@file:Suppress("MagicNumber")

package com.mmlab.supercontroller.feature.headeye

import android.content.Context
import android.os.SystemClock
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.google.android.play.core.splitcompat.SplitCompat
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.ImageProcessingOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarker
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarkerResult
import com.mmlab.supercontroller.core.control.FaceEngine
import com.mmlab.supercontroller.core.domain.control.FaceSample
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.math.asin
import kotlin.math.atan2

/**
 * الكاميرا الأمامية (CameraX) + MediaPipe Face Landmarker، كلها على الهاتف.
 * لا تُحفظ الإطارات ولا تُرسل؛ نستخرج منها زاويتي الرأس ودرجة إغماض العينين فقط.
 * يُنشأ بالانعكاس من التطبيق الأساسي، لذلك يلزمه منشئ بلا معاملات.
 */
class MediaPipeFaceEngine : FaceEngine {
    private var landmarker: FaceLandmarker? = null
    private var provider: ProcessCameraProvider? = null
    private var executor: ExecutorService? = null

    override fun start(context: Context, owner: LifecycleOwner, onFace: (FaceSample?) -> Unit) {
        // أصول الوحدة (النموذج) تُقرأ من سياق ثُبّتت فيه الوحدة
        SplitCompat.install(context)
        val main = ContextCompat.getMainExecutor(context)
        val options = FaceLandmarker.FaceLandmarkerOptions.builder()
            .setBaseOptions(BaseOptions.builder().setModelAssetPath(MODEL).setDelegate(Delegate.CPU).build())
            .setRunningMode(RunningMode.LIVE_STREAM)
            .setNumFaces(1)
            .setOutputFaceBlendshapes(true)
            .setOutputFacialTransformationMatrixes(true)
            .setResultListener { result: FaceLandmarkerResult, _ -> main.execute { onFace(sample(result)) } }
            .setErrorListener { main.execute { onFace(null) } }
            .build()
        val lm = FaceLandmarker.createFromOptions(context, options)
        landmarker = lm
        val worker = Executors.newSingleThreadExecutor().also { executor = it }
        val analysis = ImageAnalysis.Builder()
            .setResolutionSelector(
                ResolutionSelector.Builder().setResolutionStrategy(
                    ResolutionStrategy(android.util.Size(640, 480), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER),
                ).build(),
            )
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
            .build()
        analysis.setAnalyzer(worker) { frame -> analyze(lm, frame) }
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            val p = future.get()
            provider = p
            runCatching {
                p.unbindAll()
                p.bindToLifecycle(owner, CameraSelector.DEFAULT_FRONT_CAMERA, analysis)
            }.onFailure { onFace(null) }
        }, main)
    }

    override fun stop() {
        runCatching { provider?.unbindAll() }
        provider = null
        runCatching { landmarker?.close() }
        landmarker = null
        executor?.shutdown()
        executor = null
    }

    // نسلّم الإطار لـ MediaPipe مع زاوية دورانه، ثم نتركه فورًا
    private fun analyze(lm: FaceLandmarker, frame: ImageProxy) {
        frame.use {
            val image = BitmapImageBuilder(it.toBitmap()).build()
            val rotation = ImageProcessingOptions.builder().setRotationDegrees(it.imageInfo.rotationDegrees).build()
            runCatching { lm.detectAsync(image, rotation, SystemClock.uptimeMillis()) }
        }
    }

    /**
     * زاويتا الرأس من مصفوفة تحويل الوجه (عمودية الترتيب)، ونحوّلهما لمنظور المستخدم:
     * الكاميرا الأمامية ترى الوجه معكوسًا، فالتفات المستخدم لليمين يظهر يسارًا في الصورة.
     */
    private fun sample(r: FaceLandmarkerResult): FaceSample? {
        val m = r.facialTransformationMatrixes().orElse(null)?.firstOrNull() ?: return null
        val shapes = r.faceBlendshapes().orElse(null)?.firstOrNull().orEmpty()
        fun score(name: String) = shapes.firstOrNull { it.categoryName() == name }?.score() ?: 0f
        // R[row][col] = m[col * 4 + row]
        val r02 = m[8]
        val r12 = m[9]
        val r22 = m[10]
        val yaw = Math.toDegrees(atan2(r02.toDouble(), r22.toDouble())).toFloat()
        val pitch = Math.toDegrees(asin((-r12).toDouble().coerceIn(-1.0, 1.0))).toFloat()
        return FaceSample(
            timeMs = SystemClock.uptimeMillis(),
            yaw = -yaw,
            pitch = -pitch,
            blinkLeft = score("eyeBlinkLeft"),
            blinkRight = score("eyeBlinkRight"),
        )
    }

    private companion object {
        const val MODEL = "face_landmarker.task"
    }
}

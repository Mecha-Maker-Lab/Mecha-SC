package com.mmlab.supercontroller.core.control

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.mmlab.supercontroller.core.domain.control.FaceSample
import com.mmlab.supercontroller.core.domain.control.HeadEyeDetector
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * محرك تتبع الوجه. تنفيذه في وحدة head-eye التي تُنزَّل عند الطلب (MediaPipe + الكاميرا الأمامية)،
 * فلا يعرفه التطبيق الأساسي إلا بهذه الواجهة. القراءات تصل على الخيط الرئيسي، وnull تعني أن الوجه غاب.
 */
interface FaceEngine {
    fun start(context: Context, owner: LifecycleOwner, onFace: (FaceSample?) -> Unit)
    fun stop()
}

/** يشغّل محرك الوجه إن نُزِّلت وحدته ومُنح إذن الكاميرا، ويحوّل قراءاته إلى مفاتيح أوامر. */
@Singleton
class HeadEyeTracker @Inject constructor(@ApplicationContext private val context: Context) {
    private var engine: FaceEngine? = null
    private var running = false

    /** هل الوحدة مثبّتة (مُنزَّلة من Play أو مدمجة في نسخة المالك)؟ */
    fun installed(): Boolean = load() != null

    fun cameraGranted(): Boolean = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    /** يبدأ التتبع؛ يعيد false إن تعذّر (لا وحدة أو لا إذن). */
    fun start(serviceContext: Context, owner: LifecycleOwner, onKey: (String) -> Unit): Boolean {
        if (running) return true
        if (!cameraGranted()) return false
        val e = load() ?: return false
        val detector = HeadEyeDetector()
        running = runCatching {
            e.start(serviceContext, owner) { s -> if (s == null) detector.onFaceLost() else detector.onSample(s)?.let(onKey) }
        }.isSuccess
        return running
    }

    fun stop() {
        if (!running) return
        running = false
        runCatching { engine?.stop() }
    }

    // نحمّل الصنف بالاسم: بعد تنزيل الوحدة يصير متاحًا في محمّل أصناف التطبيق (SplitCompat)
    private fun load(): FaceEngine? = engine ?: runCatching {
        Class.forName(ENGINE_CLASS, true, context.classLoader).getDeclaredConstructor().newInstance() as FaceEngine
    }.getOrNull()?.also { engine = it }

    companion object {
        const val ENGINE_CLASS = "com.mmlab.supercontroller.feature.headeye.MediaPipeFaceEngine"
    }
}

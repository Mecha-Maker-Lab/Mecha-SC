package com.mmlab.supercontroller.core.control

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import com.mmlab.supercontroller.core.domain.control.MotionDetector
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/**
 * حركات الهاتف من مقياس التسارع، داخل خدمة التحكم فقط وبينما التطبيق الظاهر مدعوم (توفيرًا للبطارية).
 * لا يحتاج أي إذن، ولا يُحفظ أو يُرسل شيء من القراءات.
 */
class MotionSensor @Inject constructor(@ApplicationContext private val context: Context) {
    private val manager get() = context.getSystemService(SensorManager::class.java)
    private var listener: SensorEventListener? = null

    /** للهاتف مقياس تسارع؟ */
    val available: Boolean get() = manager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null

    /** يبدأ الاستماع ويرسل كل حركة إلى [onMotion]؛ يتجاهل الطلب إن كان يعمل أصلًا. */
    fun start(onMotion: (String) -> Unit) {
        if (listener != null) return
        val sensor = manager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return
        val detector = MotionDetector()
        val l = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                detector.onSample(e.timestamp / NANOS_PER_MS, e.values[0], e.values[1], e.values[2])?.let(onMotion)
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        listener = l
        manager?.registerListener(l, sensor, SensorManager.SENSOR_DELAY_GAME)
    }

    fun stop() {
        listener?.let { manager?.unregisterListener(it) }
        listener = null
    }

    private companion object {
        const val NANOS_PER_MS = 1_000_000L
    }
}

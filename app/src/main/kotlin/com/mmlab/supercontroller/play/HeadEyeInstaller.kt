package com.mmlab.supercontroller.play

import android.content.Context
import com.google.android.play.core.splitinstall.SplitInstallManagerFactory
import com.google.android.play.core.splitinstall.SplitInstallRequest
import com.google.android.play.core.splitinstall.SplitInstallStateUpdatedListener
import com.google.android.play.core.splitinstall.model.SplitInstallSessionStatus
import com.mmlab.supercontroller.core.control.HeadEyeTracker
import com.mmlab.supercontroller.core.domain.control.HeadEyeModule
import com.mmlab.supercontroller.core.domain.control.ModuleState
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * تنزيل وحدة الرأس والعين من Play عند طلب المستخدم، مع نسبة التقدم.
 * في نسخة المالك تكون الوحدة مدمجة في الـ APK فتظهر مثبّتة مباشرة.
 */
@Singleton
class HeadEyeInstaller @Inject constructor(@ApplicationContext private val context: Context, private val tracker: HeadEyeTracker) : HeadEyeModule {
    private val manager by lazy { SplitInstallManagerFactory.create(context) }
    private val mutable = MutableStateFlow(if (tracker.installed()) ModuleState.Installed else ModuleState.NotInstalled)
    override val state: StateFlow<ModuleState> = mutable.asStateFlow()
    override val sizeMb: Int = SIZE_MB

    private val listener = SplitInstallStateUpdatedListener { s ->
        if (MODULE !in s.moduleNames()) return@SplitInstallStateUpdatedListener
        mutable.value = when (s.status()) {
            SplitInstallSessionStatus.INSTALLED -> ModuleState.Installed

            SplitInstallSessionStatus.FAILED, SplitInstallSessionStatus.CANCELED -> ModuleState.Failed

            else -> {
                val total = s.totalBytesToDownload().coerceAtLeast(1)
                ModuleState.Downloading((s.bytesDownloaded() * PERCENT / total).toInt().coerceIn(0, PERCENT))
            }
        }
    }

    override fun install() {
        if (tracker.installed()) {
            mutable.value = ModuleState.Installed
            return
        }
        mutable.value = ModuleState.Downloading(0)
        runCatching {
            manager.registerListener(listener)
            manager.startInstall(SplitInstallRequest.newBuilder().addModule(MODULE).build())
                .addOnFailureListener { mutable.value = ModuleState.Failed }
        }.onFailure { mutable.value = ModuleState.Failed }
    }

    private companion object {
        const val MODULE = "headeye"
        const val PERCENT = 100
        const val SIZE_MB = 15
    }
}

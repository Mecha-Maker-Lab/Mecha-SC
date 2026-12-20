package com.mmlab.supercontroller.play

import android.app.Activity
import android.content.Context
import androidx.core.content.edit
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability
import com.google.android.play.core.review.ReviewManagerFactory
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * المراجعة داخل التطبيق والتحديث المرن من Google Play.
 * المراجعة: مرة واحدة فقط، بعد الجلسة الخامسة، وليس أثناء أي عملية (Google يقرر عرضها أو لا).
 * التحديث: مرن (يُنزَّل في الخلفية)، ثم نعرض زر "إعادة التشغيل".
 */
@Singleton
class PlayEngagement @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("play_engagement", Context.MODE_PRIVATE)
    private val updates = AppUpdateManagerFactory.create(context)
    private val reviews = ReviewManagerFactory.create(context)
    private val _updateDownloaded = MutableStateFlow(false)
    val updateDownloaded: StateFlow<Boolean> = _updateDownloaded.asStateFlow()

    fun checkForUpdate(activity: Activity) {
        updates.registerListener { state ->
            if (state.installStatus() == InstallStatus.DOWNLOADED) _updateDownloaded.value = true
        }
        updates.appUpdateInfo.addOnSuccessListener { info ->
            if (info.installStatus() == InstallStatus.DOWNLOADED) {
                _updateDownloaded.value = true
            } else if (info.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE && info.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE)) {
                runCatching {
                    updates.startUpdateFlow(info, activity, AppUpdateOptions.newBuilder(AppUpdateType.FLEXIBLE).build())
                }
            }
        }
    }

    fun completeUpdate() {
        updates.completeUpdate()
    }

    fun maybeAskForReview(activity: Activity, sessionCount: Int) {
        if (sessionCount < REVIEW_AFTER_SESSIONS || prefs.getBoolean(KEY_REVIEW_ASKED, false)) return
        prefs.edit { putBoolean(KEY_REVIEW_ASKED, true) }
        reviews.requestReviewFlow().addOnSuccessListener { info ->
            if (!activity.isFinishing) reviews.launchReviewFlow(activity, info)
        }
    }

    private companion object {
        const val REVIEW_AFTER_SESSIONS = 5
        const val KEY_REVIEW_ASKED = "review_asked"
    }
}

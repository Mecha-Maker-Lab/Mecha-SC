package com.mmlab.supercontroller.core.data.monetization

import android.content.Context
import android.content.pm.PackageManager
import com.mmlab.supercontroller.core.domain.automation.Clock
import com.mmlab.supercontroller.core.domain.edition.Edition
import com.mmlab.supercontroller.core.domain.monetization.AdsPolicy
import com.mmlab.supercontroller.core.domain.monetization.AdsRules
import com.mmlab.supercontroller.core.domain.monetization.EntitlementRules
import com.mmlab.supercontroller.core.domain.repo.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first

/** يجمع مصادر قرار الإعلانات: النسخة، الاستحقاق الموقَّع، شاشة TV، وعدد الجلسات. */
@Singleton
class DefaultAdsPolicy @Inject constructor(
    @ApplicationContext private val context: Context,
    private val edition: Edition,
    private val settings: SettingsRepository,
    private val entitlements: EntitlementStore,
    private val clock: Clock,
) : AdsPolicy {
    private val isTv by lazy { context.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK) }

    override suspend fun adsActive(): Boolean {
        if (edition.ownerUnlocked || isTv) return false
        val removed = EntitlementRules.adsRemoved(entitlements.current(), entitlements.installId(), clock.nowUtcMs())
        return AdsRules.active(settings.settings.first().sessionCount, isTv, edition.ownerUnlocked, removed)
    }
}

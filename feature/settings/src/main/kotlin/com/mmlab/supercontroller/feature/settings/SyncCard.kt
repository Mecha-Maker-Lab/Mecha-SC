package com.mmlab.supercontroller.feature.settings

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.mmlab.supercontroller.core.domain.sync.SyncError
import com.mmlab.supercontroller.core.domain.sync.SyncStatus
import com.mmlab.supercontroller.designsystem.component.PillButton
import com.mmlab.supercontroller.designsystem.component.RivetedCard
import com.mmlab.supercontroller.designsystem.component.SwitchRow
import com.mmlab.supercontroller.designsystem.theme.Oz
import com.mmlab.supercontroller.designsystem.theme.Spacing

/**
 * حساب Google والمزامنة (اختيارية دائمًا): ربط، تشغيل/إيقاف، «آخر مزامنة»، وكل خطأ برسالة وزر إصلاح.
 * الحالة تظهر هنا فقط، لا في أي شاشة أخرى.
 */
@Composable
internal fun SyncCard(status: SyncStatus, onEvent: (SettingsEvent) -> Unit, onConnect: () -> Unit, onUpdateApp: () -> Unit) {
    val c = Oz.colors
    val connected = status.enabled || status.account != null
    RivetedCard(Modifier.fillMaxWidth()) {
        if (!connected) {
            Text(stringResource(R.string.st_sync_intro), style = MaterialTheme.typography.bodySmall, color = c.inkMuted)
            PillButton(stringResource(R.string.st_sync_connect), onConnect, Modifier.padding(top = Spacing.sm))
            return@RivetedCard
        }
        status.account?.let { Text(stringResource(R.string.st_sync_account, it), style = MaterialTheme.typography.bodyMedium, color = c.ink) }
        SwitchRow(stringResource(R.string.st_sync_toggle), status.enabled, { onEvent(SettingsEvent.SetSync(it)) })
        val line = when {
            status.running -> stringResource(R.string.st_sync_running)

            status.lastSyncAt != null -> stringResource(
                R.string.st_sync_last,
                DateUtils.getRelativeTimeSpanString(status.lastSyncAt!!, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString(),
            )

            else -> stringResource(R.string.st_sync_never)
        }
        Text(line, style = MaterialTheme.typography.bodySmall, color = c.inkMuted)
        status.error?.takeIf { status.enabled }?.let { e ->
            Text(stringResource(errorText(e)), style = MaterialTheme.typography.bodySmall, color = c.warning, modifier = Modifier.padding(top = Spacing.xs))
        }
        FlowRow(
            Modifier.padding(top = Spacing.sm),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            when (status.error?.takeIf { status.enabled }) {
                SyncError.REVOKED -> PillButton(stringResource(R.string.st_sync_reconnect), onConnect)
                SyncError.NEEDS_UPDATE -> PillButton(stringResource(R.string.st_sync_update), onUpdateApp)
                else -> if (status.enabled) PillButton(stringResource(R.string.st_sync_now), { onEvent(SettingsEvent.SyncNow) })
            }
            PillButton(stringResource(R.string.st_sync_disconnect), { onEvent(SettingsEvent.Disconnect) }, filled = false)
        }
    }
}

private fun errorText(e: SyncError): Int = when (e) {
    SyncError.OFFLINE -> R.string.st_sync_err_offline
    SyncError.REVOKED -> R.string.st_sync_err_revoked
    SyncError.STORAGE_FULL -> R.string.st_sync_err_full
    SyncError.NEEDS_UPDATE -> R.string.st_sync_err_update
    SyncError.FAILED -> R.string.st_sync_err_failed
}

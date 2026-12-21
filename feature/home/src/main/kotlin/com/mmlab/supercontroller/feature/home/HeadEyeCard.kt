package com.mmlab.supercontroller.feature.home

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.mmlab.supercontroller.core.domain.control.ModuleState
import com.mmlab.supercontroller.designsystem.component.PillButton
import com.mmlab.supercontroller.designsystem.component.RivetedCard
import com.mmlab.supercontroller.designsystem.theme.Oz
import com.mmlab.supercontroller.designsystem.theme.Spacing

/**
 * تجهيز الرأس والعين: تنزيل الوحدة بضغطة المستخدم، ثم إفصاح واضح قبل طلب الكاميرا.
 * الرفض لا يُعاد طلبه تلقائيًا؛ نعرض زر صفحة إعدادات التطبيق.
 */
@Composable
fun HeadEyeCard(state: MethodUiState, onEvent: (MethodEvent) -> Unit) {
    val c = Oz.colors
    val context = LocalContext.current
    fun granted() = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    var camera by remember { mutableStateOf(granted()) }
    var denied by remember { mutableStateOf(false) }
    var disclosure by remember { mutableStateOf(false) }
    // نعيد الفحص عند العودة من إعدادات النظام
    LifecycleResumeEffect(Unit) {
        camera = granted()
        onPauseOrDispose { }
    }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        camera = ok
        denied = !ok
    }

    RivetedCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Text(stringResource(R.string.he_module_title), style = MaterialTheme.typography.titleMedium, color = c.ink)
            when (val m = state.module) {
                ModuleState.Installed -> Text(stringResource(R.string.he_ready), color = c.inkMuted)

                is ModuleState.Downloading -> {
                    Text(stringResource(R.string.he_downloading, m.percent), color = c.inkMuted)
                    LinearProgressIndicator(progress = { m.percent / 100f }, modifier = Modifier.fillMaxWidth())
                }

                ModuleState.NotInstalled, ModuleState.Failed -> {
                    Text(stringResource(R.string.he_module_size, state.moduleSizeMb), color = c.inkMuted)
                    if (m == ModuleState.Failed) Text(stringResource(R.string.he_failed), color = c.error)
                    PillButton(stringResource(R.string.he_download), { onEvent(MethodEvent.InstallModule) })
                }
            }
            if (state.module == ModuleState.Installed) {
                Text(stringResource(R.string.he_camera_title), style = MaterialTheme.typography.titleMedium, color = c.ink)
                when {
                    camera -> Text(stringResource(R.string.he_camera_ready), color = c.inkMuted)

                    denied -> {
                        Text(stringResource(R.string.he_camera_denied), color = c.error)
                        PillButton(stringResource(R.string.he_open_settings), {
                            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                            runCatching { context.startActivity(intent) }
                        }, filled = false)
                    }

                    else -> PillButton(stringResource(R.string.he_camera_allow), { disclosure = true })
                }
            }
        }
    }

    // الإفصاح الواضح قبل نافذة النظام (سياسة Play للكاميرا)
    if (disclosure) {
        AlertDialog(
            onDismissRequest = { disclosure = false },
            title = { Text(stringResource(R.string.he_camera_title)) },
            text = { Text(stringResource(R.string.he_camera_disclosure)) },
            confirmButton = {
                TextButton({
                    disclosure = false
                    request.launch(Manifest.permission.CAMERA)
                }) { Text(stringResource(R.string.he_continue)) }
            },
            dismissButton = { TextButton({ disclosure = false }) { Text(stringResource(R.string.he_not_now)) } },
        )
    }
}

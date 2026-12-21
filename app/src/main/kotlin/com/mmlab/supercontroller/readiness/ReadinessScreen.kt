package com.mmlab.supercontroller.readiness

import android.content.ActivityNotFoundException
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.mmlab.supercontroller.R
import com.mmlab.supercontroller.designsystem.R as DsR
import com.mmlab.supercontroller.designsystem.component.OzTopBar
import com.mmlab.supercontroller.designsystem.component.PillButton
import com.mmlab.supercontroller.designsystem.component.RivetedCard
import com.mmlab.supercontroller.designsystem.component.StatusLine
import com.mmlab.supercontroller.designsystem.theme.Oz
import com.mmlab.supercontroller.designsystem.theme.Spacing

/** صفحة الجاهزية: ما يعمل وما ينقص، وكل نقص بزر «أصلحها» يفتح المكان الصحيح مباشرة. */
@Composable
fun ReadinessRoute(onBack: () -> Unit) {
    val context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { tick++ }
    val checks = remember(tick) { Readiness.checks(context) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { tick++ }
    val c = Oz.colors
    val ready = checks.filter { it.required }.all { it.ok }
    Column(Modifier.fillMaxSize()) {
        OzTopBar(stringResource(R.string.rd_title), onBack = onBack)
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(Spacing.screen),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item {
                StatusLine(
                    if (ready) DsR.drawable.ic_check_circle else DsR.drawable.ic_warning,
                    stringResource(if (ready) R.string.rd_ready else R.string.rd_not_ready),
                    if (ready) c.success else c.warning,
                    Modifier.widthIn(max = Spacing.contentMaxWidth).fillMaxWidth(),
                )
            }
            items(checks, key = { it.id }) { ch ->
                RivetedCard(Modifier.widthIn(max = Spacing.contentMaxWidth).fillMaxWidth()) {
                    StatusLine(
                        if (ch.ok) DsR.drawable.ic_check_circle else DsR.drawable.ic_warning,
                        stringResource(ch.title),
                        when {
                            ch.ok -> c.success
                            ch.required -> c.error
                            else -> c.inkMuted
                        },
                    )
                    Text(stringResource(ch.why), style = MaterialTheme.typography.bodyMedium, color = c.ink, modifier = Modifier.padding(top = Spacing.xs))
                    if (!ch.ok) {
                        PillButton(stringResource(R.string.rd_fix), {
                            val p = ch.permission
                            if (p != null) {
                                ask.launch(p)
                            } else {
                                try {
                                    context.startActivity(Readiness.fixIntent(context, ch.id))
                                } catch (_: ActivityNotFoundException) {
                                    context.startActivity(Readiness.fixIntent(context, "app").setAction(Settings.ACTION_APPLICATION_DETAILS_SETTINGS))
                                }
                            }
                        }, Modifier.padding(top = Spacing.sm), icon = DsR.drawable.ic_open_in_new)
                    }
                }
            }
        }
    }
}

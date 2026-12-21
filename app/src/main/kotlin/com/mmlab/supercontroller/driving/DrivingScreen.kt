package com.mmlab.supercontroller.driving

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.mmlab.supercontroller.R
import com.mmlab.supercontroller.core.control.AutoScroller
import com.mmlab.supercontroller.core.control.ControlSessionService
import com.mmlab.supercontroller.core.domain.control.SupportedApps
import com.mmlab.supercontroller.core.domain.repo.SettingsRepository
import com.mmlab.supercontroller.designsystem.R as DsR
import com.mmlab.supercontroller.designsystem.component.filterTouchesWhenObscured
import com.mmlab.supercontroller.designsystem.theme.Oz
import com.mmlab.supercontroller.designsystem.theme.Spacing
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

@HiltViewModel
class DrivingViewModel @Inject constructor(private val scroller: AutoScroller, settings: SettingsRepository) : ViewModel() {
    /** هل التمرير التلقائي يعمل الآن. */
    val uiState = scroller.running

    fun toggleScroll() = scroller.toggle()

    private val preferred = settings.settings.map { it.preferredApp }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** التطبيق المفضل أو أول تطبيق مدعوم مثبت. */
    fun launchIntent(context: Context): Intent? {
        val pm = context.packageManager
        val pkg = (listOfNotNull(preferred.value) + SupportedApps.packages).firstOrNull { pm.getLaunchIntentForPackage(it) != null }
        return pkg?.let { pm.getLaunchIntentForPackage(it) }?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}

/**
 * شاشة القيادة: أربعة أزرار ضخمة فقط، بلمسة واحدة لكل منها، وتباين عالٍ.
 * لا قراءة ولا إعدادات هنا: التحكم الفعلي بأزرار السيارة والصوت، والراكب يستخدم الشاشة.
 */
@Composable
fun DrivingRoute(onExit: () -> Unit, onMika: () -> Unit, viewModel: DrivingViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val scrolling by viewModel.uiState.collectAsStateWithLifecycle()
    val c = Oz.colors
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().padding(Spacing.screen),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.driving_note), style = MaterialTheme.typography.bodyLarge, color = c.ink)
        Big(stringResource(R.string.driving_open_app), DsR.drawable.ic_apps) {
            ControlSessionService.start(context)
            viewModel.launchIntent(context)?.let(context::startActivity)
        }
        Big(stringResource(if (scrolling) R.string.driving_scroll_stop else R.string.driving_scroll_start), DsR.drawable.ic_skip_next) {
            viewModel.toggleScroll()
        }
        Big(stringResource(R.string.driving_mika), DsR.drawable.ic_mic, onClick = onMika)
        Big(stringResource(R.string.driving_exit), DsR.drawable.ic_close, primary = false, onClick = onExit)
    }
}

@Composable
private fun ColumnScope.Big(label: String, icon: Int, primary: Boolean = true, onClick: () -> Unit) {
    val c = Oz.colors
    Button(
        onClick,
        Modifier.fillMaxWidth().weight(1f).heightIn(min = 88.dp).filterTouchesWhenObscured(),
        colors = if (primary) {
            ButtonDefaults.buttonColors(
                containerColor = c.accent,
                contentColor = c.onAccent,
            )
        } else {
            ButtonDefaults.outlinedButtonColors(contentColor = c.ink)
        },
        border = if (primary) null else BorderStroke(2.dp, c.border),
        shape = MaterialTheme.shapes.large,
    ) {
        Icon(painterResource(icon), null, Modifier.size(40.dp))
        Text(label, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(start = Spacing.md))
    }
}

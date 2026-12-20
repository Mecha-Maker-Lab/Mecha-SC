package com.mmlab.supercontroller.feature.adbreak

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mmlab.supercontroller.core.domain.repo.InterstitialState
import com.mmlab.supercontroller.designsystem.R as DsR
import com.mmlab.supercontroller.designsystem.component.MechanicalLoader
import com.mmlab.supercontroller.designsystem.component.OzMood
import com.mmlab.supercontroller.designsystem.component.OzRobot
import com.mmlab.supercontroller.designsystem.component.OzTopBar
import com.mmlab.supercontroller.designsystem.component.PillButton
import com.mmlab.supercontroller.designsystem.component.StatusLine
import com.mmlab.supercontroller.designsystem.theme.Oz
import com.mmlab.supercontroller.designsystem.theme.Spacing

/**
 * @param onBack رجوع دون إعلان: الاستراحة تبقى مستحقة، والضغطة التالية في السيارة تعيد فتح الشاشة.
 * @param onFinished اكتملت الاستراحة: نعود إلى TikTok.
 */
@Composable
fun AdBreakRoute(onBack: () -> Unit, onFinished: () -> Unit, viewModel: AdBreakViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(state.finished) { if (state.finished) onFinished() }
    AdBreakScreen(state, viewModel::onEvent, onBack)
}

/** شاشة الاستراحة الإعلانية: زر واحد واضح، والإعلان يبدأ فقط بعد النقر عليه. */
@Composable
fun AdBreakScreen(state: AdBreakUiState, onEvent: (AdBreakEvent) -> Unit, onBack: () -> Unit) {
    val c = Oz.colors
    Column(Modifier.fillMaxSize().background(c.background)) {
        OzTopBar(stringResource(R.string.ab_title), onBack = onBack, backLabel = stringResource(R.string.ab_back))
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Spacing.screen),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = Spacing.contentMaxWidth).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                val unavailable = state.phase == InterstitialState.UNAVAILABLE
                OzRobot(if (unavailable) OzMood.CONFUSED else OzMood.EXPLAINING, Modifier.size(width = 140.dp, height = 168.dp))
                Spacer(Modifier.height(Spacing.md))
                Text(
                    stringResource(R.string.ab_heading),
                    style = MaterialTheme.typography.headlineSmall,
                    color = c.ink,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { heading() },
                )
                Spacer(Modifier.height(Spacing.sm))
                Text(stringResource(R.string.ab_body), style = MaterialTheme.typography.bodyLarge, color = c.inkMuted, textAlign = TextAlign.Center)
                Spacer(Modifier.height(Spacing.lg))
                when {
                    state.finished || state.phase == InterstitialState.DONE -> MechanicalLoader(stringResource(R.string.ab_returning))

                    state.phase == InterstitialState.READY -> PillButton(
                        stringResource(R.string.ab_watch),
                        { onEvent(AdBreakEvent.Watch) },
                        Modifier.fillMaxWidth(),
                        icon = DsR.drawable.ic_ads_click,
                    )

                    unavailable -> {
                        // لا إعلان (لا إنترنت أو فشل التحميل): المتابعة دون إعلان متاحة دائمًا، مع إعادة المحاولة
                        StatusLine(DsR.drawable.ic_info, stringResource(R.string.ab_unavailable), c.info)
                        Spacer(Modifier.height(Spacing.md))
                        PillButton(stringResource(R.string.ab_continue), { onEvent(AdBreakEvent.ContinueWithoutAd) }, Modifier.fillMaxWidth())
                        Spacer(Modifier.height(Spacing.sm))
                        PillButton(stringResource(R.string.ab_retry), { onEvent(AdBreakEvent.Retry) }, filled = false, icon = DsR.drawable.ic_refresh)
                    }

                    else -> MechanicalLoader(stringResource(R.string.ab_loading))
                }
            }
        }
    }
}

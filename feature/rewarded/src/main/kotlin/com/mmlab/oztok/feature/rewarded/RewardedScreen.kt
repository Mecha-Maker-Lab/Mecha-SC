package com.mmlab.oztok.feature.rewarded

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
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mmlab.oztok.designsystem.R as DsR
import com.mmlab.oztok.designsystem.component.MechanicalLoader
import com.mmlab.oztok.designsystem.component.OzMood
import com.mmlab.oztok.designsystem.component.OzRobot
import com.mmlab.oztok.designsystem.component.OzTopBar
import com.mmlab.oztok.designsystem.component.PillButton
import com.mmlab.oztok.designsystem.component.StatusLine
import com.mmlab.oztok.designsystem.format.latinQuantity
import com.mmlab.oztok.designsystem.theme.Oz
import com.mmlab.oztok.designsystem.theme.Spacing

@Composable
fun RewardedRoute(onBack: () -> Unit, onSubscribe: () -> Unit, viewModel: RewardedViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    RewardedScreen(state, viewModel::onEvent, onBack, onSubscribe)
}

/** شاشة نفاد الرصيد: زر واحد واضح، والإعلان يبدأ فقط بعد النقر عليه. */
@Composable
fun RewardedScreen(state: RewardedUiState, onEvent: (RewardedEvent) -> Unit, onBack: () -> Unit, onSubscribe: () -> Unit) {
    val c = Oz.colors
    val res = LocalContext.current.resources
    Column(Modifier.fillMaxSize().background(c.background)) {
        OzTopBar(stringResource(R.string.rw_title), onBack = onBack, backLabel = stringResource(R.string.rw_back))
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Spacing.screen),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = Spacing.contentMaxWidth).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                val granted = state.phase == RewardedPhase.GRANTED
                OzRobot(if (granted) OzMood.HAPPY else OzMood.EXPLAINING, Modifier.size(width = 140.dp, height = 168.dp))
                Spacer(Modifier.height(Spacing.md))
                Text(
                    stringResource(if (granted) R.string.rw_done_title else R.string.rw_empty_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = c.ink,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { heading() },
                )
                Spacer(Modifier.height(Spacing.sm))
                Text(
                    stringResource(if (granted) R.string.rw_done_body else R.string.rw_empty_body),
                    style = MaterialTheme.typography.bodyLarge,
                    color = c.inkMuted,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(Spacing.lg))
                when (state.phase) {
                    RewardedPhase.OFFER -> PillButton(
                        res.latinQuantity(R.plurals.rw_button, state.rewardScrolls),
                        { onEvent(RewardedEvent.Watch) },
                        Modifier.fillMaxWidth(),
                        icon = DsR.drawable.ic_ads_click,
                    )

                    RewardedPhase.LOADING -> MechanicalLoader(stringResource(R.string.rw_loading))

                    RewardedPhase.WAITING_GRANT -> {
                        MechanicalLoader(stringResource(R.string.rw_adding))
                        Text(stringResource(R.string.rw_adding), style = MaterialTheme.typography.bodyMedium, color = c.inkMuted)
                    }

                    RewardedPhase.UNAVAILABLE -> {
                        // الزر معطّل مع تلميح قصير، وزر إعادة المحاولة متاح
                        PillButton(res.latinQuantity(R.plurals.rw_button, state.rewardScrolls), {}, Modifier.fillMaxWidth(), enabled = false)
                        Spacer(Modifier.height(Spacing.sm))
                        StatusLine(DsR.drawable.ic_info, stringResource(R.string.rw_unavailable), c.info)
                        Spacer(Modifier.height(Spacing.sm))
                        PillButton(stringResource(R.string.rw_retry), { onEvent(RewardedEvent.Retry) }, filled = false, icon = DsR.drawable.ic_refresh)
                    }

                    RewardedPhase.GRANTED -> PillButton(stringResource(R.string.rw_close), onBack, Modifier.fillMaxWidth())
                }
                if (!granted) {
                    Spacer(Modifier.height(Spacing.md))
                    PillButton(stringResource(R.string.rw_subscribe), onSubscribe, Modifier.fillMaxWidth(), filled = false)
                }
            }
        }
    }
}

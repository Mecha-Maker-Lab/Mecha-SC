package com.mmlab.oztok.feature.subscription

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mmlab.oztok.core.domain.plan.ResetPeriod
import com.mmlab.oztok.core.domain.repo.PurchaseStatus
import com.mmlab.oztok.designsystem.R as DsR
import com.mmlab.oztok.designsystem.component.LoadingState
import com.mmlab.oztok.designsystem.component.OzMood
import com.mmlab.oztok.designsystem.component.OzStateView
import com.mmlab.oztok.designsystem.component.OzTopBar
import com.mmlab.oztok.designsystem.component.PillButton
import com.mmlab.oztok.designsystem.component.RivetedCard
import com.mmlab.oztok.designsystem.component.StatusLine
import com.mmlab.oztok.designsystem.component.filterTouchesWhenObscured
import com.mmlab.oztok.designsystem.format.latinQuantity
import com.mmlab.oztok.designsystem.theme.Oz
import com.mmlab.oztok.designsystem.theme.Spacing

@Composable
fun SubscriptionRoute(onBack: () -> Unit, viewModel: SubscriptionViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    SubscriptionScreen(state, viewModel::onEvent, onBack)
}

@Composable
fun SubscriptionScreen(state: SubscriptionUiState, onEvent: (SubscriptionEvent) -> Unit, onBack: () -> Unit) {
    val c = Oz.colors
    val res = LocalContext.current.resources
    val language = LocalConfiguration.current.locales[0].language
    Column(Modifier.fillMaxSize().background(c.background)) {
        OzTopBar(stringResource(R.string.sub_title), onBack = onBack, backLabel = stringResource(R.string.sub_back))
        when {
            state.loading && state.plans.isEmpty() -> LoadingState(stringResource(R.string.sub_loading))

            state.plans.isEmpty() -> OzStateView(
                OzMood.CONFUSED,
                stringResource(R.string.sub_empty_title),
                stringResource(R.string.sub_empty_body),
                actionLabel = stringResource(R.string.sub_retry),
                actionIcon = DsR.drawable.ic_refresh,
                onAction = { onEvent(SubscriptionEvent.Load) },
            )

            else -> Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(Spacing.screen),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(Modifier.widthIn(max = Spacing.contentMaxWidth).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    Text(stringResource(R.string.sub_intro), style = MaterialTheme.typography.bodyLarge, color = c.ink)
                    StatusMessage(state.status)
                    state.plans.forEach { plan ->
                        val price = plan.productId?.let { state.prices[it] }
                        val current = plan.id == state.currentPlanId
                        RivetedCard(Modifier.fillMaxWidth()) {
                            Text(plan.displayName(language), style = MaterialTheme.typography.titleLarge, color = c.ink)
                            Spacer(Modifier.height(Spacing.xs))
                            val quota = plan.quota
                            Text(
                                when {
                                    quota == null -> stringResource(R.string.sub_unlimited)
                                    plan.period == ResetPeriod.WEEKLY -> res.latinQuantity(R.plurals.sub_weekly, quota)
                                    else -> res.latinQuantity(R.plurals.sub_monthly, quota)
                                },
                                style = MaterialTheme.typography.bodyLarge,
                                color = c.inkMuted,
                            )
                            Spacer(Modifier.height(Spacing.md))
                            if (current) {
                                StatusLine(DsR.drawable.ic_check_circle, stringResource(R.string.sub_current), c.success)
                            } else {
                                PillButton(
                                    if (price != null) stringResource(R.string.sub_buy, price.formattedPrice) else stringResource(R.string.sub_price_loading),
                                    { plan.productId?.let { onEvent(SubscriptionEvent.Buy(it)) } },
                                    // حماية من النقر الخادع فوق نوافذ أخرى (tapjacking)
                                    Modifier.fillMaxWidth().filterTouchesWhenObscured(),
                                    enabled = price != null && state.status != PurchaseStatus.VERIFYING,
                                )
                            }
                        }
                    }
                    PillButton(stringResource(R.string.sub_restore), {
                        onEvent(SubscriptionEvent.Restore)
                    }, Modifier.fillMaxWidth(), filled = false, icon = DsR.drawable.ic_restart_alt)
                }
            }
        }
    }
}

@Composable
private fun StatusMessage(status: PurchaseStatus) {
    val c = Oz.colors
    when (status) {
        PurchaseStatus.PENDING -> StatusLine(DsR.drawable.ic_info, stringResource(R.string.sub_pending), c.info)
        PurchaseStatus.VERIFYING -> StatusLine(DsR.drawable.ic_sync, stringResource(R.string.sub_verifying), c.info)
        PurchaseStatus.ACTIVE -> StatusLine(DsR.drawable.ic_check_circle, stringResource(R.string.sub_active), c.success)
        PurchaseStatus.FAILED -> StatusLine(DsR.drawable.ic_error, stringResource(R.string.sub_failed), c.error)
        PurchaseStatus.IDLE -> Unit
    }
}

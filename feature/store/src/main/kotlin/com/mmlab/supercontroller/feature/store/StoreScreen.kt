package com.mmlab.supercontroller.feature.store

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mmlab.supercontroller.core.domain.monetization.ProductIds
import com.mmlab.supercontroller.core.domain.monetization.ProductKind
import com.mmlab.supercontroller.core.domain.monetization.PurchaseResult
import com.mmlab.supercontroller.core.domain.monetization.RewardKind
import com.mmlab.supercontroller.core.domain.monetization.StoreProduct
import com.mmlab.supercontroller.core.domain.monetization.StoreState
import com.mmlab.supercontroller.core.domain.monetization.Tier
import com.mmlab.supercontroller.designsystem.R as DsR
import com.mmlab.supercontroller.designsystem.component.LoadingState
import com.mmlab.supercontroller.designsystem.component.PillButton
import com.mmlab.supercontroller.designsystem.component.RivetedCard
import com.mmlab.supercontroller.designsystem.component.SectionTitle
import com.mmlab.supercontroller.designsystem.component.StatusLine
import com.mmlab.supercontroller.designsystem.format.latinString
import com.mmlab.supercontroller.designsystem.theme.Oz
import com.mmlab.supercontroller.designsystem.theme.Spacing

/** النشاط المضيف لنافذة الشراء. */
tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun StoreRoute(viewModel: StoreViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snack = remember { SnackbarHostState() }
    val context = LocalContext.current
    LaunchedEffect(viewModel) {
        viewModel.results.collect { r ->
            snack.showSnackbar(
                context.getString(
                    when (r) {
                        PurchaseResult.VERIFIED -> R.string.sx_verified
                        PurchaseResult.PENDING -> R.string.sx_pending
                        PurchaseResult.CANCELLED -> R.string.sx_cancelled
                        PurchaseResult.OFFLINE -> R.string.sx_offline
                        PurchaseResult.FAILED -> R.string.sx_failed
                    },
                ),
            )
        }
    }
    val activity = context.findActivity()
    StoreScreen(
        state,
        onBuy = { id -> activity?.let { viewModel.buy(it, id) } },
        onRestore = viewModel::restore,
        onReward = { k -> activity?.let { viewModel.reward(it, k) } },
        snack = snack,
    )
}

@Composable
fun StoreScreen(state: StoreUiState, onBuy: (String) -> Unit, onRestore: () -> Unit, onReward: (RewardKind) -> Unit, snack: SnackbarHostState) {
    val c = Oz.colors
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(Spacing.screen),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = Spacing.contentMaxWidth).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                if (state.owner) {
                    RivetedCard(Modifier.fillMaxWidth()) { StatusLine(DsR.drawable.ic_check_circle, stringResource(R.string.sx_owner), c.success) }
                    return@Column
                }
                when (val s = state.store) {
                    StoreState.Loading -> LoadingState(stringResource(R.string.sx_loading))

                    StoreState.Unavailable -> RivetedCard(Modifier.fillMaxWidth()) {
                        StatusLine(DsR.drawable.ic_warning, stringResource(R.string.sx_unavailable), c.warning)
                    }

                    is StoreState.Ready -> {
                        SectionTitle(stringResource(R.string.sx_subscriptions))
                        ProductIds.subscriptions.forEach { id ->
                            s.products.firstOrNull { it.id == id }?.let { p -> SubscriptionCard(p, state, onBuy) }
                        }
                        SectionTitle(stringResource(R.string.sx_packs))
                        RivetedCard(Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.sx_tokens_rule), style = MaterialTheme.typography.bodyMedium, color = c.ink)
                            Text(stringResource(R.string.sx_link_notice), style = MaterialTheme.typography.bodySmall, color = c.warning)
                        }
                        s.products.filter { it.kind == ProductKind.TOKENS }.forEach { p ->
                            RivetedCard(Modifier.fillMaxWidth()) {
                                Text(stringResource(packLabel(p.id)), style = MaterialTheme.typography.titleMedium, color = c.ink)
                                PillButton(p.price, { onBuy(p.id) }, Modifier.padding(top = Spacing.sm), enabled = !state.busy)
                            }
                        }
                    }
                }
                if (state.rewardsAvailable) {
                    SectionTitle(stringResource(R.string.sx_rewards))
                    RivetedCard(Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.sx_rewards_note), style = MaterialTheme.typography.bodySmall, color = c.inkMuted)
                        listOf(
                            RewardKind.AD_FREE_HOUR to R.string.sx_reward_hour,
                            RewardKind.TOKENS_30 to R.string.sx_reward_tokens,
                            RewardKind.AUTOMATION_SLOT to R.string.sx_reward_slot,
                        )
                            .forEach { (k, l) ->
                                PillButton(stringResource(l), {
                                    onReward(k)
                                }, Modifier.padding(top = Spacing.sm), enabled = !state.busy, filled = false, icon = DsR.drawable.ic_ads_click)
                            }
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    PillButton(stringResource(R.string.sx_restore), onRestore, enabled = !state.busy, filled = false, icon = DsR.drawable.ic_refresh)
                    PillButton(stringResource(R.string.sx_manage), {
                        // إدارة الاشتراك في Google Play (رابط رسمي)
                        val uri = Uri.parse("https://play.google.com/store/account/subscriptions?package=${context.packageName}")
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                    }, filled = false, icon = DsR.drawable.ic_open_in_new)
                }
                Text(stringResource(R.string.sx_legal), style = MaterialTheme.typography.bodySmall, color = c.inkMuted)
            }
        }
        SnackbarHost(snack)
    }
}

@Composable
private fun SubscriptionCard(p: StoreProduct, state: StoreUiState, onBuy: (String) -> Unit) {
    val c = Oz.colors
    val tier = ProductIds.tierOf(p.id)
    val active = tier != null && tier == state.tier
    RivetedCard(Modifier.fillMaxWidth()) {
        Text(stringResource(subLabel(p.id)), style = MaterialTheme.typography.titleMedium, color = c.ink)
        Text(stringResource(subBenefits(p.id)), style = MaterialTheme.typography.bodyMedium, color = c.inkMuted)
        if (active) {
            StatusLine(DsR.drawable.ic_check_circle, stringResource(R.string.sx_active), c.success)
        } else {
            val label = if (p.hasTrial) latinString(R.string.sx_trial, p.price) else latinString(R.string.sx_per_month, p.price)
            PillButton(label, { onBuy(p.id) }, Modifier.padding(top = Spacing.sm), enabled = !state.busy)
        }
    }
}

private fun subLabel(id: String) = when (id) {
    ProductIds.BASIC -> R.string.sx_basic
    ProductIds.ADVANCED -> R.string.sx_advanced
    else -> R.string.sx_pro
}

private fun subBenefits(id: String) = when (id) {
    ProductIds.BASIC -> R.string.sx_basic_b
    ProductIds.ADVANCED -> R.string.sx_advanced_b
    else -> R.string.sx_pro_b
}

private fun packLabel(id: String) = when (id) {
    ProductIds.TOKENS_500 -> R.string.sx_pack_500
    ProductIds.TOKENS_2000 -> R.string.sx_pack_2000
    else -> R.string.sx_pack_10000
}

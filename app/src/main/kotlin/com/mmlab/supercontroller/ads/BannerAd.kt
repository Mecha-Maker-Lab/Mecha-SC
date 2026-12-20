package com.mmlab.supercontroller.ads

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.mmlab.supercontroller.R
import com.mmlab.supercontroller.designsystem.theme.Oz
import com.mmlab.supercontroller.designsystem.theme.Spacing

/** شريط إعلان متكيّف أسفل الشاشة الرئيسية، مع وسم "إعلان" واضح. */
@Composable
fun BannerAd(ads: AdsManager) {
    val context = LocalContext.current
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val width = maxWidth.value.toInt()
        val view = remember(width) {
            AdView(context).apply {
                adUnitId = ads.bannerUnitId
                setAdSize(AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(context, width))
                loadAd(ads.request())
            }
        }
        DisposableEffect(view) { onDispose { view.destroy() } }
        Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
            Text(
                stringResource(R.string.ad_label),
                style = MaterialTheme.typography.labelSmall,
                color = Oz.colors.inkMuted,
                modifier = Modifier.padding(horizontal = Spacing.md),
            )
            AndroidView({ view }, Modifier.fillMaxWidth())
        }
    }
}

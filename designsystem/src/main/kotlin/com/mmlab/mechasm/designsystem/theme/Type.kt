package com.mmlab.mechasm.designsystem.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.mmlab.mechasm.designsystem.R

/** IBM Plex Sans Arabic لكل النصوص في اللغتين (OFL). */
val PlexArabic = FontFamily(
    Font(R.font.ibm_plex_sans_arabic_regular, FontWeight.Normal),
    Font(R.font.ibm_plex_sans_arabic_semibold, FontWeight.SemiBold),
    Font(R.font.ibm_plex_sans_arabic_bold, FontWeight.Bold),
)

/** ارتفاع سطر أطول قليلًا يناسب العربية، وبلا تباعد أحرف. */
private fun style(size: Int, weight: FontWeight, line: Float = 1.5f) = TextStyle(
    fontFamily = PlexArabic,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = (size * line).sp,
    letterSpacing = 0.em,
)

/** مقياس Material 3: العناوين 700، الأزرار 600، النص 400. */
val OzTypography = Typography(
    displayLarge = style(52, FontWeight.Bold, 1.2f),
    displayMedium = style(42, FontWeight.Bold, 1.2f),
    displaySmall = style(34, FontWeight.Bold, 1.25f),
    headlineLarge = style(30, FontWeight.Bold, 1.3f),
    headlineMedium = style(26, FontWeight.Bold, 1.3f),
    headlineSmall = style(22, FontWeight.Bold, 1.35f),
    titleLarge = style(22, FontWeight.Bold, 1.4f),
    titleMedium = style(18, FontWeight.Bold),
    titleSmall = style(16, FontWeight.Bold),
    bodyLarge = style(18, FontWeight.Normal, 1.6f),
    bodyMedium = style(16, FontWeight.Normal, 1.6f),
    bodySmall = style(14, FontWeight.Normal, 1.55f),
    labelLarge = style(16, FontWeight.SemiBold),
    labelMedium = style(14, FontWeight.SemiBold),
    labelSmall = style(12, FontWeight.SemiBold),
)

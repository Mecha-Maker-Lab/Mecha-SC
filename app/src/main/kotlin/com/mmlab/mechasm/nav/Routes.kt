package com.mmlab.mechasm.nav

import kotlinx.serialization.Serializable

/** مسارات التنقل الآمنة النوع. */
@Serializable data object OnboardingRoute

// التبويبان
@Serializable data object HomeTab

@Serializable data object SettingsTab

// الشاشات الفرعية
@Serializable data class MethodRoute(val method: String)

@Serializable data object PermissionsRoute

@Serializable data class SettingsPageRoute(val page: String)

@Serializable data object AdBreakRoute

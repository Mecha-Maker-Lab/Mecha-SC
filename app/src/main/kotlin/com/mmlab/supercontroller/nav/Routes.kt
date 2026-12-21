package com.mmlab.supercontroller.nav

import kotlinx.serialization.Serializable

/** مسارات التنقل الآمنة النوع. */
@Serializable data object OnboardingRoute

// التبويبات الأربعة
@Serializable data object ControlTab

@Serializable data object AutomationsTab

@Serializable data object StoreTab

@Serializable data object SettingsTab

// الشاشات الفرعية
@Serializable data class MethodRoute(val method: String)

@Serializable data class EditorRoute(val id: String = "")

@Serializable data object ReadinessRoute

@Serializable data object DevicesRoute

@Serializable data object SearchRoute

@Serializable data object DrivingRoute

@Serializable data object AdBreakRoute

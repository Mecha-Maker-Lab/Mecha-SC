package com.mmlab.supercontroller.devices

import androidx.compose.runtime.Composable

/** شاشة الأجهزة تأتي من وحدة الأجهزة؛ هذا الغلاف يبقي التنقل ثابتًا. */
@Composable
fun DevicesHost(onBack: () -> Unit) = com.mmlab.supercontroller.feature.devices.DevicesRoute(onBack = onBack)

/** يد الألعاب من وحدة الأجهزة أيضًا (تشترك معها في اتصال الكمبيوتر). */
@Composable
fun GamepadHost(onBack: () -> Unit, onPhysical: () -> Unit) = com.mmlab.supercontroller.feature.devices.pad.PadRoute(onBack, onPhysical)

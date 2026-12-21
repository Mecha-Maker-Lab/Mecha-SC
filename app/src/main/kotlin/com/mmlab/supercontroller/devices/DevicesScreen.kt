package com.mmlab.supercontroller.devices

import androidx.compose.runtime.Composable

/** شاشة الأجهزة تأتي من وحدة الأجهزة؛ هذا الغلاف يبقي التنقل ثابتًا. */
@Composable
fun DevicesHost(onBack: () -> Unit) = com.mmlab.supercontroller.feature.devices.DevicesRoute(onBack = onBack)

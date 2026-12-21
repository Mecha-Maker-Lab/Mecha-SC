package com.mmlab.supercontroller.core.domain.control

import kotlinx.coroutines.flow.StateFlow

/** حالة وحدة تُنزَّل عند الطلب. */
sealed interface ModuleState {
    data object NotInstalled : ModuleState
    data class Downloading(val percent: Int) : ModuleState
    data object Installed : ModuleState
    data object Failed : ModuleState
}

/** وحدة الرأس والعين: حجمها التقريبي وحالتها وطلب تنزيلها (لا يُنزَّل شيء إلا بضغطة المستخدم). */
interface HeadEyeModule {
    val state: StateFlow<ModuleState>
    val sizeMb: Int
    fun install()
}

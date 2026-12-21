package com.mmlab.supercontroller.konsist

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.ext.list.withNameEndingWith
import com.lemonappdev.konsist.api.verify.assertFalse
import com.lemonappdev.konsist.api.verify.assertTrue
import org.junit.Test

/** قواعد البنية: المجال خالص، الطبقات لا تعرف ما فوقها، الميزات مستقلة، وكل ViewModel له حالة واحدة. */
class ArchitectureTest {
    private val scope = Konsist.scopeFromProduction()
    private val features = listOf("onboarding", "home", "settings", "adbreak")

    private fun filesIn(path: String) = scope.files.filter { it.path.contains(path) }

    @Test fun `domain has no android or data imports`() {
        filesIn("/core/domain/").assertFalse { file ->
            file.imports.any { it.name.startsWith("android.") || it.name.startsWith("androidx.") || it.name.startsWith("com.mmlab.supercontroller.core.data") }
        }
    }

    @Test fun `core layers never import features or app`() {
        filesIn("/core/").assertFalse { f ->
            f.imports.any { it.name.startsWith("com.mmlab.supercontroller.feature") || it.name == "com.mmlab.supercontroller.MainActivity" }
        }
    }

    @Test fun `features do not import each other`() {
        features.forEach { feature ->
            filesIn("/feature/$feature/").assertFalse { f ->
                f.imports.any { imp -> features.any { other -> other != feature && imp.name.startsWith("com.mmlab.supercontroller.feature.$other") } }
            }
        }
    }

    @Test fun `view models are hilt view models exposing one ui state`() {
        scope.classes().withNameEndingWith("ViewModel").assertTrue { vm ->
            // حالة عامة واحدة باسم uiState (الحالة الخاصة القابلة للتغيير خلفها مسموحة)
            vm.hasAnnotationWithName("HiltViewModel") && vm.properties().count { !it.hasPrivateModifier && it.name == "uiState" } == 1
        }
    }

    @Test fun `no hardcoded io or default dispatchers outside di`() {
        scope.files.filterNot { it.path.contains("/di/") }
            .assertFalse { f -> f.text.contains("Dispatchers.IO") || f.text.contains("Dispatchers.Default") }
    }

    @Test fun `tiktok package names live only in SupportedApps`() {
        scope.files.filterNot { it.name == "SupportedApps" }.assertFalse { f -> f.text.contains("\"com.zhiliaoapp.musically\"") }
    }

    @Test fun `gesture geometry lives only in GestureSpec`() {
        scope.files.filterNot { it.name == "GestureSpec" }.assertFalse { f -> f.text.contains("SWIPE_DURATION_MS =") }
    }
}

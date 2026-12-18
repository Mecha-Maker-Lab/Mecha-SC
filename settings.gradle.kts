// إعدادات المشروع: مصادر الإضافات والمكتبات، والوحدات المضمَّنة
pluginManagement {
    includeBuild("build-logic")
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}
rootProject.name = "OzTok"
include(":app")
include(":core:domain")
include(":core:data")
include(":core:control")
include(":designsystem")
include(":feature:onboarding")
include(":feature:home")
include(":feature:settings")
include(":feature:subscription")
include(":feature:rewarded")
include(":konsist")

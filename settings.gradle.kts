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
rootProject.name = "SuperController"
include(":app")
include(":core:domain")
include(":core:data")
include(":core:control")
include(":core:automation")
include(":core:devices")
include(":core:sync")
include(":designsystem")
include(":feature:onboarding")
include(":feature:home")
include(":feature:settings")
include(":feature:adbreak")
include(":feature:automations")
include(":feature:store")
include(":feature:devices")
include(":feature:headeye")
include(":konsist")

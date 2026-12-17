// طبقة المجال: Kotlin خالص بلا أي اعتماد على Android
plugins {
    id("oztok.jvm.library")
    alias(libs.plugins.kotlin.serialization)
}

dependencies {
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.json)
    implementation("javax.inject:javax.inject:1")
}

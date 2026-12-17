// طبقة المجال: Kotlin خالص بلا أي اعتماد على Android
plugins {
    id("oztok.jvm.library")
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.kover)
    alias(libs.plugins.pitest)
}

dependencies {
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.json)
    implementation("javax.inject:javax.inject:1")
}

// بوابة التغطية: 80% على الأقل لطبقة المجال
kover {
    reports {
        verify {
            rule { minBound(80) }
        }
    }
}

// اختبار الطفرات: 60% على الأقل من الطفرات تُقتل
pitest {
    targetClasses.set(listOf("com.mmlab.oztok.core.domain.*"))
    excludedClasses.set(listOf("com.mmlab.oztok.core.domain.di.*", "com.mmlab.oztok.core.domain.repo.*", "*\$\$serializer", "*\$Companion"))
    // فحوص null التي يولّدها Kotlin ليست منطقًا نختبره
    avoidCallsTo.set(listOf("kotlin.jvm.internal"))
    mutationThreshold.set(60)
    threads.set(2)
    outputFormats.set(listOf("HTML", "XML"))
    timestampedReports.set(false)
}

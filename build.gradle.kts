plugins {
    alias(libs.plugins.android.application) apply false
    // AGP 9 intègre Kotlin ; on épingle seulement la version de KGP (le SDK SumUp 7.x exige Kotlin 2.4)
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
}

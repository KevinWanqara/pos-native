// Top-level build file. Same toolchain as Printers-Wanqara20-Android so both
// projects build with the same Android Studio / Gradle setup.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
}

import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

val localProperties = Properties()
val localFile = rootProject.file("local.properties")
if (localFile.exists()) {
    localProperties.load(localFile.inputStream())
}

fun getEnvOrProperty(name: String, defaultValue: String): String =
    System.getenv(name) ?: localProperties.getProperty(name) ?: defaultValue

android {
    namespace = "com.wanqara.posnative"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.wanqara.posnative"
        minSdk = 30
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0-prototype"

        // Same API host whitelist as the printers app (AppStorage.allowedApiHosts).
        val apiHost = getEnvOrProperty("POS_API_HOST", "system.wanqara.net")
        buildConfigField("String", "DEFAULT_API_HOST", "\"$apiHost\"")
        // Package of the printers app that receives wanqaraprintermobile: intents.
        val printerPackage = getEnvOrProperty("PRINTER_APP_PACKAGE", "com.printerswanqara.release")
        buildConfigField("String", "PRINTER_APP_PACKAGE", "\"$printerPackage\"")
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-DEBUG"
        }
        // Release-speed build signed with the debug key, for testing on the
        // low-end devices. Debug Compose builds are several times slower and
        // are not representative of what the cashier will feel.
        create("staging") {
            initWith(getByName("release"))
            applicationIdSuffix = ".staging"
            versionNameSuffix = "-STAGING"
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_11)
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.foundation)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.profileinstaller)

    implementation(libs.okhttp)
    implementation(libs.okhttp.logging)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.coil.compose)

    debugImplementation(libs.androidx.ui.tooling)

    // Impresoras section (ported from Printers-Wanqara20-Android): same libraries and versions.
    implementation("com.github.DantSu:ESCPOS-ThermalPrinter-Android:3.3.0")
    implementation("com.github.anastaciocintra:escpos-coffee:4.1.0")
    implementation("com.squareup.retrofit2:retrofit:2.9.0")
    implementation("com.squareup.retrofit2:converter-gson:2.9.0")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("androidx.navigation:navigation-compose:2.8.9")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("io.coil-kt:coil-gif:2.7.0")
    implementation("androidx.appcompat:appcompat:1.7.0")

    testImplementation(libs.junit)
}

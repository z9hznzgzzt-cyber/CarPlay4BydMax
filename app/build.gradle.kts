import java.io.File
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

val localProps = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.isFile) {
        file.inputStream().use(::load)
    }
}

fun signingProp(propKey: String, envKey: String): String? =
    localProps.getProperty(propKey)?.takeIf { it.isNotBlank() }
        ?: providers.environmentVariable(envKey).orNull?.takeIf { it.isNotBlank() }

val customKeystorePath = signingProp("bydmax.keystore.path", "BYDMAX_KEYSTORE_PATH")
val customKeystorePassword = signingProp("bydmax.keystore.password", "BYDMAX_KEYSTORE_PASSWORD")
val customKeyAlias = signingProp("bydmax.key.alias", "BYDMAX_KEY_ALIAS")
val customKeyPassword = signingProp("bydmax.key.password", "BYDMAX_KEY_PASSWORD")
val hasCustomSigning = customKeystorePath != null &&
    customKeystorePassword != null &&
    customKeyAlias != null &&
    customKeyPassword != null &&
    File(customKeystorePath).isFile

android {
    namespace = "com.bydmax.carplay"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.bydmax.carplay"
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0-dev"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (hasCustomSigning) {
            create("bydmax") {
                storeFile = File(customKeystorePath!!)
                storePassword = customKeystorePassword
                keyAlias = customKeyAlias
                keyPassword = customKeyPassword
            }
        }
    }

    buildTypes {
        debug {
            // Prepare for signature-level IPC with com.bydmax.app when keystore properties are provided;
            // fall back cleanly to the default debug keystore otherwise.
            if (hasCustomSigning) {
                signingConfig = signingConfigs.getByName("bydmax")
            }
        }
        release {
            isMinifyEnabled = false
            signingConfig = if (hasCustomSigning) {
                signingConfigs.getByName("bydmax")
            } else {
                signingConfigs.getByName("debug")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    buildFeatures {
        compose = true
        aidl = true
    }

    lint {
        abortOnError = true
        warningsAsErrors = false
        disable += setOf("AndroidGradlePluginVersion", "GradleDependency", "NewerVersionAvailable")
    }
}

dependencies {
    implementation(project(":shared"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.bouncycastle)

    testImplementation(libs.junit)
    testImplementation(libs.bouncycastle)
    debugImplementation(libs.androidx.compose.ui.tooling)
}

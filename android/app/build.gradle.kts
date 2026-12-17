import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

// Supabase URL + publishable key and the backend URL come from android/config.properties (gitignored).
// Never put the Supabase secret key or the OpenAI key here: they live only on the server.
val appConfig = Properties().apply {
    val file = rootProject.file("config.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}
fun config(key: String) = "\"" + (appConfig.getProperty(key) ?: "") + "\""

android {
    namespace = "com.derekflores.contractorofficepro"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.derekflores.contractorofficepro"
        minSdk = 26
        targetSdk = 36
        versionCode = 4
        versionName = "0.4.0"
        buildConfigField("String", "SUPABASE_URL", config("SUPABASE_URL"))
        buildConfigField("String", "SUPABASE_ANON_KEY", config("SUPABASE_ANON_KEY"))
        buildConfigField("String", "BACKEND_URL", config("BACKEND_URL"))
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        create("field") {
            // A local keystore for sideloaded field-test builds (android/field-test.keystore, gitignored).
            val keystore = rootProject.file("field-test.keystore")
            if (keystore.exists()) {
                storeFile = keystore
                storePassword = appConfig.getProperty("KEYSTORE_PASSWORD")
                keyAlias = "field"
                keyPassword = appConfig.getProperty("KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("field")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    testOptions {
        // JVM unit tests: Android framework calls (e.g. the photo thumbnail cache) return defaults instead of throwing.
        unitTests.isReturnDefaultValues = true
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons)
    debugImplementation(libs.compose.ui.tooling)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(platform(libs.supabase.bom))
    implementation(libs.supabase.auth)
    implementation(libs.supabase.postgrest)
    implementation(libs.ktor.client.okhttp)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}

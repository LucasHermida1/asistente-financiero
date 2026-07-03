import java.util.Properties

// build.gradle.kts del MÓDULO app — acá sí se construye la aplicación.
// Declara: plugins aplicados, configuración de Android (SDK, versiones,
// la API key) y la lista de dependencias.

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

// Lee la API key del servicio de IA desde local.properties (que NO se sube a git).
// Así la clave no queda hardcodeada en el código.
val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
val anthropicApiKey: String = localProps.getProperty("ANTHROPIC_API_KEY", "")
val elevenApiKey: String = localProps.getProperty("ELEVENLABS_API_KEY", "")

android {
    namespace = "com.example.asistente"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.example.asistente"
        minSdk = 26              // Android 8.0 — necesario para java.time (Instant/LocalDate/YearMonth)
        targetSdk = 34
        versionCode = 1
        versionName = "0.1"

        // Inyecta las API keys como constantes en BuildConfig.
        buildConfigField("String", "ANTHROPIC_API_KEY", "\"$anthropicApiKey\"")
        // Voz neuronal (opcional). Si está vacía, Asistente usa la voz del sistema.
        buildConfigField("String", "ELEVENLABS_API_KEY", "\"$elevenApiKey\"")
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

// Le dice a Room dónde exportar el esquema (útil para migraciones futuras).
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    // Base Android / ciclo de vida
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)

    // Compose (UI). El BOM alinea todas las versiones de Compose.
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.navigation.compose)
    debugImplementation(libs.androidx.ui.tooling)

    // Room (persistencia). El compiler corre vía KSP y genera el código.
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // Red + JSON + corrutinas
    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
}

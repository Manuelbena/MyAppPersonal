import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

android {
    namespace = "com.syncro"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.manuelgalindo.syncro"
        minSdk = 26
        targetSdk = 37
        versionCode = 4
        versionName = "1.3"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // Firma de la versión para Google Play: las claves van en keystore.properties (en la raíz del
    // proyecto, fuera de git). Sin ese archivo la versión release se compila sin firmar
    val keystoreFile = rootProject.file("keystore.properties")
    if (keystoreFile.exists()) {
        val keystore = Properties().apply { keystoreFile.inputStream().use { load(it) } }
        signingConfigs {
            create("release") {
                storeFile = rootProject.file(keystore.getProperty("storeFile"))
                storePassword = keystore.getProperty("storePassword")
                keyAlias = keystore.getProperty("keyAlias")
                keyPassword = keystore.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            // R8: app más pequeña y más difícil de copiar; las reglas para Google están en proguard-rules.pro
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (keystoreFile.exists()) signingConfig = signingConfigs.getByName("release")
        }
    }
    testOptions {
        // Robolectric necesita los recursos de Android en los tests JVM
        unitTests.isIncludeAndroidResources = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "META-INF/DEPENDENCIES"
            excludes += "META-INF/INDEX.LIST"
            excludes += "META-INF/LICENSE"
            excludes += "META-INF/LICENSE.txt"
            excludes += "META-INF/license.txt"
            excludes += "META-INF/NOTICE"
            excludes += "META-INF/NOTICE.txt"
            excludes += "META-INF/notice.txt"
            excludes += "META-INF/ASL2.0"
        }
    }
}

dependencies {
    // Resumen del correo (desactivado hasta que el usuario lo activa; todo se queda en el móvil)
    implementation(project(":feature:maildigest"))
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.hilt.navigation.compose)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.com.kizitonwose.calendar.compose)
    implementation(libs.coil.compose)
    implementation(libs.coil.gif)
    implementation(libs.coil.video)
    implementation(libs.coil.network)
    implementation(libs.androidx.media3.exoplayer)
    // Saber si hay una versión nueva en Google Play (el asistente lo cuenta y lleva a la tienda)
    implementation(libs.play.app.update.ktx)
    implementation(libs.androidx.media3.ui)
    // Widget de la pantalla de inicio ("Tu día")
    implementation(libs.androidx.glance.appwidget)
    implementation(libs.androidx.glance.material3)
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.androidx.test.core)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.androidx.glance.appwidget.testing)
    // Solo para construir UserRecoverableAuthException en los tests (misma versión que trae google-api-client-android)
    testImplementation("com.google.android.gms:play-services-auth-base:18.0.4")
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
    // La versión más actual de Material 3 (donde residen las novedades Expressive)
    implementation("androidx.compose.material3:material3:1.4.0")

    // La librería de iconos extendidos (vital para usar iconos como el de "Ahorros")
    implementation(libs.androidx.compose.material.icons.extended)

    // Autenticación de Google (Credential Manager es lo más moderno)
    implementation("androidx.credentials:credentials:1.2.1")
    implementation("androidx.credentials:credentials-play-services-auth:1.2.1")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.0")

    // APIs de Google (Calendar y Tasks)
    implementation("com.google.api-client:google-api-client-android:1.35.0")
    implementation("com.google.apis:google-api-services-calendar:v3-rev20211229-1.32.1")
    implementation("com.google.apis:google-api-services-tasks:v1-rev20210709-1.32.1")

    // Autenticación con OAuth2 para las APIs
    implementation("com.google.auth:google-auth-library-oauth2-http:1.23.0")
    // Leer el texto de la foto de un ticket en el propio móvil (modelo incluido en la app: sin red ni coste)
    implementation("com.google.mlkit:text-recognition:16.0.1")
    // Gemini Nano en el propio móvil (Android AICore): entender el chat en los móviles que lo tienen
    implementation("com.google.mlkit:genai-prompt:1.0.0")
}

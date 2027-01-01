plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

// Persistent release signing values may be supplied through local Gradle properties
// or CI environment variables. Never commit the keystore or passwords to source control.
val signingStoreFilePath = providers.gradleProperty("ROZHINAGRAM_STORE_FILE")
    .orElse(providers.environmentVariable("ROZHINAGRAM_STORE_FILE")).orNull
val signingStorePassword = providers.gradleProperty("ROZHINAGRAM_STORE_PASSWORD")
    .orElse(providers.environmentVariable("ROZHINAGRAM_STORE_PASSWORD")).orNull
val signingKeyAlias = providers.gradleProperty("ROZHINAGRAM_KEY_ALIAS")
    .orElse(providers.environmentVariable("ROZHINAGRAM_KEY_ALIAS")).orNull
val signingKeyPassword = providers.gradleProperty("ROZHINAGRAM_KEY_PASSWORD")
    .orElse(providers.environmentVariable("ROZHINAGRAM_KEY_PASSWORD")).orNull
val releaseSigningConfigured = !signingStoreFilePath.isNullOrBlank() &&
    !signingStorePassword.isNullOrBlank() &&
    !signingKeyAlias.isNullOrBlank() &&
    !signingKeyPassword.isNullOrBlank()

android {
    namespace = "com.amz.messenger"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.rozhinagram.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 17
        versionName = "0.6.9"
    }

    signingConfigs {
        create("release") {
            storeFile = signingStoreFilePath?.let { file(it) }
            storePassword = signingStorePassword
            keyAlias = signingKeyAlias
            keyPassword = signingKeyPassword
        }
    }

    buildTypes {
        getByName("release") {
            if (releaseSigningConfigured) {
                signingConfig = signingConfigs.getByName("release")
            }
            isMinifyEnabled = false
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    defaultConfig {
        buildConfigField("String", "SUPABASE_URL", "\"https://jpimozrtiganabybumcp.supabase.co\"")
        buildConfigField("String", "BUILD_DATE", "\"2026-12-21\"")
        buildConfigField("String", "SUPABASE_PUBLISHABLE_KEY", "\"sb_publishable_30CK_uveRK3rY2hRxqgCDQ_ygwb5Yt7\"")
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.12.00"))
    implementation("androidx.activity:activity-compose:1.12.1")
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("me.pushy:sdk:1.0.129")
    implementation("androidx.biometric:biometric:1.1.0")
    implementation("androidx.fragment:fragment-ktx:1.8.9")
    implementation("androidx.recyclerview:recyclerview:1.4.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.10.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.10.0")
    implementation("androidx.work:work-runtime-ktx:2.11.0")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.media3:media3-exoplayer:1.11.1")
    implementation("androidx.media3:media3-database:1.11.1")
    implementation("androidx.media3:media3-ui:1.11.1")
    implementation("io.coil-kt.coil3:coil-compose:3.3.0")
    implementation("io.coil-kt.coil3:coil-gif:3.3.0")
    implementation("io.coil-kt.coil3:coil-network-ktor3:3.3.0")

    implementation(platform("io.github.jan-tennert.supabase:bom:3.5.0"))
    implementation("io.github.jan-tennert.supabase:auth-kt")
    implementation("io.github.jan-tennert.supabase:postgrest-kt")
    implementation("io.github.jan-tennert.supabase:realtime-kt")
    implementation("io.github.jan-tennert.supabase:storage-kt")

    implementation("io.ktor:ktor-client-android:3.0.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.0")
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.5")

    testImplementation("junit:junit:4.13.2")
    debugImplementation("androidx.compose.ui:ui-tooling")
}

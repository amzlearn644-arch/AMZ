plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

val sharedMessengerApp = rootProject.projectDir.parentFile.resolve("android-messenger/app")

android {
    // Reuse the already integrated Rozhinagram client source, while producing a
    // separate experimental installation so it cannot overwrite the production app.
    namespace = "com.amz.messenger"
    compileSdk = 36

    sourceSets {
        getByName("main") {
            java.setSrcDirs(listOf("src/main/java", sharedMessengerApp.resolve("src/main/java")))
            res.setSrcDirs(listOf("src/main/res", sharedMessengerApp.resolve("src/main/res")))
            assets.setSrcDirs(listOf("src/main/assets", sharedMessengerApp.resolve("src/main/assets")))
            manifest.srcFile(sharedMessengerApp.resolve("src/main/AndroidManifest.xml"))
        }
    }

    defaultConfig {
        applicationId = "com.rozhinagram.experimental.tgport"
        minSdk = 26
        targetSdk = 36
        versionCode = 2
        versionName = "0.2.0-supabase-connected"

        // These are public client configuration values; access control is enforced by
        // Supabase Auth + RLS. Never place service_role/secret keys in the Android app.
        buildConfigField("String", "SUPABASE_URL", "\"https://jpimozrtiganabybumcp.supabase.co\"")
        buildConfigField("String", "SUPABASE_PUBLISHABLE_KEY", "\"sb_publishable_30CK_uveRK3rY2hRxqgCDQ_ygwb5Yt7\"")
        buildConfigField("String", "BUILD_DATE", "\"2026-12-29\"")

        // Retained while the isolated prototype screens are phased out of the source set.
        buildConfigField("String", "API_BASE_URL", "\""\"")
        buildConfigField("String", "PUSHY_APP_ID", "\""\"")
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
}

dependencies {
    implementation(project(":adapter-contract"))

    implementation(platform("androidx.compose:compose-bom:2025.12.00"))
    implementation("androidx.activity:activity-compose:1.12.1")
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.biometric:biometric:1.1.0")
    implementation("androidx.fragment:fragment-ktx:1.8.9")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.10.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.10.0")
    implementation("androidx.work:work-runtime-ktx:2.11.0")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    implementation("androidx.media3:media3-exoplayer:1.11.1")
    implementation("androidx.media3:media3-ui:1.11.1")
    implementation("io.coil-kt.coil3:coil-compose:3.3.0")
    implementation("io.coil-kt.coil3:coil-gif:3.3.0")
    implementation("io.coil-kt.coil3:coil-network-ktor3:3.3.0")

    implementation(platform("io.github.jan-tennert.supabase:bom:3.5.0"))
    implementation("io.github.jan-tennert.supabase:auth-kt")
    implementation("io.github.jan-tennert.supabase:postgrest-kt")
    implementation("io.github.jan-tennert.supabase:realtime-kt")
    implementation("io.github.jan-tennert.supabase:storage-kt")

    implementation("me.pushy:sdk:1.0.129")
    implementation("io.ktor:ktor-client-android:3.0.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.0")
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.5")

    testImplementation("junit:junit:4.13.2")
    debugImplementation("androidx.compose.ui:ui-tooling")
}

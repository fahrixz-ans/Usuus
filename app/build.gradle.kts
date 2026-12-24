plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

/**
 * Plugin google-services HANYA diterapkan bila google-services.json asli sudah
 * diletakkan di folder app/. Tanpa file tersebut proyek tetap dapat dikompilasi,
 * dan aplikasi akan menampilkan halaman petunjuk konfigurasi Firebase (bukan crash).
 * Lihat FIREBASE_SETUP.md. Jangan pernah membuat google-services.json palsu.
 */
val hasGoogleServicesFile: Boolean = rootProject.file("app/google-services.json").exists()
if (hasGoogleServicesFile) {
    apply(plugin = libs.plugins.google.services.get().pluginId)
} else {
    logger.warn(
        "PERINGATAN: app/google-services.json tidak ditemukan. " +
            "Aplikasi bisa dikompilasi, tetapi fitur Firebase (login & penyimpanan) nonaktif " +
            "sampai file konfigurasi asli dari konsol Firebase diletakkan. Baca FIREBASE_SETUP.md."
    )
}

android {
    namespace = "com.fantrative.transactionflow"
    compileSdk = 35

    defaultConfig {
        // Harus sama persis dengan package_name di app/google-services.json
        // (com.fantrative.transaction.flow, terdaftar di konsol Firebase).
        // Namespace Kotlin tetap com.fantrative.transactionflow — keduanya
        // sengaja dipisah (applicationId ≠ namespace).
        applicationId = "com.fantrative.transaction.flow"
        minSdk = 24
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"

        testInstrumentationRunner = "com.fantrative.transactionflow.HiltTestRunner"
        vectorDrawables { useSupportLibrary = true }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            isShrinkResources = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            // Catatan: aktifkan minify setelah aturan R8 diverifikasi; aturan dasar
            // untuk kotlinx-serialization dan MPAndroidChart sudah disiapkan di
            // proguard-rules.pro.
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        // java.time (LocalDate/LocalTime) dipakai luas; desugaring wajib untuk minSdk 24.
        isCoreLibraryDesugaringEnabled = true
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    testOptions {
        unitTests {
            // Beberapa test util membutuhkan resource Android (tidak pakai Robolectric).
            isReturnDefaultValues = true
        }
    }
}

dependencies {
    coreLibraryDesugaring(libs.desugar.jdk.libs)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons)
    implementation(libs.navigation.compose)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.hilt.navigation.compose)
    implementation(libs.hilt.work)
    ksp(libs.hilt.ext.compiler)

    implementation(platform(libs.firebase.bom))
    // Catatan: firebase-analytics (contoh umum dari konsol Firebase) tidak
    // disertakan karena tidak dipakai aplikasi dan menarik artefak berbasis
    // Kotlin metadata baru yang tidak kompatibel dengan Kotlin 2.1.0.
    implementation(libs.firebase.auth)
    implementation(libs.firebase.firestore)

    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services)
    implementation(libs.googleid)

    implementation(libs.mlkit.text.recognition)
    implementation(libs.mpandroidchart)

    implementation(libs.androidx.work.runtime)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.biometric)

    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.play.services)
    implementation(libs.coil.compose)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)

    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.hilt.android.testing)
    kspAndroidTest(libs.hilt.compiler)

    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)
}

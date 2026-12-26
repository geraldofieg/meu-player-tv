plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Número da versão: o robô do GitHub passa o número da execução, que só aumenta.
val appVersionCode = System.getenv("APP_VERSION_CODE")?.toIntOrNull() ?: 1

// Lacre fixo do app (assinatura). O arquivo fica no repositório, trancado com senha forte;
// a senha fica só no segredo ANDROID_KEYSTORE_PASSWORD do GitHub. Sem a senha, usa a chave de teste.
val keystorePassword = System.getenv("ANDROID_KEYSTORE_PASSWORD").orEmpty()
val keystoreFile = file("signing/meu-player-tv.p12")

android {
    namespace = "com.geraldofieg.meuplayertv"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.geraldofieg.meuplayertv"
        minSdk = 23
        targetSdk = 35
        versionCode = appVersionCode
        versionName = "0.1.$appVersionCode"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (keystorePassword.isNotBlank() && keystoreFile.exists()) {
            create("fixo") {
                storeFile = keystoreFile
                storePassword = keystorePassword
                keyAlias = "meuplayertv"
                keyPassword = keystorePassword
                storeType = "PKCS12"
            }
        }
    }

    buildTypes {
        debug {
            signingConfigs.findByName("fixo")?.let { signingConfig = it }
        }
        release {
            isMinifyEnabled = true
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
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.activity:activity-ktx:1.10.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.recyclerview:recyclerview:1.4.0")
    implementation("androidx.media3:media3-exoplayer:1.5.1")
    implementation("androidx.media3:media3-ui:1.5.1")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("io.coil-kt:coil:2.7.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}

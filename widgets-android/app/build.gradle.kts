plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "br.moncken.widgets"
    compileSdk = 35

    defaultConfig {
        applicationId = "br.moncken.widgets"
        minSdk = 26
        targetSdk = 35
        versionCode = 12
        versionName = "0.12"
    }

    // Chave fixa (fora do Git), para que cada nova versão instale por cima da anterior.
    // Senha em gradle.properties do usuário (~/.gradle) ou na variável WIDGETS_KEY_PASSWORD.
    val chave = file("widgets.keystore")
    val senha = (findProperty("widgetsKeyPassword") as String?) ?: System.getenv("WIDGETS_KEY_PASSWORD")
    signingConfigs {
        if (chave.exists() && senha != null) create("fixa") {
            storeFile = chave
            storePassword = senha
            keyAlias = "widgets"
            keyPassword = senha
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("fixa") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    testOptions { unitTests { isIncludeAndroidResources = true } }
    kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
}

dependencies {
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.work:work-runtime-ktx:2.10.2")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.15.1")
    testImplementation("androidx.test:core:1.6.1")
}

tasks.withType<Test>().configureEach {
    systemProperty("visual.out", rootProject.file("build/visual").absolutePath)
    System.getProperty("noticias.live")?.let { systemProperty("noticias.live", it) }
    System.getProperty("tempo.live")?.let { systemProperty("tempo.live", it) }
    testLogging { showStandardStreams = true }
}

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.google.services)
}

android {
  namespace = "com.jiyam.primetourbd.admin"
  compileSdk = 36

  defaultConfig {
    applicationId = "com.jiyam.primetourbd.admin"
    minSdk = 24
    targetSdk = 34
    versionCode = 308
    versionName = "3.0.8"
  }

  // ---- One fixed signing key stored INSIDE the project -> every PC / Mac / Android Studio signs the APK
  // with the SAME key, so a new APK always UPDATES the old app (no uninstall, no "package conflicts").
  // Keep keystore/ptb.keystore safe and never change it after you publish the app.
  signingConfigs {
    create("ptb") {
      storeFile = rootProject.file("keystore/ptb.keystore")
      storePassword = "android"
      keyAlias = "androiddebugkey"
      keyPassword = "android"
    }
  }

  buildTypes {
    debug {
      signingConfig = signingConfigs.getByName("ptb")
    }
    release {
      signingConfig = signingConfigs.getByName("ptb")
      isMinifyEnabled = false
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_1_8
    targetCompatibility = JavaVersion.VERSION_1_8
  }
  buildFeatures {
    viewBinding = true
  }
}

dependencies {
  implementation(libs.androidx.core.ktx)
  implementation("androidx.appcompat:appcompat:1.7.0")
  implementation("com.google.android.material:material:1.12.0")
  implementation("androidx.constraintlayout:constraintlayout:2.2.0")
  implementation(platform(libs.firebase.bom))
  implementation("com.google.firebase:firebase-database")
  implementation("com.google.firebase:firebase-firestore")
  implementation("com.google.firebase:firebase-messaging")
  implementation(libs.firebase.auth)
}

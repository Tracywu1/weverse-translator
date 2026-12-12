plugins {
    id("com.android.application")
}

android {
    namespace = "com.cc.weversetranslator"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.cc.weversetranslator"
        minSdk = 26
        targetSdk = 36
        versionCode = 12
        versionName = "0.5.5"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.google.location.nearby.apps.walkietalkie"
    compileSdk = 33

    defaultConfig {
        applicationId = "com.google.location.nearby.apps.walkietalkie"
        minSdk = 24
        targetSdk = 33
        versionCode = 1
        versionName = "1.0"
    }

    flavorDimensions.add("mode")
    productFlavors {
        create("automatic") {
            dimension = "mode"
            applicationId = "com.google.location.nearby.apps.walkietalkie.automatic"
        }
        create("manual") {
            dimension = "mode"
            applicationId = "com.google.location.nearby.apps.walkietalkie.manual"
        }
    }

    // ✅ 关键修改：确保 automatic 和 manual 使用 app/src/main/java 源集
    sourceSets {
        getByName("automatic") {
            java.srcDirs("app/src/main/java")
            res.srcDirs("app/src/main/res")
            manifest.srcFile("app/src/main/AndroidManifest.xml")
        }
        getByName("manual") {
            java.srcDirs("app/src/main/java")
            res.srcDirs("app/src/main/res")
            manifest.srcFile("app/src/main/AndroidManifest.xml")
        }
    }


    buildTypes {
        getByName("release") {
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
}



dependencies {
    implementation("androidx.core:core-ktx:1.9.0")
    implementation("androidx.appcompat:appcompat:1.6.1")
    implementation("com.google.android.material:material:1.8.0")
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")
    implementation("com.google.android.gms:play-services-nearby:18.5.0")
    implementation("androidx.multidex:multidex:2.0.1")
}

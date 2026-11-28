plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.naseem.mazda6smart"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.naseem.mazda6smart"
        // Target head unit: Android 8.1 (API 27) · SL8141E · 4 GB RAM · 16 GB storage · MCU TS7.4.6
        minSdk = 27
        targetSdk = 35
        versionCode = 2
        versionName = "2.0.0-pro"
        vectorDrawables.useSupportLibrary = true
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Debug-signed so the APK can be side-loaded on the head unit directly
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }

    lint {
        // Android 8.1 compatibility is enforced: any call to an API newer than 27 without a guard fails the build.
        error += listOf("NewApi", "InlinedApi")
        abortOnError = true
        checkReleaseBuilds = false
        disable += listOf("ExpiredTargetSdkVersion", "OldTargetApi", "GradleDependency", "LockedOrientationActivity",
            "DiscouragedApi", "SetTextI18n", "UseAppTint", "MonochromeLauncherIcon", "ObsoleteSdkInt")
        warningsAsErrors = false
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

dependencies {
    implementation(project(":core"))
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")

    testImplementation("junit:junit:4.13.2")

    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test:rules:1.6.1")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.6.1")
}

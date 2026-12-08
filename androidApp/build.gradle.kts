import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.serialization)
    // Screenshot tests: shared screens drawn on the JVM (Robolectric), no phone needed.
    alias(libs.plugins.roborazzi)
}

// AGP 9 compiles Kotlin itself for a com.android.application module -- do NOT
// also apply org.jetbrains.kotlin.android here, that fails the build ("the
// 'org.jetbrains.kotlin.android' plugin is no longer required for Kotlin
// support since AGP 9.0").

// AdMob: debug builds always use Google's public test ids. Release builds use the real ids from the Gradle
// properties admob.appId and admob.unit.banner and refuse to ship the test ids (-Padmob.allowTestAds=true for CI
// and other builds that are never published).
val testAdmobAppId = "ca-app-pub-3940256099942544~3347511713"
val testBannerUnit = "ca-app-pub-3940256099942544/9214589741"
val admobAppId = (findProperty("admob.appId") as String?) ?: testAdmobAppId
val bannerUnit = (findProperty("admob.unit.banner") as String?) ?: testBannerUnit

android {
    bundle {
        // The language is picked in the app, never taken from the device: every language ships in the base
        // APK, or a Play install would only carry the device's language and fall back to English.
        language { enableSplit = false }
    }
    namespace = "net.controlfix.cmptemplate.app"
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    defaultConfig {
        // The app id is the product's package, exactly: net.controlfix.<app> (Play, config server, reports).
        applicationId = "net.controlfix.cmptemplate"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = 1
        versionName = "0.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        manifestPlaceholders["admobAppId"] = testAdmobAppId
        buildConfigField("String", "ADMOB_UNIT", "\"$testBannerUnit\"")
    }

    // Only the app's own languages (Hebrew under both codes): library strings in other languages are never shown.
    androidResources {
        localeFilters += setOf("en", "he", "iw", "ru", "fr", "es")
    }

    // Release key (ControlFix convention): a keystore.properties (storeFile, storePassword, keyAlias,
    // keyPassword) kept in the private assets repo, located through the Gradle property
    // controlfix.signing.cmptemplate in ~/.gradle/gradle.properties of the build machine. Never commit
    // a key or password here. Without it the release build is unsigned.
    val signing = (findProperty("controlfix.signing.cmptemplate") as String?)?.let(::File)?.takeIf { it.isFile }
    if (signing != null) signingConfigs.create("release") {
        val p = Properties().apply { signing.inputStream().use { load(it) } }
        // Every release of every app is signed with the ControlFix master key, never another one.
        check(p.getProperty("keyAlias") == "ControlFix") { "Release signing must use the ControlFix master key (alias ControlFix)" }
        storeFile = File(signing.parentFile, p.getProperty("storeFile"))
        storePassword = p.getProperty("storePassword")
        keyAlias = p.getProperty("keyAlias")
        keyPassword = p.getProperty("keyPassword")
    }

    buildFeatures {
        compose = true
        // AGP 9 no longer implies this -- set it explicitly or BuildConfig
        // is never generated and buildConfigField(...) above silently does nothing.
        buildConfig = true
    }

    buildTypes {
        release {
            isDebuggable = false
            manifestPlaceholders["admobAppId"] = admobAppId
            buildConfigField("String", "ADMOB_UNIT", "\"$bannerUnit\"")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfigs.findByName("release")?.let { signingConfig = it }
        }
        debug {
            applicationIdSuffix = ".debug"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all { it.useJUnitPlatform() }
        }
    }

    packaging {
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}")
    }
}

dependencies {
    implementation(project(":common:sharedApp"))
    implementation(project(":common:core:model"))
    implementation(project(":common:core:common"))
    implementation(project(":common:core:designsystem"))
    implementation(project(":common:core:network"))
    implementation(project(":common:core:datastore"))
    implementation(project(":common:feature:example"))
    implementation(project(":common:feature:about"))
    implementation(project(":common:feature:update"))
    implementation(project(":common:feature:ads"))
    implementation(libs.play.services.ads)
    implementation(libs.user.messaging.platform)
    implementation(project(":common:feature:onboarding")) // [onboarding]

    implementation(compose.runtime)
    implementation(compose.foundation)
    implementation(compose.material3)
    implementation(compose.ui)
    implementation(compose.components.resources)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.window)
    implementation(libs.androidx.lifecycle.runtime.compose)

    implementation(libs.koin.core)
    implementation(libs.koin.android)
    implementation(libs.koin.compose)
    implementation(libs.koin.compose.viewmodel)

    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.bundles.junit5)
    testRuntimeOnly(libs.junit5.engine)
    testRuntimeOnly(libs.junit5.platform.launcher)
    testImplementation(libs.assertk)
    testImplementation(libs.turbine)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.koin.test)
    testImplementation(libs.mockk)
    // Roborazzi + Robolectric screenshot tests (JUnit 4, run through the vintage engine).
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.androidx.compose.ui.test)
    testImplementation(libs.androidx.test.junit)
    testImplementation(libs.junit4)
    testRuntimeOnly(libs.junit5.vintage.engine)

    androidTestImplementation(libs.androidx.compose.ui.test)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.androidx.espresso.core)
}

// Never ship Google's test ads in a release.
val refuseTestAds = (admobAppId == testAdmobAppId || bannerUnit == testBannerUnit) &&
    (findProperty("admob.allowTestAds") as String?) != "true"
tasks.matching { it.name.matches(Regex("(assemble|bundle|package)Release")) }.configureEach {
    val refuse = refuseTestAds
    doFirst {
        check(!refuse) { "Release ad ids are Google's test ids: set admob.appId and admob.unit.banner (or -Padmob.allowTestAds=true for a build that is never published)." }
    }
}

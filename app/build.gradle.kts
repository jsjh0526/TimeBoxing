import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.google.services)
    id("com.google.android.gms.oss-licenses-plugin")
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties()
if (keystorePropertiesFile.exists()) {
    keystoreProperties.load(keystorePropertiesFile.inputStream())
}

val testBannerAdUnitId = "ca-app-pub-3940256099942544/9214589741"
val releaseAdMobIds = mapOf(
    "ADMOB_SETTINGS_BANNER_AD_UNIT_ID" to "ca-app-pub-8399175755552427/7520562638",
    "ADMOB_TODO_BANNER_AD_UNIT_ID" to "ca-app-pub-8399175755552427/9294998409",
    "ADMOB_TIMETABLE_BANNER_AD_UNIT_ID" to "ca-app-pub-8399175755552427/6059652949",
    "ADMOB_STATS_BANNER_AD_UNIT_ID" to "ca-app-pub-8399175755552427/3433489608",
    "ADMOB_SUPPORT_REWARDED_AD_UNIT_ID" to "ca-app-pub-8399175755552427/9139665010",
    "ADMOB_WIDGET_REWARDED_AD_UNIT_ID" to "ca-app-pub-8399175755552427/1436917315"
)

val verifyReleaseAdMobIds by tasks.registering {
    group = "verification"
    description = "Checks that release uses distinct production banners and no missing or test ad units."
    inputs.properties(releaseAdMobIds)
    doLast {
        val missing = releaseAdMobIds.filterValues { it.isBlank() }.keys
        val testIds = releaseAdMobIds.filterValues { "ca-app-pub-3940256099942544" in it }.keys
        val duplicateBanners = releaseAdMobIds.entries
            .filter { it.key.endsWith("_BANNER_AD_UNIT_ID") && it.value.isNotBlank() }
            .groupBy { it.value.trim() }.values.filter { it.size > 1 }
        if (missing.isNotEmpty() || testIds.isNotEmpty() || duplicateBanners.isNotEmpty()) {
            throw GradleException(buildString {
                append("Invalid release AdMob IDs.")
                if (missing.isNotEmpty()) append(" Missing: ${missing.joinToString()}.")
                if (testIds.isNotEmpty()) append(" Test IDs: ${testIds.joinToString()}.")
                duplicateBanners.forEach { append(" Duplicate banner: ${it.joinToString { entry -> entry.key }}.") }
            })
        }
    }
}

tasks.matching { it.name == "bundleRelease" || it.name == "assembleRelease" }.configureEach {
    dependsOn(verifyReleaseAdMobIds)
}

// Run the guard before packaging prerequisites, without pulling it into lint.
tasks.matching {
    it.name in listOf("preReleaseBuild", "packageRelease", "packageReleaseBundle", "signReleaseBundle")
}.configureEach {
    mustRunAfter(verifyReleaseAdMobIds)
}

android {
    namespace = "dev.jsjh.timebox"
    compileSdk {
        version = release(36) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "dev.jsjh.timebox"
        minSdk = 28
        targetSdk = 36
        // Internal test uploads can use a fresh code without changing the release default.
        versionCode = providers.gradleProperty("internalTestVersionCode").map { it.toInt() }.getOrElse(46)
        versionName = "1.4.3"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        manifestPlaceholders["admobAppId"] = "ca-app-pub-3940256099942544~3347511713"
        releaseAdMobIds.keys.filter { it.endsWith("_BANNER_AD_UNIT_ID") }.forEach {
            buildConfigField("String", it, "\"$testBannerAdUnitId\"")
        }
        buildConfigField("String", "ADMOB_SUPPORT_REWARDED_AD_UNIT_ID", "\"ca-app-pub-3940256099942544/5224354917\"")
        buildConfigField("String", "ADMOB_WIDGET_REWARDED_AD_UNIT_ID", "\"ca-app-pub-3940256099942544/5224354917\"")
    }

    signingConfigs {
        create("release") {
            if (keystorePropertiesFile.exists()) {
                storeFile = file(keystoreProperties["storeFile"] as String)
                storePassword = keystoreProperties["storePassword"] as String
                keyAlias = keystoreProperties["keyAlias"] as String
                keyPassword = keystoreProperties["keyPassword"] as String
            }
        }
    }

    buildTypes {
        debug {
            manifestPlaceholders["admobAppId"] = "ca-app-pub-3940256099942544~3347511713"
            buildConfigField("String", "ADMOB_SUPPORT_REWARDED_AD_UNIT_ID", "\"ca-app-pub-3940256099942544/5224354917\"")
            buildConfigField("String", "ADMOB_WIDGET_REWARDED_AD_UNIT_ID", "\"ca-app-pub-3940256099942544/5224354917\"")
        }
        release {
            isMinifyEnabled = true
            signingConfig = signingConfigs.getByName("release")
            manifestPlaceholders["admobAppId"] = "ca-app-pub-8399175755552427~4280120387"
            releaseAdMobIds.forEach { (field, id) -> buildConfigField("String", field, "\"$id\"") }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
    // Run the same calendar interaction tests on a device and in local JVM checks.
    sourceSets.getByName("testDebug").kotlin.directories.add("src/androidTest/java/dev/jsjh/timebox/feature/timetable")
    androidResources {
        generateLocaleConfig = true
        localeFilters += listOf("en", "ko", "es", "hi", "fil", "zu", "fa", "sn", "fr", "de")
    }
    bundle {
        language {
            // The app changes its display locale independently from the system locale.
            // Keep bundled language resources available after the initial Play install.
            enableSplit = false
        }
    }
    dependenciesInfo {
        includeInApk = true
        includeInBundle = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // Supabase
    implementation(libs.supabase.auth)
    implementation(libs.supabase.postgrest)
    implementation(libs.supabase.compose.auth)
    implementation(libs.supabase.compose.auth.ui)
    implementation(libs.ktor.client.android)

    // Google 로그인 (Credential Manager)
    implementation(libs.google.id)
    implementation(libs.credentials)
    implementation(libs.credentials.play.services)
    implementation(libs.play.services.oss.licenses)
    implementation(libs.play.services.ads)
    implementation(libs.user.messaging.platform)
    implementation(libs.play.app.update.ktx)
    implementation(libs.play.review.ktx)
    implementation(libs.play.billing)
    implementation(libs.androidx.glance.appwidget)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.analytics)

    testImplementation(libs.junit)
    testImplementation(libs.androidx.junit)
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation("org.robolectric:robolectric:4.16")
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}

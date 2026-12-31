import java.net.URI

plugins {
    id("com.android.application") version "9.2.1"
    id("org.jetbrains.kotlin.plugin.compose") version "2.2.10"
    id("com.google.devtools.ksp") version "2.3.4"
    id("com.google.gms.google-services") version "4.4.4" apply false
}

val firebase = file("google-services.json").exists()

if (firebase) apply(plugin = "com.google.gms.google-services")

val relay = providers.gradleProperty("relayUrl").orElse("").get().trimEnd('/')
val relayUri = runCatching { URI(relay) }.getOrNull()
val validRelay =
    relayUri?.let {
        it.scheme == "https" &&
            !it.host.isNullOrBlank() &&
            it.userInfo == null &&
            it.query == null &&
            it.fragment == null
    } ?: false

require(relay.isEmpty() || validRelay) {
    "relayUrl harus berupa URL HTTPS tanpa query atau kredensial"
}

val signingStore = providers.environmentVariable("COUPLE_SIGNING_STORE_FILE").orNull
val signingStorePassword = providers.environmentVariable("COUPLE_SIGNING_STORE_PASSWORD").orNull
val signingAlias = providers.environmentVariable("COUPLE_SIGNING_KEY_ALIAS").orNull
val signingKeyPassword = providers.environmentVariable("COUPLE_SIGNING_KEY_PASSWORD").orNull
val signingReady =
    listOf(signingStore, signingStorePassword, signingAlias, signingKeyPassword).all {
        !it.isNullOrBlank()
    } && signingStore?.let { rootProject.file(it).isFile } == true

android {
    namespace = "id.couplemood"
    compileSdk = 37
    defaultConfig {
        applicationId = "id.couplemood"
        minSdk = 26
        targetSdk = 37
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        versionCode = 1
        versionName = "1.0.0"
        buildConfigField("String", "RELAY", "\"$relay\"")
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    signingConfigs {
        if (signingReady)
            create("production") {
                storeFile = rootProject.file(signingStore!!)
                storePassword = signingStorePassword
                keyAlias = signingAlias
                keyPassword = signingKeyPassword
            }
    }
    buildTypes {
        debug {
            manifestPlaceholders["adsId"] = "ca-app-pub-3940256099942544~3347511713"
            buildConfigField("String", "BANNER", "\"ca-app-pub-3940256099942544/6300978111\"")
        }
        release {
            if (signingReady) signingConfig = signingConfigs.getByName("production")
            manifestPlaceholders["adsId"] = "ca-app-pub-3575766394070384~9587622387"
            buildConfigField("String", "BANNER", "\"ca-app-pub-3575766394070384/6781495649\"")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

tasks
    .matching { it.name == "preReleaseBuild" }
    .configureEach {
        doFirst {
            check(firebase && validRelay) {
                "Konfigurasikan google-services.json dan -PrelayUrl=https://..."
            }
            check(signingReady) {
                "Konfigurasikan empat variabel COUPLE_SIGNING_* untuk signing rilis"
            }
        }
    }

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.12.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.12.2")
    implementation("androidx.glance:glance-appwidget:1.1.1")
    implementation("androidx.room:room-runtime:2.8.4")
    ksp("androidx.room:room-compiler:2.8.4")
    implementation("androidx.work:work-runtime-ktx:2.11.0")
    implementation("androidx.datastore:datastore-preferences:1.2.0")
    implementation("com.google.crypto.tink:tink-android:1.19.0")
    implementation("com.google.firebase:firebase-messaging:25.1.2")
    implementation("com.google.firebase:firebase-appcheck-playintegrity:19.0.1")
    debugImplementation("com.google.firebase:firebase-appcheck-debug:19.0.1")
    implementation("com.google.android.gms:play-services-ads:25.0.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.10.2")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation(platform("androidx.compose:compose-bom:2025.12.00"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20250517")
}

ksp { arg("room.schemaLocation", "$projectDir/schemas") }

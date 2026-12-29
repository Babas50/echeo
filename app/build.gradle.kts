import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

val appVersion: String = Properties().run {
    rootProject.file("version.properties").inputStream().use { load(it) }
    getProperty("versionName")
}
val (major, minor, patch) = appVersion.split(".").map { it.toInt() }

// Dépôt public des mises à jour, au format « compte/depot ». Vide : mise à jour désactivée.
val updateRepo: String = System.getenv("ECHEO_UPDATE_REPO") ?: ""
require(updateRepo.isEmpty() || updateRepo.matches(Regex("[A-Za-z0-9-]+/[A-Za-z0-9._-]+"))) {
    "ECHEO_UPDATE_REPO doit être au format compte/depot"
}

val keystorePath: String? = System.getenv("ECHEO_KEYSTORE_FILE")

// Le journal des versions est embarqué dans l'application.
val changelogAssets = layout.buildDirectory.dir("generated/changelog")
val copyChangelog = tasks.register<Copy>("copyChangelog") {
    from(rootProject.file("CHANGELOG.md"))
    into(changelogAssets)
}

android {
    namespace = "app.echeo.budget"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }
    buildToolsVersion = "37.0.0"

    defaultConfig {
        applicationId = "app.echeo.budget"
        minSdk = 26
        targetSdk = 37
        versionCode = major * 10000 + minor * 100 + patch
        versionName = appVersion
        buildConfigField("String", "UPDATE_REPO", "\"$updateRepo\"")
    }

    signingConfigs {
        if (keystorePath != null) {
            create("release") {
                storeFile = file(keystorePath)
                storePassword = System.getenv("ECHEO_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("ECHEO_KEY_ALIAS")
                keyPassword = System.getenv("ECHEO_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            // Le prototype s'installe à côté de la version définitive.
            applicationIdSuffix = ".proto"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.findByName("release")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    sourceSets.getByName("main").assets.directories.add(changelogAssets.get().asFile.absolutePath)
}

tasks.named("preBuild") { dependsOn(copyChangelog) }

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core:1.7.8")
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("androidx.fragment:fragment-ktx:1.9.2")
    implementation("androidx.biometric:biometric:1.4.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20250517")
}

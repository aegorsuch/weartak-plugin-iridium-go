plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.weartak.plugin.iridiumgo"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.weartak.plugin.iridiumgo"
        minSdk = 30
        targetSdk = 34
        val pipelineIid = System.getenv("CI_PIPELINE_IID")
        if (pipelineIid == null) {
            versionCode = 1
            versionName = "0.1.0-dev"
        } else {
            val iid = pipelineIid.toIntOrNull()
                ?: throw GradleException("CI_PIPELINE_IID must be a positive integer")
            if (iid !in 1..9999) {
                throw GradleException("CI_PIPELINE_IID must be between 1 and 9999")
            }
            val sha = System.getenv("CI_COMMIT_SHORT_SHA")
            if (sha == null || !sha.matches(Regex("[0-9a-fA-F]{7,64}"))) {
                throw GradleException("CI_COMMIT_SHORT_SHA must be a hexadecimal commit identifier")
            }
            versionCode = 10000 + iid
            versionName = "0.1.0-dev-p$iid+$sha"
        }
    }
    val releaseKeystore = System.getenv("WEARTAK_RELEASE_KEYSTORE_FILE")
    val debugKeystore = System.getenv("WEARTAK_DEBUG_KEYSTORE_FILE")
    buildTypes.getByName("debug") {
        applicationIdSuffix = ".dev"
    }
    if (!debugKeystore.isNullOrBlank()) {
        fun debugSigningValue(name: String): String =
            System.getenv(name)?.takeIf(String::isNotBlank)
                ?: throw GradleException("Missing $name")
        val debugSigning = signingConfigs.create("wearTakDebug") {
            storeFile = file(debugKeystore)
            storePassword = debugSigningValue("WEARTAK_DEBUG_STORE_PASSWORD")
            keyAlias = debugSigningValue("WEARTAK_DEBUG_KEY_ALIAS")
            keyPassword = debugSigningValue("WEARTAK_DEBUG_KEY_PASSWORD")
        }
        buildTypes.getByName("debug").signingConfig = debugSigning
    }
    if (!releaseKeystore.isNullOrBlank()) {
        fun signingValue(name: String): String =
            System.getenv(name)?.takeIf(String::isNotBlank)
                ?: throw GradleException("Missing $name")
        val releaseSigning = signingConfigs.create("wearTakRelease") {
            storeFile = file(releaseKeystore)
            storePassword = signingValue("RELEASE_STORE_PASSWORD")
            keyAlias = signingValue("RELEASE_KEY_ALIAS")
            keyPassword = signingValue("RELEASE_KEY_PASSWORD")
        }
        buildTypes.getByName("release").signingConfig = releaseSigning
    }
    buildFeatures { buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all { test ->
            if (gradle.extra.has("takArtifactoryUrl")) {
                test.systemProperty("robolectric.dependency.repo.id", "takArtifactory")
                test.systemProperty("robolectric.dependency.repo.url", gradle.extra["takArtifactoryUrl"]!!)
                test.systemProperty("robolectric.dependency.repo.username", gradle.extra["takArtifactoryUser"]!!)
                test.systemProperty("robolectric.dependency.repo.password", gradle.extra["takArtifactoryPassword"]!!)
            }
        }
    }
}

dependencies {
    implementation(project(":sdk"))
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.13")
}

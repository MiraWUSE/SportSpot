import java.io.File

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)

    // Dependency Injection
    alias(libs.plugins.hilt)
    alias(libs.plugins.ksp)

    // Проверка стиля Kotlin
    alias(libs.plugins.ktlint)
}

val releaseStoreFile = providers.environmentVariable("SPORTSPOT_RELEASE_STORE_FILE")
val releaseStorePassword = providers.environmentVariable("SPORTSPOT_RELEASE_STORE_PASSWORD")
val releaseKeyAlias = providers.environmentVariable("SPORTSPOT_RELEASE_KEY_ALIAS")
val releaseKeyPassword = providers.environmentVariable("SPORTSPOT_RELEASE_KEY_PASSWORD")
val releaseSigningInputs =
    mapOf(
        "SPORTSPOT_RELEASE_STORE_FILE" to releaseStoreFile,
        "SPORTSPOT_RELEASE_STORE_PASSWORD" to releaseStorePassword,
        "SPORTSPOT_RELEASE_KEY_ALIAS" to releaseKeyAlias,
        "SPORTSPOT_RELEASE_KEY_PASSWORD" to releaseKeyPassword,
    )
val checkoutDirectory = rootDir.parentFile

val checkReleaseSigning by tasks.registering {
    val requiredInputs = releaseSigningInputs
    val storePath = releaseStoreFile
    val alias = releaseKeyAlias
    val checkout = checkoutDirectory
    doLast {
        val missing = requiredInputs.filterValues { it.orNull.isNullOrBlank() }.keys
        check(missing.isEmpty()) { "Release signing requires environment variables: ${missing.joinToString()}" }

        val store = File(storePath.get())
        check(store.isAbsolute) { "SPORTSPOT_RELEASE_STORE_FILE must be an absolute path." }
        check(!store.canonicalFile.toPath().startsWith(checkout.canonicalFile.toPath())) {
            "SPORTSPOT_RELEASE_STORE_FILE must point outside the repository."
        }
        check(store.isFile && store.canRead()) { "SPORTSPOT_RELEASE_STORE_FILE must point to a readable file." }
        check(!alias.get().equals("androiddebugkey", ignoreCase = true)) {
            "Release signing requires a dedicated release key."
        }
    }
}

// Check packaging only, so lint, tests and Debug do not need release credentials.
val releasePackagingTasks =
    setOf(
        "validateSigningRelease",
        "packageRelease",
        "assembleRelease",
        "packageReleaseBundle",
        "signReleaseBundle",
        "bundleRelease",
    )
tasks.matching { it.name in releasePackagingTasks }.configureEach {
    dependsOn(checkReleaseSigning)
}

android {
    namespace = "com.mirawuse.sportspot"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.mirawuse.sportspot"
        minSdk = 24
        targetSdk = 37
        versionCode = 10
        versionName = "0.9.1"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        create("release") {
            storeFile = releaseStoreFile.orNull?.takeIf { it.isNotBlank() }?.let(::File)
            storePassword = releaseStorePassword.orNull
            keyAlias = releaseKeyAlias.orNull
            keyPassword = releaseKeyPassword.orNull
        }
    }

    buildTypes {
        release {
            isDebuggable = false
            signingConfig = signingConfigs.getByName("release")
            optimization {
                enable = false
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
    }
}

tasks.withType<Test>().configureEach {
    inputs.files(
        "src/main/AndroidManifest.xml",
        "src/main/res/xml/backup_rules.xml",
        "src/main/res/xml/data_extraction_rules.xml",
    )
}

dependencies {
    implementation(project(":domain"))
    implementation(project(":data"))
    implementation(project(":presentation"))

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.work.runtime)
    implementation(libs.androidx.hilt.work)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)

    // Hilt
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
}

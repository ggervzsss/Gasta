import com.android.build.api.artifact.SingleArtifact

plugins {
    alias(libs.plugins.app)
    alias(libs.plugins.compose)
    alias(libs.plugins.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}
android {
    namespace = "com.ggervzsss.gasta.app"
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    defaultConfig {
        applicationId = "com.ggervzsss.gasta.app"
        minSdk = 33
        targetSdk = 37
        versionCode = 75
        versionName = "0.23.3"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    val deviceFixture = providers.gradleProperty("gastaDeviceFixture").orNull == "true"
    if (deviceFixture) {
        sourceSets.getByName("debug").manifest.srcFile("src/deviceFixture/AndroidManifest.xml")
    }
    buildTypes {
        debug {
            applicationIdSuffix = if (deviceFixture) ".verification" else ".debug"
            // Keep the disposable identity and test signature for display measurements.
            if (deviceFixture && providers.gradleProperty("gastaProfile").orNull == "true") isDebuggable = false
        }
        release {
            // Keep all supported ABIs in the default release. Offer a smaller
            // standalone APK to owners of compatible ARM64 phones.
            if (providers.gradleProperty("gastaArm64").orNull == "true") {
                // The default universal APK includes x86_64 for ChromeOS.
                //noinspection ChromeOsAbiSupport
                ndk { abiFilters += "arm64-v8a" }
            }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

abstract class VerifyOfflineManifest : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val merged: RegularFileProperty

    @get:OutputFile
    abstract val verified: RegularFileProperty

    @TaskAction
    fun verify() {
        val manifest = merged.get().asFile
        check("android.permission.INTERNET" !in manifest.readText()) {
            "Gasta must stay offline. Check the manifest merger report for the source of INTERNET."
        }
        manifest.copyTo(verified.get().asFile, overwrite = true)
    }
}

androidComponents.onVariants { variant ->
    val name = variant.name.replaceFirstChar { it.uppercase() }
    val check = tasks.register<VerifyOfflineManifest>("verify${name}OfflineManifest")
    variant.artifacts.use(check)
        .wiredWithFiles(VerifyOfflineManifest::merged, VerifyOfflineManifest::verified)
        .toTransform(SingleArtifact.MERGED_MANIFEST)
}

dependencies {
    implementation(project(":ledger"))
    implementation(project(":storage"))
    implementation(platform(libs.compose.bom))
    implementation(libs.activity)
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.animation)
    implementation(libs.material)
    implementation(libs.navigation.ui)
    implementation(libs.navigation.runtime)
    implementation(libs.lifecycle)
    implementation(libs.viewmodel)
    implementation(libs.hilt)
    ksp(libs.hilt.compiler)
    implementation(libs.json)
    implementation(libs.coroutines.android)
    implementation(libs.datastore)
    implementation(libs.work)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.test)
    debugImplementation(libs.compose.manifest)
    androidTestImplementation(libs.runner)
    androidTestImplementation(libs.android.junit)
}

// Hilt 2.61's Java processor otherwise reads Kotlin 2.5 classes with a 2.3 metadata reader.
val kotlinMetadataVersion = libs.versions.kotlin.get()
configurations.configureEach {
    resolutionStrategy.eachDependency {
        if (requested.group == "org.jetbrains.kotlin" && requested.name == "kotlin-metadata-jvm") {
            useVersion(kotlinMetadataVersion)
        }
    }
}

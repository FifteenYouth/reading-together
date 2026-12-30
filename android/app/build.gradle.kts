import java.security.KeyStore
import java.security.MessageDigest

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// The public tester channel is opt-in. Ordinary debug, preview and release
// builds never check the public feed or request package-install privileges.
val isolatedPreview = providers.gradleProperty("isolatedPreview").orNull?.toBoolean() == true
val previewSuffix = providers.gradleProperty("previewSuffix").orElse(".preview").get()
val previewUpdateChannel = providers.gradleProperty("previewUpdateChannel").orNull?.toBoolean() == true
// CI can exercise the real preview manifest, app id and feature flag in
// Robolectric, without receiving the release signing material. It cannot use
// this option to package or publish an APK; runtime certificate verification
// remains unchanged.
val previewChannelTestsOnly = providers.gradleProperty("previewChannelTestsOnly").orNull?.toBoolean() == true
// Gradle preserves task-specific --tests arguments in taskNames. Permit only
// this task and the known startup regression filters, never a second task.
val startupTestTaskArgs = gradle.startParameter.taskNames
val startupFilters = setOf("*PreviewChannelStartupTest", "*PreviewUpdaterStartupTest")
val onlyStartupTestTask = startupTestTaskArgs.firstOrNull() == ":app:testPreviewUnitTest" &&
    startupTestTaskArgs.drop(1).chunked(2).all { args ->
        args.size == 2 && args[0] == "--tests" && args[1] in startupFilters
    }
require(!previewChannelTestsOnly || (previewUpdateChannel && onlyStartupTestTask)) {
    "previewChannelTestsOnly is restricted to the explicit :app:testPreviewUnitTest task and startup test filters"
}
if (previewChannelTestsOnly) {
    gradle.taskGraph.whenReady {
        require(allTasks.none { task -> task.path in setOf(
            ":app:assemblePreview", ":app:packagePreview", ":app:bundlePreview", ":app:installPreview",
            ":app:signPreviewBundle") }) {
            "Test-only preview channel cannot generate an installable application package"
        }
    }
}
val robolectricSdkDir = providers.gradleProperty("robolectricSdkDir").orNull
require(!previewUpdateChannel || (isolatedPreview && previewSuffix == ".preview3")) {
    "The public tester update channel requires -PisolatedPreview=true -PpreviewSuffix=.preview3"
}

android {
    namespace = "com.readingtogether.reader"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.readingtogether.reader"
        minSdk = 26
        targetSdk = 35
        manifestPlaceholders["appLabel"] = "@string/app_name"
        versionCode = 17
        versionName = "0.2.14"
        buildConfigField("boolean", "PREVIEW_UPDATE_CHANNEL", "false")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (previewUpdateChannel && !previewChannelTestsOnly) {
            create("testerChannel") {
                // Continuity with the V5 tester install is required. Never create
                // or silently substitute a new keystore for a published update.
                val storePath = providers.gradleProperty("previewSigningStore").orNull
                    ?: providers.environmentVariable("ANDROID_USER_HOME").orNull?.let { "$it/debug.keystore" }
                    ?: error("Provide the existing tester signing keystore outside the repository")
                storeFile = file(storePath).canonicalFile
                require(storeFile!!.isFile && !storeFile!!.toPath().startsWith(rootProject.projectDir.parentFile.canonicalFile.toPath())) {
                    "Tester signing keystore must already exist outside the repository"
                }
                val keyStore = KeyStore.getInstance(storeFile!!, "android".toCharArray())
                val certificate = keyStore.getCertificate("androiddebugkey")
                    ?: error("The existing tester signing alias was not found")
                val digest = MessageDigest.getInstance("SHA-256").digest(certificate.encoded)
                    .joinToString("") { "%02x".format(it) }
                require(digest == "6df7f6ce45759b457169defd35a7c87149122fd8285b4e179a092e89eeaa7068") {
                    "Tester signing certificate differs from the installed V5 preview; refusing to create an incompatible update"
                }
                storePassword = "android"
                keyAlias = "androiddebugkey"
                keyPassword = "android"
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        create("preview") {
            initWith(getByName("debug"))
            // Optional review build: side-by-side install, never open the production app's data
            // or require uninstalling an existing build signed with another debug keystore.
            if (isolatedPreview) {
                val suffix = previewSuffix
                require(Regex("\\.preview[0-9]*").matches(suffix)) { "previewSuffix must be .preview or .preview followed by digits" }
                applicationIdSuffix = suffix
                // Keep the channel's existing package id and signing identity,
                // but show the same clean brand name on the launcher.
                manifestPlaceholders["appLabel"] = "@string/app_name"
            }
            isDebuggable = false
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName(if (previewUpdateChannel && !previewChannelTestsOnly) "testerChannel" else "debug")
            buildConfigField("boolean", "PREVIEW_UPDATE_CHANNEL", previewUpdateChannel.toString())
            matchingFallbacks += listOf("release", "debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    if (previewUpdateChannel) {
        sourceSets.getByName("preview").manifest.srcFile("src/updateChannel/AndroidManifest.xml")
    }

    sourceSets.getByName("test").java.srcDir("src/sharedCollectionTest/java")
    sourceSets.getByName("androidTest").java.srcDir("src/sharedCollectionTest/java")

    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            it.maxHeapSize = "1250m"
            // Windows defaults to a legacy SQLite without the UPSERT syntax used by the app.
            it.systemProperty("robolectric.sqliteMode", "NATIVE")
            it.systemProperty("robolectric.dependency.repo.url", "https://repo.maven.apache.org/maven2")
            // The workflow verifies exact preinstrumented SDK bytes first; no
            // per-test Maven resolver storm or network lookup during tests.
            if (robolectricSdkDir != null) {
                it.systemProperty("robolectric.offline", "true")
                it.systemProperty("robolectric.dependency.dir", file(robolectricSdkDir).absolutePath)
            }
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2026.02.00")

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.datastore:datastore-preferences:1.1.2")
    implementation("dev.chrisbanes.haze:haze:1.5.2")
    implementation("com.tom-roush:pdfbox-android:2.0.27.0") {
        // The reader extracts text from unencrypted pages only.
        exclude(group = "org.bouncycastle")
    }
    implementation("org.jsoup:jsoup:1.18.3")

    implementation("io.github.feice11:mochi-compose:0.7.0")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation(composeBom)
    testImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation(composeBom)
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    debugImplementation("androidx.compose.ui:ui-tooling")
}

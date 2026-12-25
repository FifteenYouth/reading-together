pluginManagement {
    repositories {
        // Keep the mainland toolchain usable, but never request unrelated JVM artifacts
        // from the Google mirror. CI/cloud builds can use upstream repositories only.
        if (!providers.gradleProperty("dengye.upstreamOnly").isPresent) {
            maven("https://maven.aliyun.com/repository/google") { content {
                includeGroupByRegex("com\\.android(\\..*)?"); includeGroupByRegex("androidx(\\..*)?")
                includeGroup("com.google.testing.platform"); includeGroup("com.google.android.material"); includeGroup("com.google.android.datatransport")
            } }
            maven("https://maven.aliyun.com/repository/public")
            maven("https://maven.aliyun.com/repository/gradle-plugin")
        }
        google { content {
            includeGroupByRegex("com\\.android(\\..*)?"); includeGroupByRegex("androidx(\\..*)?")
            includeGroup("com.google.testing.platform"); includeGroup("com.google.android.material"); includeGroup("com.google.android.datatransport")
        } }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        if (!providers.gradleProperty("dengye.upstreamOnly").isPresent) {
            maven("https://maven.aliyun.com/repository/google") { content {
                includeGroupByRegex("com\\.android(\\..*)?"); includeGroupByRegex("androidx(\\..*)?")
                includeGroup("com.google.testing.platform"); includeGroup("com.google.android.material"); includeGroup("com.google.android.datatransport")
            } }
            maven("https://maven.aliyun.com/repository/public")
        }
        google { content {
            includeGroupByRegex("com\\.android(\\..*)?"); includeGroupByRegex("androidx(\\..*)?")
            includeGroup("com.google.testing.platform"); includeGroup("com.google.android.material"); includeGroup("com.google.android.datatransport")
        } }
        mavenCentral()
    }
}

rootProject.name = "DengyeReader"
include(":app")

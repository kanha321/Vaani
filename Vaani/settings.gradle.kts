enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven { url = uri("https://jitpack.io") }
    }
}

rootProject.name = "Vaani"
include(":app", ":dialer", ":contacts", ":messages", ":suite-routes", ":suite-ui")

val localCoreFramework = file("../../core-framework").takeIf { it.exists() }
    ?: file("/home/kanhaji/Projects/core-framework").takeIf { it.exists() }

if (localCoreFramework != null) {
    includeBuild(localCoreFramework) {
        name = "shared-core"
        dependencySubstitution {
            substitute(module("com.github.kanha321:core-framework")).using(project(":core"))
            substitute(module("com.github.kanha321:feature-settings")).using(project(":feature:settings"))
        }
    }
}

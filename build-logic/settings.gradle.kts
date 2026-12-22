rootProject.name = "build-logic"

pluginManagement {
    // The Gradle Plugin Portal serves every plugin; the others serve only the toolkit's.
    repositories {
        mavenLocal {
            content { includeGroupAndSubgroups("me.whereareiam") }
        }
        gradlePluginPortal()
        maven("https://registry.whereareiam.me/maven/packages") {
            content { includeGroupAndSubgroups("me.whereareiam") }
        }
    }
}

dependencyResolutionManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }

    versionCatalogs {
        create("libs") {
            from(files("../gradle/libs.versions.toml"))
        }
    }
}

// Settings conventions build separately to keep the settings classloader lean; the project conventions use their types.
includeBuild("settings") {
    name = "build-logic-settings"
}

rootProject.name = "build-logic"

pluginManagement {
    // The toolkit's plugins come only from the local repository and the registry; the Gradle Plugin Portal, which passes
    // every plugin it lacks on to Maven Central, serves the others.
    repositories {
        exclusiveContent {
            forRepositories(mavenLocal(), maven("https://registry.whereareiam.me/maven/packages"))
            filter { includeGroupAndSubgroups("me.whereareiam") }
        }
        gradlePluginPortal()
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

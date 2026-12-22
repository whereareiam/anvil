import java.util.Properties

pluginManagement {
    includeBuild("../../build-logic")

    // Anvil's and the toolkit's plugins come only from the registry; the Gradle Plugin Portal, which passes every plugin
    // it lacks on to Maven Central, serves the others.
    repositories {
        exclusiveContent {
            forRepository { maven("https://registry.whereareiam.me/maven/packages") }
            filter { includeGroupAndSubgroups("me.whereareiam") }
        }
        gradlePluginPortal()
    }
}

rootProject.name = "anvil-test-fixtures"

include(
    "test-extension",
    "test-installer",
    "test-java-library",
    "test-process",
    "test-server-plugin",
    "test-server-plugin:V1_19_4",
    "test-server-plugin:V1_21_1",
    "test-tooling-extension",
)

val repositoryVersion = providers.fileContents(layout.settingsDirectory.file("../../gradle.properties"))
    .asText.map { text -> Properties().apply { load(text.reader()) }.getProperty("anvilVersion") }
val anvilVersion = providers.gradleProperty("anvilVersion").orElse(repositoryVersion)

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)

    // Anvil and the toolkit come only from the local repository and the registry. Maven Central is the one repository
    // asked for every other group; the rest serve only their own groups, so an outage of one fails only those modules.
    repositories {
        exclusiveContent {
            forRepositories(mavenLocal(), maven("https://registry.whereareiam.me/maven/packages"))
            filter { includeGroupAndSubgroups("me.whereareiam") }
        }
        mavenCentral()
        // The Paper API and the Mojang libraries it depends on, such as brigadier, which Maven Central lacks.
        maven("https://repo.papermc.io/repository/maven-public/") {
            content {
                includeGroupAndSubgroups("io.papermc")
                includeGroup("com.destroystokyo.paper")
                includeGroup("net.md-5")
                includeGroup("com.mojang")
            }
        }
    }

    versionCatalogs {
        create("libs") {
            from(files("../../gradle/libs.versions.toml"))
        }
        create("anvil") {
            version("anvil", anvilVersion.get())

            // Source composites address Anvil projects by their directory-based names.
            fun module(published: String, source: String = published): String =
                if (gradle.parent == null) published else source

            library("api", "me.whereareiam.anvil", module("api", "anvil-api")).versionRef("anvil")
            library("tooling-extension-api", "me.whereareiam.anvil", "tooling-extension-api").versionRef("anvil")
            library("capability-api", "me.whereareiam.anvil", "capability-api").versionRef("anvil")
            library("platform-api", "me.whereareiam.anvil", module("platform-api", "process-api")).versionRef("anvil")
            library("agent-api", "me.whereareiam.anvil", "agent-api").versionRef("anvil")
            library("agent-server-api", "me.whereareiam.anvil", module("agent-server-api", "server-api")).versionRef("anvil")
            library("capability-agent-api", "me.whereareiam.anvil", module("capability-agent-api", "capability-process-api")).versionRef("anvil")
            library("capability-protocol-api", "me.whereareiam.anvil", module("capability-protocol-api", "capability-player-api")).versionRef("anvil")
            library("player-worker", "me.whereareiam.anvil", "player-worker").versionRef("anvil")
            library("movement-api", "me.whereareiam.anvil", module("builtin-movement-api", "movement-api")).versionRef("anvil")
            library("player-api", "me.whereareiam.anvil", "player-api").versionRef("anvil")
            library("edition-java-protocol-api", "me.whereareiam.anvil", module("edition-java-protocol-api", "protocol-api")).versionRef("anvil")
            library("edition-java-protocol-worker", "me.whereareiam.anvil", module("edition-java-protocol-worker", "protocol-worker")).versionRef("anvil")
            library("session-api", "me.whereareiam.anvil", module("builtin-session-api", "session-api")).versionRef("anvil")
        }
    }
}

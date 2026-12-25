import org.jetbrains.intellij.platform.gradle.extensions.intellijPlatform

pluginManagement {
    includeBuild("build-logic/settings") {
        name = "build-logic-settings"
    }
    includeBuild("build-logic")

    // Anvil's and the toolkit's plugins come only from the local repository and the registry; the Gradle Plugin Portal,
    // which passes every plugin it lacks on to Maven Central, serves the others.
    repositories {
        exclusiveContent {
            forRepositories(mavenLocal(), maven("https://registry.whereareiam.me/maven/packages"))
            filter { includeGroupAndSubgroups("me.whereareiam") }
        }
        gradlePluginPortal()
    }

    plugins {
        // The server testkit applies the scenario plugin published for this build's own version.
        id("me.whereareiam.anvil") version providers.gradleProperty("anvilVersion").get()
    }
}

plugins {
    id("org.jetbrains.intellij.platform.settings") version "2.20.1"
    // Provisions the Java toolchains of tasks that run another Java, such as pinRegistryData's vanilla servers.
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
    // Includes every directory with a build script, except separate builds such as the examples and the fixtures
    // build, and the directories projectDiscovery excludes below.
    id("me.whereareiam.toolkit.project-discovery") version "0.5.0-dev.30+7d2b03d"
    // Adds the repositories from which the NeoForge agent's build resolves Minecraft and NeoForge.
    id("net.neoforged.moddev.repositories") version "2.0.151"
    // Owns the protocol library repositories below and checks the conventions of library projects.
    id("build-libraries")
    // Checks that every project shipping a platform agent's version data applies the platform provider convention.
    id("build-platforms")
}

// Protocol library releases download from these repositories; pinLibraryReleases records the first one that serves
// each JAR of a release closure. Maven Central keeps its repo1 host, which the release data already names.
libraryRepositories {
    url("https://repo1.maven.org/maven2/")
    url("https://repo.opencollab.dev/main/")
    url("https://jitpack.io/")
}

rootProject.name = "Anvil"

projectDiscovery {
    // The server suite applies the Anvil plugin at this build's own version, which a clean machine has not published
    // yet. A bootstrap build leaves the suite out, so that publishToMavenLocal can publish the plugin first.
    if (providers.gradleProperty("anvil.bootstrap").isPresent)
        exclude("anvil-testkit/tests/server")
    // Resolving the IntelliJ plugin's IDE distribution indexes it, which fails now and then on a fresh machine
    // (JetBrains/intellij-platform-gradle-plugin#2192). CI builds the plugin in a job of its own and leaves it out of
    // the others with -Panvil.intellij=false.
    if (providers.gradleProperty("anvil.intellij").orNull == "false")
        exclude("anvil-integration/integration-intellij")
}

includeBuild(".")

includeBuild("anvil-testkit/fixtures") {
    name = "anvil-test-fixtures"
}

enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.PREFER_SETTINGS)

    // Gradle asks every repository whose content admits a module for it, in order, and fails the resolution when one
    // of them fails. So Maven Central is the one repository asked for every group but Anvil's and the toolkit's, ahead
    // of the repositories that mirror some of its groups, and every other repository serves only its own groups: an
    // outage of one fails only the modules it serves.
    repositories {
        // net.neoforged.moddev.repositories adds this one without a filter, although it mirrors Maven Central, and
        // filters the two Mojang repositories it adds itself.
        named<MavenArtifactRepository>("NeoForged Releases") {
            content {
                includeGroupAndSubgroups("net.neoforged")
                includeGroup("cpw.mods")
                includeGroup("net.minecraftforge")
            }
        }
        // Anvil and the toolkit come only from here: builds published from a local checkout, such as the Anvil plugin a
        // bootstrap build publishes, and the registry's.
        exclusiveContent {
            forRepositories(mavenLocal(), maven("https://registry.whereareiam.me/maven/packages"))
            filter { includeGroupAndSubgroups("me.whereareiam") }
        }
        mavenCentral()
        // The IntelliJ Platform plugin's repositories: the IDEs from the installers, the platform's own modules, such
        // as its test framework, from the releases, and their dependencies, JetBrains' groups and JetBrains builds of a
        // few others such as jsvg 1.3.0-jb.8, from the dependencies repository. It filters the local artifacts itself.
        intellijPlatform {
            localPlatformArtifacts()
            jetbrainsIdeInstallers {
                content { includeGroup("idea") }
            }
            releases {
                content { includeGroupAndSubgroups("com.jetbrains.intellij") }
            }
            intellijDependencies {
                content {
                    includeGroupAndSubgroups("com.jetbrains")
                    includeGroupAndSubgroups("org.jetbrains")
                    includeGroup("com.github.weisj")
                    includeGroup("com.google.protobuf")
                }
            }
        }
        maven("https://repo.papermc.io/repository/maven-public/") {
            content {
                includeGroup("com.velocitypowered")
                includeGroup("org.spigotmc")
                includeGroup("net.md-5")
            }
        }
        maven("https://repo.opencollab.dev/main/") {
            content {
                includeGroupAndSubgroups("org.geysermc")
                includeGroup("org.cloudburstmc.math")
                includeGroup("com.nukkitx.fastutil")
                includeGroup("com.github.steveice10")
            }
        }
        // The dependencies of the MCProtocolLib release for 1.18.2 are published only here.
        maven("https://jitpack.io") {
            content {
                includeGroup("com.github.GeyserMC")
                includeGroup("com.github.steveice10")
            }
        }
        // The forwarding mod of the live NeoForge servers.
        exclusiveContent {
            forRepository { maven("https://api.modrinth.com/maven") }
            filter { includeGroup("maven.modrinth") }
        }
        // The PrismarineJS minecraft-data files data-block's block-data.toml pins, addressed by commit:
        // PrismarineJS:minecraft-data:<commit> with the file's directory below data/pc as classifier, such as
        // data/pc/1.20.5/blocks.json for the artifact blocks with classifier 1.20.5.
        exclusiveContent {
            forRepository {
                ivy("https://raw.githubusercontent.com/") {
                    name = "minecraft-data"
                    patternLayout { artifact("[organisation]/[module]/[revision]/data/pc/[classifier]/[artifact].[ext]") }
                    metadataSources { artifact() }
                }
            }
            filter { includeModule("PrismarineJS", "minecraft-data") }
        }
    }
}

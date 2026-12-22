---
title: Installation
description: Configure repositories, Gradle plugins, protocol support, and the live-test source set.
---

Apply Anvil to the Gradle project that will contain your scenarios and journeys. This can be an
existing plugin project or a dedicated Java test project. The setup below supplies JUnit, the built-in
capabilities, Paper support, and the MCProtocolLib protocol library used by the [first test](../first-test/index.mdx).

## Configure repositories

Add these blocks to `settings.gradle.kts`. Keep any repositories your application already needs.

```kotlin
pluginManagement {
	repositories {
		exclusiveContent {
			forRepository { maven("https://registry.whereareiam.me/maven/packages") }
			filter { includeGroupAndSubgroups("me.whereareiam") }
		}
		gradlePluginPortal()
		maven("https://repo.opencollab.dev/main/")
		maven("https://repo.opencollab.dev/maven-snapshots/")
	}
}

dependencyResolutionManagement {
	repositories {
		exclusiveContent {
			forRepository { maven("https://registry.whereareiam.me/maven/packages") }
			filter { includeGroupAndSubgroups("me.whereareiam") }
		}
		mavenCentral()
		maven("https://repo.opencollab.dev/main/")
		maven("https://repo.opencollab.dev/maven-snapshots/")
	}
}
```

`exclusiveContent` makes the registry the only repository asked for Anvil. Without it, Gradle asks the
repositories listed before the registry first, and when one of them fails, for example because Maven Central
limits a CI runner's requests, it reports the Anvil plugin as not found without asking the registry.

These examples use Anvil version `0.0.1`. Use one available Anvil version consistently across the
framework, platform units, and capability units. For a locally published checkout, replace
`forRepository { maven(...) }` in both blocks with `forRepositories(mavenLocal(), maven(...))` and use
that checkout's publication version. See
[building and publication](../../contributing/publishing/index.md).

## Configure the build

Use this in `build.gradle.kts`:

```kotlin
plugins {
	java
	id("me.whereareiam.anvil") version "0.0.1"
	id("me.whereareiam.anvil.junit") version "0.0.1"
	id("me.whereareiam.anvil.capability.default") version "0.0.1"
	id("me.whereareiam.anvil.platform.paper") version "0.0.1"
}

tasks.withType<JavaCompile>().configureEach {
	options.release.set(21)
}

dependencies {
	add("anvilRuntimeOnly", "me.whereareiam.anvil:protocol-mcprotocol:0.0.1")
}

anvil {
	acceptEula()
	engine {
		protocolLibrary("mcprotocol")
	}
}
```

Calling `acceptEula()` records your acceptance of the [Minecraft EULA](https://www.minecraft.net/eula).
Review it before using this configuration.

The standard Anvil plugin adds foreground scenarios and IDE discovery. The JUnit plugin adds
automated tests, and the explicitly selected default capability unit supplies the built-in capabilities. The Paper unit adds Paper provisioning and its platform agent. Add a protocol library to `anvilRuntimeOnly` when using simulated players; `protocolLibrary("mcprotocol")` makes MCProtocolLib the default for every player. See [Versions and compatibility](../../building-blocks/environments/platforms/versions/index.md) for the Minecraft versions it supports. Applying Anvil does not package your plugin into a server automatically;
[register its built JAR as an asset](../../building-blocks/environments/workspaces/assets/index.md) when you are ready
to test its behavior.

## Choose source locations

```text
src/
├── main/             Your application or plugin
├── test/             Ordinary unit tests
└── anvil/
    ├── java/         Scenarios and live JUnit tests
    └── resources/    Test resources
```

Run `./gradlew tasks --group verification` to confirm that `anvilTest` is available. This lists tasks
without starting a server. Then follow the [first test](../first-test/index.mdx).

## Smaller installations

Use `me.whereareiam.anvil.junit` for the automated JUnit workflow or
`me.whereareiam.anvil` for foreground environments. For either entry point,
choose [capability units](../../building-blocks/players/capabilities/index.md) explicitly and keep the
required platform providers and protocol library installed. The [Gradle integration](../../integrations/gradle/index.md)
lists the plugin and dependency choices.

---
title: Platform
description: Pin remote server and proxy executables or supply local and named artifacts.
---

A distribution selects the executable server or proxy JAR. Use a provider build number or verified
content checksum in automated scenarios so another machine resolves the same intended artifact.

## Select a source

| Source | Declaration | Required context |
|---|---|---|
| Remote build | `Distribution.remote(version, build)` | Provider-specific immutable build selector, such as a Paper build or a NeoForge release |
| Remote content | `Distribution.pinned(version, sha256)` | A provider supporting checksums, including Spigot |
| Local JAR | `Distribution.local(path)` | Existing executable file on the Anvil host; for NeoForge, its installer JAR |
| Named artifact | `Distribution.artifact(name)` | Artifact registered in Gradle or `EngineOptions` |

Import `me.whereareiam.anvil.api.process.model.Distribution` in the scenario definition.
The platform pages provide actual pinned remote selections for [servers](../../platforms/servers/index.md) and
[proxies](../../platforms/proxies/index.md).

`Distribution.latest(version)`, the newest build a provider publishes, is allowed only for manual
scenarios by providers that support it. Spigot requires its
checksum pin even in manual mode. A version number alone does not identify a repeatable Spigot download.

## Pin the content of the JAR

A build number says which build you want. A SHA-256 says which bytes you expect, so it also notices a build that was
published again with other content, or a local file that was replaced. Add one to any selection in the table, on every
platform:

```java
Distribution pinned = Distribution.remote("1.21.11", "132").toBuilder()
		.sha256("5ffef465eeeb5f2a3c23a24419d97c51afd7dbb4923ff42df9a3f58bba1ccfba")
		.build();
```

A SHA-256 has 64 hexadecimal digits; a declaration with any other text fails before anything is downloaded. A process
then starts only from a JAR with the declared SHA-256:

- A remote build is checked after its download, and again whenever it comes from the cache. For NeoForge, that is the
  installer.
- PaperMC names a SHA-256 for every Paper and Velocity build, and GitHub does for the newest BungeeCord build. If the
  declared one differs, preparation already fails before the download, and the message names both.
- A local JAR or named artifact is checked every time a scenario prepares it.

Without a declared SHA-256, a remote build is checked against the one its publisher names, if there is one. A local JAR
runs as it is.

## Supply an executable from your build

Register a file in your existing `build.gradle.kts`:

```kotlin
anvil {
	artifact("server-under-test", layout.projectDirectory.file("fixtures/server.jar"))
}
```

Place your executable at `fixtures/server.jar`. Alternatively register a task provider, project
dependency, or Maven coordinate through the same artifact API; Gradle resolves its output before the run.
Use this fragment inside the scenario definition:

```java
import me.whereareiam.anvil.api.process.model.Distribution;
import me.whereareiam.anvil.api.process.model.MinecraftServer;
import me.whereareiam.anvil.api.process.type.Platforms;

MinecraftServer server = MinecraftServer.builder()
		.name("server")
		.platform(Platforms.PAPER)
		.distribution(Distribution.artifact("server-under-test"))
		.minecraftVersion("1.21.11")
		.build();
```

Choose the platform and Minecraft version that actually match your executable. Add `server` to your
scenario, then run its JUnit test with `./gradlew anvilTest --tests 'your.package.YourTest'`.
Anvil resolves the registered artifact before provisioning and uses the declared version for native
client validation.

A server executable differs from the plugin JAR being tested. Install plugin JARs through
[workspace assets](../../workspaces/index.md), usually under the managed process's
`plugins` directory.

## Supply the runtime and retain downloads

The selected JAR also needs a compatible [Java](../java/index.md) installation. Provisioning can keep
the executable in the shared cache; its location is independent of the process's working directory.

[Cache](../cache/artifacts/index.md) explains acquired artifacts, resolution metadata, offline use, and refresh
behavior. When a JAR does not have the expected SHA-256, inspect its source and bytes before
selecting a new pin. Do not replace a recorded checksum merely to bypass the mismatch.

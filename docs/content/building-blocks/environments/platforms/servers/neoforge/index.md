---
title: NeoForge
description: Run a NeoForge server installed from a pinned NeoForge release and load your mods into it.
---

Use NeoForge to exercise server-side mods. Apply `me.whereareiam.anvil.platform.neoforge` at the same
version as your main Anvil plugin. The unit includes the NeoForge agent, a small mod that Anvil installs
for native server observations and console commands.

## Select a NeoForge release

A remote distribution names the Minecraft version and, as its build, the NeoForge release. Add this
declaration fragment to your scenario definition:

```java
import me.whereareiam.anvil.api.process.model.Distribution;
import me.whereareiam.anvil.api.process.model.MinecraftServer;
import me.whereareiam.anvil.api.process.type.Platforms;

MinecraftServer server = MinecraftServer.builder()
		.name("server")
		.platform(Platforms.NEOFORGE)
		.distribution(Distribution.remote("1.21.1", "21.1.256"))
		.build();
```

Add `server` to the scenario and use its name as the entrypoint. The release must belong to the
Minecraft version: NeoForge drops Minecraft's leading `1.`, so releases for `1.21.1` start with
`21.1.` and releases for `1.21.11` with `21.11.`; from Minecraft `26.1` on they keep the whole
version, such as `26.1.2.114`. A release of another version, a missing release, and `Distribution.latest` are
refused before anything is downloaded.

Anvil downloads the installer from the NeoForged Maven repository and verifies it against the
SHA-256 that repository publishes for the release. To pin the installer yourself, add its checksum:

```java
Distribution pinned = Distribution.remote("1.21.1", "21.1.256").toBuilder()
		.sha256("<64-digit SHA-256 of neoforge-21.1.256-installer.jar>")
		.build();
```

Anvil then checks the installer against your SHA-256 and does not ask the repository for its own. See
[Pin the content of the JAR](../../../provisioning/platform/index.md#pin-the-content-of-the-jar).

## How the server is installed

NeoForge publishes an installer, not a server JAR. The first scenario that uses a release runs its
installer once with the JVM that runs Anvil. Scenarios that need the same release at the same time, in one
JVM or in several sharing the cache, wait for that installation instead of running their own. The installer downloads the Minecraft server and NeoForge's
libraries itself, so the first run needs network access even when Anvil's own downloads are cached.
Its output is kept in `<cacheDirectory>/distributions/neoforge/<release>/server-install.log`, and a failed
installation reports the last 40 lines of that output, so the reason shows in a CI log whose cache is gone.

The installed server is cached under `<cacheDirectory>/distributions/neoforge/<release>/server`. Each
process workspace receives hard links to those files, or copies when the file system has no hard
links, and starts through the installer's server starter JAR.

If you pin the installer, the server and the output lie in `<release>/<sha256>` instead, so your scenario never
starts a server that another installer of the release installed.

## Install mods

Install mods into `mods/` with [workspace assets](../../../workspaces/index.md):

```java
import me.whereareiam.anvil.api.workspace.model.AssetSource;
import me.whereareiam.anvil.api.workspace.model.WorkspaceAsset;
import me.whereareiam.anvil.api.workspace.model.WorkspacePlan;

import java.nio.file.Path;

WorkspacePlan workspace = WorkspacePlan.builder()
		.asset(WorkspaceAsset.builder()
				.group("mod")
				.source(AssetSource.artifact("mod"))
				.target(Path.of("mods", "example-mod.jar"))
				.build())
		.build();
```

Pass it to the server with `.workspace(workspace)`. A simulated player is a vanilla client by default: it joins a
NeoForge server as long as no installed mod requires a matching mod on the client. To join a server whose mods do,
declare a [NeoForge client](../../../../players/connections/index.md#present-a-neoforge-client) with the channels the
server's [Network](../../../actions/network/index.md) capability reads.

## Use your own installer

Use `Distribution.local(path)` or `Distribution.artifact(name)` with a NeoForge installer JAR and
declare `minecraftVersion` on the server. See
[distribution selection](../../../provisioning/platform/index.md) for registration and invocation.

## Java

NeoForge runs on the LTS release its Minecraft version prefers; see
[Java per platform version](../../../provisioning/java/index.md#java-per-platform-version).

## Limitations

- NeoForge servers are supported from Minecraft `1.21.1`. The agent does not load on older releases.
- NeoForge has no identity forwarding of its own. A NeoForge server can be a proxy backend only when your scenario
  [sets forwarding up with a mod](../../proxies/forwarding/index.md#set-forwarding-up-with-a-mod-or-plugin); without
  that, planning refuses it.
- `.setting(...)` updates `server.properties`. Anvil manages the listener, authentication, and EULA
  settings.
- Minecraft 26.3 enables the whitelist of a new server. Anvil keeps it off, as on earlier versions,
  unless `.setting("white-list", "true")` or the server's own `server.properties` turns it on.

---
title: BungeeCord
description: Configure a pinned BungeeCord proxy with YAML settings and legacy forwarding.
---

Apply `me.whereareiam.anvil.platform.bungeecord` alongside your backend platform unit.
The unit supplies the provider and matching BungeeCord agent. BungeeCord builds carry no release
version, so one Java row applies to every build, and the agent's Java 21 floor sets the default; see
[Java per platform version](../../../provisioning/java/index.md#java-per-platform-version).

## Select a build

Anvil downloads BungeeCord builds from the releases SpigotMC publishes on GitHub, tagged `build/b<number>`,
and caches each build once. In the complete [proxy environment](../index.md), replace the proxy platform and
distribution with these builder fragments:

```java
.platform(Platforms.BUNGEECORD)
.distribution(Distribution.remote("BungeeCord", "2119"))
```

`BungeeCord` names the project and `2119` is the build number, the pinned build used in Anvil's compatibility
definitions. Anvil knows no checksum for such a build, so
[pin the JAR's content](../../../provisioning/platform/index.md#pin-the-content-of-the-jar) if you want the download
checked. `Distribution.latest("BungeeCord")` selects the newest release in manual scenarios, and Anvil checks it
against the SHA-256 GitHub publishes.

Builds start at `2112`, the first SpigotMC released on GitHub. Earlier builds existed only on md-5's Jenkins,
which refuses automated downloads, and fetched their command and reconnect modules from it as the proxy started,
so Anvil refuses them before downloading anything. A build from a release carries its modules in its JAR.

Keep the existing backend declarations, default server, and scenario entrypoint.
Run the same consumer test to establish that the player reaches the named lobby through BungeeCord.

## Supply YAML settings

Proxy `.setting(key, value)` entries are parsed as YAML values in `config.yml`.
For a journey that deliberately reconnects immediately, add this builder fragment:

```java
.setting("connection_throttle", "-1")
```

Anvil rejects entries for runtime-owned keys, including `online_mode`, `ip_forward`, `listeners`,
`servers`, and `network_compression_threshold`. Use `.onlineMode(...)`, `.server(...)`, and
`.defaultServer(...)` to express the corresponding scenario behavior.

To seed other YAML values, install `config.yml` as a workspace asset. The writer preserves unrelated
values and replaces its managed routing fields. Malformed YAML or duplicate keys fail preparation;
comments and formatting may change during serialization.

## Route to Paper or Spigot

BungeeCord uses legacy forwarding. Anvil enables the matching backend configuration and waits for the
proxy and agent to become ready. All reachable backends must match the player's native version.
See [forwarding](../forwarding/index.md) for the supported combinations and route assertions.

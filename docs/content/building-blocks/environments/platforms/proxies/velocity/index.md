---
title: Velocity
description: Configure a pinned Velocity proxy and express typed TOML settings.
---

Apply `me.whereareiam.anvil.platform.velocity` alongside the backend platform unit.
Start with the complete [proxy environment](../index.md); it uses Velocity `4.3.1` build `45`.
The unit supplies the provider and its matching Velocity agent.

## Set the distribution

Use `Distribution.remote("4.3.1", "45")` with `Platforms.VELOCITY` on a `MinecraftProxy`.
The version names the Velocity release, while each backend independently declares its Minecraft version.
Anvil finds the selected build through PaperMC Fill and checks the JAR against the SHA-256 that PaperMC
publishes for it. You can also
[pin the content yourself](../../../provisioning/platform/index.md#pin-the-content-of-the-jar).
Java follows the Velocity release, and
a qualifier such as `-SNAPSHOT` is ignored. Velocity 4 releases run Java 25. The Velocity agent needs Java 21, so
releases that start on Java 17 also run Java 21; see
[Java per platform version](../../../provisioning/java/index.md#java-per-platform-version). A local or
artifact JAR carries no release and uses the newest row.

The same agent JAR runs on Velocity 3 and Velocity 4: it compiles against the Velocity 3.5.1 API and
uses only events and services both majors keep. The live matrix runs Velocity 4; Velocity 3 releases,
which PaperMC no longer supports, remain `COMPATIBLE`.

## Supply TOML values

A Velocity `.setting(key, value)` must contain a TOML literal. These are fragments to add to the
`MinecraftProxy.builder()` chain from the proxy guide:

```java
.setting("advanced.login-ratelimit", "0")
.setting("advanced.connection-timeout", "10000")
```

Dotted keys address nested TOML tables. Use numbers such as `"10000"`, booleans such as `"true"`,
arrays such as `"[1, 2]"`, and quoted TOML strings such as `"'hello'"`.
A plain Java string containing `hello` alone is not a TOML string literal.

The zero login rate limit is useful for rapid reconnect tests; configure it only when the journey
needs repeated connections. Run that journey after changing the setting and verify the reconnect
through Session and the backend's [Players](../../../actions/players/index.md) capability.

To verify online logins against another session server than Mojang's, declare `.sessionServer(uri)` on the
proxy; see [Sign in through another session server](../../../../players/authentication/index.md#sign-in-through-another-session-server).

Anvil rejects settings for runtime-owned keys such as `bind`, `online-mode`, `servers`, and
`player-info-forwarding-mode`. Configure topology and authentication through the proxy declaration.
Existing unrelated TOML values are preserved; serialization may change comments and formatting.

## Forward player identity

Velocity supports modern forwarding to Paper and legacy forwarding to Paper or Spigot. Anvil
negotiates a compatible mode for the connected group, writes its forwarding secret, and updates backend
configuration. See [topology and forwarding](../forwarding/index.md).

The provider reuses its `libraries` cache by default, also after a rebuilt plugin. It shuts down Velocity using its native
shutdown command when the scenario closes.

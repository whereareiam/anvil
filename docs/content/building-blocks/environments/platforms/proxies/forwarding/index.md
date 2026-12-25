---
title: Topology and forwarding
description: Negotiate proxy-to-server identity forwarding and verify the backend a player actually reaches.
---

Declare the proxy's backend names and default server, then let Anvil configure their allocated
addresses and forwarding settings. The complete [proxy environment](../index.md) supplies a working
Velocity-to-Paper topology.

## Compatible forwarding modes

| Proxy | Paper backend | Spigot backend |
|---|---|---|
| Velocity | Modern or legacy | Legacy |
| BungeeCord | Legacy | Legacy |

NeoForge has no identity forwarding of its own, so a NeoForge server is a backend only when your scenario
[sets forwarding up](#set-forwarding-up-with-a-mod-or-plugin) with a mod.

Anvil chooses a common mode from the installed providers before launch. When a proxy and its servers share none,
planning refuses the scenario and lists the modes each of them supports. Proxies with overlapping
backend sets belong to a connected forwarding group; they need a compatible configuration for the
shared servers. Conflicting online-authentication settings in a modern forwarding group fail validation.

Forwarded backend game listeners use offline authentication. Set online mode on the entry proxy
when testing authenticated player connections. The engine manages modern forwarding secrets and
platform configuration; do not store per-run forwarding values in fixture files.

## Set forwarding up with a mod or plugin

A server whose platform has no fitting mode can take players' identities through a mod or plugin that your scenario
installs. Tell Anvil with `forwarding(...)` which mode it takes, and write the run's secret into the mod's settings
with the placeholder `${anvil.forwarding.secret}`. This NeoForge server takes players from Velocity through
[Proxy Compatible Forge](https://modrinth.com/mod/proxy-compatible-forge), which your build supplies as the artifact
`proxy-compatible-forge`:

```java
MinecraftServer lobby = MinecraftServer.builder()
		.name("lobby")
		.platform(Platforms.NEOFORGE)
		.distribution(Distribution.remote("1.21.1", "21.1.256"))
		.forwarding(ForwardingMode.MODERN)
		.workspace(WorkspacePlan.builder()
				.asset(WorkspaceAsset.builder()
						.source(AssetSource.artifact("proxy-compatible-forge"))
						.target(Path.of("mods", "proxy-compatible-forge.jar"))
						.build())
				.asset(WorkspaceAsset.builder()
						.source(AssetSource.text("""
								[forwarding]
								enabled = true
								mode = "MODERN"
								secret = "${anvil.forwarding.secret}"
								"""))
						.target(Path.of("config", "proxy-compatible-forge.toml"))
						.build())
				.build())
		.build();
```

The declared mode replaces the modes of the server's platform, and the proxy has to send it: Velocity sends modern and
legacy forwarding, BungeeCord only legacy. Anvil does not check that the mod is there. Without it the server starts, but
players cannot join through the proxy.

Anvil makes a new secret for every run and fills the placeholder in text assets and JVM arguments of the servers and
proxies that use forwarding. A server without a proxy in front of it has no secret, so the placeholder fails there.

## Assert the route

In a JUnit method receiving `ScenarioContext anvil`, this fragment targets the example proxy and
checks the backend. The default capability unit supplies the required Session and Players capabilities;
a smaller installation must add both units.

```java
import me.whereareiam.anvil.api.player.model.PlayerConnection;
import me.whereareiam.anvil.api.player.config.PlayerOptions;
import me.whereareiam.anvil.capability.players.PlayerWatch;
import me.whereareiam.anvil.capability.players.Players;
import me.whereareiam.anvil.capability.session.Session;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

Players lobby = anvil.processes().server("lobby").capability(Players.class);
Players proxy = anvil.processes().proxy("proxy").capability(Players.class);
PlayerWatch arrivals = lobby.watch();
PlayerWatch moves = proxy.watch();

var alice = anvil.players().create(PlayerOptions.builder()
		.name("RouteAlice")
		.connection(PlayerConnection.to("proxy"))
		.build());
var session = alice.capability(Session.class);
session.connect();
session.connected();

arrivals.joined(alice);
moves.joined(alice, "lobby");
assertEquals(Optional.of("lobby"), proxy.backend(alice));
assertEquals(alice.grantedProfile(), lobby.profile(alice).orElseThrow());
```

Run the containing class using `./gradlew anvilTest --tests 'your.package.YourTest'`.
The first wait establishes the client connection. `arrivals.joined(alice)` waits until the lobby's
own agent reports that Alice joined it, and `moves.joined(alice, "lobby")` until the proxy reports
connecting her to `lobby`. Only after that wait does `proxy.backend(alice)` reliably name `lobby`: it is
a snapshot of the proxy's reports, which can arrive a moment after the backend's. The last assertion compares the profile the lobby received through forwarding with
the one the proxy granted the client; a broken forwarding setup shows up there as another username or
UUID. Use a backend-specific [agent operation](../../../../../extending/agent-operations/index.md) if
your test needs proof of application behavior inside that backend.

Use the same check after a server switch or [process restart](../../../actions/restarts/index.md).
Keep every reachable backend on the same [native version](../../versions/index.md).

## Forwarding and network exposure

Forwarding transfers identity information; it does not by itself prevent direct connections to a
backend. Local loopback listeners remain reachable by other programs on the host.
For Docker's private backend publication and its current networking limits, see
[execution providers](../../../configuration/execution/index.md).

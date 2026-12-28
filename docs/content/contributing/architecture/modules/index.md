---
title: Module boundaries
description: Locate the owning Gradle family and keep dependencies pointed toward public contracts.
---

Begin in the module that owns the behavior. `anvil-api` describes global lifecycle and registration;
a family's API describes its services and extension points. The launcher binds those scoped contracts.

| Family or module                                | Owns                                                                                                                |
|-------------------------------------------------|---------------------------------------------------------------------------------------------------------------------|
| `anvil-api`                                     | Global engine registration, scenario definitions/lifecycles, public process/player handles, and capability ownership |
| `anvil-engine`                                  | Scenario structure, the process-property contract, setup hooks, active contexts, retention of process groups, and overall cleanup ordering |
| `anvil-environment/cache`                       | Independent cache API plus filesystem entry coordination and staged publication                                     |
| `anvil-environment/provisioning`                | Separate artifact, Java, and workspace APIs with acquisition, installation, layout, snapshots, and retention policy |
| `anvil-environment/execution/execution-managed` | Execution plans, preparation handoff, readiness, consoles, generation replacement, and ordered finalization         |
| Other `anvil-environment/execution` modules     | Execution-provider contracts, local processes, and Docker execution                                                 |
| `anvil-workbench/workbench-api`                 | The workbench a scenario's processes run on: its execution providers, provisioning, facts, and download policy      |
| `anvil-workbench/workbench-common`              | Checking a scenario's declared and implied requirements against a workbench's facts, and the machine's capacity     |
| `anvil-workbench`                               | The local workbench: cache, provisioning, and execution providers assembled in the engine's own JVM                 |
| `anvil-process/process-common`              | Distribution validation, effective Java/topology requirements, forwarding, the download, content check and hand-over of distribution JARs, and provider preparation/configuration |
| `anvil-process/process-api`                     | Platform-provider contracts, version data, artifact sources, the form of a SHA-256 (`Sha256`), and configuration contracts |
| `anvil-process/process-platform/platform-common` | What platform providers share: `ServerSettings`, which writes the `server.properties` and EULA answer of every server platform, `PaperMcDistributionResolver`, which locates the builds PaperMC publishes, and `BuildNumber`, the form of a build number |
| `anvil-process/process-platform/platform-<name>` | One family per platform: its provider and, where it installs one, its platform agent assembly; `platform-bukkit` also holds `bukkit-startup`, the Java agent that repairs how old Paper and Spigot servers start                |
| `anvil-edition/edition-java`                | Java Edition, a family of its own that players, libraries and capabilities use: its protocol (`java-protocol`: the protocol `protocol-api`, its worker kit `protocol-worker`, which dispatches the protocol over a library's connection and offers extension tests a player that speaks it, and the JSON form of the protocol's values `protocol-json`, which the worker channel and packet recordings share), its data (`java-data`: the block data `data-block` and packet names `data-packet` of every protocol, generated from pinned PrismarineJS minecraft-data, and the registry keys `data-registry`, generated from the data reports of each protocol's pinned vanilla server) and its physics (`java-physics`: the vanilla client's geometry `physics-geometry` and the physics kit `physics-entity`, which moves entities and living entities over the world a client knows as the vanilla client of each version does and which Movement's player extends); each member publishes as `edition-java-<member>` |
| `anvil-player/player-common/src`                            | Player registration, per-player library and release selection, authentication compatibility, and observations     |
| `anvil-player/player-api`                   | Protocol library contracts, releases, players, protocol-owned channels and native worker contracts                 |
| `anvil-player/player-worker`                | Worker runtime kit every library embeds: extension discovery and binding, session generations, and the protocols a player speaks, with the test player and operations extension tests bind to |
| `anvil-player/player-library/library-mcprotocol`            | The MCProtocolLib library: release data, client port, client segments, worker host and shell, and account storage |
| `anvil-capability/capability-api`                | Generic composition, neutral player contracts, descriptors, exceptions, and typed requests |
| `anvil-capability/capability-common`             | Dependency validation, agent-provider adaptation and agent extensions, logical process owners, player facades, and capability cleanup |
| `anvil-capability/capability-player/capability-player-api` | Protocol-backed player providers/contexts, channels/events, and native worker bindings |
| `anvil-capability/capability-player/capability-player-builtin` | Player capability families: feature APIs with their channel contracts, host providers, and Java Edition worker extensions |
| `anvil-capability/capability-process/capability-process-api` | Agent-backed process providers and scoped request-channel contexts |
| `anvil-capability/capability-process/capability-process-builtin` | Process capability families with agent-backed host wiring: Dispatch, and Players, which reports what one server or proxy knows about the players on it from its own agent's events |
| `anvil-capability/capability-default`            | Aggregate of every built-in capability |
| `anvil-process/process-agent/agent-api`                          | Shared operation descriptors, payloads, identities, and exceptions                                                   |
| `anvil-process/process-agent/agent-client/client-api`            | Client side: agent clients, connections, directories, and artifact lookup                               |
| `anvil-process/process-agent/agent-client/client-common`                       | Connections, stable process clients and sessions, directories, and observations in the Anvil JVM                    |
| `anvil-process/process-agent/agent-server/server-api`      | Server side: native services, operation handlers, and embedded endpoint contracts                                                 |
| `anvil-process/process-agent/agent-server/server-common`                       | Embedded native operation dispatch, transport endpoint, and external-handler loading                                |
| `anvil-launcher`                                | Global engine builder, default scenario factory, scoped-service bindings, and shaded assembly; no rules of its own |
| `anvil-integration/integration-junit`                        | JUnit lifecycle, context injection, and outcome propagation                                                   |
| `anvil-tooling`                                 | Neutral session contracts, extensible actions, and foreground/IDE runner              |
| `anvil-integration/integration-gradle` | Shared Gradle declarations and explicit scenario, JUnit, and provider-selection adapters |
| `anvil-integration/integration-intellij` | IntelliJ plugin assembly: descriptor composing the feature modules, settings group, branding, and packaging |
| `anvil-integration/integration-intellij/intellij-api` | Contracts the IntelliJ features and build integrations share |
| `anvil-integration/integration-intellij/intellij-common` | Standard implementations of the shared IntelliJ services, and shared test fixtures |
| `anvil-integration/integration-intellij/intellij-scenario` | Scenario catalog, environments, consoles, run configurations, and editor run actions |
| `anvil-integration/integration-intellij/intellij-account` | Project and global accounts, pools, sign-in, and account directories |
| `anvil-integration/integration-intellij/intellij-gradle` | Native Gradle adapter |
| `anvil-integration/integration-gradle/gradle-tooling` | Native Gradle task discovery, definition scanning, artifact binding, and prepared-launch production |
| `anvil-testkit/tests`                           | Cross-module runtime and live assertions                                                                            |
| `anvil-testkit/fixtures`                        | Independent consumer build producing real fixture JARs                                                              |
| `anvil-testkit/support`                         | Shared host-side artifact access and extension classloader lifetime                                                 |
| `build-logic`                                   | Java, testing, assembly, and publication conventions                                                                |
| `build-logic/settings`                          | Lean settings conventions: library registry, library repositories and library layout checks                         |

The tooling API exposes predefined wire operation contracts at its root:
`ScenarioOperations`, `EnvironmentOperations`, and `ProcessOperations`. `model.ToolingOperation`
pairs request and response schemas, and shared request payloads live beside their related models. The
runner binds these contracts to behavior through `ToolingOperationRegistry`; its reader has no
operation-specific decoding methods.

IntelliJ is a frontend in the logical tooling API family. The `integration-intellij` project declares
`architecture.family = projects.anvilTooling.path`, which its modules inherit. Its physical location
remains under `anvil-integration`. The tooling runner executes in a separate project JVM; the plugin
never depends on its implementation.

### IntelliJ plugin modules

The plugin is split by feature. The family root is the plugin itself and holds no logic: its
`plugin.xml` includes one descriptor fragment per module and declares the **Settings → Tools → Anvil**
group, and its build packages the modules with the plugin icons.

```text
integration-intellij/
  src/                plugin.xml (includes the fragments below), settings group, branding
  intellij-api/       contracts the features and build integrations share
  intellij-common/    anvil-common.xml: their standard implementations; shared test fixtures
  intellij-scenario/  anvil-scenario.xml: catalog, environments, consoles, run configurations, editor
  intellij-account/   anvil-account.xml: accounts, pools, sign-in, account directories
  intellij-gradle/    anvil-gradle.xml: the Gradle build integration, loaded only with the Gradle plugin
```

Feature modules are implementations, so the architecture verifier lets them depend only on APIs. A
feature reaches shared behaviour through a service interface in `intellij-api`, bound by the module that
implements it; it never imports another feature. `intellij-api` holds:

| Contract | Implemented by | Used for |
|---|---|---|
| `BuildIntegration` extension point | `intellij-gradle` | Discovering, syncing, and preparing scenario sources of one build system |
| `BuildIntegrations` | `intellij-common` (`ProjectBuildIntegrations`) | All installed integrations as one project service |
| `ToolingCommands` | `intellij-common` (`ManifestToolingCommands`) | Reading a prepared launch manifest into runner and sign-in commands |
| `AccountStaging`, `StagedAccounts` | `intellij-account` (`ProjectAccountStaging`) | Giving a scenario run a private copy of the project's accounts |
| `ScenarioSource.DATA_KEY` | Scenario views | Telling actions contributed by other features which source a view shows |

Features also meet through the IDE's action system rather than through code. The scenario module
registers its actions and the groups that show them (`Anvil.Catalog.Toolbar`, `Anvil.Catalog.Popup`,
`Anvil.Environment.Toolbar`, `Anvil.Environment.Popup`); the account module adds **Anvil Accounts…** to the
catalog toolbar from its own fragment. The root `plugin.xml` includes the scenario fragment before the
account fragment, so the group exists when the account action joins it.

### Scenario module

`intellij-scenario` groups its packages by what they own, each with a `view` subpackage where it has
Swing screens. Concrete classes are project or application services (`@Service`); only the shared
contracts above are interfaces.

| Package | Responsibility |
|---------|----------------|
| `tooling` | `ToolingHost` arbitrates the project's single tooling launch and its `Purpose`; `ToolingLaunch` orders one launch and publishes one `ToolingOutcome`. `tooling.process` holds `LaunchRun`, which owns preparation, the runner, staged accounts, and cleanup, and `ToolingConnection`, which owns the child processes. `tooling.protocol` holds `ToolingClient`, its `ToolingRequests`, and `ToolingMessageCodec`. |
| `catalog` | `ScenarioCatalog` loads the selected source's scenarios into one `ScenarioCatalog.Snapshot`. `catalog.source.SourceDiscovery` orders `SourceDetection`, which inspects the project and selects a source, `ProjectSync`, and `CatalogLoading`, which leaves reload-after-import decisions to `ImportRefreshPolicy`. `catalog.view` holds `CatalogPanel`, its `CatalogController` with `CatalogMessage` and `CatalogDetails`, and the scenario tree. |
| `environment` | `EnvironmentLifecycle` owns the active environment and the retained sessions, and decides through `availability` whether a scenario or process can run and why not. Each `EnvironmentSession` is bound to one launch through `EnvironmentExecution`, reports an `EnvironmentState` with its `EnvironmentStatus`, and takes requests through `EnvironmentCommands`. `environment.view` holds the session tab with its `overview`, `console`, `players`, and `contribution` pages. |
| `action` | The registered actions: run, stop, restart, save as run configuration, reload, and sync. They read `ScenarioDataKeys` and `ScenarioSource.DATA_KEY` from the invoking view and describe why they are unavailable. |
| `editor` | `ScenarioLineMarker` puts a Run icon beside definition classes recognised through UAST by `ScenarioDefinitions`. |
| `runconfiguration` | `AnvilRunConfiguration` stores a source, a definition class, and an optional process; `ScenarioConfigurationProducer` creates one from a class; `RunConfigurationService` saves, validates, and launches them through `EnvironmentLifecycle`. |
| `log`, `console` | `SessionLog` retains neutral output; each `ConsolePresentation` renders it in one native console. `CommandHistory` keeps accepted commands per `CommandHistory.Scope`. |
| `navigation` | `DefinitionNavigator` and `WorkspaceNavigator` open definition sources and process directories. |
| `settings` | `ScenarioSettings` and its **Scenarios** settings page. |
| `window` | The tool-window factory, `ToolWindowController` for its tabs, retention, and failure notifications, `ScenarioPresentation`, and shared view components. |

Views offer their selection through `UiDataProvider` and show registered action groups; they never
decide what a command does. Every entry point to running — the catalog, the editor gutter, run
configurations, and environment tabs — goes through `EnvironmentLifecycle.run`, or through the tab's own
`EnvironmentSession` when it already runs the scenario, so all of them follow the one-environment rule
and give the same reasons.

The account module follows the same split: `AccountLibrary` reads the project and global directories,
`storage` owns the account and pool files and staged copies, `signin.AccountSignIn` runs one browser
sign-in, whose programs `SignInProcesses` starts and stops,
`settings` holds `AccountSettings` and the **Accounts** settings page, and `view` holds the account window.
There `AccountsController` loads and shows the accounts and pools, `AccountActions` and `pool.PoolActions` change
them, and `BackgroundWork` runs their slow steps while the window's lists are disabled.

Panels and dialogs are written in Kotlin, with Kotlin UI DSL for forms; controllers, services, and
platform adapters are Java in the matching packages. Kotlin targets the API level of the baseline IDE's
bundled standard library, which the `module-intellij` convention sets for every module that applies the
Kotlin plugin. The feature modules apply Kotlin's Lombok plugin so views can use members Lombok
generates for Java classes.

`examples/proof-of-patience` is a standalone consumer build. It consumes published artifacts and stays
outside root project discovery. Framework system assertions belong in `anvil-testkit`.

## Locate a capability or agent extension

Capability ownership and transport are separate. `Capability` and `CapabilityOwner` are global
identity/lookup contracts. `PlayerCapability` and `ProcessCapability` constrain the types accepted
by players and running processes. Their APIs do not require an agent transport.

Built-in families are grouped by participant, decided by who can normally do or know it, never by how it is
implemented. `capability-player/capability-player-builtin` contains what a client can do or see, which players
own, such as Session and Messages. `capability-process/capability-process-builtin` contains what a server or proxy
can do or know, which running processes own, such as Dispatch and Players; a proxy is server side. The groups
are no public owners themselves: public feature packages and artifact IDs remain feature-specific, such as
`builtin-players`.

Each built-in capability is a family folder `builtin-<feature>`: `<feature>-api` holds the public API and, for a
player capability, the contract between host and worker in its `channel` package; `<feature>-common` holds the host
provider in the feature packages; and a player capability's `<feature>-java` holds its worker extension, which
speaks the Java Edition protocol through the player's `JavaProtocol`. The library's client segments translate that
protocol for each release, so no built-in capability has segments of its own. The family root applies the
`module-capability` convention and only wires these members into the `builtin-<feature>` bundle. The convention publishes the members as `builtin-<member>`,
such as `builtin-movement-api`, and refuses a child that is not a member, a `common` or `util` package, and
code in the root of a family with common code or sides.

A family that reads its processes through their agents, such as dispatch or players, keeps its provider in
`<feature>-common` as well: it uses the platform agents' general operations, so it ships nothing into the
processes.

A process family that needs a platform's own API, such as worlds, ships an agent extension of its own instead.
`<feature>-agent` is its agent channel: the agent operations and payloads its host provider and platform sides
share, and the handlers every side answers them with, compiled for the oldest Java a server runs on. Each
`<feature>-<platform>`, such as `worlds-bukkit` for Paper and Spigot, answers those operations over one agent
platform's API. The provider declares the channel's JAR and each side's through `agentExtensions()`, and the family
root brings them to the runtime class path, where Anvil finds them. NeoForge renames Minecraft's names between the
releases Anvil supports, so `worlds-neoforge` only wires one part per change, a folder such as `1.21.11`, each compiled
against the first release it serves; every part goes into every NeoForge server, and only the part whose range
holds the server's Minecraft version installs.

Capability providers share `CapabilityProvider`, `CapabilityContext`, and `CapabilityDescriptor`
from `capability-api`. Its `RequestChannel` performs a process's typed calls described by `ChannelOperation`; a
player's channel uses `player-api`'s own `OperationDescriptor`, because capability APIs never reach into the
player family's contracts the other way.
The shared `capability.api.player` package contains `PlayerCapabilityProvider` and
`PlayerCapabilityContext`: player identity/version, the requested and granted profiles, the connection,
declared dependencies, and lifetime.

The mechanism APIs add only the access their providers need. `capability-player-api` groups protocol player
factories and their context under `capability.protocol.api.player`; the context hands a provider the player's
`ProtocolChannel` from `player-api`. The player family owns that channel and the worker contracts: `player-api`
holds `WorkerExtension`, `PlayerBindingContext`, `OperationRegistry` and `WorkerBinding` under
`player.api.worker`, `OperationDescriptor<Q, R>` and `EventDescriptor<E>` under `player.api.channel.model`,
and `PlayerConnectionEvent` and `ViewRotation` under `player.api.model`. A descriptor pairs an ID with
the classes of its payloads; publishers and subscribers share it, and each emitted event is a separate payload
value. `capability-process-api` groups native request factories under `capability.agent.api.process`. Both
mechanism APIs depend on `capability-api`, without exposing the other mechanism or an agent transport API.

Agent transport and native handlers have separate contracts. `agent-client-api`, in `agent.client.api`,
contains clients, connections, directories, and artifact lookup. `agent-server-api`, in
`agent.server.api`, contains `AgentOperationProvider`, native platform service access, and transport
registration. Both receive operation descriptors and payloads from `agent-api`, in `agent.api`.
The client implementation and native handler run in different JVMs.

The launcher packages `agent-client`; platform-agent artifacts package the `agent-server`
implementation published as `agent`. Launcher bindings supply request channels to capability-owned agent factory adapters. Those adapters
participate in neutral capability composition without exposing agent transport APIs.

The agent role APIs depend on their explicitly shared ancestor `agent-api`, but cannot depend on
one another. Neither role nor the shared agent API depends on `anvil-api`; libraries can consume
agent transport and handler contracts independently of engine and capability contracts. The host
implementation uses global player observations where needed without exposing them through client APIs.

## Locate an edition

An edition is the protocol a simulated player speaks, with what its client knows and computes, and owns none of the
players, libraries or capabilities that use it. Each edition is a folder `anvil-edition/edition-<edition>` whose
members are grouped by what each part is. Java Edition's are laid out like this:

```text
anvil-edition/edition-java/
  java-protocol/
    protocol-api       JavaProtocol, the packets, models and types it carries, and the client's JavaWorld
    protocol-worker    the worker kit every library embeds, with the TestJavaPlayer extension tests bind to
    protocol-json      the one JSON form of the protocol's values
  java-data/
    data-block         block data by global block state ID
    data-packet        packet names by connection state and ID
    data-registry      registry keys by registry and numeric ID
  java-physics/
    physics-geometry   the vanilla client's vectors, boxes, axes and trigonometry
    physics-entity     entity and living entity movement over the world the client knows
```

Every member applies the `module-edition` convention, which makes the edition one API family
(`:anvil-edition:edition-java`), so its protocol, data and physics use each other without grants, and publishes it
under its folders, such as `edition-java-protocol-api` and `edition-java-data-block`; a build file that sets its own
artifact ID fails, and so does a module below `anvil-edition` without the convention. The edition depends on nothing
of the player, library or capability families but `player-api`, whose styled text the protocol carries and whose
worker contracts the worker kit runs: each member that exposes it declares it through
`architecture.dependsOnApis`. The families that use an edition declare each of its APIs they expose the same way,
such as Movement for `protocol-api`, `data-block`, `physics-entity` and `physics-geometry`. A capability family's
`<feature>-<edition>` side exists for each `edition-<edition>` folder, and the family root compiles its common code
against that edition's `protocol-api`.

## Locate a protocol library

A protocol library is a family under `anvil-player/player-library/library-<library>`, and its folder holds the
library's release data, `<library>-releases.toml`. The settings plugin `build-libraries` registers
every such library. MCProtocolLib's family is laid out like this:

| Module | Owns |
|---|---|
| `library-mcprotocol` | Wiring-only root: shades `mcprotocol-common`, publishes `protocol-mcprotocol`, and owns `mcprotocol-releases.toml` and its `pinLibraryReleases` task |
| `mcprotocol-api` | The release-neutral client port `McProtocolClient<S>` that client segments implement, and, in `client.translation`, what their translations share: `PacketTranslation`, the `PacketTable` that carries a release's translations, `EntityDataLayout`, the `PacketDemand` that tells a session's translations what the player wants decoded, and the `ConnectionLevel` that the connection translation records and the chunk translation reads |
| `mcprotocol-adventure` | `ComponentTranslator`, which translates Adventure components to the protocol's `Text` through Adventure API that has not changed since 4.0, for the segments of releases whose components are Adventure's (MCProtocolLib for Minecraft 1.16 on). Each chain extends it once as its `TextTranslator` with what its releases' Adventure keeps differently, such as a translation's arguments, a click's value, the shadow colour and object components, and the segment's adapter hands that translator to every translation that reads text; Adventure itself comes from each release's closure |
| `mcprotocol-netty` | `ReceivedFrames`, the netty handlers every client segment puts around its session's decoder: one copies each frame's bytes while the player wants frames, the other translates the packet decoded from them and hands both to the session's `ClientListener` on the channel's own thread, so packets reach the player in the order they arrive on the wire whatever thread the release hands decoded packets to; netty itself comes from each release's closure |
| `mcprotocol-common` | `McProtocolLibraryProvider`, the release catalog, worker host and segment selection, the worker shell, and the private account store; the worker checks that each selected segment's classes link with Toolkit's linkage library, which the build checks every release with too |
| `mcprotocol-java` | Source-free side folder whose `V*` children are the client segments |
| `mcprotocol-java/V1_16_5`, `V1_17_1`, `V1_18_2`, `V1_19_4`, `V1_20_6`, `V1_21_1`, `V1_21_11`, `V26_1_2` and `V26_3` | One client segment per range of releases. `V1_16_5` starts the chain of the client and server packet names, `V1_18_2` the chain of the clientbound and serverbound names in the `com.github.steveice10` packages and `V1_20_6` the chain of the `org.geysermc` packages, each with the chain's public `JavaClient` base; `V1_17_1` extends `V1_16_5`, `V1_19_4` extends `V1_18_2`, `V1_21_1` extends `V1_20_6`, `V1_21_11` extends `V1_21_1`, `V26_1_2` extends `V1_21_11` and `V26_3` extends `V26_1_2`, replacing the base classes that changed. Every segment has a `McProtocolClientAdapter` listing its release's translations |

The worker shell never imports MCProtocolLib. Every class that does lives in a segment: a project named
after the release key it starts at, under a side folder named after its owner and library, such as
`mcprotocol-java` or an external capability's `teleport-mcprotocol`. A segment holds only the adapters of library-neutral ports
and their service descriptors; it never wires anything. Its package ends in the folder name in lower
case, such as `.v1_18_2`. For a release, the worker keeps the segment of each side with the greatest
start version that does not exceed the release key, and checks that the segment's classes link against the class
files of the class path it runs on, with Toolkit's linkage library (`me.whereareiam.toolkit:linkage`). A new
segment is added only when a release breaks the code of the previous one, which `checkSegmentLinkage` reports
with the same library; see
[Adding a Minecraft version](../../minecraft-versions/index.md).

A capability that needs packets the protocol does not model can still repeat the pattern: its API declares a
port in its `packet` package, and its `<feature>-mcprotocol` side holds the wiring extension and the `V*` segments
that implement it; see [Protocol adapters](../../../extending/capabilities/protocol-adapters/index.md).

## Preserve dependency direction

`anvil-api` has no Anvil project dependency, and the engine depends only on `anvil-api`. Ordinary
implementations and family APIs may depend on their own family's APIs and `anvil-api`. They must
not import another family's API through either a direct dependency or an API re-export.

`anvil-environment` groups directories; it does not combine cache, execution, artifacts, Java, and
workspaces into one API family. Cache operations remain in `cache-api`, HTTP acquisition in
`artifact-api`, Java installation in `java-api`, and workspace lifecycle in `workspace-api`.
The engine has no dependency on these APIs. Two APIs belong to `anvil-environment` itself:
`environment-paths`, whose `PathConfinement` decides whether a path stays inside a root, and
`environment-output`, whose `OutputTail` builds the failure of a process run to completion, such as a vendor
installer or a Java inspection, with the last 40 lines of its output. The cache, Java and workspace implementations declare
`environment-paths` through `architecture.sharedApis` instead of checking `..` themselves, and the artifact and Java
implementations declare `environment-output` instead of reading their process's output themselves.

These families are the building blocks a workbench is assembled from. A workbench is the place a scenario's
processes run: the host plans a scenario and orchestrates its processes through managed execution, and
everything it plans against or runs is held by the workbench. `workbench-api` therefore carries the environment
APIs it hands out, declared through `architecture.dependsOnApis` on the `anvil-workbench` family. The launcher
assembles one `LocalWorkbench` from the installed and supplied execution providers, and the scenario factory
refuses a scenario through `RequirementCheck` before planning it when the workbench's facts cannot meet it. Concrete SDKs, serialization, and transports also stay
outside the global contract.

What a workbench may download for an engine is one `DownloadPolicy`, taken from the engine's options and handed over
when the launcher opens the workbench. A workbench on another machine receives it with the engine's greeting, `Hello`,
before any other request. The server narrows it to its operator's limit and serves that engine through
`LocalWorkbench.under(policy)`: a view with its own artifact, Java and image acquisition over the cache, ports and
download limit every engine on the machine shares. No later request carries these settings, so anything added to the
workbench that downloads follows them without a change to the protocol.

When another family needs part of a service, define a focused input or preparation boundary in the
consumer's API. For example, execution requests a local executable through `LocalRuntimePreparation`
and guards image metadata through `ImageLocks`; the local workbench's adapters bind those requests to Java and
cache APIs. Docker keeps its image selection, cache layout, and validation order.

Implementations depend on APIs and external libraries, not sibling implementations. Introduce a
shared API only for a real extension or module boundary. Ordinary collaborators such as a
configuration writer and a distribution resolver remain concrete within their owning implementation.

Assembly modules can bind and package implementations. Keep service construction in the launcher and
external integrations in `anvil-integration`. Classifying an ordinary implementation as an assembly
does not resolve a misplaced dependency. Service descriptors belong with the implementation or
assembly that supplies the service, and shading must merge them. Feature wiring bundles register their
providers and worker extensions; the native feature implementation consumes its own API and actual SDK.

## Consume a scoped API directly

`cache-api` and the artifact API published as `provisioning-api` have no dependency on `anvil-api`.
A library can consume them without constructing an engine or installing the launcher.

The published `cache-filesystem` implementation supplies `cache-api` transitively. For a Java
application, use this build fragment with your chosen `anvilVersion` property and the usual Maven
repositories:

```kotlin
plugins {
	application
}

val anvilVersion = providers.gradleProperty("anvilVersion").get()

dependencies {
	implementation("me.whereareiam.anvil:cache-filesystem:$anvilVersion")
}

application {
	mainClass.set("CachedText")
}
```

Put this complete program in `src/main/java/CachedText.java` and run `./gradlew run`. It publishes a
staged entry and prints `hello` after reopening it:

```java
import me.whereareiam.anvil.environment.cache.api.model.CacheKey;
import me.whereareiam.anvil.environment.cache.filesystem.FileCache;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public final class CachedText {
	public static void main(String[] args) throws IOException {
		var cache = new FileCache(Path.of("build", "example-cache"));
		var key = CacheKey.builder().namespace("example-text").value("greeting").suffix(".txt").build();
		try (var entry = cache.open(key); var write = entry.stageFile()) {
			Files.writeString(write.path(), "hello");
			write.commit();
		}
		try (var entry = cache.open(key)) {
			System.out.println(Files.readString(entry.path()));
		}
	}
}
```

Neither cache artifact requires `anvil-api` or an engine. A library that accepts a caller-supplied
`Cache` can depend on `cache-api` alone. Entry leases own coordination, and staged writes own publication.
An artifact consumer similarly borrows `ArtifactResolver` from its own API; it does not need to know
which storage implementation the resolver uses, or whether the cache is on another machine. Code that runs on the
machine with the cache, such as Java provisioning, borrows `ArtifactAcquirer` instead, whose `read(uri, usable)`
keeps only a response the caller's own code accepts.

## Keep packages navigable

Group packages by what they are about first, then by role. A subject's contracts stand in its own package, its
reusable public values in `model` below it, enums and closed value types in `type`, and options in `config`:
`api.process`, `api.process.model` and `api.process.type`, never `api.model.process`. `./gradlew verifyPackages`,
part of `check`, refuses a subject below a role folder. Physical directories match package names. Small
implementation-local carriers can be inner records; public models use separate top-level files.
A package holds two to seven files, and a larger one is split below by subject. A sealed type and the types it
permits count as one, because Java keeps such a family in one package. The fixed role packages `config`,
`exception`, `model`, `type`, `channel` and `mixin` may hold a single file: a capability with a worker side keeps the
contract both sides share in `channel`, so it has the same place in every family. The MCProtocolLib client segments
share one set of subject packages for the same reason, so a class stands in the same one in every release. Avoid catch-all `util` or `common`
packages; common code lives in the feature packages.

Within workspace provisioning, `directory` owns confined file access and layout, `preparation` owns
plan validation and prepared sessions, and `snapshot` owns snapshot identity and storage. The root
`DefaultWorkspaceProvisioner` coordinates those responsibilities. Tests mirror the production
packages; immutable layout and preparation contracts remain in `workspace-api`.

Use imports, JetBrains nullability annotations, and useful multiline Javadocs on public APIs. Prefer
immutable values and Lombok for routine construction. Java source uses tabs; dependencies and other
shared build behavior follow `build-logic` conventions and the grouped version catalog.

Accessors are fluent everywhere: the root `lombok.config` sets `lombok.accessors.fluent = true`, so a field
`name` is read through `name()`, a boolean `connected` through `connected()` and a `@Setter` field set through
`name(value)`. Write hand-written and interface property reads the same way, and keep `isX()` only for a
predicate computed from other state, such as `AssetSource.isPath()`. Never put `@Accessors` on a class. A module
whose framework binds by JavaBean names keeps getters as a whole through its own `lombok.config` with
`lombok.accessors.fluent = false` and a comment naming the framework; today these are the Gradle integration
(`anvil-integration/integration-gradle`) and the IntelliJ plugin (`anvil-integration/integration-intellij`).
Jackson does not see fluent accessors as properties, so a mapper that reads or writes Anvil's values makes
their fields visible and getters invisible, which keeps the JSON named after the fields. Each wire protocol sets
this once, in the class that owns its JSON form, and every mapper of that protocol takes its configuration from it:
`JavaProtocolJson` in `protocol-json` for the Java protocol's values, which the MCProtocolLib worker channel and
packet recordings carry, `AgentJson` in `agent-api` for the agent protocol, `ToolingJson` in `tooling-api` for the
tooling protocol, and `WireMapper` in `workbench-protocol` for the workbench protocol.

## Verify a boundary change

Update project dependencies, public imports, service filenames, descriptor contents, and published
artifact wiring together. Run the owning module's tests and `./gradlew verifyArchitecture`. For a
packaging change, also verify [runtime discovery](../../testing/unit-runtime/index.md) and a consumer
build against the produced artifacts.

The architecture task inspects production project dependencies, including inherited configurations,
API exports, and runtime or embedded dependencies. It does not inspect external Maven artifacts or
prove public signatures and runtime behavior correct. Review those boundaries alongside the check.

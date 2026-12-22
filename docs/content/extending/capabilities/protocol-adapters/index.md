---
title: Protocol adapters
description: Connect a player's typed channel to a worker extension that acts over the Java Edition protocol.
---

Use a protocol adapter for behavior carried by the native player's connection. Keep your public
capability and request models in a feature API, depending on `me.whereareiam.anvil:api`. Put provider
and worker registration in the wiring artifact, which adds `me.whereareiam.anvil:capability-protocol-api`.

Host providers call `ProtocolPlayerCapabilityContext.channel()`, which returns the player's typed
`ProtocolChannel`. Worker extensions implement `WorkerExtension` from the player API,
`me.whereareiam.anvil:protocol-api`, which `capability-protocol-api` brings along. Its `bind` method receives a
`PlayerBindingContext` for the player's lifecycle and protocol, and an `OperationRegistry` for typed handlers.
The protocol library owns serialization and transport; your extension owns the operations, the per-player state,
and the listeners.

Packet classes differ between releases of a client library: MCProtocolLib renamed its packets and moved them
between packages from Minecraft 1.16.5 to 1.21.11. Your extension does not see them. It speaks the Java Edition
protocol, `me.whereareiam.anvil:edition-java-protocol-api`, whose packets are the same for every release; the library
translates them for the release the player runs. Where releases say the same thing in different packets, the library
reports the current packet for every release: a release that spawns mobs through a packet of their own reports a
`ClientboundAddEntity`, one that addresses the player's own inventory through a container slot packet reports a
`ClientboundSetPlayerInventory`, and an attack you send as `ServerboundAttack` reaches a release without that packet
as its entity interaction packet.

## Define a shared operation

This diagnostic operation returns a supplied message without sending a game packet. It checks the
host/worker installation path. Put the request in your feature API and the operation descriptor in
your wiring artifact, both under `src/main/java/com/example/roundtrip`. Enable Lombok and Java's
`-parameters` compiler option for immutable request construction. The player's channel writes a value's fields,
not its getters, so its JSON is named after its fields.

`RoundTripRequest.java`:

```java
package com.example.roundtrip;

import lombok.Value;
import org.jetbrains.annotations.NotNull;

/**
 * Message passed to the worker diagnostic operation.
 */
@Value
public class RoundTripRequest {
	@NotNull String message;
}
```

`RoundTripOperations.java`:

```java
package com.example.roundtrip;

import me.whereareiam.anvil.player.api.model.channel.OperationDescriptor;

/**
 * Shared descriptors used by the host provider and native worker extension.
 */
public final class RoundTripOperations {
	/**
	 * Returns the request message from the worker.
	 */
	public static final OperationDescriptor<RoundTripRequest, String> ROUNDTRIP = new OperationDescriptor<>(
			"com.example.roundtrip.message.v1", RoundTripRequest.class, String.class
	);
}
```

The descriptor binds a namespaced operation ID to explicit request and response classes. Use a new
ID when changing its payload contract. MCProtocol requests use immutable object models, or `Void`
for an operation with no request. Only `Void` stands for no value: a handler of any other response type
answers with a value, and the worker refuses `null` (`OperationDescriptor.response`). An answer that may be
absent is a model of its own that says so, such as the World capability's `BlockLookup`, which holds no block
while the client lacks the block's chunk. Keep packet-library types and transport annotations out of these
models; the bundled codec supports constructors whose parameter names are retained by `-parameters`.

## Bind behavior to a player

Put this registration class in your wiring artifact's `src/main/java/com/example/roundtrip/java`
directory. Its compile dependencies are your feature API and Anvil's `protocol-api` (and `edition-java-protocol-api` once it
uses packets); it does not compile against a client library, because it runs on every release of every library.

```java
package com.example.roundtrip.java;

import com.example.roundtrip.RoundTripOperations;
import me.whereareiam.anvil.player.api.worker.OperationRegistry;
import me.whereareiam.anvil.player.api.worker.PlayerBindingContext;
import me.whereareiam.anvil.player.api.worker.WorkerBinding;
import me.whereareiam.anvil.player.api.worker.WorkerExtension;
import org.jetbrains.annotations.NotNull;

/**
 * Registers a diagnostic operation for each MCProtocol player.
 */
public final class RoundTripExtension implements WorkerExtension {
	@Override
	public @NotNull String id() {
		return "com.example.roundtrip";
	}

	@Override
	public @NotNull WorkerBinding bind(@NotNull PlayerBindingContext player, @NotNull OperationRegistry operations) {
		operations.register(RoundTripOperations.ROUNDTRIP, request -> request.getMessage());
		return () -> { };
	}
}
```

`libraryId()` names the library whose workers install the extension. Its default is empty, which installs the
extension in every library's worker, as an extension that speaks only the Java Edition protocol wants; override it
when the extension needs a library's own adapters. An extension declares nothing about native sessions: only
segmented code of its own reaches them, through the port that knows their type, as
[below](#reach-a-packet-the-protocol-does-not-carry-yet) shows.

`PlayerBindingContext` supplies the existing player's protocol, the client it presents itself as (`client()`, with
the payload channels a NeoForge client claims), connection lifecycle, and event emission to this binding. Keep the binding's state in the object returned from `bind`.
`OperationRegistry` accepts the shared descriptor and a typed handler; the worker encodes and decodes the
values outside the feature implementation.

Create `src/main/resources/META-INF/services/me.whereareiam.anvil.player.api.worker.WorkerExtension`
in the wiring artifact containing:

```text
com.example.roundtrip.java.RoundTripExtension
```

The host `ProtocolPlayerCapabilityProvider` needs its own [service descriptor](../../packaging/index.md).
Give its descriptor the matching capability ID `com.example.roundtrip` and return `Set.of(JavaProtocol.class)`
from `requiredProtocols()`, so it applies to the players of every library that speaks the Java Edition protocol.
Obtain `ProtocolChannel channel = context.channel()` from `player.api.channel` during
its `create` method and construct the host capability over it. Do not check
`channel.installedCapabilities()` yourself: composition creates the provider only for players whose worker
installed `com.example.roundtrip`. For any other player it skips the provider and every provider that
depends on its capability, and requesting the capability throws `CapabilityUnavailableException` with the
worker's reason, such as a member missing from the loaded release, or `not installed by the mcprotocol worker`.

With that channel, this fragment performs the diagnostic request:

```java
import com.example.roundtrip.RoundTripOperations;
import com.example.roundtrip.RoundTripRequest;

String reply = channel.request(RoundTripOperations.ROUNDTRIP, new RoundTripRequest("hello"));
```

The reply should be `hello`. This proves the registered worker operation ran; it does not establish
that a Minecraft server accepted a game action.

## Act over the Java Edition protocol

`player.protocol(JavaProtocol.class)` returns the player's protocol. Packets are immutable values grouped by area,
such as `chat` and `interaction` below `me.whereareiam.anvil.edition.java.protocol`, one class per game packet, with the
values it carries in the area's `model` and `type`:

```java
JavaProtocol protocol = player.protocol(JavaProtocol.class);
Subscription chat = protocol.listen(ClientboundSystemChat.class, packet -> received(packet.text().plain()));
protocol.send(new ServerboundChatCommand("spawn"));
```

Chat messages, container titles and the names and lore of item stacks arrive as `Text` from `player-api`'s
`model.text`: the text component the server sent, with `spans()` for what the player sees and `plain()` for the text
alone; other text arrives flattened to plain strings. NBT, such as the dialog of a show-dialog packet or the entries of a
registry the server sends during configuration (`configuration.ClientboundRegistryData`), arrives as the
protocol's tags in `nbt.model`: `NbtCompound` keeps its entries in order, finds a typed tag by key, such as
`dialog.string("title")`, and `with(key, tag)` returns a changed copy. Your capability interprets that NBT itself.

The protocol belongs to the player, not to one connection: a listener receives the packets of whichever connection
is current, never a late packet of a replaced one, and `send` uses the current connection and fails while the
player is disconnected. `protocol.listenSent(type, listener)` observes the packets the player sends through the
protocol, whichever capability sends them, such as the moves of Movement; packets the library sends on its own,
such as the acceptance of a teleport, are not reported. Close your subscriptions from `WorkerBinding.close()`, and
keep state such as counters in an object created by `bind`, so different players cannot share it.
`Subscription.all(...)` closes several subscriptions together, each one even when another fails:

```java
Subscription listening = Subscription.all(
		protocol.listen(ClientboundSystemChat.class, packet -> received(packet.text())),
		protocol.listen(ClientboundPlayerChat.class, packet -> received(packet.text()))
);
return listening::close;
```

A release may lack a packet; `protocol.supports(type)` tells. Listen to an optional packet only when the release
carries it. When your capability cannot work without some packets, require them from `bind`:
`protocol.require("cookies", List.of(ClientboundCookieRequest.class, ServerboundCookieResponse.class))` throws
`ProtocolUnavailableException` naming the first one the release lacks; the worker reports the capability as
unavailable with that message, and the player keeps its other capabilities. `listen` and `send` throw it themselves
for a packet the release cannot carry. A player of a library that does not speak the Java Edition protocol throws it
from `protocol(JavaProtocol.class)`.

### Read the world the client knows

`protocol.world()` returns the player's `JavaWorld`: the level the login and each respawn named, and the blocks of the
chunk columns the server sent, kept up to date by the block updates that followed. Ask for it in `bind`, before the
player connects: the player keeps chunks only from the first call on, and until then its library does not even
decode them, so players that nothing asks about blocks spend nothing on them.

```java
JavaWorld world = protocol.world();
OptionalInt below = world.blockState(x, y - 1, z);
int[] column = world.read(view -> new int[] {
		view.blockState(x, y - 1, z).orElse(LevelChunkSection.AIR),
		view.blockState(x, y - 2, z).orElse(LevelChunkSection.AIR)
});
```

A block state is a global ID in the release's block state registry; `edition-java-data-block`'s `JavaBlockData` tells
what it is for the player's protocol. Each packet applies to the world whole, before its listeners see it. Every call
of `JavaWorld` sees the world at one moment, and `read(...)` holds that moment for a whole reader, such as a physics
tick that reads many blocks: no packet applies while it runs, so keep it short and never wait in it for the player's
packets. The world follows the player's current connection: a login replaces it, a respawn into a level of another
key empties it, and so do a return to the configuration phase and a closed connection. A column the release cannot
read is left out with a warning rather than disconnecting the player, so the world never claims blocks it does not
know.

`player.bindConnection(...)` tells you when a connection starts: its callback runs before each connection logs in
and returns a `Subscription` that is closed when that connection ends or a new one replaces it. Use it for state
that belongs to one connection, such as cookies:

```java
Subscription connections = player.bindConnection(() -> {
	cookies.opened();
	return cookies::ended;
});
```

Connections are the player's; the library's native sessions stay out of your extension. Only segmented code of
your own, below, works with native sessions.

An `EventDescriptor<E>` declares the event ID and payload class shared by the worker and host. Send a value with
`player.emit(eventDescriptor, payload)` and receive it through `channel.subscribe(eventDescriptor, listener)`. A
connection event, for example, carries a `PlayerConnectionEvent` with the profile the joined process granted at
login, or the reason the connection ended. Use `Void` with a `null` payload when an event carries no value.

Register host subscription cleanup with `context.on(Closed.class, closed -> ...)`; a player reports only
`Closed`, when it is destroyed for good. `player.viewRotation()` returns the shared
`ViewRotation`: yaw and pitch in degrees, including server corrections. Movement updates it when sending a new
direction, and interaction reads it for the current view; `player.viewRotation(rotation)` only records the value.

## Reach a packet the protocol does not carry yet

The Java Edition protocol carries the packets Anvil's own capabilities need. A packet it does not model yet belongs
in the protocol: add it to `edition-java-protocol-api` and its translation to the library's client segments, so every
capability can use it. Until then, an external capability can keep its own release-specific code in segments.

For example, a family whose capability teleports a player declares the port
`com.example.teleport.packet.TeleportPackets<S>` in its API artifact: a stateless interface that extends
`SessionPort<S>` (`me.whereareiam.anvil.player.api.worker`), whose `sessionType()` names the release's session class,
and whose methods take that session. Its library side, `teleport-mcprotocol`, holds the extension and one segment per
range of releases, such as `V1_18_2` and `V1_21_11`. A segment is named after the release key it starts at and serves
every later release up to the next segment, and implements only the port.

```java
public interface TeleportPackets<S> extends SessionPort<S> {
	void teleport(S session, double x, double y, double z);
}
```

The extension obtains the selected segment's implementation, the adapter, while binding a player, and asks the
player for its native sessions through that adapter. Each release has its own session class, so the extension
captures the adapter's session type `S` in a generic method; the sessions then come typed by the port and need no
cast:

```java
@Override
public @NotNull WorkerBinding bind(@NotNull PlayerBindingContext player, @NotNull OperationRegistry operations) {
	TeleportPackets<?> packets = player.adapter(TeleportPackets.class);
	return bind(player, operations, packets);
}

private <S> WorkerBinding bind(PlayerBindingContext player, OperationRegistry operations, TeleportPackets<S> packets) {
	NativeSessions<S> sessions = player.sessions(packets);
	operations.register(TeleportOperations.TELEPORT, target -> {
		packets.teleport(sessions.current(), target.x(), target.y(), target.z());
		return null;
	});
	return () -> { };
}
```

`sessions.current()` is the player's connected session and throws `IllegalStateException` while it is not
connected. `sessions.bind(session -> ...)` binds native listeners to each session before it connects and closes them
when its connection ends, and `sessions.isCurrent(session)` tells a callback still in flight from a replaced session.

Call `adapter` and `sessions` while binding, never in the extension's constructor, and never call `ServiceLoader`
yourself. When no segment serves the release, the segment does not link, or more than one adapter is declared,
`adapter` throws `ProtocolUnavailableException`; so does `sessions` when the player has no native sessions or they
are not of the port's `sessionType()`. Either way the worker reports the capability unavailable with the reason.

## Package a segment

A segment JAR contains the port implementation, its one-line `META-INF/services/<port>` descriptor,
and one resource the worker reads:

| Resource | Content |
|---|---|
| `META-INF/anvil/segment.properties` | `library` (the library ID, such as `mcprotocol`), `owner` (the side, such as `roundtrip-mcprotocol`), and `since` (the release key the segment starts at, such as `1.16.5`) |

For a release, the worker keeps the segment of each owner with the greatest `since` that does not
exceed the release key, and removes the owner's other segments from its class path. Before it uses a
segment, the worker checks that every class, field and method the segment's classes reference links on the class
files of its class path and its JDK, as the JVM would link it, without loading a class: the class or member
exists, a class is still a class or an interface, a member is still static or not, and the segment's class may
still access it. A segment that does not link makes its adapters unavailable with the first problem, such as
`missing method a.b.C m()V, referenced by c.d.Adapter`. The check is Toolkit's linkage library
(`me.whereareiam.toolkit:linkage`), which a build can run against each release a segment serves.

Anvil's own families apply internal build conventions that compile each segment against the release
named by its folder, generate the resource, and fail the build when a segment does not link against
a release it serves. Those conventions are not published, so an external build writes the
resource itself. Compile each segment against its release's MCProtocolLib module with `compileOnly`
and never bundle the library: a worker refuses a class path entry outside the release's own runtime
that mixes netty, MCProtocolLib, CloudburstMC, or adventure classes with its own. Install the segment JARs with
your wiring artifact on the Anvil runtime class path.

## Declare support and verify it

The worker installs an extension whose `libraryId()` names its library, or is empty; other extensions are absent
from `installedCapabilities()`, and so is one whose binding finds the player's protocol, adapters or native sessions
unavailable. Native extensions load in the selected worker JVM. MCProtocol starts that
worker with the Java executable of the Anvil JVM on the selected release's pinned runtime closure,
followed by the host class path with one segment per side.

Operation IDs must be unique and namespaced. The lifecycle IDs `create`, `destroy`, and `shutdown`
are reserved. Register operations only during `bind`; a capability cannot add handlers after its
player is exposed.

Test the packaged adapter on every library release you support. Cover requests, events, malformed
payloads, duplicate registration, per-player isolation, cleanup, and releases that lack a packet. Exercise
reconnects to catch duplicate listeners and stale-connection observations. For game actions, assert the result through a
real server observation. See the repository's [live and worker tests](../../../contributing/testing/live/index.md).

For another client library, bind to its own session type or expose a stable library-specific
service. See [Protocol libraries](../../protocol-libraries/index.md).

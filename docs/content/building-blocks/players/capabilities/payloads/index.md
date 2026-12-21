---
title: Payloads
description: Send a mod's packets from a NeoForge player on the payload channels it claimed, and wait for the payloads the server sends on them.
---

`Payloads` sends custom payloads, the packets mods exchange on their payload channels, from a simulated player
as a client with the mod would, and keeps the payloads the server sends on the channels the player claimed. A
test uses it to drive a mod's packet handlers on the server: the player writes the mod's packet itself and the
server handles it as one from a real client. Install the payloads unit and its Session dependency, or explicitly
select the default capability unit.

The capability is installed on every MCProtocolLib release, but only a
[NeoForge client](../../connections/index.md#present-a-neoforge-client) claims payload channels, so in practice it
sends from players on Minecraft 1.21.1. A vanilla player claims no channel, and every send is refused.

## Send a mod's packet

This fragment belongs in a live test after Alice has joined a NeoForge server whose mod registered the
serverbound game channel `example:action`. Alice was created as a NeoForge client with the server's channels,
as [Reading a server's mod channels](../../../environments/actions/network/index.md#join-a-modded-server-as-a-neoforge-client)
shows. It uses `SimulatedPlayer alice` and these imports:

```java
import me.whereareiam.anvil.capability.payloads.PayloadWatch;
import me.whereareiam.anvil.capability.payloads.Payloads;
import me.whereareiam.anvil.capability.payloads.model.ChannelPayload;
import me.whereareiam.anvil.player.api.model.Key;
import java.time.Duration;
```

Send the packet's bytes on the channel, then wait for the mod's answer on its clientbound channel:

```java
Payloads payloads = alice.capability(Payloads.class);
PayloadWatch answers = payloads.watch();
payloads.send(Key.of("example", "action"), new byte[]{1, 42});
ChannelPayload answer = answers.received(Key.of("example", "result"), Duration.ofSeconds(10));
byte[] result = answer.payload();
```

The bytes are the payload's body after the channel, exactly as the mod's codec reads them; the capability does
not interpret them. Write them as the mod's packet writes them, for example with a `DataOutputStream` for fixed-size
values, and mind that Minecraft writes most integers as VarInts. A payload holds at most 32767 bytes, as a server
accepts from a client; a larger one fails with `IllegalArgumentException`.

## What the player refuses to send

`send(channel, payload)` fails with `IllegalStateException`, naming the reason, when the player refuses to send:

- the player did not claim the channel: it claims exactly the channels it was created with, and a vanilla player
  claims none;
- the channel was claimed only for the configuration phase, or only towards the client;
- the player is not in the game: it sends from the server's login packet until its connection ends or the server
  returns it to the configuration, so connect and wait until it is connected first.

The server decides what it does with a payload the player sends: it handles a payload on a channel its mod
registered, and NeoForge disconnects a client that sends on a channel the two did not agree on.

## Wait for the server's payloads

The payloads the server sends on a channel the player claimed towards the client, in the configuration or the game
phase, are kept in order and across reconnects; the player runs no mod code, so it reads none of them. A watch sees
only the payloads received after it was created: `received(channel)` waits for the next payload on the channel, and
the following wait continues after it. Start the watch before the action that makes the server send.

`neverReceived(channel, duration)` fails as soon as the server has sent a payload on the channel since the previous
wait and returns normally once the duration has passed without one; it does not move the watch.
`expectReceived(channel)` describes the next payload without waiting, for
[`player.awaitFirst(...)`](../../../../workflows/testing/assertions/index.md#wait-for-whichever-outcome-comes-first).

## Inspect failures

`received()` returns every payload the server sent on a claimed channel, in order, without waiting. When a send is
refused, read the reason: compare the channel's ID with the channels the player was created with, and check that the
mod registered the channel for the game phase towards the server. When a wait fails, check that the player claimed
the channel the server answers on and that the mod sends on it to this player.

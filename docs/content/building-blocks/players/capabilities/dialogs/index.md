---
title: Dialogs
description: Wait for a dialog the server shows, fill its inputs and press its buttons as the client does.
---

`Dialogs` observes the dialogs the server shows a player and presses their buttons as the Minecraft
client does. Dialogs arrived in Minecraft 1.21.6, so players on 1.21.11 and newer get this capability;
players on older releases do not, and retrieving it fails with `CapabilityUnavailableException`. Install
the dialogs unit and its Session dependency, or explicitly select the default capability unit.

## Answer a dialog

This fragment belongs in a live test after Alice has connected and joined a server whose plugin shows
her a login dialog. It uses `SimulatedPlayer alice` and these imports:

```java
import me.whereareiam.anvil.capability.dialogs.Dialogs;
import me.whereareiam.anvil.capability.dialogs.model.dialog.Dialog;
import me.whereareiam.anvil.capability.dialogs.model.input.DialogInputValue;
import java.time.Duration;
import java.util.Map;
```

Wait for the dialog by its title, fill its password input and press its button:

```java
Dialogs dialogs = alice.capability(Dialogs.class);
Dialog login = dialogs.shown("Log in", Duration.ofSeconds(10));
dialogs.press("Log in", Map.of("password", DialogInputValue.text("Secret123!")));
dialogs.closed(Duration.ofSeconds(10));
```

`shown(title)` waits until the open dialog's title contains the text. `press(button, inputs)` takes the
button's label, matched exactly, and the values of the inputs to fill by their keys; inputs left out keep
their initial value. A value is a `DialogInputValue` of the kind its input holds: `text(...)` for a text
input, `toggle(...)` for a checkbox, `choice(...)` with an option's ID for a single-option input and
`number(...)` for a slider. `press(button)` presses with every input at its initial value.

## What a button does

Anvil does what the Minecraft client does for the button's action:

| Action | `DialogAction` | The client |
|---|---|---|
| `run_command` | `RunCommandAction` | Runs the command, without its leading slash, after [checking it](#commands-the-client-asks-about) |
| `dynamic/run_command` | `DynamicRunCommandAction` | Runs the template with each `$(key)` replaced by the value of that input, after checking it |
| `custom` | `CustomAction` | Sends a custom click with the action's ID and payload |
| `dynamic/custom` | `DynamicCustomAction` | Sends a custom click with the action's ID; its payload holds the action's additions and every input value under its key |
| `show_dialog` | `ShowDialogAction`, or `ShowRegistryDialogAction` for a dialog of the registry | Opens the dialog in place of this one |
| `suggest_command`, `open_url`, `copy_to_clipboard`, `change_page` | `SuggestCommandAction`, `OpenUrlAction`, `CopyToClipboardAction`, `ChangePageAction` | Sends nothing |
| an action Anvil does not know | `UnknownAction`, with the action's type | Sends nothing |

`DialogAction` is a sealed interface in `me.whereareiam.anvil.capability.dialogs.model.action`, so a switch
over a button's `action()` names every kind; a button without an action has none.

A template puts in the text of a text input, the ID of the selected option, the number of a slider,
without a fraction when it is whole, and the `on_true` or `on_false` text of a checkbox. A custom payload
holds text and options as strings, a checkbox as a byte and a slider as a float. A value the input would
not accept fails the press: a value of another kind than the input holds, text longer than its maximum
length, an option the input does not have, or a number outside the slider's range.

The payload a `custom` or `dynamic/custom` action declares stays in the player's worker, which sends it with
the click; the action's `CustomAction` or `DynamicCustomAction` carries the ID and a `handle()` that the
press names it by. Pressing
such a button fails with an `IllegalStateException` when the server replaced or cleared its dialog, or the
connection that showed it ended, before the click was sent.

After the action the dialog stays open, closes or gives way to the waiting screen, as its `after_action`
says. A dialog whose `after_action` Anvil does not know has `DialogAfterAction.OTHER`, and pressing its
buttons fails without sending anything. `waitingForResponse()` tells whether the waiting screen is shown; it
stays until the server shows another dialog, and `close()` leaves it once the client enables its back button,
five seconds after it appeared.

## Commands the client asks about

Before it runs a command from a button, the client checks it against the command tree the server sent,
as [Commands](../commands/index.md#check-a-command-as-the-client-does) describes:

| The check finds | The client |
|---|---|
| `NO_ISSUES` | Sends the command |
| `PARSE_ERRORS` or `PERMISSIONS_REQUIRED` | Asks whether to run it |
| `SIGNATURE_REQUIRED` | Asks, and never sends it; it only offers to put it into the chat input or the clipboard |

While the client asks, `confirmation()` returns the command and the reason, and `current()` is empty.
`confirm()` runs the command, or sends nothing for a signed one, and `decline()` returns to the dialog:

```java
dialogs.press("Teleport");
CommandConfirmation question = dialogs.confirmation().orElseThrow();
assertEquals(CommandCheck.PERMISSIONS_REQUIRED, question.reason());
dialogs.confirm();
```

Import `me.whereareiam.anvil.capability.dialogs.model.click.CommandConfirmation` and
`me.whereareiam.anvil.capability.commands.type.CommandCheck`.

The check needs the player's `Commands` capability, which the default capability unit includes. Dialogs
work without it, except that pressing a button that runs a command then fails and asks to install
it.

## Follow the screens

`current()` returns the dialog on screen, and `history()` every dialog the player was shown, including
dialogs a button opened, across reconnects. Like the client:

- a dialog the server shows replaces the open dialog and returns to the screen below it;
- the server's clear packet returns from the open dialog to the screen below it;
- joining a level, respawning, changing servers behind a proxy, starting configuration again or
  reconnecting closes every dialog;
- `close()` presses Escape: on a dialog it presses the exit button, if there is one, and closes the
  dialog, which fails for a dialog that cannot be closed with Escape; on a confirmation it declines.

A `Dialog` holds its `DialogType`, such as `MULTI_ACTION`, with the type's key in `typeKey()`, so a type Anvil
does not know is `OTHER` with its key kept, its title, its body texts, its inputs and its
buttons, the exit button last. A dialog list has a button for each dialog it lists, labelled with the
dialog's external title; a dialog tag lists nothing. Its text is plain text, built as
[Messages](../messages/index.md#read-received-text) builds received messages, so a default notice button
reads `gui.ok`.

A dialog shown during the configuration phase has `configuration()` set. The client runs no commands
there: a button that runs one sends nothing and leaves the dialog as it is.

The server may refer to a dialog of its dialog registry, such as one from a data pack, instead of sending
it. Anvil resolves it from the registry the server sent during configuration and keeps its
`registryId()` and `registryName()`. The server leaves the data of the built-in dialogs out of
the registry, because the client tells it that it knows vanilla's own data pack, and Anvil fills them in
as a vanilla client does: `minecraft:server_links`, `minecraft:custom_options` and
`minecraft:quick_actions`, the same on every release from Minecraft 1.21.6 to 26.3. A custom-options or
quick-actions dialog lists the dialogs of a tag, which Anvil does not resolve, so it lists none. A dialog
the server left out that Anvil does not know carries only its registry ID and name; its title, body,
inputs and buttons are empty.

## Watch the dialogs shown next

When the same dialog is shown again, such as a login form after a wrong password, start a watch before the
press, so the earlier dialog cannot satisfy the wait:

```java
DialogWatch shown = dialogs.watch();
dialogs.press("Log in", Map.of("password", DialogInputValue.text("wrong")));
Dialog again = shown.shown(dialog -> dialog.body().contains("Invalid password."), Duration.ofSeconds(10));
shown.neverShown(dialog -> dialog.title().contains("Welcome"), Duration.ofSeconds(2));
```

A watch sees only the dialogs shown after it was created, and each wait continues after the dialog the previous
one found; `neverShown` does not move it. Pressing, closing and confirming stay on `Dialogs`. Import
`me.whereareiam.anvil.capability.dialogs.DialogWatch`; `expectShown(matcher)` describes the next matching dialog
for `player.awaitFirst(...)`, and `unread()` lists the dialogs shown since the previous wait.

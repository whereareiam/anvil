package me.whereareiam.anvil.player.library.mcprotocol.worker.transport;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import me.whereareiam.anvil.api.player.model.PlayerClient;
import me.whereareiam.anvil.api.player.model.PlayerProfile;
import me.whereareiam.anvil.api.player.type.DisconnectCause;
import me.whereareiam.anvil.capability.dialogs.action.model.ChangePageAction;
import me.whereareiam.anvil.capability.dialogs.action.model.CopyToClipboardAction;
import me.whereareiam.anvil.capability.dialogs.action.model.CustomAction;
import me.whereareiam.anvil.capability.dialogs.action.model.DialogAction;
import me.whereareiam.anvil.capability.dialogs.action.model.DynamicCustomAction;
import me.whereareiam.anvil.capability.dialogs.action.model.DynamicRunCommandAction;
import me.whereareiam.anvil.capability.dialogs.action.model.OpenUrlAction;
import me.whereareiam.anvil.capability.dialogs.action.model.RunCommandAction;
import me.whereareiam.anvil.capability.dialogs.action.model.ShowDialogAction;
import me.whereareiam.anvil.capability.dialogs.action.model.ShowRegistryDialogAction;
import me.whereareiam.anvil.capability.dialogs.action.model.SuggestCommandAction;
import me.whereareiam.anvil.capability.dialogs.action.model.UnknownAction;
import me.whereareiam.anvil.capability.dialogs.click.model.DialogClick;
import me.whereareiam.anvil.capability.dialogs.click.model.DialogValue;
import me.whereareiam.anvil.capability.dialogs.input.model.DialogInputValue;
import me.whereareiam.anvil.capability.dialogs.model.Dialog;
import me.whereareiam.anvil.capability.dialogs.model.DialogButton;
import me.whereareiam.anvil.capability.dialogs.model.DialogInput;
import me.whereareiam.anvil.capability.dialogs.type.DialogAfterAction;
import me.whereareiam.anvil.capability.dialogs.type.DialogInputType;
import me.whereareiam.anvil.capability.interaction.model.BlockUse;
import me.whereareiam.anvil.capability.interaction.model.EntityUse;
import me.whereareiam.anvil.capability.interaction.model.ItemUse;
import me.whereareiam.anvil.capability.interaction.type.BlockFace;
import me.whereareiam.anvil.capability.interaction.type.EntityInteraction;
import me.whereareiam.anvil.capability.interaction.type.Hand;
import me.whereareiam.anvil.capability.inventory.model.InventoryAction;
import me.whereareiam.anvil.capability.inventory.model.InventoryItem;
import me.whereareiam.anvil.capability.inventory.model.InventorySnapshot;
import me.whereareiam.anvil.capability.inventory.model.ItemDisplay;
import me.whereareiam.anvil.capability.inventory.model.ItemType;
import me.whereareiam.anvil.capability.inventory.model.SlotSelection;
import me.whereareiam.anvil.capability.inventory.type.InventoryClick;
import me.whereareiam.anvil.capability.inventory.type.ItemNameSource;
import me.whereareiam.anvil.capability.messages.model.ChatMessage;
import me.whereareiam.anvil.capability.messages.model.MessageText;
import me.whereareiam.anvil.capability.movement.model.Position;
import me.whereareiam.anvil.capability.world.block.model.BlockIdentity;
import me.whereareiam.anvil.capability.world.block.model.BlockPosition;
import me.whereareiam.anvil.capability.world.channel.BlockLookup;
import me.whereareiam.anvil.capability.world.channel.BlockReading;
import me.whereareiam.anvil.capability.world.channel.WorldChannel;
import me.whereareiam.anvil.player.api.channel.model.OperationDescriptor;
import me.whereareiam.anvil.player.api.model.Key;
import me.whereareiam.anvil.player.api.model.PlayerConnectionEvent;
import me.whereareiam.anvil.player.api.text.click.model.ChangePageClick;
import me.whereareiam.anvil.player.api.text.click.model.CopyToClipboardClick;
import me.whereareiam.anvil.player.api.text.click.model.CustomClick;
import me.whereareiam.anvil.player.api.text.click.model.OpenFileClick;
import me.whereareiam.anvil.player.api.text.click.model.OpenUrlClick;
import me.whereareiam.anvil.player.api.text.click.model.RunCommandClick;
import me.whereareiam.anvil.player.api.text.click.model.ShowDialogClick;
import me.whereareiam.anvil.player.api.text.click.model.SuggestCommandClick;
import me.whereareiam.anvil.player.api.text.click.model.TextClick;
import me.whereareiam.anvil.player.api.text.content.model.KeybindContent;
import me.whereareiam.anvil.player.api.text.content.model.LiteralContent;
import me.whereareiam.anvil.player.api.text.content.model.NbtContent;
import me.whereareiam.anvil.player.api.text.content.model.PlayerHeadContent;
import me.whereareiam.anvil.player.api.text.content.model.ScoreContent;
import me.whereareiam.anvil.player.api.text.content.model.SelectorContent;
import me.whereareiam.anvil.player.api.text.content.model.SpriteContent;
import me.whereareiam.anvil.player.api.text.content.model.TextContent;
import me.whereareiam.anvil.player.api.text.content.model.TranslatedContent;
import me.whereareiam.anvil.player.api.text.content.nbt.model.StorageNbt;
import me.whereareiam.anvil.player.api.text.hover.model.ShowEntityHover;
import me.whereareiam.anvil.player.api.text.hover.model.ShowItemHover;
import me.whereareiam.anvil.player.api.text.hover.model.ShowTextHover;
import me.whereareiam.anvil.player.api.text.hover.model.TextHover;
import me.whereareiam.anvil.player.api.text.model.ShadowColor;
import me.whereareiam.anvil.player.api.text.model.Text;
import me.whereareiam.anvil.player.api.text.model.TextColor;
import me.whereareiam.anvil.player.api.text.model.TextStyle;
import me.whereareiam.anvil.player.api.text.type.TextDecoration;
import me.whereareiam.anvil.player.library.mcprotocol.type.WorkerControlOperation;
import me.whereareiam.anvil.player.library.mcprotocol.worker.channel.WorkerControlChannel;
import me.whereareiam.anvil.player.library.mcprotocol.worker.message.model.WorkerEvent;
import me.whereareiam.anvil.player.library.mcprotocol.worker.message.model.WorkerReady;
import me.whereareiam.anvil.player.library.mcprotocol.worker.message.model.WorkerRequest;
import me.whereareiam.anvil.player.library.mcprotocol.worker.message.model.WorkerResponse;
import me.whereareiam.anvil.player.library.mcprotocol.worker.player.model.WorkerClient;
import me.whereareiam.anvil.player.library.mcprotocol.worker.player.model.WorkerConnection;
import me.whereareiam.anvil.player.library.mcprotocol.worker.player.model.WorkerCredentials;
import me.whereareiam.anvil.player.library.mcprotocol.worker.player.model.WorkerPlayerOptions;
import me.whereareiam.anvil.player.library.mcprotocol.worker.player.model.WorkerProfile;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkerMessageCodecTest {
	private final WorkerMessageCodec codec = new WorkerMessageCodec();

	@Test
	void roundTripsEveryEnvelopeWithoutTreatingDiagnosticsAsMessages() {
		var result = JsonNodeFactory.instance.objectNode().put("message", "line\nbreak");
		var response = WorkerResponse.builder().id(1).success(true).result(result).build();
		var event = WorkerEvent.builder().event("example.changed").player("player").payload(result).build();
		var ready = WorkerReady.builder().release("1.21.11").protocol(774).segment("mcprotocol-java", "1.21.11")
				.capabilities(Set.of("example.capability"))
				.unavailableCapability("example.missing", "NoClassDefFoundError: example/Missing").build();
		assertEquals(response, codec.decodeMessage(codec.encodeMessage(response)).orElseThrow());
		assertEquals(event, codec.decodeMessage(codec.encodeMessage(event)).orElseThrow());
		assertEquals(ready, codec.decodeMessage(codec.encodeMessage(ready)).orElseThrow());
		assertTrue(codec.decodeMessage("ordinary worker diagnostic").isEmpty());
	}

	@Test
	void writesEnvelopesAndValuesUnderTheNamesOfTheirFields() {
		var ready = WorkerReady.builder().release("1.21.11").protocol(774).segment("mcprotocol-java", "1.21.11")
				.capability("example.capability").unavailableCapability("example.missing", "missing").build();
		var response = WorkerResponse.builder().id(3).success(false).error("refused").build();
		var options = WorkerPlayerOptions.builder()
				.profile(WorkerProfile.builder().name("Alice").uniqueId(new UUID(0, 1)).build())
				.minecraftVersion("1.21")
				.language("en_us")
				.client(WorkerClient.of(PlayerClient.vanilla()))
				.connection(WorkerConnection.builder().host("localhost").port(25565).build())
				.build();
		var reading = new BlockReading(new BlockPosition(1, 64, -3), 1, new BlockIdentity(Key.minecraft("air"), Map.of(), true), 767);

		assertEquals("ANVIL:{\"event\":\"ready\",\"release\":\"1.21.11\",\"protocol\":774,\"segments\":{\"mcprotocol-java\":\"1.21.11\"},"
				+ "\"capabilities\":[\"example.capability\"],\"unavailable\":{\"example.missing\":\"missing\"}}",
				codec.encodeMessage(ready));
		assertEquals("ANVIL:{\"id\":3,\"success\":false,\"error\":\"refused\"}", codec.encodeMessage(response));
		assertEquals("{\"profile\":{\"name\":\"Alice\",\"uniqueId\":\"00000000-0000-0000-0000-000000000001\"},"
				+ "\"credentials\":null,\"minecraftVersion\":\"1.21\",\"language\":\"en_us\",\"client\":{\"loader\":\"VANILLA\","
				+ "\"channels\":[]},\"connection\":{\"host\":\"localhost\","
				+ "\"port\":25565,\"virtualHost\":null,\"sourceAddress\":null}}",
				codec.controlRequest(WorkerControlChannel.CREATE_PLAYER, options).toString());
		assertEquals("{\"value\":{\"position\":{\"x\":1,\"y\":64,\"z\":-3},\"state\":1,\"identity\":{\"name\":\"minecraft:air\","
				+ "\"properties\":{},\"air\":true},\"protocol\":767}}",
				codec.envelope(reading).toString());
	}

	@Test
	void carriesCredentialsPrivatelyWithoutIncludingThemInModelDiagnostics() {
		var options = WorkerPlayerOptions.builder()
				.profile(WorkerProfile.builder().name("Alice").uniqueId(UUID.randomUUID()).build())
				.credentials(WorkerCredentials.builder().accessToken("private-token").build())
				.minecraftVersion("1.21")
				.language("ru_ru")
				.client(WorkerClient.of(PlayerClient.vanilla()))
				.connection(WorkerConnection.builder().host("localhost").port(25565)
						.virtualHost("lobby.example.test").sourceAddress("127.0.0.2").build())
				.build();
		var request = WorkerRequest.builder().id(1).operation(WorkerControlOperation.CREATE_PLAYER.wireName())
				.player("player").arguments(codec.controlRequest(WorkerControlChannel.CREATE_PLAYER, options)).build();
		var decoded = codec.decodeRequest(codec.encodeRequest(request));
		assertEquals(options, codec.openControlRequest(WorkerControlChannel.CREATE_PLAYER, decoded.arguments()));
		assertFalse(options.toString().contains("private-token"));
		assertFalse(request.toString().contains("private-token"));
	}

	@ParameterizedTest
	@ValueSource(strings = {
			"ANVIL:null", "ANVIL:[]", "ANVIL:{}", "ANVIL:{\"id\":1}",
			"ANVIL:{\"event\":\"ready\",\"protocol\":774}", "ANVIL:{\"event\":\"example.event\"}",
			"ANVIL:{\"event\":\"ready\",\"protocol\":774,\"capabilities\":[],\"unavailable\":{}}",
			"ANVIL:{\"event\":\"ready\",\"release\":\"1.21.11\",\"protocol\":774,\"capabilities\":[]}",
			"ANVIL:{\"event\":\"ready\",\"release\":\"1.21.11\",\"protocol\":774,\"capabilities\":[],\"unavailable\":{}}"
	})
	void rejectsMalformedWorkerEnvelopes(String line) {
		assertThrows(IllegalArgumentException.class, () -> codec.decodeMessage(line));
	}

	@Test
	void neverIncludesMalformedPayloadsOrParserCausesInFailures() {
		var failure = assertThrows(IllegalArgumentException.class, () -> codec.decodeRequest(
				"{\"id\":1,\"operation\":\"create\",\"arguments\":{\"accessToken\":\"private-token\"},BROKEN}"
		));
		assertEquals("Invalid worker message", failure.getMessage());
		assertNull(failure.getCause());
		assertThrows(IllegalArgumentException.class, () -> codec.decodeRequest("{}"));
	}

	@Test
	void roundTripsImmutablePlayerValuesInTheirEnvelope() {
		roundTrip(new MessageText("hello"));
		roundTrip("text");
		roundTrip(5);
		roundTrip(new ItemUse(Hand.MAIN));
		roundTrip(new BlockUse(1, 2, 3, BlockFace.UP, Hand.MAIN));
		roundTrip(new EntityUse(12, EntityInteraction.ATTACK, Hand.MAIN));
		roundTrip(new SlotSelection(1));
		roundTrip(new InventoryAction(2, InventoryClick.LEFT, 0));
		roundTrip(Position.builder().x(1).y(64).z(2).yaw(90).pitch(20).onGround(true).build());
		roundTrip(InventorySnapshot.builder()
				.containerId(2)
				.stateId(5)
				.screen(3)
				.menuType(Key.minecraft("generic_9x3"))
				.title(Text.literal("Shop"))
				.item(InventoryItem.builder().slot(0).type(new ItemType(null, 1)).amount(2).build())
				.item(InventoryItem.builder()
						.slot(11)
						.type(new ItemType(Key.minecraft("emerald"), 800))
						.amount(1)
						.display(ItemDisplay.builder()
								.name(Text.literal("Buy"))
								.nameSource(ItemNameSource.CUSTOM)
								.lore(Text.literal("Costs 64 coins"))
								.build())
						.build())
				.build());
		roundTrip(new PlayerConnectionEvent(true, null, null, new PlayerProfile("Steve_Premium", UUID.randomUUID())));
		roundTrip(new PlayerConnectionEvent(false, "kicked", DisconnectCause.SERVER, null));
		roundTrip(new ChatMessage(4, Text.builder()
				.content(new TranslatedContent("arbor.welcome", "Welcome", List.of(Text.literal("Ivan"))))
				.style(TextStyle.builder()
						.color(new TextColor(0x12ab34))
						.shadowColor(new ShadowColor(0x80000000))
						.decoration(TextDecoration.BOLD, true)
						.decoration(TextDecoration.ITALIC, false)
						.font(Key.minecraft("uniform"))
						.insertion("Arbor")
						.click(new RunCommandClick("/arbor help"))
						.hover(new ShowTextHover(Text.literal("Open the help")))
						.build())
				.child(text(
						new KeybindContent("key.jump"),
						new OpenUrlClick("https://example.test"),
						new ShowItemHover(Key.minecraft("diamond"), 2)
				))
				.child(text(new SelectorContent("@p", Text.literal(", ")), new SuggestCommandClick("/vote "),
						new ShowEntityHover(Key.minecraft("zombie"), UUID.randomUUID(), null)))
				.child(text(new ScoreContent("Alice", "kills"), new ChangePageClick(2), null))
				.child(text(new NbtContent("Items", true, null, new StorageNbt(Key.of("arbor", "state"))), new CopyToClipboardClick("x"),
						null))
				.child(text(new SpriteContent(Key.minecraft("blocks"), Key.minecraft("block/stone")), new ShowDialogClick(), null))
				.child(text(new PlayerHeadContent("Alice", UUID.randomUUID(), null, true), new CustomClick(Key.of("arbor", "vote")), null))
				.child(text(new LiteralContent("!"), new OpenFileClick("screenshot.png"), null))
				.build()));
	}

	@Test
	void roundTripsEveryKindOfDialogInputAndButton() {
		Dialog rules = Dialog.builder().title("Rules").externalTitle("Rules").afterAction(DialogAfterAction.CLOSE).build();
		Dialog.DialogBuilder login = Dialog.builder().title("Login").externalTitle("Login").afterAction(DialogAfterAction.NONE)
				.input(input("password", DialogInputType.TEXT, DialogInputValue.text("")))
				.input(input("remember", DialogInputType.BOOLEAN, DialogInputValue.toggle(true)))
				.input(input("language", DialogInputType.SINGLE_OPTION, DialogInputValue.choice("en")))
				.input(input("volume", DialogInputType.NUMBER_RANGE, DialogInputValue.number(0.5F)));
		for (DialogAction action : List.of(
				new RunCommandAction("login"), new DynamicRunCommandAction("login $(password)"), new SuggestCommandAction("register"),
				new OpenUrlAction("https://example.test"), new CopyToClipboardAction("x"), new ChangePageAction(2),
				new ShowDialogAction(rules), new ShowRegistryDialogAction(Key.of("arbor", "rules"), rules),
				new CustomAction(Key.of("arbor", "vote"), 1), new DynamicCustomAction(Key.of("arbor", "login"), 2),
				new UnknownAction(Key.of("arbor", "later"))
		))
			login.button(new DialogButton(action.getClass().getSimpleName(), action, false));

		roundTrip(login.build());
		roundTrip(DialogClick.custom(2, List.of(
				new DialogValue("password", DialogInputValue.text("secret")),
				new DialogValue("remember", DialogInputValue.toggle(false)),
				new DialogValue("language", DialogInputValue.choice("ru")),
				new DialogValue("volume", DialogInputValue.number(1))
		)));
	}

	@Test
	void carriesVoidAsAnEnvelopeHoldingNull() {
		ObjectNode envelope = codec.envelope(null);

		assertTrue(envelope.path("value").isNull());
		assertNull(codec.open(envelope, Void.class));
		assertNull(codec.open(JsonNodeFactory.instance.objectNode(), Void.class));
	}

	@Test
	void rejectsMissingNullOrMismatchedValuesWithoutRevealingThem() {
		ObjectNode missing = JsonNodeFactory.instance.objectNode();
		ObjectNode nullPrimitive = JsonNodeFactory.instance.objectNode();
		nullPrimitive.putObject("value").putNull("slot");
		ObjectNode notAnObject = JsonNodeFactory.instance.objectNode();
		notAnObject.putArray("value");

		for (JsonNode invalid : List.of(missing, codec.envelope(null), codec.envelope(Map.of()), nullPrimitive, notAnObject))
			assertThrows(IllegalArgumentException.class, () -> codec.open(invalid, SlotSelection.class), invalid.toString());

		var failure = assertThrows(
				IllegalArgumentException.class,
				() -> codec.open(codec.envelope(new MessageText("secret")), SlotSelection.class)
		);
		assertEquals("Invalid player message for " + SlotSelection.class.getName(), failure.getMessage());
		assertNull(failure.getCause());
	}

	@Test
	void handlersOpenTheDeclaredRequestBeforeInvokingTypedCode() {
		AtomicInteger invoked = new AtomicInteger();
		var operation = new OperationDescriptor<>("test.slot", SlotSelection.class, MessageText.class);
		var handler = codec.handler(operation, request -> {
			invoked.incrementAndGet();
			return new MessageText("slot:" + request.slot());
		});

		assertEquals(new MessageText("slot:3"), codec.open(handler.apply(codec.envelope(new SlotSelection(3))), MessageText.class));
		assertThrows(IllegalArgumentException.class, () -> handler.apply(codec.envelope(new MessageText("invalid"))));
		assertThrows(IllegalArgumentException.class, () -> handler.apply(codec.envelope(null)));
		assertEquals(1, invoked.get());
	}

	@Test
	void handlersPassVoidRequestsAndResponsesAndPreserveHandlerFailures() {
		var operation = new OperationDescriptor<>("test.void", Void.class, Void.class);
		var handler = codec.handler(operation, request -> {
			assertNull(request);
			return null;
		});
		assertEquals(codec.envelope(null), handler.apply(codec.envelope(null)));

		IllegalStateException failure = new IllegalStateException("handler failed");
		var failing = codec.handler(operation, request -> { throw failure; });
		assertSame(failure, assertThrows(IllegalStateException.class, () -> failing.apply(codec.envelope(null))));
	}

	@Test
	void handlersRefuseToAnswerNullForAResponseOtherThanVoid() {
		var handler = codec.handler(WorldChannel.BLOCK, position -> null);

		var failure = assertThrows(IllegalStateException.class,
				() -> handler.apply(codec.envelope(new BlockPosition(3, -64, 7))));
		assertEquals("Operation 'world.lookup' answered no " + BlockLookup.class.getName(), failure.getMessage());
	}

	@Test
	void anAbsentAnswerCrossesAsAValueThatSaysSo() {
		BlockPosition known = new BlockPosition(3, -64, 7);
		BlockReading stone = new BlockReading(known, 1, new BlockIdentity(Key.minecraft("stone"), Map.of(), false), 767);
		var handler = codec.handler(WorldChannel.BLOCK, position -> new BlockLookup(position.equals(known) ? stone : null));

		assertEquals(new BlockLookup(stone), codec.open(handler.apply(codec.envelope(known)), BlockLookup.class));
		assertEquals(new BlockLookup(null),
				codec.open(handler.apply(codec.envelope(new BlockPosition(100, 64, 100))), BlockLookup.class));
	}

	@Test
	@SuppressWarnings({"rawtypes", "unchecked"})
	void handlersRejectResponsesOutsideTheDeclaredResponseType() {
		AtomicInteger invoked = new AtomicInteger();
		Function<MessageText, String> incompatible = (Function) (Function<MessageText, Integer>) request -> {
			invoked.incrementAndGet();
			return 42;
		};
		var handler = codec.handler(new OperationDescriptor<>("test.echo", MessageText.class, String.class), incompatible);

		assertThrows(ClassCastException.class, () -> handler.apply(codec.envelope(new MessageText("hello"))));
		assertEquals(1, invoked.get());
	}

	private static Text text(TextContent content, TextClick click, @Nullable TextHover hover) {
		return Text.builder().content(content).style(TextStyle.builder().click(click).hover(hover).build()).build();
	}

	private static DialogInput input(String key, DialogInputType type, DialogInputValue initial) {
		return DialogInput.builder().key(key).type(type).label(key).initial(initial).build();
	}

	private void roundTrip(Object value) {
		assertEquals(value, codec.open(codec.envelope(value), value.getClass()));
	}
}

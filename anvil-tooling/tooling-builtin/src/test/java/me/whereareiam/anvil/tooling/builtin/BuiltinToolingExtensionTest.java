package me.whereareiam.anvil.tooling.builtin;

import me.whereareiam.anvil.api.player.SimulatedPlayer;
import me.whereareiam.anvil.capability.messages.Messages;
import me.whereareiam.anvil.capability.session.Session;
import me.whereareiam.anvil.capability.session.model.SessionState;
import me.whereareiam.anvil.tooling.api.model.action.binding.ActionAvailability;
import me.whereareiam.anvil.tooling.api.model.action.definition.ActionInput;
import me.whereareiam.anvil.tooling.api.model.action.observation.ObservationValue;
import me.whereareiam.anvil.tooling.api.type.ObservationTone;
import me.whereareiam.anvil.tooling.api.type.action.ActionInputType;
import me.whereareiam.anvil.tooling.extension.api.ToolingExtension;
import me.whereareiam.anvil.tooling.extension.api.ToolingRegistration;
import me.whereareiam.anvil.tooling.extension.api.action.ToolingAction;
import me.whereareiam.anvil.tooling.extension.api.model.ToolingArguments;
import me.whereareiam.anvil.tooling.extension.api.observation.ToolingObservation;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.ServiceLoader;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BuiltinToolingExtensionTest {
	private final List<ToolingAction<?>> actions = new ArrayList<>();
	private final List<ToolingObservation<?>> observations = new ArrayList<>();
	private final List<String> sent = new ArrayList<>();

	@Test
	void isDiscoveredThroughTheToolingExtensionService() {
		assertTrue(ServiceLoader.load(ToolingExtension.class).stream()
				.anyMatch(provider -> provider.type() == BuiltinToolingExtension.class));
	}

	@Test
	void contributesTheMessagesActionsAndTheConnectionObservation() {
		register();

		assertEquals(List.of("anvil.messages.command", "anvil.messages.chat"),
				actions.stream().map(action -> action.definition().id()).toList());
		for (ToolingAction<?> action : actions)
			assertEquals(List.of(ActionInputType.TEXT), action.definition().inputs().stream().map(ActionInput::type).toList());
		assertEquals(List.of("anvil.session.connection"),
				observations.stream().map(observation -> observation.definition().id()).toList());
	}

	@Test
	void sendsOneLineAsACommandOrAsChat() {
		register();
		SimulatedPlayer player = player(null);

		action(0).execute(player, arguments("spawn"));
		action(1).execute(player, arguments("hello"));

		assertEquals(List.of("command:spawn", "chat:hello"), sent);
	}

	@Test
	void refusesBlankTextAndMoreThanOneLine() {
		register();
		SimulatedPlayer player = player(null);

		assertThrows(IllegalArgumentException.class, () -> action(1).execute(player, arguments("  ")));
		assertThrows(IllegalArgumentException.class, () -> action(1).execute(player, arguments("one\ntwo")));
		assertThrows(IllegalArgumentException.class, () -> action(0).execute(player, arguments("one\rtwo")));
		assertEquals(List.of(), sent);
	}

	@Test
	void offersMessagesOnlyWhileThePlayerIsConnected() {
		register();

		ActionAvailability disconnected = action(0).availability(player(false));
		ActionAvailability connected = action(0).availability(player(true));
		ActionAvailability withoutSession = action(0).availability(player(null));

		assertFalse(disconnected.enabled());
		assertEquals("Player is disconnected", disconnected.reason());
		assertTrue(connected.enabled());
		assertNull(connected.reason());
		assertTrue(withoutSession.enabled());
	}

	@Test
	void observesTheConnectionThroughTheSession() {
		register();
		PlayerConnectionObservation observation = assertInstanceOf(PlayerConnectionObservation.class,
				observations.getFirst());

		ObservationValue connected = observation.observe(player(true));
		ObservationValue disconnected = observation.observe(player(false));

		assertEquals("Connected", connected.text());
		assertEquals(ObservationTone.SUCCESS, connected.tone());
		assertEquals("Disconnected", disconnected.text());
		assertEquals(ObservationTone.WARNING, disconnected.tone());
		assertFalse(observation.supports(player(null)));
		assertTrue(observation.supports(player(true)));
	}

	private void register() {
		new BuiltinToolingExtension().register(new ToolingRegistration() {
			@Override
			public void action(@NotNull ToolingAction<?> action) {
				actions.add(action);
			}

			@Override
			public void observation(@NotNull ToolingObservation<?> observation) {
				observations.add(observation);
			}
		});
	}

	private PlayerMessageAction action(int index) {
		return assertInstanceOf(PlayerMessageAction.class, actions.get(index));
	}

	private static ToolingArguments arguments(String text) {
		return new ToolingArguments(Map.of("text", text));
	}

	private SimulatedPlayer player(@Nullable Boolean connected) {
		Messages messages = proxy(Messages.class, (ignored, method, arguments) -> switch (method.getName()) {
			case "command", "chat" -> {
				sent.add(method.getName() + ":" + arguments[0]);
				yield null;
			}
			default -> throw new AssertionError(method);
		});
		Session session = proxy(Session.class, (ignored, method, arguments) -> switch (method.getName()) {
			case "state" -> SessionState.builder().connected(Boolean.TRUE.equals(connected)).build();
			default -> throw new AssertionError(method);
		});
		return proxy(SimulatedPlayer.class, (ignored, method, arguments) -> switch (method.getName()) {
			case "hasCapability" -> arguments[0] == Messages.class || arguments[0] == Session.class && connected != null;
			case "capability" -> arguments[0] == Messages.class ? messages : session;
			default -> throw new AssertionError(method);
		});
	}

	private static <T> T proxy(Class<T> type, InvocationHandler handler) {
		return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler));
	}
}

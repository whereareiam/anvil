package me.whereareiam.anvil.integration.junit;

import me.whereareiam.anvil.api.process.model.Distribution;
import me.whereareiam.anvil.api.process.model.MinecraftServer;
import me.whereareiam.anvil.api.scenario.AnvilScenarioDefinition;
import me.whereareiam.anvil.api.scenario.model.AnvilScenario;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AnvilTestTest {
	@Test
	void selectsOneScenarioDefinitionByType() throws ReflectiveOperationException {
		Method method = Fixture.class.getDeclaredMethod("scenario");
		AnvilTest annotation = method.getAnnotation(AnvilTest.class);

		assertEquals(ExampleScenario.class, annotation.value());
		assertEquals("typed", annotation.value().getDeclaredConstructor().newInstance().define().name());
	}

	private static final class Fixture {
		@AnvilTest(ExampleScenario.class)
		void scenario() { }
	}

	public static final class ExampleScenario implements AnvilScenarioDefinition {
		@Override
		public @NotNull AnvilScenario define() {
			MinecraftServer server = MinecraftServer.builder()
					.name("server")
					.platform("test")
					.distribution(Distribution.remote("1.21.11", "1"))
					.build();
			return AnvilScenario.builder()
					.name("typed")
					.entrypoint(server.name())
					.server(server)
					.build();
		}
	}
}

package me.whereareiam.anvil.agent.api;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import me.whereareiam.anvil.agent.api.model.AgentPlayerEvent;
import me.whereareiam.anvil.agent.api.model.AgentProfile;
import me.whereareiam.anvil.agent.api.model.transport.command.AgentCommandRequest;
import me.whereareiam.anvil.agent.api.model.transport.command.AgentCommandResponse;
import me.whereareiam.anvil.agent.api.model.transport.event.AgentPlayerEventsResponse;
import me.whereareiam.anvil.agent.api.type.AgentPlayerEventType;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

class AgentJsonTest {
	private static final AgentPlayerEventsResponse EVENTS = AgentPlayerEventsResponse.builder()
			.generation("generation-2")
			.proxy(true)
			.truncated(false)
			.event(AgentPlayerEvent.builder()
					.position(7)
					.at(1_700_000_000_000L)
					.type(AgentPlayerEventType.JOINED)
					.profile(AgentProfile.builder().username("Alice").uniqueId(new UUID(0, 1)).build())
					.server("lobby")
					.build())
			.build();

	private final ObjectMapper mapper = AgentJson.configure(new ObjectMapper());

	@Test
	void configuresTheMapperItWasHanded() {
		ObjectMapper mapper = new ObjectMapper();

		assertSame(mapper, AgentJson.configure(mapper));
	}

	@Test
	void writesPayloadsAsTheirFieldsNameThem() throws JsonProcessingException {
		assertEquals("{\"command\":\"say hello\"}",
				mapper.writeValueAsString(AgentCommandRequest.builder().command("say hello").build()));
		assertEquals("{\"accepted\":true}",
				mapper.writeValueAsString(AgentCommandResponse.builder().accepted(true).build()));

		JsonNode events = mapper.valueToTree(EVENTS);
		assertEquals("generation-2", events.get("generation").asText());
		assertEquals(true, events.get("proxy").asBoolean());
		JsonNode event = events.get("events").get(0);
		assertEquals("JOINED", event.get("type").asText());
		assertEquals("Alice", event.get("profile").get("username").asText());
		assertEquals("00000000-0000-0000-0000-000000000001", event.get("profile").get("uniqueId").asText());
		assertEquals("lobby", event.get("server").asText());
	}

	@Test
	void readsPayloadsBackThroughTheirBuilders() throws JsonProcessingException {
		assertEquals(EVENTS, mapper.readValue(mapper.writeValueAsString(EVENTS), AgentPlayerEventsResponse.class));
		assertEquals(AgentCommandRequest.builder().command("stop").build(),
				mapper.readValue("{\"command\":\"stop\"}", AgentCommandRequest.class));
	}

	@Test
	void writesFieldsAndNoneOfAPayloadsGetters() throws JsonProcessingException {
		assertEquals("{\"name\":\"lobby\"}", mapper.writeValueAsString(new Named("lobby")));
	}

	@Test
	void seesTheFieldsAPlainMapperMissesBehindFluentAccessors() throws JsonProcessingException {
		AgentCommandRequest request = AgentCommandRequest.builder().command("stop").build();

		assertEquals("{}", new ObjectMapper().writeValueAsString(request));
		assertEquals("{\"command\":\"stop\"}", mapper.writeValueAsString(request));
	}

	private static final class Named {
		private final String name;

		private Named(String name) {
			this.name = name;
		}

		public String getDisplayName() {
			return "Process " + name;
		}

		public boolean isLobby() {
			return name.equals("lobby");
		}
	}
}

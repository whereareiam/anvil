package me.whereareiam.anvil.tooling.api.model;

import com.fasterxml.jackson.databind.json.JsonMapper;
import me.whereareiam.anvil.tooling.api.ToolingJson;
import me.whereareiam.anvil.tooling.api.type.SessionState;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SessionSnapshotTest {
	private static final PlayerDescriptor ALICE = PlayerDescriptor.builder().name("alice").displayName("Alice").build();
	private static final PlayerDescriptor BOB = PlayerDescriptor.builder().name("bob").displayName("Bob").build();

	@Test
	void keepsTheListsItIsNotGivenEmpty() {
		SessionSnapshot snapshot = SessionSnapshot.builder().state(SessionState.IDLE).build();

		assertTrue(snapshot.processes().isEmpty());
		assertTrue(snapshot.players().isEmpty());
		assertTrue(snapshot.actions().isEmpty());
		assertTrue(snapshot.observations().isEmpty());
	}

	@Test
	void replacesAListACopyIsGiven() {
		SessionSnapshot snapshot = SessionSnapshot.builder().state(SessionState.RUNNING).players(List.of(ALICE)).build();

		assertEquals(List.of(BOB), snapshot.toBuilder().players(List.of(BOB)).build().players());
		assertEquals(List.of(), snapshot.toBuilder().players(List.of()).build().players());
		assertEquals(List.of(ALICE), snapshot.players());
	}

	@Test
	void readsJsonWithoutTheListsAsEmpty() throws Exception {
		JsonMapper mapper = ToolingJson.builder().build();

		SessionSnapshot read = mapper.readValue("{\"state\":\"RUNNING\",\"setupComplete\":true}", SessionSnapshot.class);

		assertEquals(SessionSnapshot.builder().state(SessionState.RUNNING).setupComplete(true).build(), read);
		assertTrue(read.processes().isEmpty());
		assertTrue(read.observations().isEmpty());
	}
}

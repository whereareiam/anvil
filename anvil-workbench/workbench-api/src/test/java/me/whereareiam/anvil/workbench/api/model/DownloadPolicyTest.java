package me.whereareiam.anvil.workbench.api.model;

import me.whereareiam.anvil.api.engine.config.EngineOptions;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DownloadPolicyTest {
	@Test
	void downloadsWhatIsMissingUnlessTheEngineSaysOtherwise() {
		DownloadPolicy policy = DownloadPolicy.of(EngineOptions.builder().build());

		assertFalse(policy.offline());
		assertFalse(policy.refresh());
		assertTrue(policy.java());
		assertEquals(policy, DownloadPolicy.builder().build());
	}

	@Test
	void takesEachSettingFromTheEnginesOptions() {
		assertEquals(DownloadPolicy.builder().offline(true).build(), DownloadPolicy.of(EngineOptions.builder().offline(true).build()));
		assertEquals(DownloadPolicy.builder().refresh(true).build(), DownloadPolicy.of(EngineOptions.builder().refresh(true).build()));
		assertEquals(DownloadPolicy.builder().java(false).build(), DownloadPolicy.of(EngineOptions.builder().downloadJava(false).build()));
	}

	@Test
	void refusesToStayOfflineAndRefreshAtOnce() {
		EngineOptions both = EngineOptions.builder().offline(true).refresh(true).build();

		assertThrows(IllegalArgumentException.class, () -> DownloadPolicy.of(both));
		DownloadPolicy refreshing = DownloadPolicy.builder().refresh(true).build();
		assertThrows(IllegalArgumentException.class, () -> refreshing.toBuilder().offline(true).build());
	}
}

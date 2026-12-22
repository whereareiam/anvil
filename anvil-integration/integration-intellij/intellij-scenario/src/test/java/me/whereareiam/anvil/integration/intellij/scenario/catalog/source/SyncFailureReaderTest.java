package me.whereareiam.anvil.integration.intellij.scenario.catalog.source;

import me.whereareiam.anvil.integration.intellij.exception.ProjectSyncException;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CompletionException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SyncFailureReaderTest {
	@Test
	void preservesIntegrationSummaryInsteadOfUnwrappingToAnEmptyRootCause() {
		var cause = new IllegalStateException("");
		var detailed =
				new ProjectSyncException(
						"Project model import failed", "The source set is missing.", cause);
		var restored = SyncFailureReader.read(new CompletionException(detailed));

		assertSame(detailed, restored);
		assertSame(cause, restored.getCause());
		assertEquals("Project model import failed", restored.getMessage());
	}

	@Test
	void replacesBareExceptionTypeWithActionableSummaryAndPreservesItsDetails() {
		var detailed =
				SyncFailureReader.read(
						new CompletionException(
								new IllegalStateException(
										"com.intellij.openapi.externalSystem.SomePartialResolutionException: ")));

		assertFalse(detailed.getMessage().contains("com.intellij"));
		assertTrue(detailed.getMessage().contains("View sync details"));
		assertTrue(detailed.getDetails().contains("SomePartialResolutionException"));
	}

	@Test
	void replacesBareExceptionTypeAnIntegrationReportedAndKeepsItsDetailsAndCause() {
		var cause = new IllegalStateException("resolution");
		var described = new ProjectSyncException("com.intellij.SomePartialResolutionException: ", "Native details", cause);
		var read = SyncFailureReader.read(described);

		assertTrue(read.getMessage().contains("View sync details"));
		assertEquals("Native details", read.getDetails());
		assertSame(cause, read.getCause());
	}
}

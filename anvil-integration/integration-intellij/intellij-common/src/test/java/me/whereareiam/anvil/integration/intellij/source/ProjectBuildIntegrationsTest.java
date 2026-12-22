package me.whereareiam.anvil.integration.intellij.source;

import com.intellij.ide.trustedProjects.TrustedProjects;
import com.intellij.openapi.Disposable;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.Disposer;
import com.intellij.testFramework.ExtensionTestUtil;
import com.intellij.testFramework.ServiceContainerUtil;
import com.intellij.testFramework.fixtures.BasePlatformTestCase;
import com.intellij.util.ui.UIUtil;
import me.whereareiam.anvil.integration.intellij.source.model.ScenarioPreparation;
import me.whereareiam.anvil.integration.intellij.source.model.ScenarioSource;
import me.whereareiam.anvil.integration.intellij.source.model.SourceListing;
import me.whereareiam.anvil.integration.intellij.source.type.ProjectChange;
import me.whereareiam.anvil.integration.intellij.source.type.SourceListingStatus;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

public class ProjectBuildIntegrationsTest extends BasePlatformTestCase {
	@Override
	protected void setUp() throws Exception {
		super.setUp();
		ServiceContainerUtil.registerOrReplaceServiceInstance(
				getProject(), BuildIntegrations.class, new ProjectBuildIntegrations(getProject()), getTestRootDisposable());
	}

	public void testSafeModeBlocksNativeSyncAndDirectPreparation() {
		ScenarioSource source = source("one", "Plugin");
		ExtensionTestUtil.maskExtensions(
				ProjectBuildIntegrations.BUILD_INTEGRATIONS,
				List.of(provider(List.of(source))),
				getTestRootDisposable());
		var service = getProject().getService(BuildIntegrations.class);
		TrustedProjects.setProjectTrusted(getProject(), false);
		try {
			assertEquals(source, service.resolve("one"));
			assertTrue(service.sync().isCompletedExceptionally());
			assertThrows(IOException.class, () -> service.prepare(source));
		} finally {
			TrustedProjects.setProjectTrusted(getProject(), true);
		}
	}

	public void testBlankSelectionUsesSoleProjectAndSavedMissingSelectionNeverFallsBack() {
		ScenarioSource source = source("one", "Plugin");
		ExtensionTestUtil.maskExtensions(
				ProjectBuildIntegrations.BUILD_INTEGRATIONS,
				List.of(provider(List.of(source))),
				getTestRootDisposable());
		var service = getProject().getService(BuildIntegrations.class);
		assertEquals(source, service.resolve(""));
		assertEquals(source, service.resolve("one"));
		assertThrows(IllegalStateException.class, () -> service.resolve("previous-checkout"));
	}

	public void testMultipleProjectsRequireExplicitSelectionAndPreparationUsesSelectedProvider()
			throws Exception {
		ScenarioSource first = source("one", "First");
		ScenarioSource second = source("two", "Second");
		ExtensionTestUtil.maskExtensions(
				ProjectBuildIntegrations.BUILD_INTEGRATIONS,
				List.of(provider(List.of(first, second))),
				getTestRootDisposable());
		var service = getProject().getService(BuildIntegrations.class);
		assertEquals(SourceListingStatus.READY, service.discover().getStatus());
		assertThrows(IllegalStateException.class, () -> service.resolve(""));
		assertEquals(second, service.resolve("two"));
		assertEquals(List.of("prepare", "two"), service.prepare(second).getCommand());
	}

	public void testNoInstalledProviderGivesUnsupportedStateWithoutLoadingOptionalGradleClasses() {
		ExtensionTestUtil.maskExtensions(
				ProjectBuildIntegrations.BUILD_INTEGRATIONS, List.of(), getTestRootDisposable());
		var service = getProject().getService(BuildIntegrations.class);
		assertEquals(SourceListingStatus.UNSUPPORTED, service.discover().getStatus());
		assertTrue(service.discover().getSources().isEmpty());
	}

	public void testPartialDiscoveryKeepsValidProjectsAndActionableFailedSyncMessage() {
		ScenarioSource available = source("available", "Available");
		String message = "Project sync failed. Select Sync project to try again.";
		ExtensionTestUtil.maskExtensions(
				ProjectBuildIntegrations.BUILD_INTEGRATIONS,
				List.of(provider(List.of(available), SourceListingStatus.NOT_IMPORTED, message)),
				getTestRootDisposable());
		var service = getProject().getService(BuildIntegrations.class);

		assertEquals(SourceListingStatus.READY, service.discover().getStatus());
		assertEquals(message, service.discover().getMessage());
		assertEquals(available, service.resolve("available"));
	}

	public void testFileBelongsToTheInnermostSourceThatContainsIt() {
		ScenarioSource root = ScenarioSource.builder().id("root").displayName("Root").integrationId("test")
				.directory(Path.of("/project")).build();
		ScenarioSource nested = ScenarioSource.builder().id("nested").displayName("Nested").integrationId("test")
				.directory(Path.of("/project/plugins/nested")).build();
		ExtensionTestUtil.maskExtensions(
				ProjectBuildIntegrations.BUILD_INTEGRATIONS, List.of(provider(List.of(root, nested))), getTestRootDisposable());
		var service = getProject().getService(BuildIntegrations.class);

		assertEquals(nested, service.findSource(Path.of("/project/plugins/nested/src/anvil/java/Example.java")));
		assertEquals(root, service.findSource(Path.of("/project/src/anvil/java/Example.java")));
		assertNull(service.findSource(Path.of("/elsewhere/Example.java")));
	}

	public void testSyncIsCoalescedAndMakesNewModelsDiscoverable() {
		var provider = new SyncProvider("test");
		ExtensionTestUtil.maskExtensions(
				ProjectBuildIntegrations.BUILD_INTEGRATIONS, List.of(provider), getTestRootDisposable());
		var service = getProject().getService(BuildIntegrations.class);
		assertTrue(service.canSync());
		assertTrue(service.discover().getSources().isEmpty());
		var first = service.sync();
		assertSame(first, service.sync());
		assertEquals(1, provider.requests.get());
		assertFalse(first.isDone());
		provider.pending.complete(null);

		assertTrue(first.isDone());
		assertEquals("test:module", service.resolve("").getId());
	}

	public void testAllLinkedProvidersFinishBeforeOverallCompletionAndFailureIsPreserved() {
		var first = new SyncProvider("first");
		var second = new SyncProvider("second");
		ExtensionTestUtil.maskExtensions(
				ProjectBuildIntegrations.BUILD_INTEGRATIONS, List.of(first, second), getTestRootDisposable());
		var future = getProject().getService(BuildIntegrations.class).sync();
		first.pending.complete(null);
		assertFalse(future.isDone());
		second.pending.completeExceptionally(new IllegalStateException("Sync failed"));
		assertTrue(future.isCompletedExceptionally());
	}

	public void testSubscriptionsStopAtOwnerDisposal() {
		var provider = new SyncProvider("test");
		ExtensionTestUtil.maskExtensions(
				ProjectBuildIntegrations.BUILD_INTEGRATIONS, List.of(provider), getTestRootDisposable());
		var owner = Disposer.newDisposable();
		Disposer.register(getTestRootDisposable(), owner);
		AtomicInteger updates = new AtomicInteger();
		getProject()
				.getService(BuildIntegrations.class)
				.subscribe(
						change -> {
							assertTrue(ApplicationManager.getApplication().isDispatchThread());
							updates.incrementAndGet();
						},
						owner);
		var listener = provider.listener;
		listener.accept(ProjectChange.IMPORTED);
		UIUtil.dispatchAllInvocationEvents();
		assertEquals(1, updates.get());
		Disposer.dispose(owner);
		listener.accept(ProjectChange.IMPORTED);
		UIUtil.dispatchAllInvocationEvents();
		assertEquals(1, updates.get());
	}

	private static ScenarioSource source(String id, String name) {
		return ScenarioSource.builder()
				.id(id)
				.displayName(name)
				.integrationId("test")
				.directory(Path.of("/project", id))
				.build();
	}

	private static BuildIntegration provider(List<ScenarioSource> projects) {
		return provider(projects, SourceListingStatus.READY, "Ready");
	}

	private static BuildIntegration provider(
			List<ScenarioSource> projects, SourceListingStatus status, String message) {
		return new BuildIntegration() {
			@Override
			public @NotNull String getId() {
				return "test";
			}

			@Override
			public @NotNull SourceListing discover(@NotNull Project project) {
				return SourceListing.builder()
						.sources(projects)
						.status(status)
						.message(message)
						.build();
			}

			@Override
			public boolean canSync(@NotNull Project project) {
				return false;
			}

			@Override
			public @NotNull CompletableFuture<Void> sync(@NotNull Project project) {
				return CompletableFuture.failedFuture(
						new UnsupportedOperationException("This fixture does not sync projects."));
			}

			@Override
			public void subscribe(
					@NotNull Project project,
					@NotNull Consumer<ProjectChange> listener,
					@NotNull Disposable owner) {}

			@Override
			public @NotNull ScenarioPreparation prepare(
					@NotNull Project project, @NotNull ScenarioSource selected) {
				return ScenarioPreparation.builder()
						.command(List.of("prepare", selected.getId()))
						.workingDirectory(selected.getDirectory())
						.manifestPath(selected.getDirectory().resolve("tooling.json"))
						.build();
			}
		};
	}

	private static final class SyncProvider implements BuildIntegration {
		private final String id;
		private final CompletableFuture<Void> pending = new CompletableFuture<>();
		private final AtomicInteger requests = new AtomicInteger();
		private Consumer<ProjectChange> listener;

		private SyncProvider(String id) {
			this.id = id;
		}

		@Override
		public @NotNull String getId() {
			return id;
		}

		@Override
		public @NotNull SourceListing discover(@NotNull Project project) {
			List<ScenarioSource> projects =
					pending.isDone() && !pending.isCompletedExceptionally()
							? List.of(
									ScenarioSource.builder()
											.id(id + ":module")
											.displayName("Module")
											.integrationId(id)
											.directory(Path.of("/project"))
											.build())
							: List.of();
			return SourceListing.builder()
					.sources(projects)
					.status(
							projects.isEmpty()
									? SourceListingStatus.NOT_IMPORTED
									: SourceListingStatus.READY)
					.message(projects.isEmpty() ? "Sync this project" : "Ready")
					.build();
		}

		@Override
		public boolean canSync(@NotNull Project project) {
			return true;
		}

		@Override
		public @NotNull CompletableFuture<Void> sync(@NotNull Project project) {
			requests.incrementAndGet();
			return pending;
		}

		@Override
		public void subscribe(
				@NotNull Project project,
				@NotNull Consumer<ProjectChange> listener,
				@NotNull Disposable owner) {
			this.listener = listener;
		}

		@Override
		public @NotNull ScenarioPreparation prepare(
				@NotNull Project project, @NotNull ScenarioSource selected) {
			throw new AssertionError("Sync must not prepare an environment");
		}
	}
}

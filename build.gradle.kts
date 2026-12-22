import org.gradle.api.publish.PublishingExtension
import org.gradle.api.publish.maven.tasks.PublishToMavenRepository
import me.whereareiam.toolkit.shipshape.rule.language.LanguageRules
import me.whereareiam.toolkit.shipshape.rule.packages.PackageRules
import me.whereareiam.toolkit.versioning.extension.ToolkitVersioningExtension

plugins {
    base
    alias(libs.plugins.toolkit.shipshape)
    alias(libs.plugins.toolkit.versioning)
    alias(libs.plugins.toolkit.architecture)
    alias(libs.plugins.toolkit.publish.maven) apply false
}

val projectVersion = extensions.getByType<ToolkitVersioningExtension>().apply {
    defaultVersion.set(providers.gradleProperty("anvilVersion"))
}.resolvedVersion().get()

allprojects {
	group = "me.whereareiam.anvil"
	version = projectVersion
}

// Anvil is held to the general rules of the standard. The categories below still have breaches, so their tasks warn
// with what is wrong instead of failing the build; once a category has none, its defer fails until it is removed.
shipshape {
	defer(PackageRules.CATEGORY, "The MCProtocolLib library has packages of over seven files, capabilities packages of one")

	// Boundaries that answer whatever is thrown: each family's cleanup owner, listener dispatch, wire request handlers
	// and threads that must report their own end.
	exempt(LanguageRules.CATCHES_EVERYTHING, "me.whereareiam.anvil.agent.bukkit.AnvilBukkitAgent",
		"Scheduler bridge: the future must complete with whatever the main-thread task threw, or the caller waits out its timeout and loses the cause")
	exempt(LanguageRules.CATCHES_EVERYTHING, "me.whereareiam.anvil.agent.server.transport.CleanupFailures",
		"The agent server's cleanup owner: the extension loader is closed whatever starting the server threw, or extension class loaders leak in the game server")
	exempt(LanguageRules.CATCHES_EVERYTHING, "me.whereareiam.anvil.agent.server.transport.PlatformAgentServer",
		"Request handler on the agent wire: every request is answered with its failure, or the host waits for its timeout and the connection breaks")
	exempt(LanguageRules.CATCHES_EVERYTHING, "me.whereareiam.anvil.capability.CapabilityRuntime",
		"A provider's create is foreign extension code; any failure becomes a CapabilityException naming the provider and owner, or the composition failure cannot say which provider broke")
	exempt(LanguageRules.CATCHES_EVERYTHING, "me.whereareiam.anvil.capability.CleanupFailures",
		"The capability family's cleanup owner: every step and every undo runs whatever an earlier one threw, or later resources leak and failures are lost")
	exempt(LanguageRules.CATCHES_EVERYTHING, "me.whereareiam.anvil.capability.movement.java.physics.PhysicsSimulation",
		"A physics tick that throws turns physics off and the player stands; without it one physics bug ends the player's client tick loop")
	exempt(LanguageRules.CATCHES_EVERYTHING, "me.whereareiam.anvil.capability.movement.java.physics.TickLoop",
		"The client tick loop thread reports whatever a tick threw and ends cleanly, or the loop dies silently and waiters never wake")
	exempt(LanguageRules.CATCHES_EVERYTHING, "me.whereareiam.anvil.capability.packets.java.CleanupFailures",
		"The packets worker's cleanup owner: an undo runs whatever the work threw, or a refused tap's wants stay open")
	exempt(LanguageRules.CATCHES_EVERYTHING, "me.whereareiam.anvil.capability.packets.tap.CleanupFailures",
		"The packets host's cleanup owner: an undo runs whatever the work threw, or a refused tap stays registered")
	exempt(LanguageRules.CATCHES_EVERYTHING, "me.whereareiam.anvil.capability.ticks.CleanupFailures",
		"The ticks family's cleanup owner: every open pace is given back whatever an earlier one threw, or the server keeps a scenario's pace")
	exempt(LanguageRules.CATCHES_EVERYTHING, "me.whereareiam.anvil.capability.world.block.CleanupFailures",
		"The world family's cleanup owner: an undo runs whatever the work threw, or a refused watch stays registered")
	exempt(LanguageRules.CATCHES_EVERYTHING, "me.whereareiam.anvil.capability.worlds.CleanupFailures",
		"The worlds family's cleanup owner: every created world is deleted whatever an earlier deletion threw, or worlds leak into later scenarios")
	exempt(LanguageRules.CATCHES_EVERYTHING, "me.whereareiam.anvil.edition.java.protocol.worker.FrameListeners",
		"Listener dispatch: one failing frame listener must not keep the frame from the others or break the connection's delivery")
	exempt(LanguageRules.CATCHES_EVERYTHING, "me.whereareiam.anvil.edition.java.protocol.worker.PacketListeners",
		"Listener dispatch: one failing packet listener must not keep the packet from the others or break the connection's delivery")
	exempt(LanguageRules.CATCHES_EVERYTHING, "me.whereareiam.anvil.engine.CleanupFailures",
		"The engine's cleanup owner: every release step runs and failed work is undone whatever it threw, or a later step's failure skips the earlier ones")
	exempt(LanguageRules.CATCHES_EVERYTHING, "me.whereareiam.anvil.engine.scenario.ScenarioSession",
		"Runs the scenario's ScenarioHook, whose contract throws any Exception; without it the hook's failure cannot become the scenario's ScenarioStartupException")
	exempt(LanguageRules.CATCHES_EVERYTHING, "me.whereareiam.anvil.environment.cache.filesystem.CleanupFailures",
		"The file cache's cleanup owner: staged writes, locks and channels are released whatever failed, or the entry's thread and file lock leak")
	exempt(LanguageRules.CATCHES_EVERYTHING, "me.whereareiam.anvil.environment.execution.docker.CleanupFailures",
		"The Docker execution's cleanup owner: every close step runs and a rolled-back failure keeps its undo's failure, or a failed session leaks its network, containers and client")
	exempt(LanguageRules.CATCHES_EVERYTHING, "me.whereareiam.anvil.environment.execution.docker.DockerCalls",
		"docker-java's transport wraps IOExceptions in bare RuntimeException and rethrows callback failures as RuntimeException; a narrower catch loses an unreachable daemon as a ProvisioningException and as Docker's unavailable reason")
	exempt(LanguageRules.CATCHES_EVERYTHING, "me.whereareiam.anvil.environment.execution.managed.FirstFailure",
		"Managed execution's cleanup owner: every finalization step runs and the first failure, Error included, reaches the caller with later ones suppressed")
	exempt(LanguageRules.CATCHES_EVERYTHING, "me.whereareiam.anvil.environment.execution.managed.slot.ProcessGenerations",
		"PreparedLaunch.started runs the launcher's attachments under an unchecked contract; the generations turn any failure into a ProcessException with the process's name and last output")
	exempt(LanguageRules.CATCHES_EVERYTHING, "me.whereareiam.anvil.environment.provisioning.workspace.preparation.CleanupFailures",
		"The workspace session's cleanup owner: a workspace whose preparation failed is finished, or its lock and fresh directory leak")
	exempt(LanguageRules.CATCHES_EVERYTHING, "me.whereareiam.anvil.integration.intellij.account.signin.AccountSignIn",
		"The sign-in's end: its future completes with whatever the preparation, the processes or the output's reader threw, or the dialog waits forever")
	exempt(LanguageRules.CATCHES_EVERYTHING, "me.whereareiam.anvil.integration.intellij.account.storage.StagedAccountDirectory",
		"Undoes a half-made staging whatever stopped it, or copied credentials stay behind in the temporary directory")
	exempt(LanguageRules.CATCHES_EVERYTHING, "me.whereareiam.anvil.integration.intellij.account.view.BackgroundWork",
		"The accounts window's background thread: whatever a step threw is shown and ends the work, or the window stays busy")
	exempt(LanguageRules.CATCHES_EVERYTHING, "me.whereareiam.anvil.integration.intellij.gradle.sync.SyncOperation",
		"The IDE's importer is foreign code; whatever it threw ends the sync's future, or its listeners stay registered and discovery waits forever")
	exempt(LanguageRules.CATCHES_EVERYTHING, "me.whereareiam.anvil.integration.intellij.scenario.tooling.LaunchListeners",
		"Listener dispatch: one failing listener must not keep the launch's events from the others, and its failure ends the launch")
	exempt(LanguageRules.CATCHES_EVERYTHING, "me.whereareiam.anvil.integration.intellij.scenario.tooling.ToolingHost",
		"Listener dispatch: a launch starts whatever a listener threw, or every later launch waits for one that never ends")
	exempt(LanguageRules.CATCHES_EVERYTHING, "me.whereareiam.anvil.integration.intellij.scenario.tooling.ToolingLaunch",
		"The launch's thread: whatever a step or its cleanup threw becomes the launch's failure, or its outcome never completes and the next launch waits forever")
	exempt(LanguageRules.CATCHES_EVERYTHING, "me.whereareiam.anvil.integration.intellij.scenario.tooling.process.CleanupFailures",
		"The tooling processes' cleanup owner: every step runs whatever an earlier one threw, or runner and build processes stay alive")
	exempt(LanguageRules.CATCHES_EVERYTHING, "me.whereareiam.anvil.integration.intellij.scenario.tooling.protocol.ToolingClient",
		"Reads the runner's messages: whatever a line or its receiver threw closes the connection, or open requests never complete")
	exempt(LanguageRules.CATCHES_EVERYTHING, "me.whereareiam.anvil.integration.intellij.scenario.tooling.protocol.ToolingRequests",
		"Request owner on the tooling wire: every exchange completes with whatever writing or decoding threw, or the caller waits forever")
	exempt(LanguageRules.CATCHES_EVERYTHING, "me.whereareiam.anvil.integration.intellij.source.ProjectBuildIntegrations",
		"A build integration's sync is foreign extension code; its failure joins the others' results, or one integration keeps the rest from syncing")
	exempt(LanguageRules.CATCHES_EVERYTHING, "me.whereareiam.anvil.integration.junit.CleanupFailures",
		"The JUnit invocation's cleanup owner: the scenario is finished and the factory's objects closed whatever failed, or a failed test leaks processes")
	exempt(LanguageRules.CATCHES_EVERYTHING, "me.whereareiam.anvil.integration.junit.ScenarioSelection",
		"Instantiates the named factory or definition through JUnit's ReflectionSupport, which rethrows a constructor's checked exceptions unchecked; without it the failure is not reported as the ExtensionConfigurationException naming the class")
	exempt(LanguageRules.CATCHES_EVERYTHING, "me.whereareiam.anvil.player.CleanupFailures",
		"The player family's cleanup owner: players are destroyed, accounts returned and libraries closed whatever an earlier step threw, or accounts stay reserved and workers keep running")
	exempt(LanguageRules.CATCHES_EVERYTHING, "me.whereareiam.anvil.player.api.channel.CleanupFailures",
		"The owner behind Subscription.all: every subscription closes whatever an earlier one threw, or listeners leak")
	exempt(LanguageRules.CATCHES_EVERYTHING, "me.whereareiam.anvil.player.library.mcprotocol.CleanupFailures",
		"The MCProtocolLib library's cleanup owner: workers, players and startup are undone whatever an earlier step threw, or worker JVMs and players leak")
	exempt(LanguageRules.CATCHES_EVERYTHING, "me.whereareiam.anvil.player.library.mcprotocol.authentication.MicrosoftAuthentication",
		"MinecraftAuth's decoding of a stored account throws bare RuntimeException among others, whose messages can quote refresh tokens; the catch replaces them with a message free of the document")
	exempt(LanguageRules.CATCHES_EVERYTHING, "me.whereareiam.anvil.player.library.mcprotocol.worker.child.McProtocolWorker",
		"Request handler on the worker wire: every request is answered with its failure, or the host waits for its timeout and loses the cause")
	exempt(LanguageRules.CATCHES_EVERYTHING, "me.whereareiam.anvil.player.library.mcprotocol.worker.host.ProtocolWorkerProcess",
		"The worker's output reader thread turns whatever reading a line throws into the worker's failure, or the thread dies silently and pending requests wait for their timeout")
	exempt(LanguageRules.CATCHES_EVERYTHING, "me.whereareiam.anvil.player.library.mcprotocol.worker.host.event.PlayerEventDispatcher",
		"Listener dispatch: one failing capability event listener is closed and recorded without keeping the event from the others")
	exempt(LanguageRules.CATCHES_EVERYTHING, "me.whereareiam.anvil.player.worker.CleanupFailures",
		"The worker kit's cleanup owner: bindings, listeners and connection state are undone whatever an extension threw, or a failed binding leaves listeners on the player")
	exempt(LanguageRules.CATCHES_EVERYTHING, "me.whereareiam.anvil.runner.command.InteractiveSession",
		"Terminal command loop: a failed action is shown as a failed result, or one action ends the interactive session")
	exempt(LanguageRules.CATCHES_EVERYTHING, "me.whereareiam.anvil.runner.extension.ActionBinding",
		"Isolates third-party tooling actions: a failing support or availability check becomes an unavailable action, or one contribution breaks every snapshot")
	exempt(LanguageRules.CATCHES_EVERYTHING, "me.whereareiam.anvil.runner.extension.ObservationBinding",
		"Isolates third-party tooling observations: a failing support or observation check becomes an error value, or one contribution breaks every snapshot")
	exempt(LanguageRules.CATCHES_EVERYTHING, "me.whereareiam.anvil.runner.protocol.ToolingCommandQueue",
		"Wire request handler: every request gets an answer with its failure, or the client waits forever")
	exempt(LanguageRules.CATCHES_EVERYTHING, "me.whereareiam.anvil.runner.protocol.ToolingProtocol",
		"Wire request reader: a malformed request is reported as a protocol error, or one bad line ends the connection")
	exempt(LanguageRules.CATCHES_EVERYTHING, "me.whereareiam.anvil.runner.protocol.ToolingSessionEvents",
		"Snapshot poller: a failed poll is reported and the next one publishes a fresh snapshot, or the client loses the connection")
	exempt(LanguageRules.CATCHES_EVERYTHING, "me.whereareiam.anvil.runner.session.CleanupFailures",
		"The runner session's cleanup owner: a scenario is abandoned and why recorded whatever failed, or the session reports a dead environment as running")
	exempt(LanguageRules.CATCHES_EVERYTHING, "me.whereareiam.anvil.workbench.local.CleanupFailures",
		"The local workbench's cleanup owner: artifact acquisition is closed when a later service fails to assemble, or its executor leaks")
	exempt(LanguageRules.CATCHES_EVERYTHING, "me.whereareiam.anvil.workbench.remote.CleanupFailures",
		"The remote workbench's cleanup owner: connections, streams and mirrored ports are closed when work fails in any way, or they outlive the failure")
	exempt(LanguageRules.CATCHES_EVERYTHING, "me.whereareiam.anvil.workbench.remote.execution.RemoteProcessExecution",
		"Bridges the workbench's exit polling into a CompletableFuture: whatever ends the poll completes the future, or waiters on the process's exit hang")
	exempt(LanguageRules.CATCHES_EVERYTHING, "me.whereareiam.anvil.workbench.server.CleanupFailures",
		"The workbench server's cleanup owner: every object a disconnected engine held is released, and the server's resources when startup fails, whatever failed")
	exempt(LanguageRules.CATCHES_EVERYTHING, "me.whereareiam.anvil.workbench.server.WorkbenchServer",
		"Per-connection router on its own virtual thread: a connection is closed whatever failed in its header or service, or the socket leaks and the failure goes unreported")
	exempt(LanguageRules.CATCHES_EVERYTHING, "me.whereareiam.anvil.workbench.server.engine.EngineSession",
		"Request handler: every engine request is answered on the wire with its result or its WireFailure, or the engine waits forever")
}

// Test projects are named after what they test, such as tests:server, so they get a group of their own.
project(":anvil-testkit").allprojects {
	group = "me.whereareiam.anvil.testkit"
}

// Gradle conflates projects with equal group:name in dependency resolution and composite substitution.
gradle.projectsEvaluated {
	val clashes = allprojects.groupBy { "${it.group}:${it.name}" }.filterValues { it.size > 1 }
	if (clashes.isNotEmpty())
		throw GradleException("Projects must have unique group:name coordinates: " + clashes.entries
			.joinToString("; ") { (coordinates, projects) -> "$coordinates is shared by ${projects.map { it.path }}" })
}

val productProjects = subprojects
val fixtureRepository = layout.buildDirectory.dir("gradle-fixtures/repository")
val prepareFixtures = tasks.register("prepareGradleFixtureRepository") {
	group = "verification"
	description = "Publishes framework artifacts for independent Gradle consumer tests."
}
val fixtureBuild = gradle.includedBuilds.singleOrNull { it.name == "anvil-test-fixtures" }
val conventionBuilds = gradle.includedBuilds.filter { it.name == "build-logic" || it.name == "build-logic-settings" }

tasks.named("build") {
	dependsOn(productProjects.map { project ->
		project.tasks.matching { task -> task.name == "build" }
	})
	fixtureBuild?.let { dependsOn(it.task(":build")) }
}

// The conventions' own tests verify segment naming, release data, linkage and the library layout.
tasks.named("check") {
	dependsOn(conventionBuilds.map { it.task(":check") })
}

listOf("publish", "publishToMavenLocal").forEach { operation ->
	tasks.register(operation) {
		group = "publishing"
		dependsOn(productProjects.map { project ->
			project.tasks.matching { task -> task.name == operation }
		})
	}
}

allprojects {
	pluginManager.withPlugin("maven-publish") {
		extensions.configure<PublishingExtension> {
			repositories.maven {
				name = "anvilTest"
				url = fixtureRepository.get().asFile.toURI()
			}
		}

		val publications = tasks.withType<PublishToMavenRepository>()
			.matching { task -> task.name.endsWith("ToAnvilTestRepository") }
		prepareFixtures.configure { dependsOn(publications) }
		publications.configureEach {
			mustRunAfter(rootProject.tasks.named("clean"))
		}
	}
}

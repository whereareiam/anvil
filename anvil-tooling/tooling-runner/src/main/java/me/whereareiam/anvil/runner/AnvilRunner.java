package me.whereareiam.anvil.runner;

import me.whereareiam.anvil.api.scenario.ScenarioEngine;
import me.whereareiam.anvil.runner.command.InteractiveSession;
import me.whereareiam.anvil.runner.command.RunnerArgumentsParser;
import me.whereareiam.anvil.runner.command.RunnerTerminal;
import me.whereareiam.anvil.runner.command.model.RunnerArguments;
import me.whereareiam.anvil.runner.scenario.ScenarioRepository;
import org.jetbrains.annotations.NotNull;

import java.io.PrintWriter;
import java.io.Reader;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * Reusable foreground command-line runner for directly discoverable Anvil scenarios.
 * The runner is independent of Gradle and receives an engine factory from its host.
 */
public final class AnvilRunner {
	private final Supplier<ScenarioEngine> engineFactory;
	private final Reader input;
	private final RunnerTerminal terminal;

	/**
	 * Creates a runner backed by the supplied terminal streams.
	 *
	 * @param input command input
	 * @param output user-facing command output
	 * @param engineFactory creates an owned engine on the first scenario start; listing does not call it
	 */
	public AnvilRunner(
			@NotNull Reader input,
			@NotNull PrintWriter output,
			@NotNull Supplier<ScenarioEngine> engineFactory
	) {
		this.engineFactory = engineFactory;
		this.input = Objects.requireNonNull(input, "input");
		this.terminal = new RunnerTerminal(Objects.requireNonNull(output, "output"));
	}

	/**
	 * Runs the scenario CLI using the supplied engine factory and borrowed terminal streams.
	 * Every registered definition is evaluated unless a direct definition class is selected.
	 *
	 * @param arguments command-line arguments
	 * @throws Exception when definition loading or scenario execution fails
	 */
	public void run(@NotNull String[] arguments) throws Exception {
		RunnerArguments parsed = RunnerArgumentsParser.parse(arguments);
		ScenarioRepository repository = parsed.definition() == null
				? ScenarioRepository.discover()
				: ScenarioRepository.load(List.of(parsed.definition()));
		if (parsed.list()) {
			terminal.showScenarios(repository.scenarios());
			return;
		}

		String selection = parsed.definition() == null ? parsed.scenario() : parsed.definition();
		if (parsed.download()) {
			download(selection == null ? repository.entries() : List.of(repository.require(selection)));
			return;
		}
		if (selection == null) throw new IllegalArgumentException("A scenario or definition selection is required");
		repository.require(selection);
		try (RunnerSession session = new RunnerSession(engineFactory, repository)) {
			// Ctrl+C or a cancelled Gradle task must still stop the environment and its processes.
			Thread shutdown = new Thread(session::close, "anvil-runner-shutdown");
			Runtime.getRuntime().addShutdownHook(shutdown);
			try {
				new InteractiveSession(session, repository, selection, input, terminal).run();
			} finally {
				unregister(shutdown);
			}
		}
	}

	/**
	 * Downloads what scenarios need, each on its own, so a failure names the scenario it belongs to.
	 */
	private void download(@NotNull List<ScenarioRepository.Entry> entries) {
		try (ScenarioEngine engine = engineFactory.get()) {
			for (ScenarioRepository.Entry entry : entries) {
				terminal.showDownload(entry.scenario().name());
				engine.download(entry.scenario());
			}
		}
	}

	private static void unregister(@NotNull Thread shutdown) {
		try {
			Runtime.getRuntime().removeShutdownHook(shutdown);
		} catch (IllegalStateException ignored) {
			// The JVM is already running the hook, which closes the session.
		}
	}
}

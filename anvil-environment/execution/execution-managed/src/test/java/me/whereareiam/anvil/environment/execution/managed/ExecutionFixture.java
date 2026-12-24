package me.whereareiam.anvil.environment.execution.managed;

import me.whereareiam.anvil.api.java.model.JavaRequirement;
import me.whereareiam.anvil.api.java.model.JavaSelection;
import me.whereareiam.anvil.api.process.ProcessFiles;
import me.whereareiam.anvil.api.process.lifecycle.model.ProcessScheduling;
import me.whereareiam.anvil.api.process.lifecycle.model.ProcessTimeouts;
import me.whereareiam.anvil.api.process.model.ProcessAddresses;
import me.whereareiam.anvil.api.process.type.RunningContainer;
import me.whereareiam.anvil.environment.execution.api.BoundExecutionProvider;
import me.whereareiam.anvil.environment.execution.api.ExecutionSession;
import me.whereareiam.anvil.environment.execution.api.model.ExecutionContext;
import me.whereareiam.anvil.environment.execution.api.model.ExecutionPlan;
import me.whereareiam.anvil.environment.execution.api.model.ImageLaunch;
import me.whereareiam.anvil.environment.execution.api.model.JavaCommand;
import me.whereareiam.anvil.environment.execution.api.model.JavaMainLaunch;
import me.whereareiam.anvil.environment.execution.api.model.ProcessLaunch;
import me.whereareiam.anvil.environment.execution.api.preparation.ExecutionPreparation;
import me.whereareiam.anvil.environment.execution.api.preparation.PreparedLaunch;
import me.whereareiam.anvil.environment.execution.api.preparation.PreparedProcess;
import me.whereareiam.anvil.environment.execution.api.process.ProcessExecution;
import me.whereareiam.anvil.environment.execution.api.process.ProcessTarget;
import me.whereareiam.anvil.environment.execution.api.process.model.ContainerImage;
import me.whereareiam.anvil.environment.execution.api.process.model.ProcessRequest;
import me.whereareiam.anvil.environment.execution.api.process.model.ProcessSpec;
import me.whereareiam.anvil.environment.provisioning.workspace.directory.WorkspaceFiles;
import me.whereareiam.anvil.environment.provisioning.workspace.directory.WorkspaceProcessFiles;
import org.jetbrains.annotations.NotNull;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PipedInputStream;
import java.io.PipedOutputStream;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/**
 * Execution-only owners used to observe preparation, generations, and independent cleanup failures.
 */
public final class ExecutionFixture {
	final Path directory;
	public final List<String> calls = Collections.synchronizedList(new ArrayList<>());
	public final Map<String, Target> targets = new LinkedHashMap<>();
	public final Preparation preparation = new Preparation();
	final Provider provider = new Provider("fixture");
	/** A second execution provider, such as one that runs the containers of a scenario whose servers run locally. */
	final Provider other = new Provider("other");
	String failingTarget;
	String failingPreparation;
	public String failingConfiguration;
	String failingAttachment;
	public RuntimeException failure = new IllegalStateException("requested failure");
	RuntimeException targetCleanupFailure;
	RuntimeException sessionCleanupFailure;
	public RuntimeException attachmentCleanupFailure;
	Runnable beforeDetach = () -> { };
	/** Runs in the thread that stops a process, before the process is recorded as stopped. */
	Consumer<String> beforeStop = name -> { };
	final Set<String> silent = Collections.synchronizedSet(new HashSet<>());
	final List<String> forcedTerminations = Collections.synchronizedList(new ArrayList<>());

	public ExecutionFixture(Path directory) {
		this.directory = directory;
	}

	public ManagedProcessService service() {
		return new ManagedProcessService(Map.of("fixture", provider, "other", other));
	}

	public ExecutionPlan plan(ProcessSpec... processes) {
		ExecutionContext context = ExecutionContext.builder().build();
		return ExecutionPlan.builder()
				.executionProviderId("fixture")
				.context(context)
				.processes(List.of(processes))
				.processScheduling(ProcessScheduling.builder().parallelism(1).startupMemoryMegabytes(1024).build())
				.processTimeouts(ProcessTimeouts.builder().startup(Duration.ofSeconds(3)).shutdown(Duration.ofSeconds(1)).build())
				.build();
	}

	public ProcessSpec spec(String name, boolean proxy, String... dependencies) {
		return ProcessSpec.builder().request(ProcessRequest.builder().name(name).workspace(directory.resolve(name))
				.javaSelection(JavaSelection.builder().requirement(JavaRequirement.builder().featureVersion(21).build()).build()).build())
				.proxy(proxy).dependencies(Set.of(dependencies)).readinessPattern(Pattern.compile("READY"))
				.stopCommand("stop").memoryMegabytes(256).build();
	}

	/**
	 * A container process that prints its readiness line, run by the given provider.
	 */
	ProcessSpec container(String name, String executionProviderId) {
		return ProcessSpec.builder().request(ProcessRequest.builder().name(name).workspace(directory.resolve(name))
						.image(ContainerImage.builder().image("redis:7.2-alpine").port(6379).build()).build())
				.container(true).readinessPattern(Pattern.compile("READY")).memoryMegabytes(64)
				.executionProviderId(executionProviderId).build();
	}

	final class Provider implements BoundExecutionProvider {
		private final String id;

		Provider(String id) { this.id = id; }

		@Override
		public @NotNull String id() { return id; }

		@Override
		public boolean preservesClientAddress() { return true; }

		@Override
		public boolean connectsEnvironments() { return true; }

		@Override
		public String unavailableReason() { return null; }

		@Override
		public @NotNull ExecutionSession open(@NotNull ExecutionContext context) {
			calls.add(id.equals("fixture") ? "session-open" : "session-open:" + id);
			return new ExecutionSession() {
				@Override
				public @NotNull ProcessTarget prepare(@NotNull ProcessRequest request) {
					calls.add("target:" + request.name());
					if (request.name().equals(failingTarget)) throw failure;
					Target target = new Target(request.name(), targets.size());
					targets.put(request.name(), target);
					return target;
				}

				@Override
				public @NotNull Process launch(@NotNull JavaMainLaunch launch) throws IOException {
					calls.add("launch:" + id);
					throw new IOException("The fixture starts no worker");
				}

				@Override
				public void close() {
					calls.add(id.equals("fixture") ? "session-close" : "session-close:" + id);
					if (sessionCleanupFailure != null) throw sessionCleanupFailure;
				}
			};
		}
	}

	public final class Preparation implements ExecutionPreparation {
		final Map<String, Map<String, InetSocketAddress>> observedPeers = new LinkedHashMap<>();
		final Map<String, ProcessAddresses> observedAddresses = new LinkedHashMap<>();

		@Override
		public void open() { calls.add("open"); }

		@Override
		public @NotNull PreparedProcess prepare(@NotNull ProcessSpec process, @NotNull ProcessTarget target,
				@NotNull Map<String, InetSocketAddress> peers, @NotNull ProcessAddresses addresses) {
			String name = process.request().name();
			calls.add("prepare:" + name);
			observedPeers.put(name, peers);
			observedAddresses.put(name, addresses);
			if (name.equals(failingPreparation)) throw failure;
			try {
				Files.createDirectories(process.request().workspace());
			} catch (IOException failure) {
				throw new UncheckedIOException(failure);
			}
			ProcessFiles files = new WorkspaceProcessFiles(process.request().workspace(), new WorkspaceFiles());
			return new PreparedProcess() {
				private int generation;

				@Override
				public @NotNull ProcessFiles files() {
					return files;
				}

				@Override
				public @NotNull PreparedLaunch launch() {
					int current = ++generation;
					calls.add("configure:" + name + ":" + current);
					if (name.equals(failingConfiguration)) throw failure;
					return new PreparedLaunch() {
						@Override
						public @NotNull ProcessLaunch command() {
							if (process.container())
								return ImageLaunch.builder().environmentVariable("GENERATION", Integer.toString(current)).build();

							return JavaCommand.builder().jar(directory.resolve("input.jar")).memoryMegabytes(256)
									.environmentVariable("GENERATION", Integer.toString(current)).build();
						}

						@Override
						public void started() {
							calls.add("attach:" + name + ":" + current);
							if (name.equals(failingAttachment)) throw failure;
						}

						@Override
						public void close() {
							calls.add("detach:" + name + ":" + current);
							beforeDetach.run();
							if (attachmentCleanupFailure != null) throw attachmentCleanupFailure;
						}
					};
				}

				@Override
				public void finish(boolean successful) { calls.add("prepared-finish:" + name + ":" + successful); }
			};
		}

		@Override
		public void finish(boolean successful) { calls.add("finish:" + successful); }
	}

	public final class Target implements ProcessTarget {
		final String name;
		final int index;
		public final List<JavaCommand> commands = new ArrayList<>();
		final List<ProcessLaunch> launches = new ArrayList<>();
		ProcessExecution current;

		Target(String name, int index) {
			this.name = name;
			this.index = index;
		}

		@Override
		public @NotNull InetSocketAddress address() { return new InetSocketAddress("127.0.0.1", 20000 + index); }
		@Override
		public @NotNull InetSocketAddress peerAddress() { return new InetSocketAddress("127.0.0.1", 30000 + index); }
		@Override
		public @NotNull String bindAddress() { return "127.0.0.1"; }
		@Override
		public @NotNull InetSocketAddress agentAddress() { return new InetSocketAddress("127.0.0.1", 40000 + index); }
		@Override
		public int agentPort() { return 40000 + index; }
		@Override
		public @NotNull String agentBindAddress() { return "127.0.0.1"; }
		@Override
		public @NotNull Map<String, InetSocketAddress> listeners() {
			return Map.of("link", new InetSocketAddress("127.0.0.1", 50000 + index));
		}
		@Override
		public @NotNull Map<String, InetSocketAddress> peerListeners() { return Map.of("link", new InetSocketAddress("127.0.0.1", 25570)); }
		@Override
		public @NotNull ProcessExecution start(@NotNull ProcessLaunch launch) {
			calls.add("start:" + name);
			launches.add(launch);
			if (launch instanceof JavaCommand command) commands.add(command);
			current = new Running(name, calls, !silent.contains(name), stopping -> beforeStop.accept(stopping), forcedTerminations::add);
			return current;
		}
		@Override
		public void close() {
			calls.add("target-close:" + name);
			if (targetCleanupFailure != null) throw targetCleanupFailure;
		}
	}

	private static final class Running implements ProcessExecution {
		private final String name;
		private final List<String> calls;
		private final Consumer<String> beforeStop;
		private final Consumer<String> forcedTermination;
		private final AtomicBoolean alive = new AtomicBoolean(true);
		private final CompletableFuture<Void> exited = new CompletableFuture<>();
		private final PipedInputStream output = new PipedInputStream();
		private final PipedOutputStream writer;
		private final ByteArrayOutputStream input = new ByteArrayOutputStream() {
			@Override
			public void flush() {
				String command = toString(StandardCharsets.UTF_8).trim();
				reset();
				if (command.equals("stop")) end();
			}
		};

		Running(String name, List<String> calls, boolean ready, Consumer<String> beforeStop, Consumer<String> forcedTermination) {
			this.beforeStop = beforeStop;
			this.forcedTermination = forcedTermination;
			this.name = name;
			this.calls = calls;
			try {
				writer = new PipedOutputStream(output);
				if (!ready) return;

				writer.write("READY\n".getBytes(StandardCharsets.UTF_8));
				writer.flush();
			} catch (IOException failure) {
				throw new UncheckedIOException(failure);
			}
		}

		@Override
		public @NotNull InputStream output() { return output; }
		@Override
		public @NotNull OutputStream input() { return input; }
		@Override
		public boolean alive() { return alive.get(); }
		@Override
		public @NotNull CompletableFuture<Void> onExit() { return exited; }
		@Override
		public boolean await(@NotNull Duration timeout) throws InterruptedException {
			try {
				exited.get(timeout.toMillis(), TimeUnit.MILLISECONDS);
				return true;
			} catch (TimeoutException failure) {
				return false;
			} catch (ExecutionException failure) {
				throw new IllegalStateException(failure);
			}
		}
		@Override
		public void terminate(boolean force) {
			if (force) forcedTermination.accept(name);
			end();
		}
		@Override
		public void freeze() { calls.add("freeze:" + name); }
		@Override
		public void thaw() { calls.add("thaw:" + name); }
		@Override
		public @NotNull RunningContainer.CommandResult diagnose(@NotNull Duration timeout, @NotNull String... command) {
			calls.add("diagnose:" + name);
			return new RunningContainer.CommandResult(0, String.join(" ", command));
		}

		private void end() {
			if (!alive.compareAndSet(true, false)) return;
			beforeStop.accept(name);
			calls.add("stop:" + name);
			try {
				writer.close();
			} catch (IOException failure) {
				throw new UncheckedIOException(failure);
			} finally {
				exited.complete(null);
			}
		}
	}
}

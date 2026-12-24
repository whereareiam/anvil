package me.whereareiam.anvil.player.manager;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.api.process.ProcessConsole;
import me.whereareiam.anvil.api.process.ProcessFiles;
import me.whereareiam.anvil.api.process.RunningProcess;
import me.whereareiam.anvil.api.process.ScenarioProcesses;
import me.whereareiam.anvil.api.process.ScenarioProcesses.DumpKind;
import me.whereareiam.anvil.api.process.type.ProcessState;
import me.whereareiam.anvil.api.process.type.RunningContainer;
import me.whereareiam.anvil.api.process.type.RunningProxy;
import me.whereareiam.anvil.api.process.type.RunningServer;
import org.jetbrains.annotations.NotNull;

import java.net.InetSocketAddress;
import java.nio.file.Path;
import java.util.Collection;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.UUID;

public final class StubScenarioProcesses implements ScenarioProcesses {
	private RunningServer server;

	public StubScenarioProcesses(String name, Path workspace) {
		server = new StubServer(name, workspace, new InetSocketAddress("127.0.0.1", 25565));
	}

	@Override
	public @NotNull Collection<RunningProcess> all() {
		return List.of(server);
	}

	@Override
	public @NotNull RunningProcess get(@NotNull String name) {
		return server(name);
	}

	@Override
	public @NotNull Collection<RunningServer> servers() {
		return List.of(server);
	}

	@Override
	public @NotNull RunningServer server(@NotNull String name) {
		if (!server.name().equals(name)) throw new NoSuchElementException(name);
		return server;
	}

	@Override
	public @NotNull Collection<RunningProxy> proxies() {
		return List.of();
	}

	@Override
	public @NotNull RunningProxy proxy(@NotNull String name) {
		throw new NoSuchElementException(name);
	}

	@Override
	public @NotNull Collection<RunningContainer> containers() {
		return List.of();
	}

	@Override
	public @NotNull RunningContainer container(@NotNull String name) {
		throw new NoSuchElementException(name);
	}

	@Override
	public @NotNull RunningProcess start(@NotNull String name) {
		return get(name);
	}

	@Override
	public void stop(@NotNull String name) {
		get(name);
	}

	@Override
	public void kill(@NotNull String name) {
		get(name);
	}

	@Override
	public void freeze(@NotNull String name) {
		get(name);
	}

	@Override
	public void thaw(@NotNull String name) {
		get(name);
	}

	@Override
	public @NotNull String dump(@NotNull String name, @NotNull DumpKind kind) {
		return get(name).name() + ".dump";
	}

	@Override
	public @NotNull RunningProcess restart(@NotNull String name) {
		RunningServer previous = server(name);
		server = new StubServer(name, ((StubServer) previous).workspace,
				new InetSocketAddress("127.0.0.1", previous.address().getPort() + 1));
		return server;
	}

	@RequiredArgsConstructor
	private static final class StubServer implements RunningServer {
		private final String name;
		private final Path workspace;
		private final InetSocketAddress address;
		private final UUID executionId = UUID.randomUUID();

		@Override
		public @NotNull UUID executionId() { return executionId; }

		@Override
		public @NotNull String name() {
			return name;
		}

		@Override
		public @NotNull InetSocketAddress address() {
			return address;
		}

		@Override
		public @NotNull ProcessFiles files() {
			throw new UnsupportedOperationException("Player tests do not touch process files");
		}

		@Override
		public @NotNull ProcessState state() {
			return ProcessState.READY;
		}

		@Override
		public @NotNull ProcessConsole console() {
			throw new UnsupportedOperationException();
		}
	}
}

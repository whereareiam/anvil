package me.whereareiam.anvil.workbench.server;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import me.whereareiam.anvil.workbench.remote.WorkbenchCommands;
import me.whereareiam.anvil.workbench.remote.type.PairingCommand;
import me.whereareiam.anvil.workbench.server.config.ServerSettings;
import me.whereareiam.anvil.workbench.server.type.ServerCommand;
import me.whereareiam.anvil.workbench.server.type.ServerOption;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * Entry point of the workbench JAR and image. On the workbench's machine it serves engines ({@code run}, the
 * default) and creates pairing codes ({@code pair}); on an engine's machine the same JAR manages the engine's
 * pairings ({@code add}, {@code list}, {@code default}, {@code remove}).
 *
 * <pre>{@code
 * java -jar anvil-workbench.jar run --data /srv/anvil
 * java -jar anvil-workbench.jar pair --data /srv/anvil
 * java -jar anvil-workbench.jar add workstation 192.168.1.20:7400 4F2A9C01D3
 * }</pre>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class WorkbenchServerMain {
	private static final String DATA_ENVIRONMENT = "ANVIL_WORKBENCH_DATA";

	/**
	 * Runs one command.
	 *
	 * @param arguments command and its arguments
	 * @throws IOException when the workbench cannot start
	 */
	public static void main(String[] arguments) throws IOException {
		if (arguments.length == 0) {
			run(settings(List.of()));
			return;
		}

		Optional<ServerCommand> command = ServerCommand.of(arguments[0]);
		if (command.isPresent()) {
			serve(command.get(), Arrays.asList(arguments).subList(1, arguments.length));
			return;
		}
		if (PairingCommand.of(arguments[0]).isEmpty()) {
			System.err.println("Usage: run | pair [--data DIR] | add NAME HOST:PORT CODE | list | default NAME | remove NAME");
			System.exit(2);
		}

		WorkbenchCommands.main(arguments);
	}

	private static void serve(ServerCommand command, List<String> arguments) throws IOException {
		switch (command) {
			case RUN -> run(settings(arguments));
			case PAIR -> pair(settings(arguments));
		}
	}

	private static void run(ServerSettings settings) throws IOException {
		WorkbenchServer server = new WorkbenchServer(settings);
		Runtime.getRuntime().addShutdownHook(new Thread(() -> {
			try {
				server.close();
			} catch (IOException ignored) {
				// The process is ending.
			}
		}));

		System.out.println("Anvil workbench '" + settings.name() + "' listens on port " + server.port()
				+ " with certificate " + server.fingerprint());
		System.out.println("It runs processes with " + String.join(", ", settings.executions())
				+ "; data in " + settings.dataDirectory());
		if (!server.paired()) printPairing(settings, server.newPairingCode(), server.port());
		server.serve();
	}

	private static void pair(ServerSettings settings) throws IOException {
		try (WorkbenchServer server = new WorkbenchServer(settings.toBuilder().port(0).bindAddress("127.0.0.1").build())) {
			printPairing(settings, server.newPairingCode(), settings.port());
		}
	}

	private static void printPairing(ServerSettings settings, String code, int port) {
		System.out.println();
		System.out.println("Pair an engine within 15 minutes, on the engine's machine:");
		System.out.println("  java -jar anvil-workbench.jar add " + settings.name() + " <this-host>:" + port + " " + code);
		System.out.println();
	}

	private static ServerSettings settings(List<String> arguments) throws IOException {
		String data = System.getenv(DATA_ENVIRONMENT);
		Integer port = null;
		for (int index = 0; index < arguments.size(); index++) {
			Optional<ServerOption> option = ServerOption.of(arguments.get(index));
			if (option.isEmpty() || index + 1 >= arguments.size()) continue;

			String value = arguments.get(++index);
			switch (option.get()) {
				case DATA -> data = value;
				case PORT -> port = Integer.parseInt(value);
			}
		}

		Path directory = data == null ? Path.of(System.getProperty("user.home"), ".anvil-workbench") : Path.of(data);
		ServerSettings settings = ServerSettings.read(directory);

		return port == null ? settings : settings.toBuilder().port(port).build();
	}
}

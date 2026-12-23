package me.whereareiam.anvil.workbench.remote;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import me.whereareiam.anvil.workbench.remote.connection.WorkbenchConnection;
import me.whereareiam.anvil.workbench.remote.pairing.Pairings;
import me.whereareiam.anvil.workbench.remote.pairing.WorkbenchTargetMapper;
import me.whereareiam.anvil.workbench.remote.pairing.model.Pairing;
import me.whereareiam.anvil.workbench.remote.pairing.model.WorkbenchTarget;
import me.whereareiam.anvil.workbench.remote.type.PairingCommand;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.net.InetAddress;
import java.util.Optional;

/**
 * The engine side of pairing, run from the workbench JAR on the engine's machine: {@code add} pairs with a
 * workbench through the code it printed, {@code list} shows the pairings, {@code default} chooses the workbench
 * runs use when nothing names one ({@code local} for none), and {@code remove} forgets a pairing.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class WorkbenchCommands {
	/**
	 * Runs one command.
	 *
	 * @param arguments command and its arguments
	 * @throws IOException when the pairings cannot be read or written
	 */
	public static void main(String @NotNull [] arguments) throws IOException {
		Pairings pairings = Pairings.standard();
		Optional<PairingCommand> command = arguments.length == 0 ? Optional.of(PairingCommand.LIST) : PairingCommand.of(arguments[0]);
		if (command.isEmpty()) {
			usage();
			return;
		}

		switch (command.get()) {
			case ADD -> add(pairings, arguments);
			case LIST -> list(pairings);
			case DEFAULT -> setDefault(pairings, arguments);
			case REMOVE -> remove(pairings, arguments);
		}
	}

	private static void add(Pairings pairings, String[] arguments) throws IOException {
		if (arguments.length != 4) usage();

		String engine = InetAddress.getLocalHost().getHostName();
		Pairing pairing = WorkbenchConnection.pair(arguments[1], arguments[2], arguments[3], engine);
		pairings.save(pairing);
		System.out.println("Paired with workbench '" + pairing.name() + "' at " + pairing.address()
				+ " (certificate " + pairing.fingerprint() + ")");
		if (pairings.defaultTarget() instanceof WorkbenchTarget.Local) {
			pairings.setDefault(new WorkbenchTarget.Paired(pairing.name()));
			System.out.println("Runs now use it by default; 'default local' runs them on this machine again.");
		}
		System.out.println("Pairings are kept in " + pairings.directory());
	}

	private static void list(Pairings pairings) throws IOException {
		WorkbenchTarget preferred = pairings.defaultTarget();
		System.out.println(marker(preferred, new WorkbenchTarget.Local()) + "local (this machine)");
		for (Pairing pairing : pairings.all())
			System.out.println(marker(preferred, new WorkbenchTarget.Paired(pairing.name())) + pairing.name() + "  " + pairing.address());
	}

	private static String marker(WorkbenchTarget preferred, WorkbenchTarget target) {
		return preferred.equals(target) ? "* " : "  ";
	}

	private static void setDefault(Pairings pairings, String[] arguments) throws IOException {
		if (arguments.length != 2) usage();

		WorkbenchTarget target = WorkbenchTargetMapper.target(arguments[1]);
		pairings.setDefault(target);
		String where = switch (target) {
			case WorkbenchTarget.Local local -> "this machine";
			case WorkbenchTarget.Paired(String name) -> "workbench '" + name + "'";
		};
		System.out.println("Runs now use " + where + " unless anvil.workbench names another.");
	}

	private static void remove(Pairings pairings, String[] arguments) throws IOException {
		if (arguments.length != 2) usage();

		System.out.println(pairings.remove(arguments[1])
				? "Removed workbench '" + arguments[1] + "'"
				: "No workbench '" + arguments[1] + "' is paired");
	}

	private static void usage() {
		System.err.println("Usage: add NAME HOST:PORT CODE | list | default NAME|local | remove NAME");
		System.exit(2);
	}
}

package me.whereareiam.anvil.workbench.remote.pairing;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import me.whereareiam.anvil.workbench.api.exception.WorkbenchException;
import me.whereareiam.anvil.workbench.remote.pairing.model.Pairing;
import me.whereareiam.anvil.workbench.remote.pairing.model.WorkbenchTarget;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.util.Optional;

/**
 * Decides which workbench an engine's scenarios run on: the one the engine options name, else the one the
 * {@value #ENVIRONMENT} environment variable names, else the pairings' default, else the engine's own machine. The
 * name {@value WorkbenchTargetMapper#LOCAL} always means the engine's own machine.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class WorkbenchChoice {
	/**
	 * Environment variable naming the workbench.
	 */
	public static final String ENVIRONMENT = "ANVIL_WORKBENCH";

	/**
	 * Returns the pairing of the chosen workbench.
	 *
	 * @param option workbench the engine options name, or null
	 * @param environment value of the environment variable, or null
	 * @param pairings the engine's pairings
	 * @return the chosen workbench's pairing, or empty for the engine's own machine
	 * @throws WorkbenchException when the chosen name is not paired
	 */
	public static @NotNull Optional<Pairing> chosen(@Nullable String option, @Nullable String environment, @NotNull Pairings pairings) {
		try {
			return switch (target(option, environment, pairings)) {
				case WorkbenchTarget.Local local -> Optional.empty();
				case WorkbenchTarget.Paired(String name) -> Optional.of(pairings.find(name).orElseThrow(() -> new WorkbenchException(
						"No workbench named '" + name + "' is paired in " + pairings.directory()
								+ "; pair it with 'java -jar anvil-workbench.jar add " + name
								+ " HOST:PORT CODE', or run on this machine with anvil.workbench=local")));
			};
		} catch (IOException failure) {
			throw new WorkbenchException("Could not read the workbench pairings in " + pairings.directory(), failure);
		}
	}

	private static WorkbenchTarget target(@Nullable String option, @Nullable String environment, Pairings pairings) throws IOException {
		if (named(option)) return WorkbenchTargetMapper.target(option);
		if (named(environment)) return WorkbenchTargetMapper.target(environment);

		return pairings.defaultTarget();
	}

	private static boolean named(@Nullable String name) {
		return name != null && !name.isBlank();
	}
}

package me.whereareiam.anvil.environment.provisioning.java.installation;

import me.whereareiam.anvil.api.exception.JavaVersionMismatchException;
import me.whereareiam.anvil.api.exception.ProvisioningException;
import me.whereareiam.anvil.api.java.model.JavaRequirement;
import me.whereareiam.anvil.environment.output.OutputTail;
import me.whereareiam.anvil.environment.provisioning.java.api.model.JavaInstallation;
import me.whereareiam.anvil.environment.provisioning.java.distribution.JavaDistributionDescriptor;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

/**
 * Inspects Java executables once and validates their typed identity against a planned
 * requirement, which always names an exact feature version.
 */
public final class JavaInstallationInspector {
	private static final Duration INSPECTION_TIMEOUT = Duration.ofSeconds(20);

	private final Map<Path, JavaInstallation> installations = new ConcurrentHashMap<>();
	private final Map<String, JavaDistributionDescriptor> distributions;
	private final Map<Path, String> properties = new ConcurrentHashMap<>();

	public JavaInstallationInspector(@NotNull Map<String, JavaDistributionDescriptor> distributions) {
		this.distributions = Map.copyOf(distributions);
	}

	public @NotNull JavaInstallation inspect(@NotNull String properties, @NotNull Path executable) {
		Path path = executable.toAbsolutePath().normalize();
		this.properties.put(path, properties);
		String version = property(properties, "java.version");

		return JavaInstallation.builder().executable(path)
				.featureVersion(feature(version, path)).version(version)
				.runtimeVersion(property(properties, "java.runtime.version"))
				.vendor(property(properties, "java.vendor"))
				.virtualMachine(property(properties, "java.vm.name"))
				.build();
	}

	public @NotNull String describe(@NotNull Path executable) {
		Path path = executable.toAbsolutePath().normalize();
		if (!properties.containsKey(path)) inspect(path);

		return properties.get(path);
	}

	public @NotNull JavaInstallation require(@NotNull Path executable, @NotNull JavaRequirement requirement) {
		JavaInstallation installation = installation(executable);
		validate(installation, requirement);
		return installation;
	}

	/**
	 * Returns the identity of an executable, which it inspects by running it once.
	 *
	 * @param executable the Java executable
	 * @return its identity
	 * @throws ProvisioningException when it cannot be run or inspected
	 */
	public @NotNull JavaInstallation installation(@NotNull Path executable) {
		return installations.computeIfAbsent(executable.toAbsolutePath().normalize(), this::inspect);
	}

	public boolean matches(@NotNull Path executable, @NotNull JavaRequirement requirement) {
		if (!Files.isExecutable(executable)) return false;

		try {
			require(executable, requirement);
			return true;
		} catch (ProvisioningException mismatch) {
			return false;
		}
	}

	/**
	 * Returns the exact feature version a planned requirement names.
	 *
	 * @param requirement planned process requirement
	 * @return required feature version
	 * @throws ProvisioningException when planning left the feature version unset
	 */
	public int featureVersion(@NotNull JavaRequirement requirement) {
		Integer feature = requirement.featureVersion();
		if (feature == null)
			throw new ProvisioningException("Java requirement " + requirement + " has no feature version; platform "
					+ "planning selects an exact LTS release before execution");

		return feature;
	}

	/**
	 * Runs the executable once for its properties. Its output goes to a temporary file that is deleted afterwards, so
	 * a run that times out or fails throws a failure carrying the output's last lines, which hold Java's own reason.
	 */
	private JavaInstallation inspect(Path executable) {
		try {
			Path output = Files.createTempFile("anvil-java-", ".properties");

			try {
				Process process = new ProcessBuilder(executable.toString(), "-XshowSettings:properties", "-version")
						.redirectErrorStream(true).redirectOutput(output.toFile()).start();
				if (!process.waitFor(INSPECTION_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS)) {
					process.destroyForcibly().waitFor();
					throw OutputTail.failure("Timed out inspecting Java: " + executable, output, ProvisioningException::new);
				}

				if (process.exitValue() != 0)
					throw OutputTail.failure("Java inspection failed: " + executable + " exited with code "
							+ process.exitValue(), output, ProvisioningException::new);

				return inspect(Files.readString(output), executable);
			} finally {
				Files.deleteIfExists(output);
			}
		} catch (IOException failure) {
			throw new ProvisioningException("Could not inspect Java: " + executable, failure);
		} catch (InterruptedException failure) {
			Thread.currentThread().interrupt();
			throw new ProvisioningException("Interrupted inspecting Java: " + executable, failure);
		}
	}

	public void validate(@NotNull JavaInstallation installation, @NotNull JavaRequirement requirement) {
		int feature = featureVersion(requirement);
		if (installation.featureVersion() != feature)
			throw new JavaVersionMismatchException("Java at " + installation.executable() + " is Java " + installation.version()
					+ ", but the process requires exactly Java " + feature);
		if (requirement.release() != null
				&& !requirement.release().equals(installation.version())
				&& !requirement.release().equals(installation.runtimeVersion()))
			throw new ProvisioningException("Java release mismatch: requested " + requirement.release());

		String distribution = requirement.distribution();
		if (distribution == null) return;

		JavaDistributionDescriptor provider = distributions.get(distribution);
		if (provider == null) throw new ProvisioningException("Unsupported Java distribution: " + distribution);
		boolean matches = provider.matches(installation);

		if (!matches) throw new ProvisioningException("Java distribution mismatch: requested " + distribution);
	}

	private int feature(String version, Path executable) {
		try {
			return Runtime.Version.parse(version).feature();
		} catch (IllegalArgumentException unreadable) {
			throw new ProvisioningException("Java at " + executable + " reports version '" + version
					+ "', which Anvil cannot read; Anvil runs Java 11 or newer", unreadable);
		}
	}

	private String property(String properties, String name) {
		var matcher = Pattern.compile("(?m)^\\s*" + Pattern.quote(name) + " = (.+)$").matcher(properties);
		if (!matcher.find()) throw new ProvisioningException("Java inspection did not report " + name);

		return matcher.group(1).trim();
	}
}

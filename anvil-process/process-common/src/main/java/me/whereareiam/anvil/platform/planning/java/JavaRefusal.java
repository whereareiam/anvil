package me.whereareiam.anvil.platform.planning.java;

import lombok.RequiredArgsConstructor;
import lombok.Value;
import me.whereareiam.anvil.api.process.model.MinecraftServer;
import me.whereareiam.anvil.api.scenario.exception.ScenarioValidationException;
import me.whereareiam.anvil.api.version.model.MinecraftVersion;
import me.whereareiam.anvil.api.version.type.SupportPolicy;
import me.whereareiam.anvil.platform.api.PlatformProvider;
import me.whereareiam.anvil.platform.api.exception.PlatformException;
import me.whereareiam.anvil.platform.planning.version.JavaCompatibility;
import me.whereareiam.anvil.platform.planning.version.PlatformVersions;
import me.whereareiam.anvil.platform.planning.version.PlatformVersionsCatalog;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Refuses a Java a process asks for, through a request or a declared source, that its platform does not run: one
 * that is not an LTS release, is older than the platform or its agent accepts, or is above a maximum the platform
 * has no bypass for. The last refusal suggests the installed platforms that run the server on that Java.
 */
@RequiredArgsConstructor
final class JavaRefusal {
	private final @NotNull Map<String, PlatformProvider> providers;
	private final @NotNull PlatformVersionsCatalog catalog;

	/**
	 * Refuses the Java the process asks for unless its platform runs it.
	 *
	 * @param subject the process
	 * @param range the Java its platform version accepts
	 * @param java the Java it asks for
	 * @param policy the support policy alternatives must satisfy
	 * @param ask how the process asks for it
	 * @throws ScenarioValidationException when the platform does not run the Java
	 */
	void refuseUnsupported(
			@NotNull JavaSubject subject,
			@NotNull JavaRange range,
			int java,
			@NotNull SupportPolicy policy,
			@NotNull JavaAsk ask
	) {
		JavaCompatibility row = range.row();
		String request = "Process '" + subject.name() + "' " + ask.asked();
		String accepted = " " + subject.label() + " " + describe(range) + "." + ask.hint();

		if (!JavaCompatibility.isLongTermSupport(java))
			throw new ScenarioValidationException(request + ", which is not an LTS release. Anvil runs processes on LTS "
					+ "releases only: 11, 17, 21, 25, then every fourth release." + accepted);
		if (range.agentMinimum() != null && java < range.agentMinimum())
			throw new ScenarioValidationException(request + ", but the Anvil agent installed into "
					+ subject.provider().id() + " requires Java " + range.agentMinimum() + " or newer." + accepted);
		if (java < row.minimum())
			throw new ScenarioValidationException(request + ", but " + subject.label() + " requires Java "
					+ row.minimum() + " or newer." + accepted);
		if (!row.exceedsMaximum(java) || row.maximumBypassProperty() != null) return;

		List<String> remedies = new ArrayList<>();
		if (range.defaultFits()) remedies.add(ask.removal() + " to use Java " + range.preferred() + " (default)");
		List<String> platforms = alternatives(subject, java, policy);
		if (!platforms.isEmpty()) remedies.add((remedies.isEmpty() ? "Use " : "use ") + String.join(" or ", platforms));
		String remedy = remedies.isEmpty() ? "" : " " + String.join(", or ", remedies) + ".";
		throw new ScenarioValidationException(request + ", but " + subject.label() + " refuses Java above "
				+ row.maximum() + " and has no bypass." + remedy + ask.hint());
	}

	private List<String> alternatives(JavaSubject subject, int java, SupportPolicy policy) {
		if (!(subject.declaration() instanceof MinecraftServer server)) return List.of();

		List<String> platforms = new ArrayList<>();
		for (PlatformProvider other : providers.values()) {
			if (other == subject.provider() || !other.configurationType().isInstance(server)) continue;

			String alternative = alternative(other, server, java, policy);
			if (alternative != null) platforms.add(alternative);
		}

		return platforms;
	}

	private @Nullable String alternative(PlatformProvider other, MinecraftServer server, int java, SupportPolicy policy) {
		MinecraftVersion version;
		PlatformVersions data;
		try {
			version = other.platformVersion(server);
			data = catalog.versions(other);
		} catch (PlatformException invalid) {
			return null;
		}

		JavaCompatibility row = version == null ? null : data.javaCompatibility(version).orElse(null);
		if (row == null) return null;
		Integer agent = other.platformAgent() == null ? null : data.agentMinimumJava();
		if (other.platformAgent() != null && agent == null) return null;
		if (java < new JavaRange(row, agent).minimum()) return null;

		boolean bypass = row.exceedsMaximum(java);
		if (bypass && row.maximumBypassProperty() == null) return null;
		if (!policy.permits(data.support(version).weakest(JavaSupportAssessment.javaLevel(data, version, java, bypass)))) return null;

		String alternative = "'" + other.id() + "', which runs Minecraft " + version + " on Java " + java;

		return bypass ? alternative + " with -D" + row.maximumBypassProperty() + "=true" : alternative;
	}

	private static String describe(JavaRange range) {
		JavaCompatibility row = range.row();
		String text = "runs " + new JavaRange(row, null).bounds();
		if (range.raisedByAgent()) text += ", and its Anvil agent requires Java " + range.agentMinimum() + " or newer";
		if (range.defaultFits()) text += " (default " + range.preferred() + ")";
		if (row.maximum() == null) return text;
		if (row.maximumBypassProperty() == null) return text + " and refuses newer Java";

		return text + "; newer Java runs only with -D" + row.maximumBypassProperty() + "=true";
	}

	/**
	 * How a process asks for a Java: through a request or through the Java declared as its source.
	 */
	@Value
	static class JavaAsk {
		/**
		 * What the process asks for, after its name.
		 */
		@NotNull String asked;

		/**
		 * The remedy that returns the process to the platform's default.
		 */
		@NotNull String removal;

		/**
		 * Where an inherited request or source can be overridden, or empty.
		 */
		@NotNull String hint;
	}
}

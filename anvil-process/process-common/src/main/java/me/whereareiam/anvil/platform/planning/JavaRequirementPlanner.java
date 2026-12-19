package me.whereareiam.anvil.platform.planning;

import lombok.Value;
import me.whereareiam.anvil.api.exception.scenario.ScenarioValidationException;
import me.whereareiam.anvil.api.model.EngineOptions;
import me.whereareiam.anvil.api.model.MinecraftVersion;
import me.whereareiam.anvil.api.model.java.JavaRequirement;
import me.whereareiam.anvil.api.model.java.JavaSelection;
import me.whereareiam.anvil.api.model.java.JavaSource;
import me.whereareiam.anvil.api.model.process.MinecraftProcess;
import me.whereareiam.anvil.api.model.process.MinecraftServer;
import me.whereareiam.anvil.api.model.scenario.AnvilScenario;
import me.whereareiam.anvil.api.type.SupportLevel;
import me.whereareiam.anvil.api.type.SupportPolicy;
import me.whereareiam.anvil.platform.api.PlatformJavaSource;
import me.whereareiam.anvil.platform.api.PlatformProvider;
import me.whereareiam.anvil.platform.api.exception.PlatformException;
import me.whereareiam.anvil.platform.planning.version.JavaCompatibility;
import me.whereareiam.anvil.platform.planning.version.PlatformVersions;
import me.whereareiam.anvil.platform.planning.version.PlatformVersionsReader;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.PrintStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * Selects the exact Java feature version of each process and assesses the process against the
 * scenario's support policy before anything is downloaded or launched.
 *
 * <p>Each provider's version data is read once, when a process first needs it. The effective
 * minimum is the platform row's minimum, raised to the agent's minimum Java when the provider
 * installs an agent. Without a request, a process whose selection declares a local Java, a home or an
 * executable, runs that Java's version, as if it requested it; otherwise it runs the row's preferred LTS,
 * raised to the smallest LTS at or above the effective minimum, and a raised default above the row's maximum is
 * refused. A request, or a declared Java, must be an LTS release at or above the effective minimum. Above the
 * row's maximum, a platform with a bypass property runs with {@code -D<property>=true}; one without a bypass is
 * refused.</p>
 *
 * <p>The process's {@link SupportLevel} is the weakest of its platform version's level and its
 * Java level. Java is {@link SupportLevel#VERIFIED} when the data verifies it for the platform
 * version, {@link SupportLevel#UNTESTED} when it runs above the maximum through a bypass, and
 * {@link SupportLevel#COMPATIBLE} otherwise. The scenario's support policy, or the engine's, then
 * refuses the process or reports an {@code [Anvil] Info} or {@code [Anvil] Warning} line.</p>
 */
final class JavaRequirementPlanner {
	private final EngineOptions options;
	private final JavaSelection defaults;
	private final Map<String, PlatformProvider> providers;
	private final PlatformJavaSource sources;
	private final PrintStream diagnostics;
	private final PlatformVersionsReader reader = new PlatformVersionsReader();
	private final Map<String, PlatformVersions> versionsByPlatform = new ConcurrentHashMap<>();

	/**
	 * Creates a planner for one engine's providers.
	 *
	 * @param options engine options supplying the default Java selection and support policy
	 * @param providers installed platform providers keyed by platform identifier
	 * @param sources the versions of declared Java sources
	 * @param diagnostics stream receiving information and warning lines
	 */
	JavaRequirementPlanner(
			@NotNull EngineOptions options,
			@NotNull Map<String, PlatformProvider> providers,
			@NotNull PlatformJavaSource sources,
			@NotNull PrintStream diagnostics
	) {
		this.options = options;
		this.defaults = options.javaSelection().withDefaults(JavaSelection.builder()
				.requirement(JavaRequirement.builder().build())
				.build());
		this.providers = new TreeMap<>(providers);
		this.sources = sources;
		this.diagnostics = diagnostics;
	}

	/**
	 * Plans Java for one validated process declaration.
	 *
	 * @param scenario scenario declaring the process
	 * @param declaration process whose platform provider is installed
	 * @return selection with an exact feature version, the JVM arguments planning adds, and the
	 * assessed support level
	 * @throws ScenarioValidationException when the version data, the version, or the Java request is refused
	 */
	@NotNull PlannedJava plan(@NotNull AnvilScenario scenario, @NotNull MinecraftProcess declaration) {
		JavaSelection selection = declaration.javaSelection()
				.withDefaults(scenario.javaSelection())
				.withDefaults(defaults);
		JavaRequirement requirement = selection.requirement();
		Subject subject = subject(scenario, declaration, providers.get(declaration.platform()));
		SupportLevel versionLevel = subject.versionLevel();
		if (versionLevel == SupportLevel.UNSUPPORTED)
			throw new ScenarioValidationException("Process '" + subject.name() + "': " + subject.label()
					+ " is UNSUPPORTED; it is older than the first version Anvil supports for this platform ("
					+ subject.versions().firstVersion() + ").");

		JavaRange range = range(subject);
		SupportPolicy policy = scenario.supportPolicy() == null ? options.supportPolicy() : scenario.supportPolicy();
		Integer requested = requested(subject, requirement);
		Integer declared = requested == null ? declared(selection.source()) : null;
		Integer asked = requested != null ? requested : declared;
		int java = asked == null ? preferred(subject, range) : asked;

		if (requested != null)
			refuseUnsupportedJava(subject, range, java, policy, "requests Java " + java + " ("
					+ subject.requestedBy() + ")", "Remove the Java requirement", subject.overrideHint());
		if (declared != null)
			refuseUnsupportedJava(subject, range, java, policy, "runs the Java declared as its source ("
					+ sourceOrigin(scenario, declaration) + "), which is Java " + java, "Point the Java source at Java "
					+ range.preferred() + " or remove it", sourceHint(scenario, declaration));

		boolean bypass = range.row().exceedsMaximum(java);
		SupportLevel level = versionLevel.weakest(javaLevel(subject.versions(), subject.version(), java, bypass));
		List<String> reasons = reasons(subject, versionLevel, range, java, bypass);
		if (!policy.permits(level))
			throw new ScenarioValidationException("Process '" + subject.name() + "': " + subject.label() + " on Java "
					+ java + " is " + level + ": " + String.join("; ", reasons) + ". The " + policy
					+ " support policy refuses " + level + " processes; " + remedy(subject, versionLevel, range, bypass) + ".");

		report(subject, java, level, bypass, reasons);
		JavaSelection planned = selection.toBuilder()
				.requirement(requirement.toBuilder().featureVersion(java).build())
				.build();
		List<String> arguments = bypass ? List.of("-D" + range.row().maximumBypassProperty() + "=true") : List.of();

		return new PlannedJava(planned, arguments, level);
	}

	private Subject subject(AnvilScenario scenario, MinecraftProcess declaration, PlatformProvider provider) {
		try {
			return new Subject(declaration, provider, versions(provider), provider.platformVersion(declaration),
					origin(scenario, declaration), declaration.javaSelection().requirement() != null);
		} catch (PlatformException invalid) {
			throw new ScenarioValidationException("Process '" + declaration.name() + "': " + invalid.getMessage(), invalid);
		}
	}

	private PlatformVersions versions(PlatformProvider provider) {
		return versionsByPlatform.computeIfAbsent(provider.id(), id -> reader.read(id, provider.versionData()));
	}

	private JavaRange range(Subject subject) {
		JavaCompatibility row = subject.versions().javaCompatibility(subject.version()).orElseThrow();
		if (subject.provider().platformAgent() == null) return new JavaRange(row, null);

		Integer agent = subject.versions().agentMinimumJava();
		if (agent != null) return new JavaRange(row, agent);

		throw new ScenarioValidationException("Process '" + subject.name() + "': platform '" + subject.provider().id()
				+ "' installs an Anvil agent, but its version data declares no [agent] minimumJava.");
	}

	private String origin(AnvilScenario scenario, MinecraftProcess declaration) {
		if (declaration.javaSelection().requirement() != null) return "process '" + declaration.name() + "'";
		if (scenario.javaSelection().requirement() != null) return "scenario '" + scenario.name() + "'";

		return "the engine Java selection";
	}

	private @Nullable Integer requested(Subject subject, JavaRequirement requirement) {
		Integer feature = requirement.featureVersion();
		String release = requirement.release();
		if (release == null) return feature;

		Integer releaseFeature = releaseFeature(release);
		if (feature == null && releaseFeature == null)
			throw new ScenarioValidationException("Process '" + subject.name() + "' requests Java release '" + release
					+ "' (" + subject.requestedBy() + "), which is not a Java version string; set featureVersion as well."
					+ subject.overrideHint());
		if (feature == null) return releaseFeature;
		if (releaseFeature != null && !releaseFeature.equals(feature))
			throw new ScenarioValidationException("Process '" + subject.name() + "' requests Java " + feature
					+ " with release " + release + " (" + subject.requestedBy() + "), but that release belongs to Java "
					+ releaseFeature + "." + subject.overrideHint());

		return feature;
	}

	/**
	 * Returns the version of a declared local Java, or null without one, or for an archive, whose version is known only
	 * once execution downloads it.
	 */
	private @Nullable Integer declared(@Nullable JavaSource source) {
		if (source == null) return null;

		OptionalInt version = sources.featureVersion(source);
		return version.isPresent() ? version.getAsInt() : null;
	}

	private static String sourceOrigin(AnvilScenario scenario, MinecraftProcess declaration) {
		if (declaration.javaSelection().source() != null) return "declared by process '" + declaration.name() + "'";
		if (scenario.javaSelection().source() != null) return "declared by scenario '" + scenario.name() + "'";

		return "declared by the engine Java selection";
	}

	private static String sourceHint(AnvilScenario scenario, MinecraftProcess declaration) {
		if (declaration.javaSelection().source() != null) return "";

		return " The source applies to every process without its own; declare a JavaSelection on process '"
				+ declaration.name() + "' to override it, or request a Java version for it.";
	}

	private @Nullable Integer releaseFeature(String release) {
		try {
			return Runtime.Version.parse(release).feature();
		} catch (IllegalArgumentException invalid) {
			return null;
		}
	}

	private int preferred(Subject subject, JavaRange range) {
		if (range.defaultFits()) return range.preferred();

		JavaCompatibility row = range.row();
		String bypass = row.maximumBypassProperty() == null ? "" : " Request Java " + range.preferred()
				+ " explicitly to run it above the maximum with -D" + row.maximumBypassProperty() + "=true.";
		throw new ScenarioValidationException("Process '" + subject.name() + "': " + subject.label() + " runs at most Java "
				+ row.maximum() + ", but the Anvil agent installed into " + subject.provider().id() + " requires Java "
				+ range.agentMinimum() + " or newer, so no LTS release runs both by default." + bypass);
	}

	/**
	 * Refuses a Java the process asks for, through a request or a declared source, that its platform does not run.
	 *
	 * @param asked what the process asks for, after its name
	 * @param removal the remedy that returns the process to the platform's default
	 * @param hint where an inherited request or source can be overridden, or empty
	 */
	private void refuseUnsupportedJava(
			Subject subject,
			JavaRange range,
			int java,
			SupportPolicy policy,
			String asked,
			String removal,
			String hint
	) {
		JavaCompatibility row = range.row();
		String request = "Process '" + subject.name() + "' " + asked;
		String accepted = " " + subject.label() + " " + describe(range) + "." + hint;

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
		if (range.defaultFits()) remedies.add(removal + " to use Java " + range.preferred() + " (default)");
		List<String> platforms = alternatives(subject, java, policy);
		if (!platforms.isEmpty()) remedies.add((remedies.isEmpty() ? "Use " : "use ") + String.join(" or ", platforms));
		String remedy = remedies.isEmpty() ? "" : " " + String.join(", or ", remedies) + ".";
		throw new ScenarioValidationException(request + ", but " + subject.label() + " refuses Java above "
				+ row.maximum() + " and has no bypass." + remedy + hint);
	}

	private List<String> alternatives(Subject subject, int java, SupportPolicy policy) {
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
			data = versions(other);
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
		if (!policy.permits(data.support(version).weakest(javaLevel(data, version, java, bypass)))) return null;

		String alternative = "'" + other.id() + "', which runs Minecraft " + version + " on Java " + java;

		return bypass ? alternative + " with -D" + row.maximumBypassProperty() + "=true" : alternative;
	}

	private static SupportLevel javaLevel(PlatformVersions versions, @Nullable MinecraftVersion version, int java, boolean bypass) {
		if (versions.verifiedJava(version).contains(java)) return SupportLevel.VERIFIED;
		if (bypass) return SupportLevel.UNTESTED;

		return SupportLevel.COMPATIBLE;
	}

	private List<String> reasons(Subject subject, SupportLevel versionLevel, JavaRange range, int java, boolean bypass) {
		List<String> reasons = new ArrayList<>();
		if (subject.version() == null)
			reasons.add("the " + subject.provider().id() + " distribution carries no version Anvil can assess");
		versionReason(subject, versionLevel).ifPresent(reasons::add);
		javaReason(subject, range, java, bypass).ifPresent(reasons::add);

		return reasons;
	}

	/**
	 * Tells why the version's own support level is below verified.
	 */
	private static Optional<String> versionReason(Subject subject, SupportLevel versionLevel) {
		return switch (versionLevel) {
			case COMPATIBLE -> Optional.of(subject.label() + " is a known version but is not verified");
			case UNTESTED -> Optional.of(subject.label() + " is not a version Anvil knows (newest known: "
					+ subject.versions().newestKnownVersion().map(MinecraftVersion::toString).orElse("none") + ")");
			case VERIFIED, UNSUPPORTED -> Optional.empty();
		};
	}

	/**
	 * Tells why the Java version is below verified for the version: it runs above the maximum through the bypass, or
	 * inside the range without the live matrix verifying it.
	 */
	private static Optional<String> javaReason(Subject subject, JavaRange range, int java, boolean bypass) {
		Set<Integer> verified = subject.versions().verifiedJava(subject.version());
		String verifiedJava = verified.isEmpty()
				? "no Java version is verified for " + subject.label()
				: "verified Java for " + subject.label() + ": " + javaList(verified);
		if (bypass)
			return Optional.of("Java " + java + " is above the maximum Java " + range.row().maximum() + " for this version and "
					+ "runs with -D" + range.row().maximumBypassProperty() + "=true; " + (verified.contains(java)
					? "Anvil's live matrix verifies this combination although the platform does not support it"
					: verifiedJava));
		if (verified.contains(java)) return Optional.empty();

		return Optional.of("Java " + java + " is inside the accepted range (" + bounds(range) + ") but " + verifiedJava);
	}

	private String remedy(Subject subject, SupportLevel versionLevel, JavaRange range, boolean bypass) {
		List<String> advice = new ArrayList<>();
		if (versionLevel == SupportLevel.UNTESTED) advice.add("use a version Anvil knows");
		if (bypass) {
			Set<Integer> verified = subject.versions().verifiedJava(subject.version());
			List<String> java = new ArrayList<>();
			if (range.defaultFits()) java.add("Java " + range.preferred() + " (default)");
			if (!verified.isEmpty()) java.add("a verified Java version (" + javaList(verified) + ")");
			if (!java.isEmpty()) advice.add("use " + String.join(" or ", java));
		}

		if (advice.isEmpty()) return "run under the LENIENT support policy";

		return String.join(" and ", advice) + ", or run under the LENIENT support policy";
	}

	private void report(Subject subject, int java, SupportLevel level, boolean bypass, List<String> reasons) {
		if (level == SupportLevel.VERIFIED && !bypass) return;

		String prefix = level == SupportLevel.UNTESTED ? "[Anvil] Warning: " : "[Anvil] Info: ";
		String suffix = level == SupportLevel.UNTESTED ? " The STRICT support policy refuses this process." : "";
		diagnostics.println(prefix + "process '" + subject.name() + "' runs " + subject.label() + " on Java " + java
				+ " (" + level + "): " + String.join("; ", reasons) + "." + suffix);
	}

	private static String bounds(JavaRange range) {
		if (range.row().maximum() == null) return "Java " + range.minimum() + " or newer";

		return "Java " + range.minimum() + " to " + range.row().maximum();
	}

	private static String describe(JavaRange range) {
		JavaCompatibility row = range.row();
		String text = "runs " + bounds(new JavaRange(row, null));
		if (range.raisedByAgent()) text += ", and its Anvil agent requires Java " + range.agentMinimum() + " or newer";
		if (range.defaultFits()) text += " (default " + range.preferred() + ")";
		if (row.maximum() == null) return text;
		if (row.maximumBypassProperty() == null) return text + " and refuses newer Java";

		return text + "; newer Java runs only with -D" + row.maximumBypassProperty() + "=true";
	}

	private static String javaList(Set<Integer> versions) {
		return versions.stream().sorted().map(String::valueOf).collect(Collectors.joining(", "));
	}

	/**
	 * Java planned for one process.
	 */
	@Value
	static class PlannedJava {
		/**
		 * Effective selection whose requirement carries the exact feature version.
		 */
		@NotNull JavaSelection selection;

		/**
		 * JVM arguments planning adds before platform defaults, such as a bypass property.
		 */
		@NotNull List<String> jvmArguments;

		/**
		 * Assessed support level of the process.
		 */
		@NotNull SupportLevel support;
	}

	/**
	 * The Java one platform version accepts with the agent its provider installs.
	 *
	 * @param row platform row for the version
	 * @param agentMinimum oldest Java the installed agent runs on, or null without an agent
	 */
	private record JavaRange(@NotNull JavaCompatibility row, @Nullable Integer agentMinimum) {
		int minimum() {
			return agentMinimum == null ? row.minimum() : Math.max(row.minimum(), agentMinimum);
		}

		int preferred() {
			if (row.preferred() >= minimum()) return row.preferred();

			return JavaCompatibility.nextLongTermSupport(minimum());
		}

		boolean defaultFits() {
			return !row.exceedsMaximum(preferred());
		}

		boolean raisedByAgent() {
			return agentMinimum != null && agentMinimum > row.minimum();
		}
	}

	private record Subject(
			@NotNull MinecraftProcess declaration,
			@NotNull PlatformProvider provider,
			@NotNull PlatformVersions versions,
			@Nullable MinecraftVersion version,
			@NotNull String origin,
			boolean ownRequirement
	) {
		String name() {
			return declaration.name();
		}

		String label() {
			return version == null ? provider.id() : provider.id() + " " + version;
		}

		SupportLevel versionLevel() {
			return version == null ? SupportLevel.VERIFIED : versions.support(version);
		}

		String requestedBy() {
			return "requested by " + origin;
		}

		String overrideHint() {
			if (ownRequirement) return "";

			return " The request comes from " + origin + " and applies to every process without its own Java "
					+ "requirement; declare a JavaRequirement on process '" + name() + "' to override it.";
		}
	}
}

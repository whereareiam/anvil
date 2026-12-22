package me.whereareiam.anvil.platform.planning.java;

import me.whereareiam.anvil.api.engine.config.EngineOptions;
import me.whereareiam.anvil.api.exception.scenario.ScenarioValidationException;
import me.whereareiam.anvil.api.java.model.JavaRequirement;
import me.whereareiam.anvil.api.java.model.JavaSelection;
import me.whereareiam.anvil.api.java.model.JavaSource;
import me.whereareiam.anvil.api.process.model.MinecraftProcess;
import me.whereareiam.anvil.api.scenario.model.AnvilScenario;
import me.whereareiam.anvil.api.version.type.SupportLevel;
import me.whereareiam.anvil.api.version.type.SupportPolicy;
import me.whereareiam.anvil.platform.api.PlatformJavaSource;
import me.whereareiam.anvil.platform.api.PlatformProvider;
import me.whereareiam.anvil.platform.api.exception.PlatformException;
import me.whereareiam.anvil.platform.planning.java.JavaRefusal.JavaAsk;
import me.whereareiam.anvil.platform.planning.version.JavaCompatibility;
import me.whereareiam.anvil.platform.planning.version.PlatformVersionsCatalog;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.PrintStream;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.TreeMap;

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
public final class JavaRequirementPlanner {
	private final EngineOptions options;
	private final JavaSelection defaults;
	private final Map<String, PlatformProvider> providers;
	private final PlatformJavaSource sources;
	private final PlatformVersionsCatalog catalog = new PlatformVersionsCatalog();
	private final JavaRefusal refusal;
	private final JavaSupportAssessment assessment;

	/**
	 * Creates a planner for one engine's providers.
	 *
	 * @param options engine options supplying the default Java selection and support policy
	 * @param providers installed platform providers keyed by platform identifier
	 * @param sources the versions of declared Java sources
	 * @param diagnostics stream receiving information and warning lines
	 */
	public JavaRequirementPlanner(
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
		this.refusal = new JavaRefusal(this.providers, catalog);
		this.assessment = new JavaSupportAssessment(diagnostics);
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
	public @NotNull PlannedJava plan(@NotNull AnvilScenario scenario, @NotNull MinecraftProcess declaration) {
		JavaSelection selection = declaration.javaSelection()
				.withDefaults(scenario.javaSelection())
				.withDefaults(defaults);
		JavaSubject subject = subject(scenario, declaration);
		refuseUnsupportedVersion(subject);

		JavaRange range = range(subject);
		SupportPolicy policy = scenario.supportPolicy() == null ? options.supportPolicy() : scenario.supportPolicy();
		int java = java(scenario, subject, selection, range, policy);
		SupportLevel level = assessment.assess(subject, range, java, policy);

		return planned(selection, range, java, level);
	}

	private JavaSubject subject(AnvilScenario scenario, MinecraftProcess declaration) {
		PlatformProvider provider = providers.get(declaration.platform());
		try {
			return new JavaSubject(declaration, provider, catalog.versions(provider), provider.platformVersion(declaration),
					origin(scenario, declaration));
		} catch (PlatformException invalid) {
			throw new ScenarioValidationException("Process '" + declaration.name() + "': " + invalid.getMessage(), invalid);
		}
	}

	private static void refuseUnsupportedVersion(JavaSubject subject) {
		if (subject.versionLevel() != SupportLevel.UNSUPPORTED) return;

		throw new ScenarioValidationException("Process '" + subject.name() + "': " + subject.label()
				+ " is UNSUPPORTED; it is older than the first version Anvil supports for this platform ("
				+ subject.versions().firstVersion() + ").");
	}

	private JavaRange range(JavaSubject subject) {
		JavaCompatibility row = subject.versions().javaCompatibility(subject.version()).orElseThrow();
		if (subject.provider().platformAgent() == null) return new JavaRange(row, null);

		Integer agent = subject.versions().agentMinimumJava();
		if (agent != null) return new JavaRange(row, agent);

		throw new ScenarioValidationException("Process '" + subject.name() + "': platform '" + subject.provider().id()
				+ "' installs an Anvil agent, but its version data declares no [agent] minimumJava.");
	}

	/**
	 * Returns the Java the process runs: the one it requests, else the one declared as its source, else the
	 * platform's default, refusing a requested or declared Java the platform does not run.
	 */
	private int java(
			AnvilScenario scenario,
			JavaSubject subject,
			JavaSelection selection,
			JavaRange range,
			SupportPolicy policy
	) {
		Integer requested = requested(subject, selection.requirement());
		if (requested != null) {
			refusal.refuseUnsupported(subject, range, requested, policy, new JavaAsk("requests Java " + requested
					+ " (" + subject.requestedBy() + ")", "Remove the Java requirement", subject.overrideHint()));

			return requested;
		}

		Integer declared = declared(selection.source());
		if (declared == null) return preferred(subject, range);

		refusal.refuseUnsupported(subject, range, declared, policy, new JavaAsk("runs the Java declared as its source ("
				+ sourceOrigin(scenario, subject.declaration()) + "), which is Java " + declared, "Point the Java source at Java "
				+ range.preferred() + " or remove it", sourceHint(scenario, subject.declaration())));

		return declared;
	}

	private static PlannedJava planned(JavaSelection selection, JavaRange range, int java, SupportLevel level) {
		JavaSelection planned = selection.toBuilder()
				.requirement(selection.requirement().toBuilder().featureVersion(java).build())
				.build();
		boolean bypass = range.row().exceedsMaximum(java);
		List<String> arguments = bypass ? List.of("-D" + range.row().maximumBypassProperty() + "=true") : List.of();

		return new PlannedJava(planned, arguments, level);
	}

	private static String origin(AnvilScenario scenario, MinecraftProcess declaration) {
		if (declaration.javaSelection().requirement() != null) return "process '" + declaration.name() + "'";
		if (scenario.javaSelection().requirement() != null) return "scenario '" + scenario.name() + "'";

		return "the engine Java selection";
	}

	private static @Nullable Integer requested(JavaSubject subject, JavaRequirement requirement) {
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

	private static @Nullable Integer releaseFeature(String release) {
		try {
			return Runtime.Version.parse(release).feature();
		} catch (IllegalArgumentException invalid) {
			return null;
		}
	}

	private static int preferred(JavaSubject subject, JavaRange range) {
		if (range.defaultFits()) return range.preferred();

		JavaCompatibility row = range.row();
		String bypass = row.maximumBypassProperty() == null ? "" : " Request Java " + range.preferred()
				+ " explicitly to run it above the maximum with -D" + row.maximumBypassProperty() + "=true.";
		throw new ScenarioValidationException("Process '" + subject.name() + "': " + subject.label() + " runs at most Java "
				+ row.maximum() + ", but the Anvil agent installed into " + subject.provider().id() + " requires Java "
				+ range.agentMinimum() + " or newer, so no LTS release runs both by default." + bypass);
	}
}

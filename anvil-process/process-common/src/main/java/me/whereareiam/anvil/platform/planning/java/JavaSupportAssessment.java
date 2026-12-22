package me.whereareiam.anvil.platform.planning.java;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.api.exception.scenario.ScenarioValidationException;
import me.whereareiam.anvil.api.version.model.MinecraftVersion;
import me.whereareiam.anvil.api.version.type.SupportLevel;
import me.whereareiam.anvil.api.version.type.SupportPolicy;
import me.whereareiam.anvil.platform.planning.version.PlatformVersions;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.PrintStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Assesses a process's support level, the weakest of its platform version's and its Java's, against the support
 * policy: a level the policy refuses fails planning with the reasons and a remedy, any other level below verified is
 * reported as an {@code [Anvil] Info} or {@code [Anvil] Warning} line.
 */
@RequiredArgsConstructor
final class JavaSupportAssessment {
	private final @NotNull PrintStream diagnostics;

	/**
	 * Assesses a process running a Java its platform accepts.
	 *
	 * @param subject the process
	 * @param range the Java its platform version accepts
	 * @param java the Java it runs
	 * @param policy the support policy in force
	 * @return the assessed support level
	 * @throws ScenarioValidationException when the policy refuses the level
	 */
	@NotNull
	SupportLevel assess(@NotNull JavaSubject subject, @NotNull JavaRange range, int java, @NotNull SupportPolicy policy) {
		SupportLevel versionLevel = subject.versionLevel();
		boolean bypass = range.row().exceedsMaximum(java);
		SupportLevel level = versionLevel.weakest(javaLevel(subject.versions(), subject.version(), java, bypass));
		List<String> reasons = reasons(subject, range, java, bypass);
		if (!policy.permits(level))
			throw new ScenarioValidationException("Process '" + subject.name() + "': " + subject.label() + " on Java "
					+ java + " is " + level + ": " + String.join("; ", reasons) + ". The " + policy
					+ " support policy refuses " + level + " processes; " + remedy(subject, range, bypass) + ".");

		report(subject, java, level, bypass, reasons);

		return level;
	}

	/**
	 * Returns the support level of a Java on a platform version: verified when the live matrix verifies it, untested
	 * when it runs above the maximum through the bypass, else compatible.
	 *
	 * @param versions the platform's version data
	 * @param version the platform version, or null when unknown
	 * @param java the Java
	 * @param bypass whether the Java runs above the maximum through the bypass
	 * @return the Java's support level
	 */
	static @NotNull SupportLevel javaLevel(
			@NotNull PlatformVersions versions,
			@Nullable MinecraftVersion version,
			int java,
			boolean bypass
	) {
		if (versions.verifiedJava(version).contains(java)) return SupportLevel.VERIFIED;
		if (bypass) return SupportLevel.UNTESTED;

		return SupportLevel.COMPATIBLE;
	}

	private List<String> reasons(JavaSubject subject, JavaRange range, int java, boolean bypass) {
		List<String> reasons = new ArrayList<>();
		if (subject.version() == null)
			reasons.add("the " + subject.provider().id() + " distribution carries no version Anvil can assess");
		versionReason(subject).ifPresent(reasons::add);
		javaReason(subject, range, java, bypass).ifPresent(reasons::add);

		return reasons;
	}

	/**
	 * Tells why the version's own support level is below verified.
	 */
	private static Optional<String> versionReason(JavaSubject subject) {
		return switch (subject.versionLevel()) {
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
	private static Optional<String> javaReason(JavaSubject subject, JavaRange range, int java, boolean bypass) {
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

		return Optional.of("Java " + java + " is inside the accepted range (" + range.bounds() + ") but " + verifiedJava);
	}

	private static String remedy(JavaSubject subject, JavaRange range, boolean bypass) {
		List<String> advice = new ArrayList<>();
		if (subject.versionLevel() == SupportLevel.UNTESTED) advice.add("use a version Anvil knows");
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

	private void report(JavaSubject subject, int java, SupportLevel level, boolean bypass, List<String> reasons) {
		if (level == SupportLevel.VERIFIED && !bypass) return;

		String prefix = level == SupportLevel.UNTESTED ? "[Anvil] Warning: " : "[Anvil] Info: ";
		String suffix = level == SupportLevel.UNTESTED ? " The STRICT support policy refuses this process." : "";
		diagnostics.println(prefix + "process '" + subject.name() + "' runs " + subject.label() + " on Java " + java
				+ " (" + level + "): " + String.join("; ", reasons) + "." + suffix);
	}

	private static String javaList(Set<Integer> versions) {
		return versions.stream().sorted().map(String::valueOf).collect(Collectors.joining(", "));
	}
}

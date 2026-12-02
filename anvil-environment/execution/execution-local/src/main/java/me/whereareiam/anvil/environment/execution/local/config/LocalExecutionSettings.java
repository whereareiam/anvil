package me.whereareiam.anvil.environment.execution.local.config;

import lombok.Builder;
import lombok.Singular;
import lombok.Value;
import me.whereareiam.anvil.api.model.java.JavaArchive;
import me.whereareiam.anvil.api.model.java.JavaRequirement;
import me.whereareiam.anvil.api.model.java.JavaSource;
import me.whereareiam.anvil.api.model.java.local.LocalJavaHome;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.nio.file.Path;
import java.util.Map;

/**
 * Local-execution Java sources keyed by {@code <distribution>:<feature>}, such as
 * {@code default:17} or {@code temurin:21}. Requirements without a distribution use the
 * {@code default} key. A process that declares its own source ignores these settings.
 */
@Value
@Builder
public class LocalExecutionSettings {
	/**
	 * Java homes keyed by {@code <distribution>:<feature>}.
	 */
	@NotNull @Singular("javaHome") Map<String, Path> javaHomes;

	/**
	 * Verified JDK archives keyed by {@code <distribution>:<feature>}.
	 */
	@NotNull @Singular("javaArchive") Map<String, JavaArchive> javaArchives;

	/**
	 * Returns the Java source configured for a requirement: its Java home when one is mapped, else its archive.
	 *
	 * @param requirement planned Java requirement
	 * @return configured source, or null when neither a home nor an archive is mapped to the requirement's key
	 */
	public @Nullable JavaSource source(@NotNull JavaRequirement requirement) {
		String key = key(requirement);
		Path home = javaHomes.get(key);

		if (home != null) return new LocalJavaHome(home);

		return javaArchives.get(key);
	}

	private String key(JavaRequirement requirement) {
		return (requirement.distribution() == null ? "default" : requirement.distribution())
				+ ":" + requirement.featureVersion();
	}
}

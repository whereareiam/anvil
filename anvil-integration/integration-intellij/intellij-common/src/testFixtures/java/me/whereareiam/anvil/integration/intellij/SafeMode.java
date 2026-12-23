package me.whereareiam.anvil.integration.intellij;

import com.intellij.ide.trustedProjects.TrustedProjects;
import com.intellij.openapi.project.Project;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * A project a test keeps in the IDE's safe mode until it trusts the project or closes this.
 *
 * <p>The IDE trusts every project while it runs tests, and since 2026.3 whatever a test said about its project. The
 * check is therefore on for as long as this is open, so the project is as untrusted as in a running IDE.</p>
 */
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
public final class SafeMode implements AutoCloseable {
	/**
	 * The platform's property that leaves projects untrusted in tests when it is {@code false}.
	 */
	private static final String TRUSTS_EVERY_PROJECT = "idea.trust.headless.disabled";

	private final @NotNull Project project;
	private final @Nullable String trustedBefore;

	/**
	 * Puts a project in safe mode.
	 *
	 * @param project the test's project
	 * @return the safe mode, which the test closes
	 */
	public static @NotNull SafeMode enter(@NotNull Project project) {
		SafeMode safeMode = new SafeMode(project, System.setProperty(TRUSTS_EVERY_PROJECT, "false"));
		TrustedProjects.setProjectTrusted(project, false);

		return safeMode;
	}

	/**
	 * Trusts the project, as the user does in the IDE.
	 */
	public void trust() {
		TrustedProjects.setProjectTrusted(project, true);
	}

	@Override
	public void close() {
		trust();
		if (trustedBefore == null) {
			System.clearProperty(TRUSTS_EVERY_PROJECT);
			return;
		}

		System.setProperty(TRUSTS_EVERY_PROJECT, trustedBefore);
	}
}

package external.tooling;

import me.whereareiam.anvil.api.process.model.MinecraftProcess;
import me.whereareiam.anvil.api.process.model.MinecraftServer;
import me.whereareiam.anvil.platform.api.PlatformProvider;
import me.whereareiam.anvil.platform.api.distribution.model.ResolvedDistribution;
import me.whereareiam.anvil.platform.api.exception.PlatformException;
import me.whereareiam.anvil.platform.api.model.PlatformContext;
import org.jetbrains.annotations.NotNull;

import java.net.URL;
import java.util.regex.Pattern;

/**
 * Runs the test-process artifact through the normal execution and readiness lifecycle.
 * Its Java data lives in {@code fixture-tooling-versions.toml}.
 */
public final class FixturePlatform implements PlatformProvider {
	private static final URL VERSION_DATA = FixturePlatform.class.getResource("fixture-tooling-versions.toml");

	@Override public @NotNull String id() { return "fixture-tooling"; }
	@Override public @NotNull Class<? extends MinecraftProcess> configurationType() { return MinecraftServer.class; }
	@Override public @NotNull ResolvedDistribution resolve(@NotNull MinecraftProcess process, @NotNull PlatformContext context) {
		throw new PlatformException("fixture-tooling has no remote builds; declare the Gradle-built process fixture as an artifact");
	}
	@Override public void configure(@NotNull MinecraftProcess process, @NotNull PlatformContext context) { }
	@Override public @NotNull Pattern readinessPattern() { return Pattern.compile("READY"); }
	@Override public @NotNull URL versionData() { return VERSION_DATA; }
}

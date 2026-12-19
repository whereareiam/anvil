package me.whereareiam.anvil.platform.bungeecord;

import me.whereareiam.anvil.api.model.process.MinecraftProxy;
import me.whereareiam.anvil.api.type.BuildSelector;
import me.whereareiam.anvil.platform.api.exception.PlatformException;
import me.whereareiam.anvil.platform.api.model.PlatformContext;
import me.whereareiam.anvil.platform.api.model.ResolvedDistribution;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Resolves a local BungeeCord JAR or an explicitly selected Jenkins build.
 */
final class BungeeCordDistributionResolver {
	ResolvedDistribution resolve(MinecraftProxy proxy, PlatformContext context) {
		var distribution = proxy.distribution();
		if (distribution.isLocal()) {
			Path jar = distribution.localJar().toAbsolutePath().normalize();
			if (!Files.isRegularFile(jar)) throw new PlatformException("BungeeCord JAR does not exist: " + jar);

			return ResolvedDistribution.builder().jar(context.artifactSource().store(jar)).description("local BungeeCord").build();
		}
		BuildSelector build = distribution.build();
		if (build == null) throw new PlatformException("BungeeCord build is required for a remote distribution");

		String selected = switch (build) {
			case BuildSelector.Latest latest -> "lastStableBuild";
			case BuildSelector.Build pinned -> pinned.id();
		};
		URI uri = URI.create("https://ci.md-5.net/job/BungeeCord/" + selected
				+ "/artifact/bootstrap/target/BungeeCord.jar");
		Path destination = context.cacheDirectory().resolve("distributions/bungeecord")
				.resolve(build.toString()).resolve("BungeeCord.jar");

		Path jar = context.artifactSource().obtain(uri, destination, distribution.sha256());

		return ResolvedDistribution.builder().jar(jar).description("BungeeCord build " + build).build();
	}
}

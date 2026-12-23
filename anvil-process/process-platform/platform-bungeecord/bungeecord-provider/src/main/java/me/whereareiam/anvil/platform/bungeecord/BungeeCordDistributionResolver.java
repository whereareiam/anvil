package me.whereareiam.anvil.platform.bungeecord;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import me.whereareiam.anvil.api.process.model.Distribution;
import me.whereareiam.anvil.api.process.model.MinecraftProxy;
import me.whereareiam.anvil.api.process.type.BuildSelector;
import me.whereareiam.anvil.platform.BuildNumber;
import me.whereareiam.anvil.platform.api.distribution.model.RemoteDistribution;
import me.whereareiam.anvil.platform.api.exception.PlatformException;
import me.whereareiam.anvil.platform.api.model.PlatformContext;

import java.io.IOException;
import java.net.URI;

/**
 * Finds BungeeCord builds among the releases SpigotMC publishes on GitHub.
 *
 * <p>Every build from {@value #FIRST_RELEASED_BUILD} on is a GitHub release tagged {@code build/b<number>} whose
 * {@code BungeeCord.jar} carries its modules, such as {@code cmd_list}. Earlier builds lived only on md-5's Jenkins,
 * which now refuses automated clients, and fetched their modules from it as the proxy started, so they can neither
 * be downloaded nor run complete.</p>
 */
final class BungeeCordDistributionResolver {
	static final int FIRST_RELEASED_BUILD = 2112;
	static final String RELEASES = "https://github.com/SpigotMC/BungeeCord/releases/download/build/b";
	static final String LATEST = "https://api.github.com/repos/SpigotMC/BungeeCord/releases/latest";

	private static final String NAME = "BungeeCord";
	private static final String JAR = "BungeeCord.jar";
	private static final String TAG = "build/b";
	private static final String DIGEST = "sha256:";

	private final ObjectMapper mapper = new ObjectMapper();

	void validate(MinecraftProxy proxy) {
		var distribution = proxy.distribution();
		if (distribution.isLocal() || distribution.isArtifact()) return;

		BuildSelector selector = selector(distribution);
		if (selector instanceof BuildSelector.Build pinned) released(pinned.id());
	}

	RemoteDistribution locate(MinecraftProxy proxy, PlatformContext context) throws IOException {
		Release release = switch (selector(proxy.distribution())) {
			case BuildSelector.Latest latest -> latest(context);
			case BuildSelector.Build pinned -> new Release(released(pinned.id()), null);
		};

		return RemoteDistribution.builder()
				.uri(URI.create(RELEASES + release.build() + "/" + JAR))
				.destination(context.cacheDirectory().resolve("distributions/bungeecord")
						.resolve(Integer.toString(release.build())).resolve(JAR))
				.sha256(release.sha256())
				.description("BungeeCord build " + release.build())
				.build();
	}

	private BuildSelector selector(Distribution distribution) {
		BuildSelector selector = distribution.build();
		if (selector == null) throw new PlatformException("BungeeCord build is required for a remote distribution");

		return selector;
	}

	private Release latest(PlatformContext context) throws IOException {
		JsonNode release = mapper.readTree(context.artifactSource().read(URI.create(LATEST)));
		String tag = release.path("tag_name").asText();
		if (!tag.startsWith(TAG)) throw new PlatformException("The latest BungeeCord release has an unexpected tag: " + tag);

		int build = BuildNumber.parse(NAME, tag.substring(TAG.length()));
		for (JsonNode asset : release.path("assets")) {
			if (!JAR.equals(asset.path("name").asText())) continue;

			String digest = asset.path("digest").asText();
			String sha256 = digest.startsWith(DIGEST) ? digest.substring(DIGEST.length()) : null;
			return new Release(build, sha256);
		}
		throw new PlatformException("BungeeCord release " + tag + " has no " + JAR);
	}

	/**
	 * Returns the number of a pinned build that has a GitHub release.
	 */
	private int released(String id) {
		int build = BuildNumber.parse(NAME, id);
		if (build < FIRST_RELEASED_BUILD)
			throw new PlatformException("BungeeCord build " + build + " predates the GitHub releases, which begin at build "
					+ FIRST_RELEASED_BUILD + "; earlier builds download their modules from md-5's Jenkins, which refuses "
					+ "automated clients. Select build " + FIRST_RELEASED_BUILD + " or later");

		return build;
	}

	/**
	 * One published build: its number, and the checksum GitHub reports for its JAR, when it was read.
	 */
	private record Release(int build, String sha256) {
	}
}

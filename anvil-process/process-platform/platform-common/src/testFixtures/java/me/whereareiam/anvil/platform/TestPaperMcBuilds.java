package me.whereareiam.anvil.platform;

import org.jetbrains.annotations.NotNull;

import java.net.URI;

/**
 * The builds of one version of a PaperMC project, addressed and described as Fill, PaperMC's download service, does it,
 * for the tests of the resolver that asks for them and of the providers that use it. A test scripts the addresses and
 * documents it needs on its {@code TestPlatformArtifactSource}.
 *
 * <pre>{@code
 * TestPaperMcBuilds builds = new TestPaperMcBuilds("paper", "1.21.11");
 * TestPlatformArtifactSource artifacts = new TestPlatformArtifactSource()
 *         .document(builds.address("133"), builds.document(133))
 *         .artifact(builds.jar(133), "jar");
 * }</pre>
 */
public final class TestPaperMcBuilds {
	/**
	 * The SHA-256 every document names for the JAR of its build.
	 */
	public static final String CHECKSUM = "2b1e11c038d4ea44d7932c3bbd00c41b120f7e5b7824dd008fdc4dd18e5e8db1";

	private final String project;
	private final String version;

	/**
	 * Describes the builds of a version.
	 *
	 * @param project Fill's identifier of the project, such as {@code paper}
	 * @param version version of the project
	 */
	public TestPaperMcBuilds(@NotNull String project, @NotNull String version) {
		this.project = project;
		this.version = version;
	}

	/**
	 * Returns the address of the version's list of builds, which grows with every new one.
	 *
	 * @return address of the list
	 */
	public @NotNull URI list() {
		return URI.create("https://fill.papermc.io/v3/projects/" + project + "/versions/" + version + "/builds");
	}

	/**
	 * Returns the address of one build's document.
	 *
	 * @param build number of the build, or {@code latest}
	 * @return address of the document
	 */
	public @NotNull URI address(@NotNull String build) {
		return URI.create(list() + "/" + build);
	}

	/**
	 * Returns the document of a build, whose JAR is named {@code <project>-<version>-<build>.jar}.
	 *
	 * @param build number of the build
	 * @return JSON document
	 */
	public @NotNull String document(int build) {
		return """
				{"id": %d, "channel": "STABLE", "downloads": {"server:default": {
				  "name": "%s",
				  "checksums": {"sha256": "%s"},
				  "url": "%s"
				}}}
				""".formatted(build, file(build), CHECKSUM, jar(build));
	}

	/**
	 * Returns the address a build's document names for its JAR.
	 *
	 * @param build number of the build
	 * @return address of the JAR
	 */
	public @NotNull URI jar(int build) {
		return URI.create("https://fill-data.papermc.io/v1/objects/" + CHECKSUM + "/" + file(build));
	}

	private String file(int build) {
		return project + "-" + version + "-" + build + ".jar";
	}
}

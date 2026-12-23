---
title: Distributions and configuration
description: Locate immutable builds and write configuration that preserves user assets.
---

Implement the search for a build and the configuration as focused collaborators within your provider
artifact. The provider's public entry point delegates to them. This makes selector and file-format
behavior testable without launching Minecraft.

## Validate before provisioning

`validateDistribution(MinecraftProcess)` must perform no downloads or process execution. Validate
provider-specific selectors here so an invalid declaration fails before startup. The default
implementation accepts local and named artifacts and requires a build identifier for remote ones,
whatever the identifier says. A provider whose builds are numbers checks them with
`BuildNumber.parse("Example", id)` from `me.whereareiam.anvil:platform-common`, and a provider that selects a JAR by
its content requires a SHA-256. How a SHA-256 is written needs no check: Anvil refuses one that does not have 64
hexadecimal digits for every platform, before it asks the provider.

Automated scenarios need an immutable build or content pin. For example, Spigot's provider uses
GetBukkit JARs selected with `Distribution.pinned(version, sha256)`. Do not silently replace a pin or
turn a missing cached artifact into an unpinned download. The latest build, `Distribution.latest(version)`,
whose selector is `BuildSelector.Latest`, is limited to manual scenarios.
Local and named server artifacts also need their declared Minecraft version for native-client
validation.

## Locate the JAR of a remote build

`locate` says where the JAR of the declared build is and downloads nothing. This provider's builds have one address
each, and its publisher names no SHA-256 for them:

```java
@Override
public @NotNull RemoteDistribution locate(@NotNull MinecraftProcess process, @NotNull PlatformContext context) {
	if (!(process.distribution().build() instanceof BuildSelector.Build build))
		throw new PlatformException("Example requires an exact build");

	return RemoteDistribution.builder()
			.uri(URI.create("https://example.org/builds/" + build.id() + "/example.jar"))
			.destination(context.cacheDirectory().resolve("distributions/example").resolve(build.id()).resolve("example.jar"))
			.description("Example build " + build.id())
			.build();
}
```

Give each build a `destination` of its own below the cache root, because later runs use the file that is there. Failures
name the build by its `description`. When the publisher names a SHA-256 for the build, add it as `.sha256(...)`. Anvil
then downloads the JAR, unless the cache holds it, and checks it:

| The declaration names | The publisher names | What happens |
|---|---|---|
| nothing | nothing | The JAR is used without a check |
| nothing | a SHA-256 | The JAR must have the published SHA-256 |
| a SHA-256 | nothing, or the same one | The JAR must have the declared SHA-256 |
| a SHA-256 | another one | Preparation fails before the download, and the message names both |

If the publisher keeps the SHA-256 in a document of its own, read that document only when
`process.distribution().sha256()` is `null`, as NeoForge's provider does. An offline run whose declaration names one
then needs no kept copy of the document.

`PlatformContext` provides a `PlatformArtifactSource`, cache root, the process's `files`, and
scenario values. Read the publisher's catalog through `artifactSource`, so offline policy and refreshes
apply to it. The source belongs to `platform-api`; the provider does not need an artifact-acquisition or
cache API dependency.

`artifactSource.read(uri)` keeps a document until a run with `anvil.refresh=true`, whatever its age. Read a
pinned build from a document of its own, such as the one PaperMC serves per build: a kept list of builds lacks
every build that came out after it. A document that the vendor does not have, or that an offline run finds no
kept copy of, fails with a `ProvisioningException`. Report it as a `PlatformException` that names the version and
build of the declaration.

For a project that PaperMC publishes, `PaperMcDistributionResolver` from `me.whereareiam.anvil:platform-common` does
all of this, as in Anvil's Paper and Velocity providers. Give it PaperMC's identifier of the project and the name its
messages use, and let it check the declaration as well:

```java
private final PaperMcDistributionResolver distributions = new PaperMcDistributionResolver("folia", "Folia");

@Override
public void validateDistribution(@NotNull MinecraftProcess process) {
	distributions.validate(process.distribution());
}

@Override
public @NotNull RemoteDistribution locate(@NotNull MinecraftProcess process, @NotNull PlatformContext context) throws IOException {
	return distributions.locate(process.distribution(), context);
}
```

## Install the server with an installer

A platform whose vendor ships an installer instead of a server JAR locates the installer, and overrides
`executable(process, jar, context)`. It receives the JAR that Anvil checked, installs the server through
`artifactSource.install(destination, command)`, and returns what to launch. A `PlatformInstallerCommand` describes how
to run the installer; the provider does not start it itself. `serverDirectory` stands for your choice of a directory
below the cache root. An installed server stays there, whichever installer made it, so name the directory after the
build and, when the declaration names a SHA-256, after that as well:

```java
@Override
public @NotNull Path executable(@NotNull MinecraftProcess process, @NotNull Path jar, @NotNull PlatformContext context) {
	Path server = serverDirectory(process, context);
	context.artifactSource().install(server, PlatformInstallerCommand.builder()
			.name("NeoForge installer")
			.installer(jar)
			.argument("--install-server").argument(PlatformInstallerCommand.STAGING)
			.argument("--server-starter")
			.product("server.jar")
			.build());

	return server.resolve("server.jar");
}
```

The source runs `java -jar` on the installer in an empty staging directory, which `PlatformInstallerCommand.STAGING`
stands for among the arguments, and publishes it at `destination` only when the installer exits successfully and
has written its `product`, so an existing destination is a complete installation. Scenarios that prepare one
destination at once, in one JVM or in several sharing the cache, run the installer once; the others wait and receive
the published directory. The installer's output is kept in `<destination>-install.log`, and a failed, timed-out or
incomplete installation fails with the last 40 lines of that output, so the reason reaches a CI log even when the
cache is discarded with the build. Offline, only an installation made before can be used. Installations run only on
the workbench in the engine's own JVM. NeoForge's provider installs its server this way.

## Run a local JAR

`locate` is asked for remote builds only. For `Distribution.local(path)` and for a named artifact, Anvil checks
that the file exists and has the SHA-256 that the declaration names, if it names one. It then hands the file to the
workbench that runs the process, and launches it as it is. Both failures read the same on every platform and name the
process.

`executable` receives such a JAR as well, where the workbench keeps it, so a platform with an installer installs a local
one the same way. A local installer has no build to name its directory after: use its content,
`Sha256.of(process.distribution().localJar())`, as NeoForge's provider does.

## Preserve unrelated configuration

Write provider-generated files through the supplied `files`, with workspace-relative paths such as
`config/paper-global.yml`: the workbench running the process may keep its workspace on another machine, so a
provider never writes through a local path.

The context supplies the allocated bind address and port, translated process addresses, EULA state,
and negotiated forwarding configuration. These values own the runtime settings in generated files.
Parse the platform's format, update the relevant structure, and preserve unrelated user values.

Test a prepared configuration containing custom settings. After `configure`, verify both that the
custom settings survive and that stale runtime ports, forwarding secrets, or EULA values have been
replaced. String append operations are unsuitable for formats where duplicate or nested keys can
change the result.

## Declare reusable caches

`defaultCaches(process)` returns cache paths that are safe to reuse for compatible distributions.
Scenarios can replace a default by declaring the same path or disable it with `CachePolicy.DISABLED`.
Keep generated application state out of a default cache unless reusing it has a clear compatibility
contract. See [Workspaces](../../../building-blocks/environments/workspaces/index.md) for the consumer controls.

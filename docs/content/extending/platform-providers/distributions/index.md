---
title: Distributions and configuration
description: Resolve immutable executables and write configuration that preserves user assets.
---

Implement distribution resolution and configuration as focused collaborators within your provider
artifact. The provider's public entry point delegates to them. This makes selector and file-format
behavior testable without launching Minecraft.

## Validate before provisioning

`validateDistribution(MinecraftProcess)` must perform no downloads or process execution. Validate
provider-specific selectors here so an invalid declaration fails before startup. The default
implementation accepts local and named artifacts and requires a build identifier for remote ones,
whatever the identifier says. A provider whose builds are numbers checks them with
`BuildNumber.parse("Example", id)` from `me.whereareiam.anvil:platform-common`, and a
checksum-pinned provider must validate its checksum rules explicitly.

Automated scenarios need an immutable build or content pin. For example, Spigot's provider uses
GetBukkit JARs selected with `Distribution.pinned(version, sha256)`. Do not silently replace a pin or
turn a missing cached artifact into an unpinned download. The latest build, `Distribution.latest(version)`,
whose selector is `BuildSelector.Latest`, is limited to manual scenarios.
Local and named server artifacts also need their declared Minecraft version for native-client
validation.

## Resolve through the supplied context

`PlatformContext` provides a `PlatformArtifactSource`, cache root, the process's `files`, and
scenario values. Obtain remote content through `artifactSource` so offline policy and integrity
checks apply to distribution artifacts and catalog metadata. The source belongs to `platform-api`;
the provider does not need an artifact-acquisition or cache API dependency.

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
public @NotNull ResolvedDistribution resolve(@NotNull MinecraftProcess process, @NotNull PlatformContext context) throws IOException {
	return distributions.resolve(process.distribution(), context);
}
```

A platform whose vendor ships an installer instead of a server JAR obtains the installer JAR and describes how to
run it with a `PlatformInstallerCommand`, then installs through `artifactSource.install(destination, command)`. The
provider does not start the installer itself:

```java
artifactSource.install(serverDirectory, PlatformInstallerCommand.builder()
		.name("NeoForge installer")
		.installer(installerJar)
		.argument("--install-server").argument(PlatformInstallerCommand.STAGING)
		.argument("--server-starter")
		.product("server.jar")
		.build());
```

The source runs `java -jar` on the installer in an empty staging directory, which `PlatformInstallerCommand.STAGING`
stands for among the arguments, and publishes it at `destination` only when the installer exits successfully and
has written its `product`, so an existing destination is a complete installation. Scenarios that prepare one
destination at once, in one JVM or in several sharing the cache, run the installer once; the others wait and receive
the published directory. The installer's output is kept in `<destination>-install.log`, and a failed, timed-out or
incomplete installation fails with the last 40 lines of that output, so the reason reaches a CI log even when the
cache is discarded with the build. Offline, only an installation made before can be used. Installations run only on
the workbench in the engine's own JVM. NeoForge's provider installs its server this way.

Return `ResolvedDistribution` with the executable JAR and a description that identifies the selected
distribution. Use exact artifact paths; do not guess another module's `build/libs` output. Write
provider-generated files through the supplied `files`, with workspace-relative paths such as
`config/paper-global.yml`: the workbench running the process may keep its workspace on another machine, so a
provider never writes through a local path.

## Run a local JAR

`resolve` is asked for remote builds only. For `Distribution.local(path)` and for a named artifact, Anvil checks
that the file exists, hands it to the workbench that runs the process, and launches it as it is. A missing file
fails with the same message on every platform, and it names the process.

Override `resolveLocal(process, jar, context)` only when such a JAR is not the server or proxy itself. It receives
the JAR where the workbench keeps it and returns what to launch instead. NeoForge's provider passes the JAR to
`artifactSource.install`, because a local NeoForge distribution is an installer, and returns the server it installs.

## Preserve unrelated configuration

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

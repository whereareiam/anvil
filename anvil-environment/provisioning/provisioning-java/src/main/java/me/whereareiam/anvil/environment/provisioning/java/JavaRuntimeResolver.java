package me.whereareiam.anvil.environment.provisioning.java;

import me.whereareiam.anvil.api.exception.JavaVersionMismatchException;
import me.whereareiam.anvil.api.exception.ProvisioningException;
import me.whereareiam.anvil.api.java.local.model.LocalJavaExecutable;
import me.whereareiam.anvil.api.java.local.model.LocalJavaHome;
import me.whereareiam.anvil.api.java.model.JavaArchive;
import me.whereareiam.anvil.api.java.model.JavaRequirement;
import me.whereareiam.anvil.api.java.model.JavaSource;
import me.whereareiam.anvil.environment.provisioning.java.api.JavaPackageSource;
import me.whereareiam.anvil.environment.provisioning.java.api.JavaProvisioner;
import me.whereareiam.anvil.environment.provisioning.java.api.installatiion.JavaInstallationAccess;
import me.whereareiam.anvil.environment.provisioning.java.api.installatiion.JavaInstallationStorage;
import me.whereareiam.anvil.environment.provisioning.java.api.model.JavaInstallation;
import me.whereareiam.anvil.environment.provisioning.java.distribution.FoojayJavaCatalog;
import me.whereareiam.anvil.environment.provisioning.java.distribution.GraalVmDistribution;
import me.whereareiam.anvil.environment.provisioning.java.distribution.JavaDistributionDescriptor;
import me.whereareiam.anvil.environment.provisioning.java.distribution.TemurinDistribution;
import me.whereareiam.anvil.environment.provisioning.java.installation.JavaArchiveInstaller;
import me.whereareiam.anvil.environment.provisioning.java.installation.JavaExecutables;
import me.whereareiam.anvil.environment.provisioning.java.installation.JavaInstallationInspector;
import me.whereareiam.anvil.environment.provisioning.java.installation.JavaPlatform;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Resolves one process Java requirement to a verified executable of exactly its feature version.
 * Local homes, user archives, current installations, and catalog packages are separate sources;
 * this class coordinates their order and owns the resulting cache identity.
 */
public final class JavaRuntimeResolver implements JavaProvisioner {
	private final @NotNull Path root;
	private final @NotNull JavaPackageSource packages;
	private final @NotNull JavaInstallationStorage storage;
	private final boolean download;
	private final boolean refresh;
	private final @NotNull FoojayJavaCatalog catalog;
	private final @NotNull JavaInstallationInspector inspector;

	/**
	 * Prepares Java installations using borrowed artifact acquisition and cache services.
	 *
	 * @param root shared cache directory containing archives and installations
	 * @param packages verified Java archives and catalog documents
	 * @param storage exclusive access to prepared Java installations
	 * @param download whether missing Java installations may be downloaded
	 * @param refresh whether catalog selections are looked up again, which only happens while downloads are allowed
	 */
	public JavaRuntimeResolver(
			@NotNull Path root,
			@NotNull JavaPackageSource packages,
			@NotNull JavaInstallationStorage storage,
			boolean download,
			boolean refresh
	) {
		this.root = root;
		this.packages = packages;
		this.storage = storage;
		this.download = download;
		this.refresh = refresh;
		Map<String, JavaDistributionDescriptor> distributions = Map.of(
				"temurin", new TemurinDistribution(),
				"graalvm-community", new GraalVmDistribution()
		);

		this.catalog = new FoojayJavaCatalog(packages, distributions);
		this.inspector = new JavaInstallationInspector(distributions);
	}

	@Override
	public @NotNull JavaInstallation inspect(@NotNull String properties, @NotNull Path executable) {
		return inspector.inspect(properties, executable);
	}

	@Override
	public void validate(@NotNull JavaInstallation installation, @NotNull JavaRequirement requirement) {
		inspector.validate(installation, requirement);
	}

	@Override
	public @NotNull Path resolve(@NotNull JavaRequirement selection, @Nullable JavaSource source) {
		int version = inspector.featureVersion(selection);

		return switch (source) {
			case LocalJavaHome home -> requireSource(JavaExecutables.atHome(home.home()), selection, version);
			case LocalJavaExecutable executable -> requireSource(executable.executable(), selection, version);
			case JavaArchive archive -> archive(archive, selection, version);
			case null, default -> automatic(selection, version);
		};
	}

	/**
	 * Finds Java without a declared source: the current JVM, then the {@code JAVA_<version>_HOME} variable, then the
	 * cache or a catalog download.
	 */
	private Path automatic(JavaRequirement selection, int version) {
		LocalCandidates candidates = LocalCandidates.of(JavaExecutables.current(), version);
		if (inspector.matches(candidates.current(), selection)) return candidates.current();

		Path variable = candidates.variableExecutable();
		if (variable != null && inspector.matches(variable, selection)) return variable;

		return installed(selection, version, candidates);
	}

	/**
	 * Returns the cached catalog installation of the selection, downloading and installing it when it is missing. A
	 * refresh looks the selection up again to replace that installation, so it changes nothing without downloads.
	 */
	private Path installed(JavaRequirement selection, int version, LocalCandidates candidates) {
		String distribution = selection.distribution() == null ? "temurin" : selection.distribution();
		JavaPlatform platform = JavaPlatform.current();
		String release = selection.release() == null ? "selected" : selection.release();
		if (!distribution.matches("[a-z0-9-]+") || !release.matches("[a-zA-Z0-9.+_-]+"))
			throw new ProvisioningException("Invalid Java distribution or release selector");

		Path installation = root.resolve("java").resolve(distribution).resolve(version + "-" + platform.key()).resolve(release);
		try (JavaInstallationAccess ignored = storage.acquire(installation)) {
			Path marker = installation.resolve("executable");
			Path cached = refresh && download ? null : cached(installation, marker);
			if (cached != null) return inspector.require(cached, selection).executable();

			if (!download)
				throw new ProvisioningException("No Java " + version + " installation matches " + selection
						+ ": " + candidates.describe() + ", and nothing is cached at " + installation + ". Set "
						+ candidates.variable() + " or enable downloads with anvil.java.download=true.");

			FoojayJavaCatalog.Package selected = catalog.select(distribution, version, selection.release(), platform);

			return install(selected, selection, installation, marker);
		} catch (IOException failure) {
			throw new ProvisioningException("Could not prepare Java " + selection, failure);
		}
	}

	/**
	 * Returns the executable an installation's marker names, or {@code null} when nothing usable is cached.
	 */
	private static @Nullable Path cached(Path installation, Path marker) throws IOException {
		if (!Files.isRegularFile(marker)) return null;

		Path executable = installation.resolve(Files.readString(marker));

		return Files.isExecutable(executable) ? executable : null;
	}

	private Path install(
			FoojayJavaCatalog.Package selected,
			JavaRequirement selection,
			Path installation,
			Path marker
	) throws IOException {
		Path archive = packages.archive(JavaArchive.builder().uri(selected.uri()).sha256(selected.sha256()).build(),
				root.resolve("java-archives").resolve(selected.sha256() + selected.extension()));
		Path contents = installation.resolve(selected.sha256());
		if (!Files.isDirectory(contents)) new JavaArchiveInstaller().install(archive, contents);

		Path executable = findJava(contents);
		inspector.require(executable, selection);
		Files.createDirectories(installation);
		Files.writeString(marker, installation.relativize(executable).toString());
		Files.writeString(installation.resolve("release.properties"),
				"source=" + selected.uri() + "\nsha256=" + selected.sha256() + "\n" + inspector.describe(executable));

		return executable;
	}

	@Override
	public @NotNull Optional<JavaInstallation> inspect(@NotNull JavaSource source) {
		if (source instanceof LocalJavaHome home) return Optional.of(inspector.installation(JavaExecutables.atHome(home.home())));
		if (source instanceof LocalJavaExecutable executable) return Optional.of(inspector.installation(executable.executable()));

		return Optional.empty();
	}

	/**
	 * Requires an explicitly declared local Java. Anvil uses nothing else while the source is declared, so a
	 * mismatch names the fixes in the declaration rather than the variables of the automatic lookup: planning runs the
	 * source's own version unless a Java version was requested, so a mismatch means the request and the source differ.
	 */
	private Path requireSource(Path executable, JavaRequirement selection, int version) {
		JavaInstallation installation = inspector.installation(executable);
		try {
			inspector.validate(installation, selection);
			return installation.executable();
		} catch (JavaVersionMismatchException mismatch) {
			throw new ProvisioningException(mismatch.getMessage() + "; request Java " + installation.featureVersion()
					+ " instead, point the Java source at Java " + version + ", or remove the source so Anvil uses "
					+ "JAVA_" + version + "_HOME, the cache or a download", mismatch);
		}
	}

	private Path archive(JavaArchive source, JavaRequirement selection, int version) {
		Path destination = root.resolve("java-sources").resolve(source.sha256()).resolve("jdk");
		try (JavaInstallationAccess ignored = storage.acquire(destination)) {
			Path executable = Files.isDirectory(destination) ? findJava(destination) : null;
			if (executable != null && Files.isExecutable(executable)) return requireArchive(executable, selection, source, version);

			if (!download) throw new ProvisioningException("Java archive is not cached and downloads are disabled: " + source.uri());

			Path archive = packages.archive(source, archivePath(source));
			new JavaArchiveInstaller().install(archive, destination);

			return requireArchive(findJava(destination), selection, source, version);
		} catch (IOException failure) {
			throw new ProvisioningException("Could not prepare Java archive " + source.uri(), failure);
		}
	}

	private Path requireArchive(Path executable, JavaRequirement selection, JavaArchive source, int version) {
		try {
			return inspector.require(executable, selection).executable();
		} catch (JavaVersionMismatchException mismatch) {
			throw new ProvisioningException(mismatch.getMessage() + "; point the Java archive source " + source.uri()
					+ " at a Java " + version + " package, or remove it so Anvil uses JAVA_" + version
					+ "_HOME, the cache or a download", mismatch);
		}
	}

	private Path archivePath(JavaArchive source) {
		String path = source.uri().getPath();
		String extension = path != null && path.toLowerCase(Locale.ROOT).endsWith(".zip") ? ".zip" : ".tar.gz";
		return root.resolve("java-archives").resolve(source.sha256() + extension);
	}

	private Path findJava(Path root) throws IOException {
		String filename = JavaExecutables.executableName(System.getProperty("os.name", ""));
		try (var files = Files.find(root, 8, (path, attributes) -> attributes.isRegularFile()
				&& path.getFileName().toString().equals(filename)
				&& path.getParent().endsWith("bin"))) {
			return files.findFirst()
					.orElseThrow(() -> new ProvisioningException("JDK archive contains no Java executable: " + root));
		}
	}

	/**
	 * The Java runtimes the automatic lookup tries on this machine before the cache: the current JVM and the one the
	 * {@code JAVA_<version>_HOME} variable names.
	 */
	private record LocalCandidates(Path current, String variable, @Nullable String environment) {
		static LocalCandidates of(Path current, int version) {
			String variable = "JAVA_" + version + "_HOME";

			return new LocalCandidates(current, variable, System.getenv(variable));
		}

		@Nullable Path variableExecutable() {
			return environment == null ? null : JavaExecutables.atHome(Path.of(environment));
		}

		/**
		 * Tells what the lookup found, for a failure that nothing matched.
		 */
		String describe() {
			return "the current JVM is Java " + Runtime.version().feature() + " (" + current + "), "
					+ (environment == null ? variable + " is not set" : variable + " points to " + environment
					+ ", which does not match");
		}
	}
}

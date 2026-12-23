package me.whereareiam.anvil.platform.api;

import me.whereareiam.anvil.platform.api.distribution.model.PlatformInstallerCommand;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * A {@link PlatformArtifactSource} that serves what a test scripts and records every request, for the tests of the
 * platform providers and of the planning that hands them the source. It reaches no network and runs no installer: a
 * read answers the document scripted for its URI, an obtain writes the artifact scripted for its URI to the
 * destination, and an install answers the destination when the test scripted it, without creating it. A URI scripted
 * to fail throws its failure instead. Any other request fails the test with an {@link AssertionError} that names it, so
 * a source nothing is scripted on asserts that the code under test needs no artifacts. A store keeps the file where it
 * is, as for a process on the engine's machine, unless the test scripted the workbench's copy of it.
 *
 * <pre>{@code
 * TestPlatformArtifactSource artifacts = new TestPlatformArtifactSource()
 *         .document(URI.create(installer + ".sha256"), checksum)
 *         .artifact(URI.create(installer), "installer");
 * provider.resolve(server, context(artifacts));
 * assertEquals(List.of(new TestPlatformArtifactSource.Read(URI.create(installer + ".sha256")), ...), artifacts.requests());
 * }</pre>
 */
public final class TestPlatformArtifactSource implements PlatformArtifactSource {
	private final Map<URI, String> documents = new ConcurrentHashMap<>();
	private final Map<URI, String> artifacts = new ConcurrentHashMap<>();
	private final Map<URI, RuntimeException> failures = new ConcurrentHashMap<>();
	private final Set<Path> installations = ConcurrentHashMap.newKeySet();
	private final Map<Path, Path> copies = new ConcurrentHashMap<>();
	private final List<Request> requests = new CopyOnWriteArrayList<>();

	/**
	 * Makes reads of a catalog document answer its content.
	 *
	 * @param uri the document
	 * @param content what a read of it returns
	 * @return this source
	 */
	public @NotNull TestPlatformArtifactSource document(@NotNull URI uri, @NotNull String content) {
		documents.put(uri, content);
		return this;
	}

	/**
	 * Makes obtaining an artifact write its content to the destination the caller asks for, creating its parents.
	 *
	 * @param uri the artifact
	 * @param content what the obtained file holds
	 * @return this source
	 */
	public @NotNull TestPlatformArtifactSource artifact(@NotNull URI uri, @NotNull String content) {
		artifacts.put(uri, content);
		return this;
	}

	/**
	 * Makes reading or obtaining a URI fail, as for a document its service does not have or one an offline run finds no
	 * kept copy of.
	 *
	 * @param uri the document or artifact
	 * @param failure what a request for it throws
	 * @return this source
	 */
	public @NotNull TestPlatformArtifactSource failure(@NotNull URI uri, @NotNull RuntimeException failure) {
		failures.put(uri, failure);
		return this;
	}

	/**
	 * Makes installing into a destination answer it, as a cache that holds or installs it would; the source creates
	 * nothing there, so a test that needs its content writes it.
	 *
	 * @param destination the installation directory
	 * @return this source
	 */
	public @NotNull TestPlatformArtifactSource installation(@NotNull Path destination) {
		installations.add(destination);
		return this;
	}

	/**
	 * Makes storing a file answer a copy of it, as a workbench on another machine does; the source creates no copy.
	 *
	 * @param file the file on the engine's machine
	 * @param copy where the workbench keeps it
	 * @return this source
	 */
	public @NotNull TestPlatformArtifactSource stored(@NotNull Path file, @NotNull Path copy) {
		copies.put(file, copy);
		return this;
	}

	/**
	 * Returns every request, refused ones included, in the order they arrived.
	 *
	 * @return the requests
	 */
	public @NotNull List<Request> requests() {
		return List.copyOf(requests);
	}

	/**
	 * Returns the installer of each install request, in the order they arrived.
	 *
	 * @return the installer commands
	 */
	public @NotNull List<PlatformInstallerCommand> installerCommands() {
		return requests.stream().filter(Install.class::isInstance).map(request -> ((Install) request).command()).toList();
	}

	@Override
	public @NotNull Path obtain(@NotNull URI uri, @NotNull Path destination, @Nullable String sha256) {
		Obtain request = new Obtain(uri, destination, sha256);
		requests.add(request);
		throwScripted(uri);
		String content = artifacts.get(uri);
		if (content == null) throw new AssertionError("Unexpected " + request);

		try {
			Files.createDirectories(destination.toAbsolutePath().getParent());
			return Files.writeString(destination, content);
		} catch (IOException exception) {
			throw new UncheckedIOException(exception);
		}
	}

	@Override
	public @NotNull Path install(@NotNull Path destination, @NotNull PlatformInstallerCommand command) {
		Install request = new Install(destination, command);
		requests.add(request);
		if (!installations.contains(destination)) throw new AssertionError("Unexpected " + request);

		return destination;
	}

	@Override
	public @NotNull String read(@NotNull URI uri) {
		Read request = new Read(uri);
		requests.add(request);
		throwScripted(uri);
		String content = documents.get(uri);
		if (content == null) throw new AssertionError("Unexpected " + request);

		return content;
	}

	@Override
	public @NotNull Path store(@NotNull Path file) {
		requests.add(new Store(file));
		return copies.getOrDefault(file, file);
	}

	private void throwScripted(URI uri) {
		RuntimeException failure = failures.get(uri);
		if (failure != null) throw failure;
	}

	/**
	 * One request the source received.
	 */
	public sealed interface Request permits Obtain, Install, Read, Store {
	}

	/**
	 * A request to obtain an artifact.
	 *
	 * @param uri the artifact
	 * @param destination where the caller wants it
	 * @param sha256 the checksum the caller expects, or {@code null}
	 */
	public record Obtain(@NotNull URI uri, @NotNull Path destination, @Nullable String sha256) implements Request {
	}

	/**
	 * A request to install a platform.
	 *
	 * @param destination the installation directory
	 * @param command the installer the caller describes
	 */
	public record Install(@NotNull Path destination, @NotNull PlatformInstallerCommand command) implements Request {
	}

	/**
	 * A request to read a catalog document.
	 *
	 * @param uri the document
	 */
	public record Read(@NotNull URI uri) implements Request {
	}

	/**
	 * A request to make a file of the engine's machine available to the process.
	 *
	 * @param file the file
	 */
	public record Store(@NotNull Path file) implements Request {
	}
}

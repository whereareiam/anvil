package me.whereareiam.anvil.environment.provisioning.artifact.api;

import org.jetbrains.annotations.NotNull;

import java.net.URI;
import java.util.function.Predicate;

/**
 * Obtains artifacts and resolution metadata on the machine that keeps them, where a caller's own code can judge a
 * response before it is cached.
 *
 * <p>Callers on that machine, such as its Java provisioning, borrow this service. Providers receive the narrower
 * {@link ArtifactResolver} contract, which a cache on another machine fulfils too.</p>
 */
public interface ArtifactAcquirer extends ArtifactResolver {
	@Override
	default @NotNull String read(@NotNull URI uri) {
		return read(uri, body -> true);
	}

	/**
	 * Reads cached resolution metadata like {@link #read(URI)}, keeping only a response the caller can use.
	 * A cached response that is not usable is downloaded again, and a downloaded response that is not usable is
	 * neither cached nor returned, so a temporary empty answer of a remote service does not outlive its request.
	 * Reading fails when no usable response is cached and none can be downloaded, such as while offline.
	 *
	 * @param uri    resource location
	 * @param usable whether a response answers the caller's request, such as a search that found something
	 * @return usable response body
	 */
	@NotNull String read(@NotNull URI uri, @NotNull Predicate<String> usable);
}

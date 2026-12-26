package me.whereareiam.anvil.player.library.mcprotocol.library;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.api.player.model.PlayerLogin;
import me.whereareiam.anvil.api.player.model.SessionIdentity;
import me.whereareiam.anvil.player.api.ProtocolPlayer;
import me.whereareiam.anvil.player.api.library.ProtocolLibrary;
import me.whereareiam.anvil.player.api.library.ProtocolWorkerLauncher;
import me.whereareiam.anvil.player.api.library.model.ProtocolRelease;
import me.whereareiam.anvil.player.api.model.PlayerRequest;
import me.whereareiam.anvil.player.library.mcprotocol.CleanupFailures;
import me.whereareiam.anvil.player.library.mcprotocol.authentication.MicrosoftAuthentication;
import me.whereareiam.anvil.player.library.mcprotocol.catalog.McProtocolReleaseCatalog;
import me.whereareiam.anvil.player.library.mcprotocol.client.McProtocolClient;
import me.whereareiam.anvil.player.library.mcprotocol.model.AuthenticationSession;
import me.whereareiam.anvil.player.library.mcprotocol.model.ReleaseDefinition;
import me.whereareiam.anvil.player.library.mcprotocol.worker.host.ProtocolWorkerProcess;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Creates protocol clients and shares one isolated worker process per selected library release.
 */
@RequiredArgsConstructor
final class McProtocolClientPool implements ProtocolLibrary {
	private final @NotNull McProtocolReleaseCatalog catalog;
	private final @NotNull MicrosoftAuthentication authentication;
	private final @NotNull ReleaseFiles files;
	private final @NotNull ProtocolWorkerLauncher launcher;

	private final Map<String, ProtocolWorkerProcess> workers = new LinkedHashMap<>();
	private boolean closed;

	@Override
	public @NotNull String id() {
		return McProtocolClient.LIBRARY_ID;
	}

	@Override
	public @NotNull List<ProtocolRelease> releases() {
		return catalog.releases();
	}

	@Override
	public synchronized @NotNull ProtocolPlayer create(@NotNull PlayerRequest request) {
		if (closed) throw new IllegalStateException("MCProtocol client pool is closed");

		// The engine refused unlaunchable releases already; this guards the library against a request it cannot serve.
		ReleaseDefinition definition = catalog.require(request.clientVersion());
		ProtocolRelease release = definition.release();
		if (!release.isLaunchable()) throw new IllegalStateException(release.launchRefusal());

		AuthenticationSession session = session(request);
		ProtocolWorkerProcess worker = workers.computeIfAbsent(release.libraryVersion(),
				ignored -> new ProtocolWorkerProcess(definition.release(), files.obtain(definition), launcher));

		return worker.create(request, session);
	}

	/**
	 * Resolves what the player signs in with: nothing offline, the scenario's session identity when it declares
	 * one, and otherwise the stored account.
	 */
	private @Nullable AuthenticationSession session(PlayerRequest request) {
		PlayerLogin login = request.login();
		if (!login.authentication().usesAccount()) return null;

		SessionIdentity identity = login.sessionIdentity();
		if (identity == null) return authentication.resolve(Objects.requireNonNull(login.accountId(), "accountId"));

		return AuthenticationSession.builder()
				.username(identity.username())
				.uuid(identity.uniqueId())
				.accessToken(identity.accessToken())
				.sessionServer(identity.sessionServer())
				.build();
	}

	@Override
	public synchronized void close() {
		if (closed) return;
		closed = true;

		IllegalStateException failure = new IllegalStateException("Could not close all protocol workers");
		for (ProtocolWorkerProcess worker : workers.values()) CleanupFailures.attempt(worker::close, failure);

		workers.clear();
		if (failure.getSuppressed().length > 0) throw failure;
	}
}

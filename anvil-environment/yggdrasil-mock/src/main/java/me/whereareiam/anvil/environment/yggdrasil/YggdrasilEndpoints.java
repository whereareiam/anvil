package me.whereareiam.anvil.environment.yggdrasil;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import me.whereareiam.anvil.api.model.player.SessionIdentity;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The mock's HTTP server: the profile lookup and the session server's {@code join} and {@code hasJoined} endpoints
 * over the accounts, answered the way Mojang does, or with a server error during a simulated outage.
 */
final class YggdrasilEndpoints {
	private static final String PROFILES = "/users/profiles/minecraft/";
	private static final String SESSION = "/session/minecraft";

	private final ObjectMapper json = new ObjectMapper();
	private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
	private final YggdrasilAccounts accounts;
	private final HttpServer server;

	private volatile boolean available = true;

	/**
	 * Starts serving the accounts.
	 *
	 * @param address address and port to listen on; port zero selects a free port
	 * @param accounts the accounts the endpoints answer for
	 * @throws IOException when the server cannot listen on the address
	 */
	YggdrasilEndpoints(@NotNull InetSocketAddress address, @NotNull YggdrasilAccounts accounts) throws IOException {
		this.accounts = accounts;
		server = HttpServer.create(address, 0);

		server.createContext(PROFILES, exchange -> answer(exchange, this::lookup));
		server.createContext(SESSION + "/join", exchange -> answer(exchange, this::join));
		server.createContext(SESSION + "/hasJoined", exchange -> answer(exchange, this::hasJoined));
		server.setExecutor(executor);
		server.start();
	}

	/**
	 * Returns the base address of the {@code join} and {@code hasJoined} endpoints.
	 *
	 * @return session server address
	 */
	@NotNull
	URI sessionServer() {
		return URI.create(origin() + SESSION);
	}

	/**
	 * Returns the profile lookup address, ending in a slash.
	 *
	 * @return profile lookup address
	 */
	@NotNull
	URI profileLookup() {
		return URI.create(origin() + PROFILES);
	}

	/**
	 * Makes every endpoint fail with a server error, or work again.
	 *
	 * @param available false to simulate an outage
	 */
	void available(boolean available) {
		this.available = available;
	}

	/**
	 * Stops serving; requests in progress are abandoned.
	 */
	void close() {
		server.stop(0);
		executor.shutdownNow();
	}

	private String origin() {
		InetSocketAddress address = server.getAddress();
		String host = address.getAddress().getHostAddress();

		return "http://" + (host.contains(":") ? "[" + host + "]" : host) + ":" + address.getPort();
	}

	private Response lookup(HttpExchange exchange) {
		String path = exchange.getRequestURI().getPath();
		SessionIdentity profile = accounts.profile(path.substring(PROFILES.length()));

		return profile == null ? Response.status(404) : Response.profile(json, profile);
	}

	/**
	 * A client reports the login it is about to complete; only the profile's own token may do so.
	 */
	private Response join(HttpExchange exchange) throws IOException {
		JsonNode request = json.readTree(exchange.getRequestBody());
		boolean joined = accounts.join(request.path("selectedProfile").asText(),
				request.path("accessToken").asText(), request.path("serverId").asText());

		return Response.status(joined ? 204 : 403);
	}

	/**
	 * A server asks whether the named player reported this login; each reported login verifies once.
	 */
	private Response hasJoined(HttpExchange exchange) {
		Map<String, String> query = query(exchange.getRequestURI().getRawQuery());
		SessionIdentity profile = accounts.verify(query.getOrDefault("username", ""), query.getOrDefault("serverId", ""));

		return profile == null ? Response.status(204) : Response.profile(json, profile);
	}

	private void answer(HttpExchange exchange, Endpoint endpoint) throws IOException {
		try (exchange) {
			Response response = available ? endpoint.answer(exchange) : Response.status(503);
			if (response.body.length == 0) {
				exchange.sendResponseHeaders(response.status, -1);
				return;
			}

			exchange.getResponseHeaders().set("Content-Type", "application/json");
			exchange.sendResponseHeaders(response.status, response.body.length);
			exchange.getResponseBody().write(response.body);
		}
	}

	private static Map<String, String> query(String raw) {
		Map<String, String> parameters = new HashMap<>();
		if (raw == null) return parameters;

		for (String pair : raw.split("&")) {
			int separator = pair.indexOf('=');
			if (separator < 0) continue;
			parameters.put(URLDecoder.decode(pair.substring(0, separator), StandardCharsets.UTF_8),
					URLDecoder.decode(pair.substring(separator + 1), StandardCharsets.UTF_8));
		}

		return parameters;
	}

	private interface Endpoint {
		@NotNull Response answer(@NotNull HttpExchange exchange) throws IOException;
	}

	private record Response(int status, byte[] body) {
		private static Response status(int status) {
			return new Response(status, new byte[0]);
		}

		private static Response profile(ObjectMapper json, SessionIdentity profile) {
			ObjectNode body = json.createObjectNode()
					.put("id", YggdrasilAccounts.undashed(profile.uniqueId()))
					.put("name", profile.username());
			body.putArray("properties");

			return new Response(200, body.toString().getBytes(StandardCharsets.UTF_8));
		}
	}
}

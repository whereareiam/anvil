package me.whereareiam.anvil.integration.intellij.scenario.tooling.protocol.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;
import me.whereareiam.anvil.tooling.api.model.LogEvent;
import me.whereareiam.anvil.tooling.api.model.SessionSnapshot;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;

/**
 * What the runner can say to the IDE.
 */
@JsonIgnoreProperties("type")
public sealed interface ToolingMessage {
	private static void requireText(@Nullable String value, @NotNull String field) {
		if (value == null || value.isBlank()) throw new IllegalArgumentException("Missing tooling field: " + field);
	}

	/**
	 * The runner takes requests, in the protocol version it speaks.
	 */
	record Ready(@JsonProperty(required = true) @NotNull Integer protocolVersion) implements ToolingMessage {
		public Ready {
			Objects.requireNonNull(protocolVersion, "Missing protocolVersion");
		}
	}

	/**
	 * The session's state has changed.
	 */
	record Snapshot(@JsonProperty(value = "snapshot", required = true) @NotNull SessionSnapshot value) implements ToolingMessage {
		public Snapshot {
			Objects.requireNonNull(value, "Missing session snapshot");
		}
	}

	/**
	 * A process or the session wrote a line.
	 */
	record Output(@NotNull LogEvent value) implements ToolingMessage {}

	/**
	 * The session has failed as a whole.
	 */
	record Failure(@JsonProperty(value = "error", required = true) @NotNull String message) implements ToolingMessage {
		public Failure {
			requireText(message, "error");
		}
	}

	/**
	 * A request waits for the one before it.
	 */
	record Queued(@JsonProperty(required = true) @NotNull String requestId) implements ToolingMessage {
		public Queued {
			requireText(requestId, "requestId");
		}
	}

	/**
	 * The answer to a request: its result, or the error it failed with.
	 *
	 * @param result what the operation returned, or null when it failed
	 * @param error why it failed, or null when it succeeded
	 */
	record Response(@NotNull String id, @Nullable JsonNode result, @Nullable String error) implements ToolingMessage {
		/**
		 * Reads a response, whose success flag has to agree with what it carries.
		 */
		@JsonCreator
		static @NotNull Response read(
				@JsonProperty(value = "id", required = true) String id,
				@JsonProperty(value = "success", required = true) Boolean success,
				@JsonProperty("result") @Nullable JsonNode result,
				@JsonProperty("error") @Nullable String error
		) {
			requireText(id, "id");
			Objects.requireNonNull(success, "Missing response success flag");
			if (!success) requireText(error, "error");
			if (success && (result == null || result.isNull()))
				throw new IllegalArgumentException("Successful tooling response requires a result");
			if (success && error != null) throw new IllegalArgumentException("Successful tooling response cannot contain an error");

			return new Response(id, result, error);
		}
	}
}

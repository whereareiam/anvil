package me.whereareiam.anvil.integration.intellij.scenario.tooling.protocol;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonUnwrapped;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import me.whereareiam.anvil.integration.intellij.scenario.tooling.protocol.model.ToolingMessage;
import me.whereareiam.anvil.tooling.api.ToolingJson;
import me.whereareiam.anvil.tooling.api.ToolingSession;
import me.whereareiam.anvil.tooling.api.model.LogEvent;
import me.whereareiam.anvil.tooling.api.model.SessionSnapshot;
import me.whereareiam.anvil.tooling.api.model.ToolingOperation;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.util.Objects;

/**
 * Maps protocol envelopes and shared tooling payloads at the JSON boundary.
 */
final class ToolingMessageCodec {
	private final @NotNull ObjectMapper json = ToolingJson.builder()
			.addMixIn(LogEvent.LogEventBuilder.class, EventPayload.class)
			.build();

	@NotNull ToolingMessage read(@NotNull String line) throws IOException {
		JsonNode message = json.readTree(line);
		if (message == null || !message.isObject()) throw new IOException("Tooling message must be an object.");

		Header header = json.treeToValue(message, Header.class);

		return switch (header.type()) {
			case READY -> {
				var ready = json.treeToValue(message, ToolingMessage.Ready.class);
				if (ready.protocolVersion() != ToolingSession.PROTOCOL_VERSION)
					throw new IOException("Unsupported Anvil tooling protocol. Update the project and IDE plugin together.");
				yield ready;
			}
			case SNAPSHOT -> json.treeToValue(message, ToolingMessage.Snapshot.class);
			case RESPONSE -> json.treeToValue(message, ToolingMessage.Response.class);
			case ERROR -> json.treeToValue(message, ToolingMessage.Failure.class);
			case QUEUED -> json.treeToValue(message, ToolingMessage.Queued.class);
			case LOG -> new ToolingMessage.Output(json.treeToValue(message, LogEvent.class));
		};
	}

	<Q, R> @NotNull String write(
			@NotNull String id,
			@NotNull ToolingOperation<Q, R> operation,
			@Nullable Q payload
	) throws IOException {
		if (payload == null && operation.requestType() != Void.class)
			throw new IllegalArgumentException("Missing request for tooling operation '" + operation.name() + "'");

		Q request = operation.requestType().cast(payload);

		return json.writeValueAsString(new Outgoing<>(id, operation.name(), request));
	}

	<R> @NotNull R decode(@NotNull JsonNode payload, @NotNull TypeReference<R> responseType) throws IOException {
		return json.readerFor(responseType).readValue(payload);
	}

	private enum Kind {
		@JsonProperty("ready") READY,
		@JsonProperty("snapshot") SNAPSHOT,
		@JsonProperty("response") RESPONSE,
		@JsonProperty("error") ERROR,
		@JsonProperty("queued") QUEUED,
		@JsonProperty("log") LOG
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	private record Header(@JsonProperty(required = true) Kind type) {
		private Header {
			Objects.requireNonNull(type, "Missing tooling message type");
		}
	}

	@JsonIgnoreProperties("type")
	private abstract static class EventPayload {}

	@JsonInclude(JsonInclude.Include.NON_NULL)
	private record Outgoing<Q>(
			@NotNull String id,
			@NotNull String operation,
			@JsonUnwrapped @Nullable Q payload
	) {}
}

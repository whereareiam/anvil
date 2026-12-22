package me.whereareiam.anvil.player.library.mcprotocol.worker.transport;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import me.whereareiam.anvil.edition.java.protocol.json.JavaProtocolJson;
import me.whereareiam.anvil.player.api.channel.model.EventDescriptor;
import me.whereareiam.anvil.player.api.channel.model.OperationDescriptor;
import me.whereareiam.anvil.player.library.mcprotocol.worker.message.model.WorkerEvent;
import me.whereareiam.anvil.player.library.mcprotocol.worker.message.model.WorkerMessage;
import me.whereareiam.anvil.player.library.mcprotocol.worker.message.model.WorkerReady;
import me.whereareiam.anvil.player.library.mcprotocol.worker.message.model.WorkerRequest;
import me.whereareiam.anvil.player.library.mcprotocol.worker.message.model.WorkerResponse;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.util.Optional;
import java.util.function.Function;

/**
 * Owns JSON-lines framing, envelope validation and the typed player values on both sides of the private worker
 * channel. Decode failures never retain input text or Jackson exceptions, which can contain credentials.
 */
public final class WorkerMessageCodec {
	private static final String FRAME_PREFIX = "ANVIL:";
	private static final String VALUE = "value";
	// The channel's envelopes, control payloads and player values, in the Java protocol's JSON form: immutable classes
	// written as their fields name them and read through their builders or creator parameters, and polymorphic values,
	// such as packets and texts, by the names of their kinds.
	private final ObjectMapper mapper = JavaProtocolJson.configure(new ObjectMapper());

	public @NotNull String encodeRequest(@NotNull WorkerRequest request) {
		return encode(request);
	}

	public @NotNull WorkerRequest decodeRequest(@NotNull String line) {
		WorkerRequest request = decode(readObject(line), WorkerRequest.class);
		if (request.id() <= 0 || request.operation().isBlank() || !request.arguments().isObject()) throw invalidMessage();
		return request;
	}

	public @NotNull String encodeMessage(@NotNull WorkerMessage message) {
		return FRAME_PREFIX + encode(message);
	}

	public @NotNull Optional<WorkerMessage> decodeMessage(@NotNull String line) {
		if (!line.startsWith(FRAME_PREFIX)) return Optional.empty();

		JsonNode value = readObject(line.substring(FRAME_PREFIX.length()));
		if (value.has("id")) {
			WorkerResponse response = decode(value, WorkerResponse.class);
			if (response.id() <= 0 || !value.path("success").isBoolean()
					|| (response.success() ? response.result() == null : response.error() == null))
				throw invalidMessage();
			return Optional.of(response);
		}

		if (WorkerReady.EVENT.equals(value.path("event").asText())) {
			WorkerReady ready = decode(value, WorkerReady.class);
			if (ready.protocol() <= 0 || !value.path("release").isTextual() || ready.release().isBlank()
					|| !value.path("segments").isObject()
					|| !value.path("capabilities").isArray()
					|| !value.path("unavailable").isObject())
				throw invalidMessage();
			return Optional.of(ready);
		}

		WorkerEvent event = decode(value, WorkerEvent.class);
		if (event.event().isBlank()) throw invalidMessage();

		return Optional.of(event);
	}

	/**
	 * Writes the arguments of a control operation ({@code WorkerControlChannel}), which carries its value without an
	 * envelope.
	 *
	 * @param operation the control operation
	 * @param request the operation's value, {@code null} for {@link Void}
	 * @return the value's fields, or an empty object for {@link Void}
	 */
	public @NotNull <Q> JsonNode controlRequest(@NotNull OperationDescriptor<Q, ?> operation, @Nullable Q request) {
		return control(operation.requestType(), request);
	}

	/**
	 * Reads the arguments of a control operation.
	 *
	 * @param operation the control operation
	 * @param arguments the arguments received
	 * @return the operation's value, {@code null} for {@link Void}
	 * @throws IllegalArgumentException when the arguments do not match the operation's request schema
	 */
	public @Nullable <Q> Q openControlRequest(@NotNull OperationDescriptor<Q, ?> operation, @NotNull JsonNode arguments) {
		return opened(operation.requestType(), arguments);
	}

	/**
	 * Writes the answer of a control operation, checked against its response schema.
	 *
	 * @param operation the control operation
	 * @param response the operation's answer, {@code null} for {@link Void}
	 * @return the answer's fields, or an empty object for {@link Void}
	 */
	public @NotNull <R> JsonNode controlResponse(@NotNull OperationDescriptor<?, R> operation, @Nullable R response) {
		return control(operation.responseType(), operation.response(response));
	}

	/**
	 * Reads the answer of a control operation.
	 *
	 * @param operation the control operation
	 * @param result the answer received
	 * @return the operation's answer, {@code null} for {@link Void}
	 * @throws IllegalArgumentException when the answer does not match the operation's response schema
	 */
	public @Nullable <R> R openControlResponse(@NotNull OperationDescriptor<?, R> operation, @NotNull JsonNode result) {
		return opened(operation.responseType(), result);
	}

	/**
	 * Wraps a player operation's request in the object envelope the worker channel carries.
	 *
	 * @param operation the operation
	 * @param request the request, {@code null} for {@link Void}
	 * @return envelope holding the encoded request
	 */
	public @NotNull <Q> ObjectNode request(@NotNull OperationDescriptor<Q, ?> operation, @Nullable Q request) {
		return envelope(operation.requestType().cast(request));
	}

	/**
	 * Wraps a player event's payload in the object envelope the worker channel carries.
	 *
	 * @param event the event
	 * @param payload the payload, {@code null} for {@link Void}
	 * @return envelope holding the encoded payload
	 */
	public @NotNull <E> ObjectNode event(@NotNull EventDescriptor<E> event, @Nullable E payload) {
		return envelope(event.payloadType().cast(payload));
	}

	/**
	 * Wraps a value in the object envelope the worker channel carries. Callers name the value's operation or event
	 * through {@link #request} and {@link #event}.
	 *
	 * @param value request, response or event value, or {@code null} for {@link Void}
	 * @return envelope holding the encoded value
	 */
	public @NotNull <T> ObjectNode envelope(@Nullable T value) {
		ObjectNode envelope = JsonNodeFactory.instance.objectNode();
		envelope.set(VALUE, mapper.valueToTree(value));
		return envelope;
	}

	/**
	 * Returns the envelope of a {@link Void} value, such as the payload of an event without one.
	 *
	 * @return envelope holding no value
	 */
	public static @NotNull ObjectNode emptyEnvelope() {
		return JsonNodeFactory.instance.objectNode().putNull(VALUE);
	}

	/**
	 * Reads a player operation or event value from its envelope, decoding only the declared schema. Only a
	 * {@link Void} schema stands for no value, as {@link OperationDescriptor} defines, so an envelope holding
	 * {@code null} for any other schema does not match it.
	 *
	 * @param envelope envelope received from the other side
	 * @param type declared schema; {@link Void} reads {@code null}
	 * @return decoded value, {@code null} only for {@link Void}
	 * @throws IllegalArgumentException when the envelope or its value does not match the schema
	 */
	public @Nullable <T> T open(@NotNull JsonNode envelope, @NotNull Class<T> type) {
		if (type == Void.class) return null;

		JsonNode value = envelope.get(VALUE);
		if (value == null || value.isNull()) throw invalidValue(type);
		try {
			T decoded = mapper.readerFor(type)
					.with(DeserializationFeature.FAIL_ON_MISSING_CREATOR_PROPERTIES)
					.with(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
					.readValue(value);
			if (decoded == null) throw invalidValue(type);

			return decoded;
		} catch (IOException | IllegalArgumentException failure) {
			throw invalidValue(type);
		}
	}

	/**
	 * Adapts a typed operation handler to envelopes: it opens the request with the declared request schema and
	 * checks the handler's result against the declared response schema
	 * ({@link OperationDescriptor#response}) before wrapping it.
	 *
	 * @param operation request and response schemas
	 * @param handler typed operation implementation
	 * @return handler of request envelopes returning response envelopes
	 */
	public @NotNull <Q, R> Function<JsonNode, JsonNode> handler(
			@NotNull OperationDescriptor<Q, R> operation,
			@NotNull Function<Q, R> handler
	) {
		return request -> {
			R response = handler.apply(open(request, operation.requestType()));
			return envelope(operation.response(response));
		};
	}

	private <T> JsonNode control(Class<T> type, @Nullable T value) {
		if (type == Void.class) return JsonNodeFactory.instance.objectNode();

		return mapper.valueToTree(value);
	}

	private <T> @Nullable T opened(Class<T> type, JsonNode value) {
		if (type == Void.class) return null;

		return decode(value, type);
	}

	private <T> String encode(T value) {
		try {
			return mapper.writeValueAsString(value);
		} catch (JsonProcessingException exception) {
			throw new IllegalStateException("Could not encode worker message");
		}
	}

	private JsonNode readObject(String line) {
		try {
			JsonNode value = mapper.readTree(line);
			if (value == null || !value.isObject()) throw invalidMessage();

			return value;
		} catch (JsonProcessingException exception) {
			throw invalidMessage();
		}
	}

	private <T> T decode(JsonNode value, Class<T> type) {
		try {
			T decoded = mapper.treeToValue(value, type);
			if (decoded == null) throw invalidMessage();

			return decoded;
		} catch (JsonProcessingException | IllegalArgumentException exception) {
			throw invalidMessage();
		}
	}

	private static IllegalArgumentException invalidMessage() {
		return new IllegalArgumentException("Invalid worker message");
	}

	private static IllegalArgumentException invalidValue(Class<?> type) {
		return new IllegalArgumentException("Invalid player message for " + type.getName());
	}
}

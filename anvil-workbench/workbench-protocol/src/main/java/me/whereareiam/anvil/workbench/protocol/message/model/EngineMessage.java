package me.whereareiam.anvil.workbench.protocol.message.model;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import me.whereareiam.anvil.workbench.protocol.model.WireLine;

/**
 * What an engine sends on its control connection: requests, and heartbeats while it has none.
 *
 * <p>A line that names no message is a request, as engines before protocol 3 sent them, so the workbench can still
 * read their greeting and tell them why it refuses them.</p>
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "message", defaultImpl = Request.class)
@JsonSubTypes({
		@JsonSubTypes.Type(Request.class),
		@JsonSubTypes.Type(Heartbeat.class)
})
public sealed interface EngineMessage extends WireLine permits Request, Heartbeat {
}

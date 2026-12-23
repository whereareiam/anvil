package me.whereareiam.anvil.workbench.protocol.message.model;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import me.whereareiam.anvil.workbench.protocol.model.WireLine;

/**
 * What a workbench sends on an engine's control connection: answers to requests, events and
 * heartbeats.
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "message")
@JsonSubTypes({
		@JsonSubTypes.Type(Response.class),
		@JsonSubTypes.Type(ReverseConnection.class),
		@JsonSubTypes.Type(Heartbeat.class)
})
public sealed interface ServerMessage extends WireLine permits Response, ReverseConnection, Heartbeat {
}

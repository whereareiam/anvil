package me.whereareiam.anvil.workbench.protocol.connection.model;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import me.whereareiam.anvil.workbench.protocol.model.WireLine;

/**
 * The workbench's answer to a connection's header.
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "answer")
@JsonSubTypes({
		@JsonSubTypes.Type(Accepted.class),
		@JsonSubTypes.Type(Refused.class),
		@JsonSubTypes.Type(Paired.class),
		@JsonSubTypes.Type(Uploaded.class)
})
public sealed interface ConnectionAnswer extends WireLine permits Accepted, Refused, Paired, Uploaded {
}

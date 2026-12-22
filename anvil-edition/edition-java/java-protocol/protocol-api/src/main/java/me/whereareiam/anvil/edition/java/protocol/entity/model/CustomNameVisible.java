package me.whereareiam.anvil.edition.java.protocol.entity.model;

import lombok.Value;

/**
 * Whether the client shows the entity's custom name above it.
 */
@Value
public class CustomNameVisible implements EntityDataValue {
	/**
	 * Whether the name is shown.
	 */
	boolean visible;
}

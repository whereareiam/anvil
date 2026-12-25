package me.whereareiam.anvil.api.network.type;

/**
 * Protocols by which a proxy hands a player's identity to the servers behind it.
 */
public enum ForwardingMode {
	/**
	 * No proxy identity forwarding, including direct server connections.
	 */
	NONE,
	/**
	 * Bungee-compatible legacy handshake forwarding.
	 */
	LEGACY,
	/**
	 * Velocity-compatible authenticated modern forwarding.
	 */
	MODERN
}

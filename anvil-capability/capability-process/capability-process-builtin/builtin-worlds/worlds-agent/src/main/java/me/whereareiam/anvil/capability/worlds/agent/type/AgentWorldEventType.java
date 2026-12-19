package me.whereareiam.anvil.capability.worlds.agent.type;

/**
 * What happened to a world, as the agent channel carries it.
 */
public enum AgentWorldEventType {
	/**
	 * The server loaded the world.
	 */
	LOADED,
	/**
	 * The server unloaded the world.
	 */
	UNLOADED
}

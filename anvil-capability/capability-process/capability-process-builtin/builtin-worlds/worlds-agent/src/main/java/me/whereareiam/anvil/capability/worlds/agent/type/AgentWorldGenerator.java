package me.whereareiam.anvil.capability.worlds.agent.type;

/**
 * How a new world's terrain is generated, as the agent channel carries it.
 */
public enum AgentWorldGenerator {
	/**
	 * The terrain the server generates for the world's kind.
	 */
	DEFAULT,
	/**
	 * A superflat world.
	 */
	FLAT,
	/**
	 * No blocks at all.
	 */
	EMPTY
}

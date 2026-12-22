package me.whereareiam.anvil.api.network.type;

/**
 * Controls whether a process listener is exposed to the execution host.
 */
public enum NetworkExposure {
	HOST,
	LOOPBACK,
	PRIVATE
}

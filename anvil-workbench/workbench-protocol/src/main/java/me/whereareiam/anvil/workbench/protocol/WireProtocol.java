package me.whereareiam.anvil.workbench.protocol;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.time.Duration;

/**
 * Constants both ends of a workbench connection agree on. Every connection is a TLS socket whose first line is a
 * {@link me.whereareiam.anvil.workbench.protocol.connection.model.ConnectionHeader header} naming what it is for; a
 * control connection then carries requests, answers and heartbeats, one per line, and every other connection raw bytes.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class WireProtocol {
	/**
	 * Version both ends must speak; a workbench refuses an engine of another version.
	 */
	public static final int VERSION = 4;

	/**
	 * Port a workbench listens on unless its operator chooses another.
	 */
	public static final int DEFAULT_PORT = 7400;

	/**
	 * How often each end of a greeted control connection sends a heartbeat.
	 */
	public static final Duration HEARTBEAT = Duration.ofSeconds(10);

	/**
	 * How long an end of a control connection may stay silent before the other holds it for gone, as after its machine
	 * fell asleep or left the network without closing the connection. It outlasts a heartbeat or two that arrive late.
	 */
	public static final Duration SILENCE = Duration.ofSeconds(30);
}

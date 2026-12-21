package me.whereareiam.anvil.environment.execution.docker.execution;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.environment.execution.api.PortReservations;
import org.jetbrains.annotations.NotNull;

import java.util.HashSet;
import java.util.Set;

/**
 * The host ports one Docker execution session reserved, which it releases when it closes.
 */
@RequiredArgsConstructor
final class ReservedPorts {
	private final @NotNull PortReservations reservations;
	private final Set<Integer> ports = new HashSet<>();

	/**
	 * Reserves a host port on an address and keeps it until {@link #release()}.
	 *
	 * @param address the address the port binds
	 * @return the reserved port
	 */
	int reserve(@NotNull String address) {
		int port = reservations.reserve(address);
		ports.add(port);

		return port;
	}

	/**
	 * Releases every reserved port.
	 */
	void release() {
		ports.forEach(reservations::release);
		ports.clear();
	}
}

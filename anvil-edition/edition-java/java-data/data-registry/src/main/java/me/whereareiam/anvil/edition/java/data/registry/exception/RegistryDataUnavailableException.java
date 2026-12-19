package me.whereareiam.anvil.edition.java.data.registry.exception;

import lombok.Getter;
import org.jetbrains.annotations.NotNull;

/**
 * Reports that Anvil ships no registry data for a protocol, or none of one registry: either the protocol is not one
 * Anvil supports, or the protocol's game has no such registry. The message names the protocol and the reason.
 */
@Getter
public class RegistryDataUnavailableException extends IllegalStateException {
	/**
	 * The protocol number without the data.
	 */
	private final int protocol;

	/**
	 * Creates the failure.
	 *
	 * @param protocol the protocol number without the data
	 * @param reason why there is none
	 */
	public RegistryDataUnavailableException(int protocol, @NotNull String reason) {
		super("No registry data for protocol " + protocol + ": " + reason);
		this.protocol = protocol;
	}
}

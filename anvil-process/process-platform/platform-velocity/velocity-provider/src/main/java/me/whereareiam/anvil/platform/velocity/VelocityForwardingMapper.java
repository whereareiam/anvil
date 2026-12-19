package me.whereareiam.anvil.platform.velocity;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import me.whereareiam.anvil.platform.api.type.ForwardingMode;

/**
 * Writes a negotiated {@link ForwardingMode} as the word of Velocity's {@code player-info-forwarding-mode}.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class VelocityForwardingMapper {
	static String playerInfoForwardingMode(ForwardingMode mode) {
		return switch (mode) {
			case NONE -> "none";
			case LEGACY -> "legacy";
			case MODERN -> "modern";
		};
	}
}

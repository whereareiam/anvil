package me.whereareiam.anvil.player.library.mcprotocol.model;

import lombok.Builder;
import lombok.Singular;
import lombok.Value;
import me.whereareiam.anvil.player.api.library.model.ProtocolRelease;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * One MCProtocolLib release from release data: the release offered to player selection, the coordinate
 * its segments compile against and the worker runtime closure, in classpath order.
 */
@Value
@Builder(toBuilder = true)
public class ReleaseDefinition {
	/**
	 * Release offered to player selection.
	 */
	@NotNull ProtocolRelease release;
	/**
	 * Maven coordinate of the MCProtocolLib release itself.
	 */
	@NotNull String module;
	/**
	 * Worker runtime closure in classpath order, including the release module.
	 */
	@Singular
	@NotNull List<ReleaseArtifact> artifacts;
}

package me.whereareiam.anvil.platform.planning.java;

import lombok.Value;
import me.whereareiam.anvil.api.java.model.JavaSelection;
import me.whereareiam.anvil.api.version.type.SupportLevel;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * Java planned for one process: the selection execution resolves, the JVM arguments it needs, and the support level
 * the process was assessed at.
 */
@Value
public class PlannedJava {
	/**
	 * Effective selection whose requirement carries the exact feature version.
	 */
	@NotNull JavaSelection selection;

	/**
	 * JVM arguments planning adds before platform defaults, such as a bypass property.
	 */
	@NotNull List<String> jvmArguments;

	/**
	 * Assessed support level of the process.
	 */
	@NotNull SupportLevel support;
}

package me.whereareiam.anvil.workbench.server;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.Builder;
import lombok.Value;
import me.whereareiam.anvil.workbench.local.LocalWorkbench;
import me.whereareiam.anvil.workbench.server.config.ServerSettings;
import me.whereareiam.anvil.workbench.server.session.EngineSessions;
import org.jetbrains.annotations.NotNull;

/**
 * What every connection of every engine shares on the workbench: the wire's mapper, the machine side, the
 * operator's settings, the engines' sessions and the files they stored.
 */
@Value
@Builder
public class WorkbenchHost {
	/**
	 * Mapper of the workbench protocol.
	 */
	@NotNull ObjectMapper mapper;

	/**
	 * The workbench's machine side, which each engine uses under its own download policy.
	 */
	@NotNull LocalWorkbench workbench;

	/**
	 * Operator's settings.
	 */
	@NotNull ServerSettings settings;

	/**
	 * Sessions of the connected engines, each with what it holds.
	 */
	@NotNull EngineSessions sessions;

	/**
	 * Files the engines stored, by content.
	 */
	@NotNull UploadStore uploads;
}

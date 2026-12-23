package me.whereareiam.anvil.workbench.server;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.Builder;
import lombok.Value;
import me.whereareiam.anvil.workbench.local.LocalWorkbench;
import me.whereareiam.anvil.workbench.server.config.ServerSettings;
import me.whereareiam.anvil.workbench.server.handle.Handles;
import org.jetbrains.annotations.NotNull;

import java.net.Socket;
import java.util.Map;

/**
 * What every connection of every engine shares on the workbench: the wire's mapper, the machine side, the
 * operator's settings, the objects engines hold, the files they stored and the connections waiting for their
 * reverse stream.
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
	 * Objects the engines hold, by handle.
	 */
	@NotNull Handles handles;

	/**
	 * Files the engines stored, by content.
	 */
	@NotNull UploadStore uploads;

	/**
	 * Connections to an exposed port, waiting for the engine's reverse stream, by ID.
	 */
	@NotNull Map<String, Socket> waitingReverse;
}

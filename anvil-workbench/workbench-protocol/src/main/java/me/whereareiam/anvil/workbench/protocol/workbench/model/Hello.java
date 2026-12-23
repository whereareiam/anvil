package me.whereareiam.anvil.workbench.protocol.workbench.model;

import lombok.Value;
import me.whereareiam.anvil.workbench.api.model.DownloadPolicy;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Opens a session, before any other request. The workbench refuses an engine that speaks another protocol version or
 * asks for downloads its operator forbids.
 *
 * <p>A workbench must be able to read the greeting of every version, or it could not tell the engine why it is
 * refused: a member another version may lack is nullable here, and the workbench looks at the version first.</p>
 */
@Value
public class Hello implements WorkbenchSetupRequest<Greeting> {
	/**
	 * Protocol version the engine speaks.
	 */
	int version;

	/**
	 * What the workbench may download for the engine while the session is open; null only from an engine that speaks
	 * protocol 1, which names none.
	 */
	@Nullable DownloadPolicy downloads;

	@Override
	public @NotNull Class<Greeting> responseType() {
		return Greeting.class;
	}
}

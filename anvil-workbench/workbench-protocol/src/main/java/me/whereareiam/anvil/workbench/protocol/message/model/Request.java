package me.whereareiam.anvil.workbench.protocol.message.model;

import lombok.Value;
import me.whereareiam.anvil.workbench.protocol.model.WireLine;
import me.whereareiam.anvil.workbench.protocol.model.WorkbenchRequest;
import org.jetbrains.annotations.NotNull;

/**
 * One request on an engine's control connection.
 */
@Value
public class Request implements WireLine {
	/**
	 * Number the answer carries.
	 */
	long id;

	/**
	 * The request.
	 */
	@NotNull WorkbenchRequest<?> request;
}

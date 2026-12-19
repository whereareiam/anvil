package me.whereareiam.anvil.workbench.protocol.model.workbench;

import lombok.Value;
import org.jetbrains.annotations.NotNull;

/**
 * Asks for the workbench's current facts under its operator's policy.
 */
@Value
public class ReadFacts implements WorkbenchSetupRequest<ReportedFacts> {
	@Override
	public @NotNull Class<ReportedFacts> responseType() {
		return ReportedFacts.class;
	}
}

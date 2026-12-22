package me.whereareiam.anvil.workbench.protocol.workbench.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.Value;
import me.whereareiam.anvil.workbench.api.model.WorkbenchFacts;
import me.whereareiam.anvil.workbench.protocol.model.WorkbenchAnswer;
import org.jetbrains.annotations.NotNull;

/**
 * The workbench's facts under its operator's policy, the answer to {@link ReadFacts}. It crosses the wire as the
 * facts themselves.
 */
@Value
public class ReportedFacts implements WorkbenchAnswer {
	/**
	 * The facts.
	 */
	@JsonValue
	@NotNull WorkbenchFacts facts;

	/**
	 * Creates the answer from the facts the wire carries.
	 *
	 * @param facts the workbench's facts
	 */
	@JsonCreator(mode = JsonCreator.Mode.DELEGATING)
	public ReportedFacts(@NotNull WorkbenchFacts facts) {
		this.facts = facts;
	}
}

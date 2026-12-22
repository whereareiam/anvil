package me.whereareiam.anvil.workbench.protocol.java.model;

import lombok.Value;
import me.whereareiam.anvil.api.java.model.JavaSource;
import org.jetbrains.annotations.NotNull;

/**
 * Inspects the installation a declared source names.
 */
@Value
public class InspectJavaSource implements JavaRequest<InspectedJava> {
	/**
	 * Declared source.
	 */
	@NotNull JavaSource source;

	@Override
	public @NotNull Class<InspectedJava> responseType() {
		return InspectedJava.class;
	}
}

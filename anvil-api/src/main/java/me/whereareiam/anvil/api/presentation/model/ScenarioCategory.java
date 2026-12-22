package me.whereareiam.anvil.api.presentation.model;

import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Value;
import org.jetbrains.annotations.NotNull;

/**
 * A presentation group a scenario author chooses, such as {@code Authentication} or {@code Proxy networks}. Editors
 * and the runner group scenarios of the same category together; a category never changes how a scenario runs and
 * never merges independent scenarios.
 *
 * <pre>{@code
 * PresentationMetadata.builder()
 *     .category(ScenarioCategory.of("Authentication"))
 *     .build();
 * }</pre>
 */
@Value
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class ScenarioCategory {
	/**
	 * The category's name as the author wrote it, which is also how editors show it.
	 */
	@NotNull String name;

	/**
	 * Names a category.
	 *
	 * @param name the category's name, shown as written
	 * @return the category
	 */
	public static @NotNull ScenarioCategory of(@NotNull String name) {
		return new ScenarioCategory(name);
	}

	/**
	 * Returns the category's name.
	 *
	 * @return the name
	 */
	@Override
	public String toString() {
		return name;
	}
}

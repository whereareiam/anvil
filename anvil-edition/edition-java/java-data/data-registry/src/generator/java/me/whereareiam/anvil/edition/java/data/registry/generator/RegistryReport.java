package me.whereareiam.anvil.edition.java.data.registry.generator;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import me.whereareiam.anvil.edition.java.data.registry.type.VanillaRegistry;
import me.whereareiam.anvil.player.api.model.Key;
import org.jetbrains.annotations.NotNull;

import java.util.EnumMap;
import java.util.Map;
import java.util.TreeMap;

/**
 * Reads the vanilla server's {@code reports/registries.json}: an object of every registry by its key, each with an
 * {@code entries} object of every entry by its key, each with its {@code protocol_id}. Only the registries
 * {@link VanillaRegistry} names are kept; one the version's game does not have is left out.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class RegistryReport {
	/**
	 * Reads the carried registries of one report.
	 *
	 * @param context what the report is, for failures, such as the version that wrote it
	 * @param report the parsed {@code registries.json}
	 * @return the key of each entry by its ID, for each carried registry the report has
	 * @throws IllegalStateException when the report breaks the expected shape
	 */
	public static @NotNull Map<VanillaRegistry, Map<Integer, Key>> registries(@NotNull String context, @NotNull JsonNode report) {
		if (!report.isObject()) throw new IllegalStateException(context + " is not an object of registries");

		Map<VanillaRegistry, Map<Integer, Key>> registries = new EnumMap<>(VanillaRegistry.class);
		for (VanillaRegistry registry : VanillaRegistry.values()) {
			JsonNode entries = report.path(registry.key().toString()).path("entries");
			if (entries.isMissingNode()) continue;
			if (!entries.isObject()) throw new IllegalStateException(context + " lists no entries of " + registry.key());

			registries.put(registry, entries(context + " " + registry.key(), entries));
		}

		return registries;
	}

	private static Map<Integer, Key> entries(String context, JsonNode entries) {
		Map<Integer, Key> keys = new TreeMap<>();
		for (Map.Entry<String, JsonNode> field : entries.properties()) {
			JsonNode id = field.getValue().path("protocol_id");
			if (!id.isIntegralNumber()) throw new IllegalStateException(context + " numbers " + field.getKey() + " with no protocol_id");
			if (keys.put(id.asInt(), Key.parse(field.getKey())) != null)
				throw new IllegalStateException(context + " numbers two entries " + id.asInt());
		}

		return keys;
	}
}

package me.whereareiam.anvil.platform.spigot;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.dataformat.yaml.YAMLGenerator;
import com.fasterxml.jackson.dataformat.yaml.YAMLMapper;
import me.whereareiam.anvil.api.process.ProcessFiles;
import me.whereareiam.anvil.api.process.model.MinecraftServer;
import me.whereareiam.anvil.platform.api.exception.PlatformException;
import me.whereareiam.anvil.platform.api.model.PlatformContext;
import me.whereareiam.anvil.platform.api.type.ForwardingMode;
import me.whereareiam.anvil.platform.server.ServerSettings;

import java.io.IOException;

/**
 * Applies Spigot listener settings and updates forwarding in the existing YAML document.
 */
final class SpigotConfiguration {
	private static final String SPIGOT_FILE = "spigot.yml";
	private final ServerSettings settings = new ServerSettings();
	private final YAMLMapper yaml = YAMLMapper.builder()
			.enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION)
			.disable(YAMLGenerator.Feature.WRITE_DOC_START_MARKER).build();

	void write(MinecraftServer server, PlatformContext context) throws IOException {
		if (context.forwarding().mode() == ForwardingMode.MODERN) throw new PlatformException("Spigot does not support modern forwarding");

		settings.write(server, context);

		ProcessFiles files = context.files();
		ObjectNode document = read(files);
		document.withObject("/settings").put("bungeecord", context.forwarding().mode() == ForwardingMode.LEGACY);
		files.write(SPIGOT_FILE, yaml.writeValueAsString(document));
	}

	private ObjectNode read(ProcessFiles files) throws IOException {
		if (!files.exists(SPIGOT_FILE)) return yaml.createObjectNode();
		JsonNode document = yaml.readTree(files.read(SPIGOT_FILE));
		if (document == null || document.isMissingNode()) return yaml.createObjectNode();
		if (document instanceof ObjectNode object) return object;

		throw new PlatformException("Spigot configuration must contain a YAML mapping: " + SPIGOT_FILE);
	}
}

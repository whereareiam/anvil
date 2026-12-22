package me.whereareiam.anvil.platform.paper;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.dataformat.yaml.YAMLGenerator;
import com.fasterxml.jackson.dataformat.yaml.YAMLMapper;
import me.whereareiam.anvil.api.process.ProcessFiles;
import me.whereareiam.anvil.api.process.model.MinecraftServer;
import me.whereareiam.anvil.api.version.model.MinecraftVersion;
import me.whereareiam.anvil.platform.api.exception.PlatformException;
import me.whereareiam.anvil.platform.api.model.PlatformContext;
import me.whereareiam.anvil.platform.api.type.ForwardingMode;
import me.whereareiam.anvil.platform.server.ServerSettings;

import java.io.IOException;

/**
 * Applies Paper runtime settings to existing properties and YAML documents.
 * Paper reads modern forwarding from {@code paper.yml} {@code settings.velocity-support} before
 * 1.19 and from {@code config/paper-global.yml} {@code proxies.velocity} since 1.19.
 */
final class PaperConfiguration {
	private static final MinecraftVersion GLOBAL_CONFIGURATION_SINCE = MinecraftVersion.parse("1.19");
	private static final String SPIGOT_FILE = "spigot.yml";
	private final ServerSettings settings = new ServerSettings();
	private final YAMLMapper yaml = YAMLMapper.builder()
			.enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION)
			.disable(YAMLGenerator.Feature.WRITE_DOC_START_MARKER).build();

	void write(MinecraftServer server, MinecraftVersion version, PlatformContext context) throws IOException {
		settings.write(server, context);
		writeForwarding(version, context);
	}

	private void writeForwarding(MinecraftVersion version, PlatformContext context) throws IOException {
		var forwarding = context.forwarding();
		boolean modern = forwarding.mode() == ForwardingMode.MODERN;
		boolean global = version.isAtLeast(GLOBAL_CONFIGURATION_SINCE);

		ProcessFiles files = context.files();
		String paperFile = global ? "config/paper-global.yml" : "paper.yml";
		ObjectNode paper = read(files, paperFile);

		ObjectNode velocity = paper.withObject(global ? "/proxies/velocity" : "/settings/velocity-support");
		velocity.put("enabled", modern);
		velocity.put("online-mode", forwarding.proxyOnlineMode());
		velocity.remove("secret");
		if (modern) {
			if (forwarding.secret() == null) throw new PlatformException("Modern forwarding requires a negotiated secret");
			velocity.put("secret", forwarding.secret());
		}
		files.write(paperFile, yaml.writeValueAsString(paper));

		ObjectNode spigot = read(files, SPIGOT_FILE);
		spigot.withObject("/settings").put("bungeecord", forwarding.mode() == ForwardingMode.LEGACY);
		files.write(SPIGOT_FILE, yaml.writeValueAsString(spigot));
	}

	private ObjectNode read(ProcessFiles files, String file) throws IOException {
		if (!files.exists(file)) return yaml.createObjectNode();
		JsonNode document = yaml.readTree(files.read(file));
		if (document == null || document.isMissingNode()) return yaml.createObjectNode();
		if (document instanceof ObjectNode object) return object;
		throw new PlatformException("Paper configuration must contain a YAML mapping: " + file);
	}
}

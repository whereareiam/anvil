package me.whereareiam.anvil.workbench.server.config;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.dataformat.toml.TomlMapper;
import lombok.Builder;
import lombok.Singular;
import lombok.Value;
import me.whereareiam.anvil.workbench.api.exception.WorkbenchException;
import me.whereareiam.anvil.workbench.api.model.DownloadPolicy;
import me.whereareiam.anvil.workbench.api.model.WorkbenchFacts;
import me.whereareiam.anvil.workbench.protocol.WireProtocol;
import me.whereareiam.anvil.workbench.server.type.DownloadLimit;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.net.InetAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * How a workbench's operator set it up: where it keeps its data, the address it listens on, its name, and what it
 * allows the engines that use it. Read from {@code workbench.toml} in the data directory:
 *
 * <pre>{@code
 * name = "workstation"
 * port = 7400
 *
 * [policy]
 * execution = ["docker"]          # "docker", "local", or both
 * reaches = ["*.mojang.com"]      # hosts processes may contact; "*" is every host
 * downloads = "refresh"           # "refresh", "missing" or "none": the most the workbench downloads
 * processors = 8                  # most one engine's scenario may use; 0 is the machine's
 * memoryMegabytes = 16384
 *
 * [images]                        # image per Java version that containers run Java processes in
 * "temurin:21" = "eclipse-temurin:21-jdk"
 * }</pre>
 */
@Value
@Builder(toBuilder = true)
public class ServerSettings {
	/**
	 * Execution provider that runs processes as containers.
	 */
	public static final String DOCKER = "docker";
	/**
	 * Execution provider that runs processes directly on the machine.
	 */
	public static final String LOCAL = "local";

	@NotNull Path dataDirectory;
	@NotNull String name;
	@NotNull String bindAddress;
	int port;

	/**
	 * Execution providers engines may use, in order of preference.
	 */
	@NotNull
	@Singular("execution")
	List<String> executions;

	/**
	 * Hosts processes may contact; {@code *} is every host.
	 */
	@NotNull
	@Singular("reach")
	List<String> reaches;

	/**
	 * The most the workbench downloads for an engine.
	 */
	@NotNull
	@Builder.Default
	DownloadLimit downloads = DownloadLimit.REFRESH;

	/**
	 * Processors a scenario may use; 0 is the machine's.
	 */
	int processors;

	/**
	 * Memory a scenario may use in MiB; 0 is the machine's.
	 */
	int memoryMegabytes;

	/**
	 * Docker images that run Java processes, keyed by {@code <distribution>:<feature>}, such as {@code temurin:21}.
	 */
	@NotNull
	@Singular("image")
	Map<String, String> images;

	/**
	 * Reads the settings of a data directory, which need not hold a {@code workbench.toml}.
	 *
	 * @param dataDirectory workbench data directory
	 * @return settings with every omitted member at its default
	 * @throws IOException when the file cannot be read
	 * @throws IllegalArgumentException when the policy sets {@code downloads} to an unknown word
	 */
	public static @NotNull ServerSettings read(@NotNull Path dataDirectory) throws IOException {
		Path file = dataDirectory.resolve("workbench.toml");
		JsonNode root = Files.exists(file) ? new TomlMapper().readTree(file.toFile()) : new TomlMapper().createObjectNode();
		JsonNode policy = root.path("policy");

		var settings = builder()
				.dataDirectory(dataDirectory.toAbsolutePath().normalize())
				.name(root.path("name").asText(hostName()))
				.bindAddress(root.path("bind").asText("0.0.0.0"))
				.port(root.path("port").asInt(WireProtocol.DEFAULT_PORT))
				.processors(policy.path("processors").asInt(0))
				.memoryMegabytes(policy.path("memoryMegabytes").asInt(0));
		root.path("images").fields().forEachRemaining(image -> settings.image(image.getKey(), image.getValue().asText()));

		List<String> executions = strings(policy.path("execution"));
		settings.executions(executions.isEmpty() ? List.of(DOCKER) : executions);
		List<String> reaches = strings(policy.path("reaches"));
		settings.reaches(reaches.isEmpty() ? List.of("*") : reaches);
		if (policy.has("downloads")) settings.downloads(limit(policy.path("downloads").asText()));

		return settings.build();
	}

	/**
	 * Returns where the workbench caches what it downloads.
	 *
	 * @return cache directory
	 */
	public @NotNull Path cacheDirectory() {
		return dataDirectory.resolve("cache");
	}

	/**
	 * Returns where engines lay out their runs.
	 *
	 * @return work directory
	 */
	public @NotNull Path workDirectory() {
		return dataDirectory.resolve("work");
	}

	/**
	 * Returns where the workbench keeps the files engines stored.
	 *
	 * @return directory of stored files
	 */
	public @NotNull Path storeDirectory() {
		return dataDirectory.resolve("store");
	}

	/**
	 * Narrows a workbench's facts to what this policy allows engines.
	 *
	 * @param facts facts of the machine
	 * @return facts under this policy, named after this workbench
	 */
	public @NotNull WorkbenchFacts restrict(@NotNull WorkbenchFacts facts) {
		return facts.toBuilder()
				.workbenchName(name)
				.local(false)
				.processors(processors > 0 ? Math.min(processors, facts.processors()) : facts.processors())
				.memoryMegabytes(memoryMegabytes > 0 ? Math.min(memoryMegabytes, facts.memoryMegabytes()) : facts.memoryMegabytes())
				.clearReachableHosts()
				.reachableHosts(reaches)
				.build();
	}

	/**
	 * Narrows what an engine asks the workbench to download to what this policy allows. An engine that refreshes is
	 * refused where that is forbidden, since its run would otherwise test what the workbench happened to keep.
	 *
	 * @param requested the engine's own download policy
	 * @return what the workbench downloads for the engine
	 * @throws WorkbenchException when the engine refreshes and this policy forbids it
	 */
	public @NotNull DownloadPolicy restrict(@NotNull DownloadPolicy requested) {
		if (requested.refresh() && downloads != DownloadLimit.REFRESH)
			throw new WorkbenchException("Workbench '" + name + "' refreshes no downloads: its operator set downloads = \""
					+ downloads.word() + "\". Run without anvil.refresh.");

		return downloads == DownloadLimit.NONE ? requested.toBuilder().offline(true).build() : requested;
	}

	private static DownloadLimit limit(String word) {
		return DownloadLimit.of(word).orElseThrow(() -> new IllegalArgumentException("The policy sets downloads = \"" + word
				+ "\", which is none of " + Arrays.stream(DownloadLimit.values()).map(DownloadLimit::word)
				.collect(Collectors.joining(", "))));
	}

	private static List<String> strings(JsonNode node) {
		List<String> values = new ArrayList<>();
		if (node.isTextual()) values.add(node.asText());
		node.forEach(value -> values.add(value.asText()));

		return values;
	}

	private static String hostName() {
		try {
			return InetAddress.getLocalHost().getHostName();
		} catch (IOException unknown) {
			return "workbench";
		}
	}
}

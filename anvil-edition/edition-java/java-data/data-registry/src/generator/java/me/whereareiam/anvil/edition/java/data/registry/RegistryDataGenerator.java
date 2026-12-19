package me.whereareiam.anvil.edition.java.data.registry;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import me.whereareiam.anvil.edition.java.data.registry.generator.GenerationRequest;
import me.whereareiam.anvil.edition.java.data.registry.generator.RegistryReport;
import me.whereareiam.anvil.edition.java.data.registry.model.RegistryDataSource;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

/**
 * Generates the registry data this module commits, when {@code pinRegistryData} runs: the registries of each pinned
 * protocol, read from its server's {@code reports/registries.json}, and the index of every protocol, written through
 * {@link RegistryDataCodec} as {@link JavaRegistryData} reads them. It lives in this package to construct registries
 * and the index as the runtime does.
 *
 * <p>The build runs it with one argument, the {@link GenerationRequest} as JSON.</p>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class RegistryDataGenerator {
	private static final ObjectMapper JSON = new ObjectMapper();

	/**
	 * Generates the data a request asks for.
	 *
	 * @param arguments the request as JSON, alone
	 * @throws IOException when a file cannot be read or written
	 * @throws IllegalStateException when a report breaks the expected shape
	 */
	public static void main(String @NotNull [] arguments) throws IOException {
		if (arguments.length != 1)
			throw new IllegalArgumentException("The registry data generator takes one argument, its request as JSON");

		generate(JSON.readValue(arguments[0], GenerationRequest.class));
	}

	/**
	 * Generates the data a request asks for.
	 *
	 * @param request the request
	 * @throws IOException when a file cannot be read or written
	 * @throws IllegalStateException when a report breaks the expected shape
	 */
	public static void generate(@NotNull GenerationRequest request) throws IOException {
		Path output = clean(request.output());
		Set<Integer> protocols = new TreeSet<>();
		for (GenerationRequest.ReportedProtocol reported : request.protocols()) {
			ProtocolRegistries registries = registries(reported);
			try (OutputStream file = Files.newOutputStream(output.resolve(JavaRegistryData.registryResource(reported.protocol())))) {
				RegistryDataCodec.writeRegistries(registries, file);
			}
			protocols.add(reported.protocol());
		}

		try (OutputStream file = Files.newOutputStream(output.resolve(JavaRegistryData.indexResource()))) {
			RegistryDataCodec.writeIndex(new JavaRegistryData(protocols), file);
		}
	}

	private static ProtocolRegistries registries(GenerationRequest.ReportedProtocol reported) throws IOException {
		String context = "The registries.json of Minecraft " + reported.minecraft();
		List<Registry> registries = RegistryReport.registries(context, JSON.readTree(reported.registries().toFile()))
				.entrySet().stream()
				.map(entry -> new Registry(entry.getKey(), entry.getValue()))
				.toList();
		RegistryDataSource source = RegistryDataSource.builder()
				.minecraft(reported.minecraft())
				.server(reported.server())
				.build();

		return new ProtocolRegistries(reported.protocol(), source, registries);
	}

	/**
	 * Empties the output directory, so no data of a protocol the request no longer lists remains.
	 */
	private static Path clean(Path output) throws IOException {
		if (Files.exists(output))
			try (Stream<Path> paths = Files.walk(output)) {
				for (Path path : paths.sorted(Comparator.reverseOrder()).filter(path -> !path.equals(output)).toList())
					Files.delete(path);
			}

		return Files.createDirectories(output);
	}
}

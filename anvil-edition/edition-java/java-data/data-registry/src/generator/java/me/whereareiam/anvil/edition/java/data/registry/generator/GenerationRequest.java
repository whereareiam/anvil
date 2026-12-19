package me.whereareiam.anvil.edition.java.data.registry.generator;

import lombok.Builder;
import lombok.Singular;
import lombok.Value;
import lombok.extern.jackson.Jacksonized;
import org.jetbrains.annotations.NotNull;

import java.nio.file.Path;
import java.util.List;

/**
 * What the build asks the generator for, as one JSON argument: the directory to write into and, for each pinned
 * protocol, the server whose reports it ran and the {@code registries.json} the reports wrote. The build's
 * {@code PinRegistryData} writes it.
 */
@Value
@Builder
@Jacksonized
public class GenerationRequest {
	/**
	 * The committed resource directory of {@code JavaRegistryData}'s package, which the generator replaces.
	 */
	@NotNull Path output;
	/**
	 * Each pinned protocol and its report.
	 */
	@Singular
	@NotNull List<ReportedProtocol> protocols;

	/**
	 * One protocol's report.
	 */
	@Value
	@Builder
	@Jacksonized
	public static class ReportedProtocol {
		/**
		 * The protocol number.
		 */
		int protocol;
		/**
		 * The Minecraft version of the server that reported it, such as {@code 1.21.1}.
		 */
		@NotNull String minecraft;
		/**
		 * The SHA-1 of the server JAR.
		 */
		@NotNull String server;
		/**
		 * The {@code reports/registries.json} the server wrote.
		 */
		@NotNull Path registries;
	}
}

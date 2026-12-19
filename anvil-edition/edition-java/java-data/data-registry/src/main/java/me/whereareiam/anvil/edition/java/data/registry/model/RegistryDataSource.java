package me.whereareiam.anvil.edition.java.data.registry.model;

import lombok.Builder;
import lombok.Value;
import org.jetbrains.annotations.NotNull;

/**
 * Where a protocol's registry data comes from: the vanilla server whose data reports numbered its registries.
 */
@Value
@Builder
public class RegistryDataSource {
	/**
	 * The Minecraft version of the server, such as {@code 1.21.1}.
	 */
	@NotNull String minecraft;
	/**
	 * The SHA-1 of the server JAR, as Mojang's version manifest names it.
	 */
	@NotNull String server;
}

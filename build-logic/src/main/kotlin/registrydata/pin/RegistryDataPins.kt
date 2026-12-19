package me.whereareiam.anvil.buildlogic.registrydata.pin

/**
 * The pins of `registry-data.toml`: for each protocol, the vanilla server whose data reports the protocol's registry
 * data comes from.
 *
 * @property releases the release rows, ordered by protocol
 */
data class RegistryDataPins(val releases: List<Release>) {
	/**
	 * One protocol, whose Minecraft versions share their registries, and the server that reports them.
	 *
	 * @property protocol the Minecraft protocol number, such as `767`, which names the generated data
	 * @property minecraft the Minecraft version whose server reports the registries, such as `1.21.1`, as Mojang's
	 * version manifest names it
	 * @property java the Java feature release the server runs on to report, an LTS the version runs on
	 * @property server the SHA-1 of the version's server JAR, as the version's manifest names it, empty until
	 * `pinRegistryData` pinned it
	 */
	data class Release(val protocol: Int, val minecraft: String, val java: Int, val server: String) {
		/**
		 * Whether the row pins its server JAR.
		 */
		val pinned: Boolean
			get() = server.isNotEmpty()
	}
}

plugins {
	id("module-adapter-segment")
}

// MCProtocolLib 1.19.4 signs chat, merged the mob and painting spawns into the entity spawn, resolves sounds itself,
// sends the block-change sequence with uses, names the dimension type by its key and the spawn point's block by a
// vector, numbers menus, effects and command parsers by the index of their constants and reports disconnect reasons
// as components; the segment takes every 1.18.2 class but the translations of these areas and brings its own.
segment {
	extends(projects.anvilPlayer.playerLibrary.libraryMcprotocol.mcprotocolJava.v1182)
	replaces(
		"me.whereareiam.anvil.player.library.mcprotocol.client.v1_18_2.chat.ChatPackets",
		"me.whereareiam.anvil.player.library.mcprotocol.client.v1_18_2.world.ChunkPackets",
		"me.whereareiam.anvil.player.library.mcprotocol.client.v1_18_2.chat.CommandPackets",
		"me.whereareiam.anvil.player.library.mcprotocol.client.v1_18_2.connection.ConnectionPackets",
		"me.whereareiam.anvil.player.library.mcprotocol.client.v1_18_2.entity.EntityDataTable",
		"me.whereareiam.anvil.player.library.mcprotocol.client.v1_18_2.entity.EntityPackets",
		"me.whereareiam.anvil.player.library.mcprotocol.client.v1_18_2.player.InteractionPackets",
		"me.whereareiam.anvil.player.library.mcprotocol.client.v1_18_2.ReleaseRegistries",
		"me.whereareiam.anvil.player.library.mcprotocol.client.v1_18_2.world.SoundPackets",
		"me.whereareiam.anvil.player.library.mcprotocol.client.v1_18_2.world.WorldPackets",
	)
}

dependencies {
	implementation(projects.anvilEdition.editionJava.javaData.dataRegistry)
	implementation(projects.anvilPlayer.playerLibrary.libraryMcprotocol.mcprotocolAdventure)
	implementation(projects.anvilPlayer.playerLibrary.libraryMcprotocol.mcprotocolApi)
	implementation(projects.anvilPlayer.playerLibrary.libraryMcprotocol.mcprotocolNetty)

	testImplementation(testFixtures(projects.anvilPlayer.playerLibrary.libraryMcprotocol.mcprotocolApi))
}

// The release bundles packetlib, which opens one io_uring ring per event-loop thread, and a ring for every core can
// exceed the locked memory a machine allows; tests that connect use as few threads as workers do.
tasks.test {
	systemProperty("io.netty.eventLoopThreads", 4)
}

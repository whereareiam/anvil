plugins {
	id("module-adapter-segment")
}

// MCProtocolLib 1.21.11 keeps the client and overlay translations of the chain and the release-neutral parts of the
// other areas; the segment replaces the classes whose release changed or that no longer link against it, and the
// connection moments, because Minecraft 1.21.11 tells a dimension type's fast lava by an environment attribute instead
// of its ultrawarm flag.
segment {
	extends(projects.anvilPlayer.playerLibrary.libraryMcprotocol.mcprotocolJava.v1211)
	replaces(
		"me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.world.BorderPackets",
		"me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.chat.ChatPackets",
		"me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.world.ChunkPackets",
		"me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.session.ClientPacketListener",
		"me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.chat.CommandPackets",
		"me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.inventory.ComponentItemTranslator",
		"me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.connection.ConnectionPackets",
		"me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.connection.CookiePackets",
		"me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.entity.EntityDataTable",
		"me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.entity.EntityPackets",
		"me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.inventory.InventoryPackets",
		"me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.player.PlayerPackets",
		"me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.world.SoundPackets",
		"me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.session.TeleportAnswer",
		"me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.TextTranslator",
		"me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.world.WorldPackets",
		"me.whereareiam.anvil.player.library.mcprotocol.client.v1_21_1.configuration.ClientConfiguration",
		"me.whereareiam.anvil.player.library.mcprotocol.client.v1_21_1.session.ClientProtocol",
		"me.whereareiam.anvil.player.library.mcprotocol.client.v1_21_1.player.InteractionPackets",
		"me.whereareiam.anvil.player.library.mcprotocol.client.v1_21_1.session.FramedClientSession",
		"me.whereareiam.anvil.player.library.mcprotocol.client.v1_21_1.session.TcpClientSessions",
	)
}

dependencies {
	implementation(projects.anvilEdition.editionJava.javaData.dataRegistry)
	implementation(projects.anvilPlayer.playerLibrary.libraryMcprotocol.mcprotocolAdventure)
	implementation(projects.anvilPlayer.playerLibrary.libraryMcprotocol.mcprotocolApi)
	implementation(projects.anvilPlayer.playerLibrary.libraryMcprotocol.mcprotocolNetty)

	testImplementation(testFixtures(projects.anvilPlayer.playerLibrary.libraryMcprotocol.mcprotocolApi))
}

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
		"me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.BorderPackets",
		"me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.ChatPackets",
		"me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.ChunkPackets",
		"me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.ClientPacketListener",
		"me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.CommandPackets",
		"me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.ComponentItemTranslator",
		"me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.ConnectionPackets",
		"me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.CookiePackets",
		"me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.EntityDataTable",
		"me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.EntityPackets",
		"me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.InventoryPackets",
		"me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.PlayerPackets",
		"me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.SoundPackets",
		"me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.TeleportAnswer",
		"me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.TextTranslator",
		"me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.WorldPackets",
		"me.whereareiam.anvil.player.library.mcprotocol.client.v1_21_1.ClientConfiguration",
		"me.whereareiam.anvil.player.library.mcprotocol.client.v1_21_1.ClientProtocol",
		"me.whereareiam.anvil.player.library.mcprotocol.client.v1_21_1.InteractionPackets",
		"me.whereareiam.anvil.player.library.mcprotocol.client.v1_21_1.FramedClientSession",
		"me.whereareiam.anvil.player.library.mcprotocol.client.v1_21_1.TcpClientSessions",
	)
}

dependencies {
	implementation(projects.anvilEdition.editionJava.javaData.dataRegistry)
	implementation(projects.anvilPlayer.playerLibrary.libraryMcprotocol.mcprotocolAdventure)
	implementation(projects.anvilPlayer.playerLibrary.libraryMcprotocol.mcprotocolApi)
	implementation(projects.anvilPlayer.playerLibrary.libraryMcprotocol.mcprotocolNetty)

	testImplementation(testFixtures(projects.anvilPlayer.playerLibrary.libraryMcprotocol.mcprotocolApi))
}

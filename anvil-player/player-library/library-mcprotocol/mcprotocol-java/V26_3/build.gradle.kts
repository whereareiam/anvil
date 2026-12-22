plugins {
	id("module-adapter-segment")
}

// Minecraft 26.3 accepts a teleport with the position and view it results in, plays arm swings on the server and
// follows an attack with a punch, types registry data as any tag and syncs an entity's position in steps. The segment
// takes every 26.1 class but those that changed and brings its own.
segment {
	extends(projects.anvilPlayer.playerLibrary.libraryMcprotocol.mcprotocolJava.v2612)
	replaces(
		"me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.configuration.ConfigurationPackets",
		"me.whereareiam.anvil.player.library.mcprotocol.client.v1_21_11.entity.EntityPackets",
		"me.whereareiam.anvil.player.library.mcprotocol.client.v1_21_11.session.ReleaseAnswers",
		"me.whereareiam.anvil.player.library.mcprotocol.client.v26_1_2.player.InteractionPackets",
	)
}

dependencies {
	implementation(projects.anvilEdition.editionJava.javaData.dataRegistry)
	implementation(projects.anvilPlayer.playerLibrary.libraryMcprotocol.mcprotocolAdventure)
	implementation(projects.anvilPlayer.playerLibrary.libraryMcprotocol.mcprotocolApi)
	implementation(projects.anvilPlayer.playerLibrary.libraryMcprotocol.mcprotocolNetty)

	testImplementation(testFixtures(projects.anvilPlayer.playerLibrary.libraryMcprotocol.mcprotocolApi))
}

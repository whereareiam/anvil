plugins {
	id("module-adapter-segment")
}

// Minecraft 1.17 added state IDs to containers, packets of their own to titles and to each change of the world border,
// the long argument to commands, the frozen ticks to every entity's data and the angle to the spawn point, gave the
// player's death a packet of its own and renamed the removal of entities, and its library renamed its effects after
// their vanilla keys; the segment takes every 1.16.5 class but the translations of these areas and the client's answers
// and brings its own.
segment {
	extends(projects.anvilPlayer.playerLibrary.libraryMcprotocol.mcprotocolJava.v1165)
	replaces(
		"me.whereareiam.anvil.player.library.mcprotocol.client.v1_16_5.world.BorderPackets",
		"me.whereareiam.anvil.player.library.mcprotocol.client.v1_16_5.chat.CommandPackets",
		"me.whereareiam.anvil.player.library.mcprotocol.client.v1_16_5.entity.EffectPackets",
		"me.whereareiam.anvil.player.library.mcprotocol.client.v1_16_5.entity.EntityDataTable",
		"me.whereareiam.anvil.player.library.mcprotocol.client.v1_16_5.entity.EntityPackets",
		"me.whereareiam.anvil.player.library.mcprotocol.client.v1_16_5.player.HealthPackets",
		"me.whereareiam.anvil.player.library.mcprotocol.client.v1_16_5.inventory.InventoryPackets",
		"me.whereareiam.anvil.player.library.mcprotocol.client.v1_16_5.session.ReleaseAnswers",
		"me.whereareiam.anvil.player.library.mcprotocol.client.v1_16_5.chat.OverlayPackets",
		"me.whereareiam.anvil.player.library.mcprotocol.client.v1_16_5.world.WorldPackets",
	)
}

dependencies {
	implementation(projects.anvilEdition.editionJava.javaData.dataRegistry)
	implementation(projects.anvilPlayer.playerLibrary.libraryMcprotocol.mcprotocolAdventure)
	implementation(projects.anvilPlayer.playerLibrary.libraryMcprotocol.mcprotocolApi)
	implementation(projects.anvilPlayer.playerLibrary.libraryMcprotocol.mcprotocolNetty)

	testImplementation(testFixtures(projects.anvilPlayer.playerLibrary.libraryMcprotocol.mcprotocolApi))
}

plugins {
	id("module-assembly")
}

description = "Default aggregate containing the built-in player and process capabilities"

toolkitPublish {
	artifactId.set("default")
}

dependencies {
	api(projects.anvilCapability.capabilityPlayer.capabilityPlayerBuiltin.builtinCommands)
	api(projects.anvilCapability.capabilityPlayer.capabilityPlayerBuiltin.builtinCookies)
	api(projects.anvilCapability.capabilityPlayer.capabilityPlayerBuiltin.builtinDialogs)
	api(projects.anvilCapability.capabilityPlayer.capabilityPlayerBuiltin.builtinEntities)
	api(projects.anvilCapability.capabilityPlayer.capabilityPlayerBuiltin.builtinInteraction)
	api(projects.anvilCapability.capabilityPlayer.capabilityPlayerBuiltin.builtinInventory)
	api(projects.anvilCapability.capabilityPlayer.capabilityPlayerBuiltin.builtinMessages)
	api(projects.anvilCapability.capabilityPlayer.capabilityPlayerBuiltin.builtinMovement)
	api(projects.anvilCapability.capabilityPlayer.capabilityPlayerBuiltin.builtinPackets)
	api(projects.anvilCapability.capabilityPlayer.capabilityPlayerBuiltin.builtinPayloads)
	api(projects.anvilCapability.capabilityPlayer.capabilityPlayerBuiltin.builtinOverlays)
	api(projects.anvilCapability.capabilityPlayer.capabilityPlayerBuiltin.builtinSession)
	api(projects.anvilCapability.capabilityPlayer.capabilityPlayerBuiltin.builtinSounds)
	api(projects.anvilCapability.capabilityPlayer.capabilityPlayerBuiltin.builtinVitals)
	api(projects.anvilCapability.capabilityPlayer.capabilityPlayerBuiltin.builtinWorld)
	api(projects.anvilCapability.capabilityProcess.capabilityProcessBuiltin.builtinDispatch)
	api(projects.anvilCapability.capabilityProcess.capabilityProcessBuiltin.builtinNetwork)
	api(projects.anvilCapability.capabilityProcess.capabilityProcessBuiltin.builtinPlayers)
	api(projects.anvilCapability.capabilityProcess.capabilityProcessBuiltin.builtinTicks)
	api(projects.anvilCapability.capabilityProcess.capabilityProcessBuiltin.builtinWorlds)
}

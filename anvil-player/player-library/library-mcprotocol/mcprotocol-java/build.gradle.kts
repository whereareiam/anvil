plugins {
	alias(libs.plugins.toolkit.shipshape)

	id("module-adapter")
	id("module-assembly")
}

// Every segment has these packages below its version package, each with only the classes its release changed.
shipshape {
	roleFolders.addAll("session", "configuration", "connection", "chat", "entity", "player", "world", "inventory")
}

description = "MCProtocolLib client segments; the worker loads the one selected for its release"

toolkitPublish {
	artifactId.set("mcprotocol-client")
}

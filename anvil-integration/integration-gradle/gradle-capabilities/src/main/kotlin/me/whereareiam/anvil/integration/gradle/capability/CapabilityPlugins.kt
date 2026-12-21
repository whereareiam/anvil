package me.whereareiam.anvil.integration.gradle.capability

import me.whereareiam.anvil.integration.gradle.AnvilBasePlugin
import me.whereareiam.anvil.integration.gradle.AnvilExtension
import org.gradle.api.Plugin
import org.gradle.api.Project

private fun Project.installCapability(artifact: String) {
	pluginManager.apply(AnvilBasePlugin::class.java)
	val anvil = extensions.getByType(AnvilExtension::class.java)
	dependencies.add(anvil.sourceSet.implementationConfigurationName, anvil.module(artifact))
}

abstract class CapabilityPlugin(private val artifact: String) : Plugin<Project> {
	final override fun apply(project: Project) = project.installCapability(artifact)
}

class SessionPlugin : CapabilityPlugin("builtin-session")
class DispatchPlugin : CapabilityPlugin("builtin-dispatch")
class NetworkPlugin : CapabilityPlugin("builtin-network")
class PlayersPlugin : CapabilityPlugin("builtin-players")
class MessagesPlugin : CapabilityPlugin("builtin-messages")
class MovementPlugin : CapabilityPlugin("builtin-movement")
class PacketsPlugin : CapabilityPlugin("builtin-packets")
class InventoryPlugin : CapabilityPlugin("builtin-inventory")
class InteractionPlugin : CapabilityPlugin("builtin-interaction")
class CommandsPlugin : CapabilityPlugin("builtin-commands")
class DialogsPlugin : CapabilityPlugin("builtin-dialogs")
class CookiesPlugin : CapabilityPlugin("builtin-cookies")
class PayloadsPlugin : CapabilityPlugin("builtin-payloads")
class OverlaysPlugin : CapabilityPlugin("builtin-overlays")
class SoundsPlugin : CapabilityPlugin("builtin-sounds")
class EntitiesPlugin : CapabilityPlugin("builtin-entities")
class VitalsPlugin : CapabilityPlugin("builtin-vitals")
class WorldPlugin : CapabilityPlugin("builtin-world")
class WorldsPlugin : CapabilityPlugin("builtin-worlds")
class TicksPlugin : CapabilityPlugin("builtin-ticks")
class DefaultPlugin : CapabilityPlugin("default")

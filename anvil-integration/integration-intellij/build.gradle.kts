import me.whereareiam.toolkit.shipshape.rule.language.LanguageRules

plugins {
	// The feature modules write their views in Kotlin. Gradle loads a plugin once per class loader, and this
	// project's conventions put the Kotlin plugin on the class loader the feature modules inherit.
	alias(libs.plugins.kotlin.jvm) apply false
	alias(libs.plugins.kotlin.lombok) apply false
	alias(libs.plugins.toolkit.shipshape)
	id("module-java")
	id("test-intellij")
}

description = "IntelliJ IDEA plugin for Anvil, assembled from the integration's feature modules"

// Ships to the JetBrains Marketplace rather than through Maven publication.
architecture {
	kind = assembly
	// IntelliJ is a frontend for tooling, with IDE-specific contracts in intellij-api.
	family = projects.anvilTooling.path
}

// Boundaries of the plugin that answer whatever is thrown. A build without the IntelliJ modules leaves them out.
shipshape {
	exempt(LanguageRules.CATCHES_EVERYTHING, "me.whereareiam.anvil.integration.intellij.account.signin.AccountSignIn",
		"The sign-in's end: its future completes with whatever the preparation, the processes or the output's reader threw, or the dialog waits forever")
	exempt(LanguageRules.CATCHES_EVERYTHING, "me.whereareiam.anvil.integration.intellij.account.storage.StagedAccountDirectory",
		"Undoes a half-made staging whatever stopped it, or copied credentials stay behind in the temporary directory")
	exempt(LanguageRules.CATCHES_EVERYTHING, "me.whereareiam.anvil.integration.intellij.account.view.BackgroundWork",
		"The accounts window's background thread: whatever a step threw is shown and ends the work, or the window stays busy")
	exempt(LanguageRules.CATCHES_EVERYTHING, "me.whereareiam.anvil.integration.intellij.gradle.sync.SyncOperation",
		"The IDE's importer is foreign code; whatever it threw ends the sync's future, or its listeners stay registered and discovery waits forever")
	exempt(LanguageRules.CATCHES_EVERYTHING, "me.whereareiam.anvil.integration.intellij.scenario.tooling.LaunchListeners",
		"Listener dispatch: one failing listener must not keep the launch's events from the others, and its failure ends the launch")
	exempt(LanguageRules.CATCHES_EVERYTHING, "me.whereareiam.anvil.integration.intellij.scenario.tooling.ToolingHost",
		"Listener dispatch: a launch starts whatever a listener threw, or every later launch waits for one that never ends")
	exempt(LanguageRules.CATCHES_EVERYTHING, "me.whereareiam.anvil.integration.intellij.scenario.tooling.ToolingLaunch",
		"The launch's thread: whatever a step or its cleanup threw becomes the launch's failure, or its outcome never completes and the next launch waits forever")
	exempt(LanguageRules.CATCHES_EVERYTHING, "me.whereareiam.anvil.integration.intellij.scenario.tooling.process.CleanupFailures",
		"The tooling processes' cleanup owner: every step runs whatever an earlier one threw, or runner and build processes stay alive")
	exempt(LanguageRules.CATCHES_EVERYTHING, "me.whereareiam.anvil.integration.intellij.scenario.tooling.protocol.ToolingClient",
		"Reads the runner's messages: whatever a line or its receiver threw closes the connection, or open requests never complete")
	exempt(LanguageRules.CATCHES_EVERYTHING, "me.whereareiam.anvil.integration.intellij.scenario.tooling.protocol.ToolingRequests",
		"Request owner on the tooling wire: every exchange completes with whatever writing or decoding threw, or the caller waits forever")
	exempt(LanguageRules.CATCHES_EVERYTHING, "me.whereareiam.anvil.integration.intellij.source.ProjectBuildIntegrations",
		"A build integration's sync is foreign extension code; its failure joins the others' results, or one integration keeps the rest from syncing")
}

intellijPlatformModule {
	bundledPlugins.add("org.jetbrains.plugins.gradle")
}

dependencies {
	implementation(projects.anvilIntegration.integrationIntellij.intellijAccount)
	implementation(projects.anvilIntegration.integrationIntellij.intellijApi)
	implementation(projects.anvilIntegration.integrationIntellij.intellijCommon)
	implementation(projects.anvilIntegration.integrationIntellij.intellijGradle)
	implementation(projects.anvilIntegration.integrationIntellij.intellijScenario)

	testImplementation(projects.anvilIntegration.integrationIntellij.intellijApi)
}

tasks.processResources {
	from(rootProject.file("assets/branding/anvil-light.svg")) {
		into("META-INF")
		rename { "pluginIcon.svg" }
	}
	from(rootProject.file("assets/branding/anvil-dark.svg")) {
		into("META-INF")
		rename { "pluginIcon_dark.svg" }
	}
}

// The plugin's own tests check its composition; each feature module's tests run with it.
tasks.test {
	dependsOn(subprojects.map { "${it.path}:test" })
}

tasks.named("build") {
	dependsOn(subprojects.map { "${it.path}:build" })
}

val verificationIdePath = providers.gradleProperty("anvil.intellijVerificationPath")

intellijPlatform {
	projectName = "anvil-intellij"
	buildSearchableOptions = false

	pluginConfiguration {
		id = "me.whereareiam.anvil"
		name = "Anvil"
		version = project.version.toString()
		ideaVersion {
			sinceBuild = "252"
			// Open-ended, so every new IDE release lists the plugin; the Marketplace verifier reports any break.
			untilBuild = provider { null }
		}
		changeNotes = providers.fileContents(layout.projectDirectory.file("marketplace/change-notes.html")).asText
		vendor {
			name = "whereareiam"
			url = "https://github.com/whereareiam"
		}
	}

	// Release publication supplies these values from repository secrets; local builds leave them unset.
	signing {
		certificateChain = providers.environmentVariable("INTELLIJ_CERTIFICATE_CHAIN")
		privateKey = providers.environmentVariable("INTELLIJ_PRIVATE_KEY")
		password = providers.environmentVariable("INTELLIJ_PRIVATE_KEY_PASSWORD")
	}

	publishing {
		token = providers.environmentVariable("JETBRAINS_MARKETPLACE_TOKEN")
		// Pre-release versions such as 1.0.0-beta.1 go to the EAP channel; plain versions are stable.
		channels = listOf(if (project.version.toString().contains('-')) "eap" else "default")
	}

	pluginVerification {
		ides {
			create("IC", libs.versions.intellij.idea)
			if (verificationIdePath.isPresent)
				local(verificationIdePath)
			else
				create("IU", libs.versions.intellij.verify)
		}
	}
}

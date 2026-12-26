package me.whereareiam.anvil.integration.gradle.task

import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.options.Option
import org.gradle.work.DisableCachingByDefault

/**
 * Runs the scenario runner for a scenario selected with `--scenario=<name>` or `--definition=<class>`.
 *
 * [ScenarioRunTask] starts it and [ScenarioDownloadTask] downloads what it needs.
 */
@DisableCachingByDefault(because = "The runner works on external servers and Anvil's own cache")
abstract class ScenarioSelectionTask : ScenarioRunnerTask() {
    /**
     * Scenario selected at the command line.
     */
    @get:Input
    @get:Optional
    abstract val scenario: Property<String>

    /**
     * Definition class selected at the command line.
     */
    @get:Input
    @get:Optional
    abstract val definition: Property<String>

    /**
     * Selects a scenario with --scenario=name.
     */
    @Option(option = "scenario", description = "Name of the scenario")
    fun selectScenario(value: String) {
        scenario.set(value)
    }

    /**
     * Selects a definition class with --definition=class.name.
     */
    @Option(option = "definition", description = "Definition class of the scenario")
    fun selectDefinition(value: String) {
        definition.set(value)
    }

    /**
     * The runner's options for the selection, none when nothing is selected.
     */
    protected fun selection(): List<String> =
        listOfNotNull(scenario.orNull?.let { "--scenario=$it" }, definition.orNull?.let { "--definition=$it" })
}

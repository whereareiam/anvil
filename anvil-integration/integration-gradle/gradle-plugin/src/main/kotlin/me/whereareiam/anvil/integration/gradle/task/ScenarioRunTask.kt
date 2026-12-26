package me.whereareiam.anvil.integration.gradle.task

import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault

/**
 * Starts one scenario in the foreground, selected with `--scenario=<name>` or `--definition=<class>`.
 */
@DisableCachingByDefault(because = "The task intentionally starts long-running external server processes")
abstract class ScenarioRunTask : ScenarioSelectionTask() {
    /**
     * Starts the selected scenario and keeps it running in the foreground.
     */
    @TaskAction
    fun runScenario() {
        val selection = selection()
        if (selection.size != 1) error("Select exactly one of --scenario=<name> or --definition=<class>")

        invokeRunner(selection)
    }
}

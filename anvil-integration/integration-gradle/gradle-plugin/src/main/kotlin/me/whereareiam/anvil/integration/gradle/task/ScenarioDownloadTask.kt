package me.whereareiam.anvil.integration.gradle.task

import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault

/**
 * Downloads what scenarios need into Anvil's cache without starting them: every scenario of the `anvil` source set, or
 * the one selected with `--scenario=<name>` or `--definition=<class>`.
 */
@DisableCachingByDefault(because = "The downloads are kept in Anvil's own cache")
abstract class ScenarioDownloadTask : ScenarioSelectionTask() {
    /**
     * Downloads what the cache lacks.
     */
    @TaskAction
    fun downloadScenarios() {
        val selection = selection()
        if (selection.size > 1) error("Select at most one of --scenario=<name> or --definition=<class>")

        invokeRunner(listOf("--download") + selection)
    }
}

package me.whereareiam.anvil.integration.intellij.account.view.pool;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.Messages;
import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.integration.intellij.account.AccountCatalog;
import me.whereareiam.anvil.integration.intellij.account.AccountLibrary;
import me.whereareiam.anvil.integration.intellij.account.view.BackgroundWork;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.function.Supplier;

/**
 * What the user can do with account pools in the account window; each change is saved immediately.
 */
@RequiredArgsConstructor
public final class PoolActions {
	private final @NotNull Project project;
	private final @NotNull AccountLibrary library;
	private final @NotNull Supplier<AccountCatalog> catalog;
	private final @NotNull BackgroundWork work;
	private final @NotNull Runnable refresh;

	public void create() {
		openEditor(null);
	}

	public void edit(@NotNull String name) {
		openEditor(name);
	}

	private void openEditor(@Nullable String name) {
		AccountCatalog current = catalog.get();
		var editor = new PoolEditorDialog(project, library, name, current.getPools(), current.getAccounts());
		if (editor.showAndGet()) refresh.run();
	}

	public void remove(@NotNull String name) {
		if (Messages.showYesNoDialog(project, "Remove pool '" + name + "'? Account files will remain available.",
				"Remove Pool", Messages.getQuestionIcon()) != Messages.YES)
			return;

		work.run("Removing pool…", () -> {
			library.removePool(name);
			return null;
		}, ignored -> refresh.run());
	}
}

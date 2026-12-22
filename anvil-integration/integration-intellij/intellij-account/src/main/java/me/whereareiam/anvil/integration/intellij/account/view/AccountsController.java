package me.whereareiam.anvil.integration.intellij.account.view;

import com.intellij.openapi.options.ShowSettingsUtil;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.text.StringUtil;
import me.whereareiam.anvil.integration.intellij.account.AccountCatalog;
import me.whereareiam.anvil.integration.intellij.account.AccountLibrary;
import me.whereareiam.anvil.integration.intellij.account.settings.AccountSettingsPage;
import me.whereareiam.anvil.integration.intellij.account.view.pool.PoolActions;
import me.whereareiam.anvil.integration.intellij.account.view.pool.PoolsPanel;
import me.whereareiam.anvil.integration.intellij.model.source.ScenarioSource;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.function.BooleanSupplier;
import javax.swing.JComponent;

/**
 * Loads and shows the project's accounts and pools. {@link AccountActions} and {@link PoolActions} change them, and the
 * directories they come from are edited on the Accounts settings page.
 */
final class AccountsController {
	private final @NotNull Project project;
	private final @NotNull BooleanSupplier disposed;
	private final @NotNull AccountLibrary library;
	private final @NotNull BackgroundWork work;
	private final @NotNull AccountListPanel accounts;
	private final @NotNull PoolsPanel pools;
	private final @NotNull AccountsForm form;

	private @NotNull AccountCatalog catalog = AccountCatalog.builder().build();

	AccountsController(
			@NotNull Project project,
			@Nullable ScenarioSource source,
			@NotNull BooleanSupplier disposed
	) {
		this.project = project;
		this.disposed = disposed;

		library = AccountLibrary.getInstance(project);
		work = new BackgroundWork(project, disposed, this::showBusy, this::showFeedback);

		var accountActions = new AccountActions(
				project, source, library, () -> catalog, work, this::showFeedback, this::refresh);
		accounts = new AccountListPanel(
				source != null,
				accountActions::signIn,
				accountActions::importFile,
				accountActions::export,
				accountActions::remove,
				this::refresh
		);

		var poolActions = new PoolActions(project, library, () -> catalog, work, this::refresh);
		pools = new PoolsPanel(poolActions::create, poolActions::edit, poolActions::remove);
		form = new AccountsForm(accounts, pools, this::openDirectories);

		refresh();
	}

	@NotNull JComponent component() {
		return form.getComponent();
	}

	private void refresh() {
		work.reload(library::catalog, this::showCatalog);
	}

	private void showCatalog(@NotNull AccountCatalog loaded) {
		catalog = loaded;
		accounts.setAccounts(loaded.getAccounts());
		pools.setPools(loaded.getPools(), !loaded.getAccounts().isEmpty());

		int count = loaded.getAccounts().size();
		showFeedback(loaded.getProblems().isEmpty()
				? count + " " + StringUtil.pluralize("account", count) + " available to this project."
				: String.join("\n", loaded.getProblems()));
	}

	private void showBusy(boolean busy) {
		accounts.setBusy(busy);
		pools.setBusy(busy);
	}

	private void showFeedback(@NotNull String message) {
		form.showFeedback(message);
	}

	private void openDirectories() {
		if (disposed.getAsBoolean() || project.isDisposed()) return;

		ShowSettingsUtil.getInstance().showSettingsDialog(project, AccountSettingsPage.class);
		refresh();
	}
}

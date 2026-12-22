package me.whereareiam.anvil.integration.intellij.account.view;

import com.intellij.openapi.fileChooser.FileChooser;
import com.intellij.openapi.fileChooser.FileChooserDescriptorFactory;
import com.intellij.openapi.fileChooser.FileChooserFactory;
import com.intellij.openapi.fileChooser.FileSaverDescriptor;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.InputValidatorEx;
import com.intellij.openapi.ui.Messages;
import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.integration.intellij.account.AccountCatalog;
import me.whereareiam.anvil.integration.intellij.account.AccountLibrary;
import me.whereareiam.anvil.integration.intellij.account.AccountSource;
import me.whereareiam.anvil.integration.intellij.account.AvailableAccount;
import me.whereareiam.anvil.integration.intellij.account.view.signin.SignInDialog;
import me.whereareiam.anvil.integration.intellij.model.source.ScenarioSource;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * What the user can do with accounts in the account window; each change is saved immediately.
 */
@RequiredArgsConstructor
final class AccountActions {
	private final @NotNull Project project;
	private final @Nullable ScenarioSource source;
	private final @NotNull AccountLibrary library;
	private final @NotNull Supplier<AccountCatalog> catalog;
	private final @NotNull BackgroundWork work;
	private final @NotNull Consumer<String> feedback;
	private final @NotNull Runnable refresh;

	void signIn() {
		if (source == null) return;

		String id = Messages.showInputDialog(project, "Choose a local ID for the account:", "Add Project Account",
				null, "", (InputValidatorEx) this::problemWith);
		if (id != null) new SignInDialog(project, source, id, refresh).show();
	}

	private @Nullable String problemWith(@NotNull String id) {
		if (!library.isValidAccountId(id)) return "Use letters, numbers, dots, underscores, or hyphens.";
		if (catalog.get().getAccounts().stream().anyMatch(entry -> entry.getAccount().accountId().equals(id)))
			return "This account ID is already available to the project.";

		return null;
	}

	void importFile() {
		var selected = FileChooser.chooseFiles(
				FileChooserDescriptorFactory.createSingleFileDescriptor("json"), project, null);
		if (selected.length == 0) return;

		Path file = Path.of(selected[0].getPath());
		work.run("Reading account file…", () -> library.inspect(file), account -> importAccount(file, account.accountId()));
	}

	private void importAccount(@NotNull Path file, @NotNull String id) {
		if (isGlobal(id)) {
			feedback.accept("Account '" + id + "' is already available globally. Disable global accounts"
					+ " before importing a project copy.");
			return;
		}

		if (Files.exists(library.directory().resolve(id + ".json"))
				&& Messages.showYesNoDialog(project, "Replace project account '" + id + "' with the selected file?",
				"Replace Account", Messages.getQuestionIcon()) != Messages.YES)
			return;

		work.run("Importing account", () -> library.importAccount(file), ignored -> refresh.run());
	}

	private boolean isGlobal(@NotNull String id) {
		return catalog.get().getAccounts().stream().anyMatch(entry ->
				entry.getSource() == AccountSource.GLOBAL && entry.getAccount().accountId().equals(id));
	}

	void export(@NotNull AvailableAccount account) {
		var descriptor = new FileSaverDescriptor("Export Account", "Choose where to save this account file.", "json");
		var destination = FileChooserFactory.getInstance().createSaveFileDialog(descriptor, project)
				.save(account.getAccount().accountId() + ".json");
		if (destination == null) return;

		work.run("Exporting account…", () -> {
			library.exportAccount(account, destination.getFile().toPath());
			return null;
		}, ignored -> feedback.accept("Account exported."));
	}

	void remove(@NotNull AvailableAccount account) {
		if (account.getSource() != AccountSource.PROJECT) return;

		String id = account.getAccount().accountId();
		String message = "Remove project account '" + id + "'? Its saved sign-in will be deleted.";
		String pools = String.join(", ", catalog.get().getPools().entrySet().stream()
				.filter(pool -> pool.getValue().contains(id))
				.map(Map.Entry::getKey)
				.toList());
		if (!pools.isEmpty()) message += "\nPool memberships are retained in: " + pools;
		if (Messages.showYesNoDialog(project, message, "Remove Project Account", Messages.getWarningIcon()) != Messages.YES)
			return;

		work.run("Removing account…", () -> {
			library.removeAccount(account);
			return null;
		}, ignored -> refresh.run());
	}
}

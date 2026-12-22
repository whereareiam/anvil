package me.whereareiam.anvil.integration.intellij.account.view.pool;

import com.intellij.openapi.ui.ValidationInfo;
import lombok.AccessLevel;
import lombok.Getter;
import me.whereareiam.anvil.integration.intellij.account.AccountLibrary;
import me.whereareiam.anvil.integration.intellij.account.AvailableAccount;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.util.List;
import java.util.Map;

/**
 * Checks and saves one account pool's name and members as the user edits them.
 */
final class PoolEditorController {
	private final @NotNull AccountLibrary library;
	private final @Nullable String original;
	private final @NotNull Map<String, List<String>> pools;
	@Getter(AccessLevel.PACKAGE)
	private final @NotNull PoolEditorForm form;

	PoolEditorController(
			@NotNull AccountLibrary library,
			@Nullable String original,
			@NotNull Map<String, List<String>> pools,
			@NotNull List<AvailableAccount> accounts
	) {
		this.library = library;
		this.original = original;
		this.pools = pools;

		List<String> selected = original == null
				? List.of()
				: pools.getOrDefault(original, List.of());

		form = new PoolEditorForm(original, selected, accounts);
	}

	@Nullable ValidationInfo validate() {
		return form.validateName(original, pools.keySet());
	}

	void save() throws IOException {
		library.savePool(original, form.poolName(), form.selectedMembers());
	}
}

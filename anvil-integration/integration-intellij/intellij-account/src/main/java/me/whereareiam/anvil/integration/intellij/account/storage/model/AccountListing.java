package me.whereareiam.anvil.integration.intellij.account.storage.model;

import lombok.Builder;
import lombok.Singular;
import lombok.Value;
import me.whereareiam.anvil.integration.intellij.account.AvailableAccount;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * What one account directory holds: its accounts, and why some of its files are none.
 */
@Value
@Builder
public class AccountListing {
	@Singular
	@NotNull List<AvailableAccount> accounts;
	@Singular
	@NotNull List<String> problems;
}

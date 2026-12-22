package me.whereareiam.anvil.integration.intellij.account.signin;

import lombok.Value;
import org.jetbrains.annotations.NotNull;

import java.nio.file.Path;

/**
 * Where a sign-in saves its account.
 */
@Value
class AccountDestination {
	/**
	 * Account directory the file is written to.
	 */
	@NotNull Path directory;

	/**
	 * Local ID the account gets there.
	 */
	@NotNull String accountId;
}

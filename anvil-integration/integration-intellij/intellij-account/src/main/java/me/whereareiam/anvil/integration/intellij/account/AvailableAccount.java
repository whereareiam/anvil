package me.whereareiam.anvil.integration.intellij.account;

import lombok.Value;
import me.whereareiam.anvil.api.player.account.model.AuthenticationAccount;
import org.jetbrains.annotations.NotNull;

import java.nio.file.Path;

/**
 * Account metadata and its source file without credential contents.
 */
@Value
public class AvailableAccount {
	@NotNull AuthenticationAccount account;
	@NotNull Path file;
	@NotNull AccountSource source;
}

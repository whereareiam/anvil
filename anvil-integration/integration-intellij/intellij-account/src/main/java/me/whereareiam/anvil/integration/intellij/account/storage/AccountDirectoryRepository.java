package me.whereareiam.anvil.integration.intellij.account.storage;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import me.whereareiam.anvil.api.player.account.model.AuthenticationAccount;
import me.whereareiam.anvil.integration.intellij.account.AccountLibrary;
import me.whereareiam.anvil.integration.intellij.account.AccountSource;
import me.whereareiam.anvil.integration.intellij.account.AvailableAccount;
import me.whereareiam.anvil.integration.intellij.account.storage.model.AccountListing;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Persists and reads account JSON files in one account directory.
 *
 * <p>This repository does not merge project and global sources or decide duplicate policy. Those
 * decisions belong to {@link AccountLibrary}.
 */
public final class AccountDirectoryRepository {
	private static final ObjectMapper JSON = new ObjectMapper();
	// Not "." or "..", which name directories.
	private static final Pattern ACCOUNT_ID = Pattern.compile("(?!\\.{1,2}$)[A-Za-z0-9_.-]+");
	private static final Set<PosixFilePermission> PRIVATE_PERMISSIONS = Set.of(
			PosixFilePermission.OWNER_READ,
			PosixFilePermission.OWNER_WRITE
	);

	public @NotNull AccountListing readAccounts(@NotNull Path directory, @NotNull AccountSource source) {
		List<AvailableAccount> accounts = new ArrayList<>();
		List<String> problems = new ArrayList<>();
		readDirectory(directory, source, accounts, problems);
		accounts.sort(Comparator.comparing(account -> account.getAccount().accountId()));

		return AccountListing.builder().accounts(accounts).problems(problems).build();
	}

	private void readDirectory(
			@NotNull Path directory,
			@NotNull AccountSource source,
			@NotNull List<AvailableAccount> accounts,
			@NotNull List<String> problems
	) {
		if (!Files.exists(directory)) return;
		try (var files = Files.list(directory)) {
			for (Path file : files
					.filter(path -> path.getFileName().toString().endsWith(".json"))
					.sorted()
					.toList())
			{
				try {
					AuthenticationAccount account = readMetadata(file);
					if (!file.getFileName().toString().equals(account.accountId() + ".json"))
						throw new IOException("File name must match the account ID.");

					accounts.add(new AvailableAccount(account, file, source));
				} catch (IOException failure) {
					problems.add(
							source.getLabel()
									+ " account '"
									+ file.getFileName()
									+ "': "
									+ failure.getMessage()
					);
				}
			}
		} catch (IOException failure) {
			problems.add(
					"Cannot read "
							+ source.getLabel().toLowerCase()
							+ " account directory: "
							+ directory
			);
		}
	}

	public @NotNull AuthenticationAccount importAccount(
			@NotNull Path source,
			@NotNull Path directory
	) throws IOException {
		AuthenticationAccount account = readMetadata(source);
		Files.createDirectories(directory);
		copyOpaqueFile(source, directory.resolve(account.accountId() + ".json"));

		return account;
	}

	public void exportAccount(
			@NotNull AvailableAccount account,
			@NotNull Path destination
	) throws IOException {
		copyOpaqueFile(account.getFile(), destination);
	}

	public void removeAccount(@NotNull AvailableAccount account) throws IOException {
		if (account.getSource() != AccountSource.PROJECT) throw new IOException("Global accounts cannot be removed from this project.");

		Files.delete(account.getFile());
	}

	public void copyAccountFiles(@NotNull Path source, @NotNull Path target) throws IOException {
		if (!Files.isDirectory(source)) return;
		Files.createDirectories(target);

		try (var files = Files.list(source)) {
			for (Path file : files
					.filter(AccountDirectoryRepository::isAccountFile)
					.toList()) {
				Path destination = target.resolve(file.getFileName());
				if (Files.exists(destination)) throw new IOException("Account file exists in both stores: " + file.getFileName());

				copyOpaqueFile(file, destination);
			}
		}
	}

	public @NotNull AuthenticationAccount readMetadata(@NotNull Path source) throws IOException {
		JsonNode root;
		try (var input = Files.newInputStream(source)) {
			root = JSON.readTree(input);
		} catch (IOException failure) {
			// Parser exceptions may include credential values from the document.
			throw new IOException("Cannot read this account file.");
		}

		if (root == null
				|| root.path("schemaVersion").asInt() != 1
				|| !isSafeAccountId(root.path("accountId").asText())
				|| root.path("provider").asText().isBlank()
				|| !root.path("credentials").isObject())
			throw new IOException("This is not a supported Anvil account file.");

		UUID uuid = null;
		try {
			if (root.path("uuid").isTextual()) uuid = UUID.fromString(root.path("uuid").asText());
		} catch (IllegalArgumentException failure) {
			throw new IOException("The account contains an invalid profile UUID.");
		}

		return new AuthenticationAccount(
				root.path("accountId").asText(),
				root.path("provider").asText(),
				root.path("username").isTextual() ? root.path("username").asText() : null,
				uuid);
	}

	public boolean isSafeAccountId(@NotNull String id) {
		return ACCOUNT_ID.matcher(id).matches();
	}

	private static boolean isAccountFile(@NotNull Path path) {
		return Files.isRegularFile(path) && path.getFileName().toString().endsWith(".json");
	}

	static void copyOpaqueFile(@NotNull Path source, @NotNull Path target) throws IOException {
		Path parent = target.toAbsolutePath().getParent();
		boolean posix = Files.getFileStore(parent).supportsFileAttributeView("posix");
		Path temporary =
				posix
						? Files.createTempFile(
								parent,
								".anvil-account-",
								".tmp",
								PosixFilePermissions.asFileAttribute(PRIVATE_PERMISSIONS))
						: Files.createTempFile(parent, ".anvil-account-", ".tmp");

		try {
			try (var input = Files.newInputStream(source); var output = Files.newOutputStream(temporary)) {
				input.transferTo(output);
			}

			try {
				Files.move(
						temporary,
						target,
						StandardCopyOption.ATOMIC_MOVE,
						StandardCopyOption.REPLACE_EXISTING);
			} catch (AtomicMoveNotSupportedException unsupported) {
				Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
			}
		} finally {
			Files.deleteIfExists(temporary);
		}
	}
}

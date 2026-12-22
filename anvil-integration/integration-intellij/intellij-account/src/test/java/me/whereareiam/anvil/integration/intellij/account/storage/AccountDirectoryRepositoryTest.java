package me.whereareiam.anvil.integration.intellij.account.storage;

import me.whereareiam.anvil.integration.intellij.account.AccountSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AccountDirectoryRepositoryTest {
	@TempDir Path directory;

	@Test
	void accountIdsNeverNameADirectory() {
		var repository = new AccountDirectoryRepository();

		for (String safe : List.of("alice", "a.b", "...", ".hidden", "a_b-c.1")) assertTrue(repository.isSafeAccountId(safe), safe);
		for (String unsafe : List.of("", ".", "..", "a/b", "../alice", "a b")) assertFalse(repository.isSafeAccountId(unsafe), unsafe);
	}

	@Test void preservesSourcesAndExportsTheSelectedFile() throws Exception {
		Path project = Files.createDirectory(directory.resolve("project"));
		Path global = Files.createDirectory(directory.resolve("global"));
		Files.writeString(project.resolve("shared.json"), account("shared", "ProjectUser"));
		Files.writeString(global.resolve("shared.json"), account("shared", "GlobalUser"));
		var repository = new AccountDirectoryRepository();
		var projectListing = repository.readAccounts(project, AccountSource.PROJECT);
		var globalListing = repository.readAccounts(global, AccountSource.GLOBAL);
		assertEquals(1, projectListing.getAccounts().size());
		assertEquals(1, globalListing.getAccounts().size());
		assertTrue(projectListing.getProblems().isEmpty());
		var selected = globalListing.getAccounts().getFirst();
		Path exported = directory.resolve("export.json");
		repository.exportAccount(selected, exported);
		assertEquals(Files.readString(global.resolve("shared.json")), Files.readString(exported));
		assertThrows(IOException.class, () -> repository.removeAccount(selected));
		assertTrue(Files.exists(global.resolve("shared.json")));
	}

	@Test void importsOnlyToTheRequestedProjectAndReportsMalformedFilesWithoutCredentials() throws Exception {
		Path project = directory.resolve("project");
		Path file = Files.writeString(directory.resolve("download.json"), account("player", "Player"));
		var repository = new AccountDirectoryRepository();
		repository.importAccount(file, project);
		assertTrue(Files.isRegularFile(project.resolve("player.json")));
		Files.writeString(project.resolve("broken.json"), "{\"credentials\":\"fixture-secret\",oops");
		var listing = repository.readAccounts(project, AccountSource.PROJECT);
		assertEquals(1, listing.getAccounts().size());
		assertEquals(AccountSource.PROJECT, listing.getAccounts().getFirst().getSource());
		assertFalse(String.join("", listing.getProblems()).contains("fixture-secret"));
		assertFalse(listing.getProblems().isEmpty());
		assertEquals(1, repository.readAccounts(project, AccountSource.PROJECT).getAccounts().size());
	}

	private String account(String id, String user) {
		return "{\"schemaVersion\":1,\"accountId\":\"" + id + "\",\"provider\":\"mcprotocol\",\"username\":\""
				+ user + "\",\"credentials\":{\"test\":\"fixture-secret\"}}";
	}
}

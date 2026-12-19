package me.whereareiam.anvil.workbench.server;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

class UploadStoreTest {
	@TempDir
	Path root;

	@Test
	void keepsAFileUnderItsHashAndName() throws Exception {
		byte[] content = "plugin".getBytes(StandardCharsets.UTF_8);
		UploadStore store = new UploadStore(root);

		Path kept = store.receive(sha256(content), "plugin.jar", false, new ByteArrayInputStream(content));

		assertEquals(root.resolve(sha256(content)).resolve("plugin.jar"), kept);
		assertEquals(kept, store.find(sha256(content), "plugin.jar"));
	}

	@ParameterizedTest
	@ValueSource(strings = {"..", ".", "nested/plugin.jar", "../plugin.jar", "/plugin.jar"})
	void refusesANameThatIsNotOnePlainFileName(String name) {
		UploadStore store = new UploadStore(root);

		var refused = assertThrows(IllegalArgumentException.class, () -> store.find(sha256(new byte[0]), name));
		assertEquals("Not a plain file name: " + name, refused.getMessage());
	}

	@Test
	void refusesADirectoryWhoseEntryLeavesIt() throws Exception {
		byte[] zip = zip("../escaped.txt");
		UploadStore store = new UploadStore(root);

		var refused = assertThrows(IOException.class,
				() -> store.receive(sha256(zip), "config", true, new ByteArrayInputStream(zip)));
		assertEquals("Zip entry leaves its directory: ../escaped.txt", refused.getMessage());
		assertFalse(Files.exists(root.resolve(sha256(zip)).resolve("escaped.txt")));
		assertFalse(Files.exists(root.resolve(sha256(zip)).resolve("config")));
	}

	@Test
	void unpacksADirectoryWhoseEntriesStayInside() throws Exception {
		byte[] zip = zip("plugins/config.yml");
		UploadStore store = new UploadStore(root);

		Path kept = store.receive(sha256(zip), "config", true, new ByteArrayInputStream(zip));

		assertEquals("entry", Files.readString(kept.resolve("plugins/config.yml")));
	}

	private static byte[] zip(String entry) throws IOException {
		var bytes = new ByteArrayOutputStream();
		try (var zip = new ZipOutputStream(bytes)) {
			zip.putNextEntry(new ZipEntry(entry));
			zip.write("entry".getBytes(StandardCharsets.UTF_8));
			zip.closeEntry();
		}

		return bytes.toByteArray();
	}

	private static String sha256(byte[] content) throws Exception {
		return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
	}
}

package me.whereareiam.anvil.environment.provisioning.java.installation;

import me.whereareiam.anvil.api.exception.ProvisioningException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JavaInstallationInspectorTest {
	@TempDir
	Path directory;

	@Test
	@DisabledOnOs(OS.WINDOWS)
	void aFailedInspectionCarriesWhatJavaPrinted() throws IOException {
		Path java = failingJava("Error: Could not create the Java Virtual Machine.");
		var inspector = new JavaInstallationInspector(Map.of());

		var failure = assertThrows(ProvisioningException.class, () -> inspector.installation(java));

		assertTrue(failure.getMessage().startsWith("Java inspection failed: " + java + " exited with code 1; last 1 of 1 lines of "),
				failure.getMessage());
		assertTrue(failure.getMessage().endsWith(":\nError: Could not create the Java Virtual Machine."), failure.getMessage());
	}

	/** A Java executable that prints one line and exits with code 1, as a JVM that cannot start does. */
	private Path failingJava(String line) throws IOException {
		Path java = directory.resolve("bin/java");
		Files.createDirectories(java.getParent());
		Files.writeString(java, "#!/bin/sh\necho '" + line + "'\nexit 1\n");
		Files.setPosixFilePermissions(java, PosixFilePermissions.fromString("rwxr-xr-x"));
		return java;
	}
}

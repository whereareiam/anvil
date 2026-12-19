package me.whereareiam.anvil.environment.provisioning.java.installation;

import me.whereareiam.anvil.api.exception.ProvisioningException;
import me.whereareiam.anvil.environment.provisioning.java.type.ArchiveType;
import me.whereareiam.anvil.environment.provisioning.java.type.JavaArchitecture;
import me.whereareiam.anvil.environment.provisioning.java.type.Libc;
import me.whereareiam.anvil.environment.provisioning.java.type.OperatingSystem;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class JavaPlatformTest {
	@Test
	void describesEachOperatingSystemInTheTermsOfJavaCatalogs() {
		assertEquals(new JavaPlatform(OperatingSystem.LINUX, JavaArchitecture.X64, Libc.GLIBC, ArchiveType.TAR_GZ),
				JavaPlatform.of("Linux", "amd64", false));
		assertEquals(new JavaPlatform(OperatingSystem.LINUX, JavaArchitecture.AARCH64, Libc.MUSL, ArchiveType.TAR_GZ),
				JavaPlatform.of("Linux", "aarch64", true));
		assertEquals(new JavaPlatform(OperatingSystem.MAC, JavaArchitecture.AARCH64, null, ArchiveType.TAR_GZ),
				JavaPlatform.of("Mac OS X", "aarch64", false));
		assertEquals(new JavaPlatform(OperatingSystem.MAC, JavaArchitecture.X64, null, ArchiveType.TAR_GZ),
				JavaPlatform.of("Darwin", "x86_64", false));
		assertEquals(new JavaPlatform(OperatingSystem.WINDOWS, JavaArchitecture.X64, null, ArchiveType.ZIP),
				JavaPlatform.of("Windows 11", "amd64", false));
	}

	@Test
	void keepsTheInstallationDirectoriesOfGlibcAndNamesMuslApart() {
		assertEquals("linux-x64", JavaPlatform.of("Linux", "amd64", false).key());
		assertEquals("linux-x64-musl", JavaPlatform.of("Linux", "amd64", true).key());
		assertEquals("mac-aarch64", JavaPlatform.of("Mac OS X", "arm64", false).key());
	}

	@Test
	void refusesWhatNoCatalogServes() {
		assertThrows(ProvisioningException.class, () -> JavaPlatform.of("FreeBSD", "amd64", false));
		assertThrows(ProvisioningException.class, () -> JavaPlatform.of("Linux", "riscv64", false));
	}
}

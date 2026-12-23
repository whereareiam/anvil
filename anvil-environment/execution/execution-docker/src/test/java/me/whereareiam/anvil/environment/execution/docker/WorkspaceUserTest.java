package me.whereareiam.anvil.environment.execution.docker;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

@DisabledOnOs(OS.WINDOWS)
class WorkspaceUserTest {
	@TempDir
	Path workspace;

	@Test
	void isTheWorkspacesOwner() throws IOException {
		String owner = Files.getAttribute(workspace, "unix:uid") + ":" + Files.getAttribute(workspace, "unix:gid");

		assertEquals(owner, WorkspaceUser.of(workspace, List.of("name=seccomp,profile=builtin", "name=cgroupns")));
	}

	@Test
	void staysTheImagesWhereTheEngineMapsUsersItself() {
		assertNull(WorkspaceUser.of(workspace, List.of("name=seccomp,profile=builtin", "name=rootless")));
		assertNull(WorkspaceUser.of(workspace, List.of("name=userns")));
	}
}

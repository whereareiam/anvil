package me.whereareiam.anvil.environment.execution.docker;

import com.github.dockerjava.api.DockerClient;
import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.api.exception.ProvisioningException;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * Decides which user a container runs as, so that the files it writes into its mounted workspace belong to the
 * workspace's owner. An image runs as root by default, and what root writes on a Linux engine only root can delete.
 */
@RequiredArgsConstructor
final class WorkspaceUser {
	/**
	 * What an engine reports when it maps container users to others of the machine: a rootless one, whose root already
	 * is the machine's user, and one with a remapped user namespace.
	 */
	private static final List<String> MAPPED_USERS = List.of("name=rootless", "name=userns");

	private final @NotNull DockerClient client;

	/**
	 * Returns the user for a container that writes into a workspace.
	 *
	 * @param workspace the existing directory the container mounts
	 * @return the owner as {@code uid:gid}, or null to keep the image's user
	 */
	@Nullable String of(@NotNull Path workspace) {
		List<String> security = DockerCalls.call("Could not read the Docker engine's settings",
				() -> client.infoCmd().exec()).getSecurityOptions();

		return of(workspace, security == null ? List.of() : security);
	}

	static @Nullable String of(@NotNull Path workspace, @NotNull List<String> securityOptions) {
		if (securityOptions.stream().anyMatch(option -> MAPPED_USERS.stream().anyMatch(option::startsWith))) return null;
		// Windows has no such owner, and its engine shares files under the user's own account.
		if (!workspace.getFileSystem().supportedFileAttributeViews().contains("unix")) return null;

		try {
			Map<String, Object> owner = Files.readAttributes(workspace, "unix:uid,gid");
			return owner.get("uid") + ":" + owner.get("gid");
		} catch (IOException failure) {
			throw new ProvisioningException("Could not read the owner of workspace " + workspace, failure);
		}
	}
}

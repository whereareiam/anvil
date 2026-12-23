package me.whereareiam.anvil.workbench.remote.execution;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.environment.execution.api.ExecutionSession;
import me.whereareiam.anvil.environment.execution.api.model.JavaMainLaunch;
import me.whereareiam.anvil.environment.execution.api.process.ProcessTarget;
import me.whereareiam.anvil.environment.execution.api.process.model.ProcessRequest;
import me.whereareiam.anvil.workbench.protocol.execution.model.CloseSession;
import me.whereareiam.anvil.workbench.protocol.execution.model.PrepareTarget;
import me.whereareiam.anvil.workbench.protocol.launch.model.Launch;
import me.whereareiam.anvil.workbench.remote.connection.WorkbenchConnection;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.net.InetAddress;

/**
 * An execution session on a workbench on another machine.
 */
@RequiredArgsConstructor
final class RemoteExecutionSession implements ExecutionSession {
	private final @NotNull WorkbenchConnection connection;
	private final @NotNull String handle;
	private final @NotNull InetAddress mirrorAddress;

	@Override
	public @NotNull ProcessTarget prepare(@NotNull ProcessRequest request) {
		return new RemoteProcessTarget(connection, connection.call(new PrepareTarget(handle, request)), mirrorAddress);
	}

	@Override
	public @NotNull Process launch(@NotNull JavaMainLaunch launch) throws IOException {
		return new RemoteWorker(connection, connection.request(new Launch(handle, launch)).handle());
	}

	@Override
	public void close() {
		connection.call(new CloseSession(handle));
	}
}

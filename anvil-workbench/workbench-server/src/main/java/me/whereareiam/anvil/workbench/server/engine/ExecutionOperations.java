package me.whereareiam.anvil.workbench.server.engine;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.api.process.type.RunningContainer;
import me.whereareiam.anvil.environment.execution.api.BoundExecutionProvider;
import me.whereareiam.anvil.environment.execution.api.ExecutionSession;
import me.whereareiam.anvil.environment.execution.api.process.ProcessExecution;
import me.whereareiam.anvil.environment.execution.api.process.ProcessTarget;
import me.whereareiam.anvil.workbench.api.Workbench;
import me.whereareiam.anvil.workbench.protocol.execution.model.AwaitProcess;
import me.whereareiam.anvil.workbench.protocol.execution.model.CheckProcess;
import me.whereareiam.anvil.workbench.protocol.execution.model.CloseSession;
import me.whereareiam.anvil.workbench.protocol.execution.model.CloseTarget;
import me.whereareiam.anvil.workbench.protocol.execution.model.CommandOutput;
import me.whereareiam.anvil.workbench.protocol.execution.model.ExecuteInProcess;
import me.whereareiam.anvil.workbench.protocol.execution.model.ExecutionRequest;
import me.whereareiam.anvil.workbench.protocol.execution.model.FreezeProcess;
import me.whereareiam.anvil.workbench.protocol.execution.model.OpenSession;
import me.whereareiam.anvil.workbench.protocol.execution.model.PrepareTarget;
import me.whereareiam.anvil.workbench.protocol.execution.model.PreparedTarget;
import me.whereareiam.anvil.workbench.protocol.execution.model.ProcessEnd;
import me.whereareiam.anvil.workbench.protocol.execution.model.ProcessLiveness;
import me.whereareiam.anvil.workbench.protocol.execution.model.StartProcess;
import me.whereareiam.anvil.workbench.protocol.execution.model.TerminateProcess;
import me.whereareiam.anvil.workbench.protocol.execution.model.ThawProcess;
import me.whereareiam.anvil.workbench.protocol.model.Done;
import me.whereareiam.anvil.workbench.protocol.model.Handle;
import me.whereareiam.anvil.workbench.protocol.model.WorkbenchAnswer;
import me.whereareiam.anvil.workbench.server.handle.HandleKind;
import me.whereareiam.anvil.workbench.server.handle.Handles;
import org.jetbrains.annotations.NotNull;

import java.time.Duration;

/**
 * Answers an engine's requests about execution sessions, prepared processes and running processes.
 */
@RequiredArgsConstructor
final class ExecutionOperations {
	private final @NotNull Workbench workbench;
	private final @NotNull Handles handles;
	private final @NotNull String owner;

	@NotNull WorkbenchAnswer handle(@NotNull ExecutionRequest<?> request) throws Exception {
		return switch (request) {
			case OpenSession open -> open(open);
			case CloseSession close -> {
				ExecutionSession session = handles.get(owner, close.handle(), HandleKind.SESSION);
				handles.remove(owner, close.handle(), HandleKind.SESSION);
				session.close();
				yield new Done();
			}
			case PrepareTarget prepare -> prepare(prepare);
			case CloseTarget close -> {
				ProcessTarget target = handles.get(owner, close.handle(), HandleKind.TARGET);
				handles.remove(owner, close.handle(), HandleKind.TARGET);
				target.close();
				yield new Done();
			}
			case StartProcess start -> {
				ProcessExecution execution = handles.get(owner, start.target(), HandleKind.TARGET).start(start.launch());
				yield new Handle(handles.register(owner, HandleKind.EXECUTION, execution, () -> execution.terminate(true)));
			}
			case CheckProcess check -> new ProcessLiveness(execution(check.handle()).alive());
			case AwaitProcess await -> new ProcessEnd(execution(await.handle()).await(Duration.ofMillis(await.timeoutMillis())));
			case TerminateProcess terminate -> {
				execution(terminate.handle()).terminate(terminate.force());
				yield new Done();
			}
			case FreezeProcess freeze -> {
				execution(freeze.handle()).freeze();
				yield new Done();
			}
			case ThawProcess thaw -> {
				execution(thaw.handle()).thaw();
				yield new Done();
			}
			case ExecuteInProcess execute -> {
				RunningContainer.CommandResult result = execution(execute.handle())
						.execute(Duration.ofMillis(execute.timeoutMillis()), execute.command().toArray(String[]::new));
				yield new CommandOutput(result.exitCode(), result.output());
			}
		};
	}

	private Handle open(OpenSession open) {
		BoundExecutionProvider provider = workbench.executions().get(open.provider());
		if (provider == null) throw new IllegalArgumentException("The workbench offers no execution provider '" + open.provider() + "'");

		ExecutionSession session = provider.open(open.context());

		return new Handle(handles.register(owner, HandleKind.SESSION, session, session::close));
	}

	/**
	 * Prepares a process; one that runs no agent, such as a container, is reported without agent addresses.
	 */
	private PreparedTarget prepare(PrepareTarget prepare) {
		ProcessTarget target = handles.get(owner, prepare.session(), HandleKind.SESSION).prepare(prepare.request());
		String handle = handles.register(owner, HandleKind.TARGET, target, target::close);
		PreparedTarget.PreparedTargetBuilder prepared = PreparedTarget.builder().handle(handle).address(target.address())
				.peerAddress(target.peerAddress()).bindAddress(target.bindAddress())
				.listeners(target.listeners()).peerListeners(target.peerListeners());
		try {
			return prepared.agentAddress(target.agentAddress()).agentPort(target.agentPort())
					.agentBindAddress(target.agentBindAddress()).build();
		} catch (UnsupportedOperationException noAgent) {
			return prepared.agentAddress(null).agentPort(0).agentBindAddress(null).noAgent(noAgent.getMessage()).build();
		}
	}

	private ProcessExecution execution(String handle) {
		return handles.get(owner, handle, HandleKind.EXECUTION);
	}
}

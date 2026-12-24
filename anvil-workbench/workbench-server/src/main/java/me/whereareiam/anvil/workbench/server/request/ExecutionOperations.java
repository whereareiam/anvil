package me.whereareiam.anvil.workbench.server.request;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.api.process.type.RunningContainer;
import me.whereareiam.anvil.environment.execution.api.BoundExecutionProvider;
import me.whereareiam.anvil.environment.execution.api.ExecutionSession;
import me.whereareiam.anvil.environment.execution.api.model.JavaCommand;
import me.whereareiam.anvil.environment.execution.api.process.ProcessExecution;
import me.whereareiam.anvil.environment.execution.api.process.ProcessTarget;
import me.whereareiam.anvil.environment.execution.api.process.model.ProcessRequest;
import me.whereareiam.anvil.workbench.api.Workbench;
import me.whereareiam.anvil.workbench.protocol.execution.model.AwaitProcess;
import me.whereareiam.anvil.workbench.protocol.execution.model.CheckProcess;
import me.whereareiam.anvil.workbench.protocol.execution.model.CloseSession;
import me.whereareiam.anvil.workbench.protocol.execution.model.CloseTarget;
import me.whereareiam.anvil.workbench.protocol.execution.model.CommandOutput;
import me.whereareiam.anvil.workbench.protocol.execution.model.DiagnoseProcess;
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
import me.whereareiam.anvil.workbench.protocol.launch.model.AwaitLaunched;
import me.whereareiam.anvil.workbench.protocol.launch.model.DestroyLaunched;
import me.whereareiam.anvil.workbench.protocol.launch.model.Launch;
import me.whereareiam.anvil.workbench.protocol.launch.model.LaunchRequest;
import me.whereareiam.anvil.workbench.protocol.launch.model.LaunchedExit;
import me.whereareiam.anvil.workbench.protocol.model.Done;
import me.whereareiam.anvil.workbench.protocol.model.Handle;
import me.whereareiam.anvil.workbench.protocol.model.WorkbenchAnswer;
import me.whereareiam.anvil.workbench.server.session.HandleKind;
import me.whereareiam.anvil.workbench.server.session.Handles;
import org.jetbrains.annotations.NotNull;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

/**
 * Answers an engine's requests about execution sessions, prepared processes, running processes and the JVMs that join them.
 */
@RequiredArgsConstructor
final class ExecutionOperations {
	private final @NotNull Workbench workbench;
	private final @NotNull Handles handles;
	private final @NotNull EnginePaths paths;

	@NotNull WorkbenchAnswer handle(@NotNull ExecutionRequest<?> request) throws Exception {
		return switch (request) {
			case OpenSession open -> open(open);
			case CloseSession close -> {
				ExecutionSession session = handles.get(close.handle(), HandleKind.SESSION);
				handles.remove(close.handle(), HandleKind.SESSION);
				session.close();
				yield new Done();
			}
			case PrepareTarget prepare -> prepare(prepare);
			case CloseTarget close -> {
				ProcessTarget target = handles.get(close.handle(), HandleKind.TARGET);
				handles.remove(close.handle(), HandleKind.TARGET);
				target.close();
				yield new Done();
			}
			case StartProcess start -> {
				if (start.launch() instanceof JavaCommand command) paths.readable(command.jar());
				ProcessExecution execution = handles.get(start.target(), HandleKind.TARGET).start(start.launch());
				yield new Handle(handles.register(HandleKind.EXECUTION, execution, () -> execution.terminate(true)));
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
			case ExecuteInProcess execute -> output(execution(execute.handle())
					.execute(Duration.ofMillis(execute.timeoutMillis()), execute.command().toArray(String[]::new)));
			case DiagnoseProcess diagnose -> output(execution(diagnose.handle())
					.diagnose(Duration.ofMillis(diagnose.timeoutMillis()), diagnose.command().toArray(String[]::new)));
		};
	}

	private static CommandOutput output(RunningContainer.CommandResult result) {
		return new CommandOutput(result.exitCode(), result.output());
	}

	private Handle open(OpenSession open) {
		BoundExecutionProvider provider = workbench.executions().get(open.provider());
		if (provider == null) throw new IllegalArgumentException("The workbench offers no execution provider '" + open.provider() + "'");

		ExecutionSession session = provider.open(open.context());

		return new Handle(handles.register(HandleKind.SESSION, session, session::close));
	}

	/**
	 * Prepares a process; one that runs no agent, such as a container, is reported without agent addresses.
	 */
	private PreparedTarget prepare(PrepareTarget prepare) {
		ProcessRequest request = prepare.request();
		paths.work(request.workspace());
		if (request.javaSelection() != null) paths.java(request.javaSelection().source());

		ProcessTarget target = handles.get(prepare.session(), HandleKind.SESSION).prepare(request);
		String handle = handles.register(HandleKind.TARGET, target, target::close);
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

	/**
	 * Answers a request about the JVMs that join a session's processes, such as player workers.
	 */
	@NotNull WorkbenchAnswer launch(@NotNull LaunchRequest<?> request) throws Exception {
		return switch (request) {
			case Launch launch -> {
				launch.launch().classpath().forEach(paths::readable);
				Process process = handles.get(launch.session(), HandleKind.SESSION).launch(launch.launch());
				yield new Handle(handles.register(HandleKind.LAUNCHED, process, process::destroyForcibly));
			}
			case AwaitLaunched await -> {
				Process process = handles.get(await.handle(), HandleKind.LAUNCHED);
				if (await.timeoutMillis() < 0) yield new LaunchedExit(process.waitFor());
				yield new LaunchedExit(process.waitFor(await.timeoutMillis(), TimeUnit.MILLISECONDS) ? process.exitValue() : null);
			}
			case DestroyLaunched destroy -> {
				Process process = handles.get(destroy.handle(), HandleKind.LAUNCHED);
				if (destroy.force()) process.destroyForcibly();
				else process.destroy();
				yield new Done();
			}
		};
	}

	private ProcessExecution execution(String handle) {
		return handles.get(handle, HandleKind.EXECUTION);
	}
}

package me.whereareiam.anvil.workbench.server.session;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.environment.execution.api.ExecutionSession;
import me.whereareiam.anvil.environment.execution.api.process.ProcessExecution;
import me.whereareiam.anvil.environment.execution.api.process.ProcessTarget;
import me.whereareiam.anvil.environment.provisioning.workspace.api.PreparedWorkspace;
import org.jetbrains.annotations.NotNull;

/**
 * What a handle names, one constant per kind of object an engine holds on the workbench, so {@link Handles} takes
 * and returns each kind's own type and a handle of one kind never finds an object of another.
 *
 * @param <T> type of the held object
 */
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
public final class HandleKind<T> {
	/**
	 * A JVM the workbench launched for the engine, such as a protocol library's worker.
	 */
	public static final HandleKind<Process> LAUNCHED = new HandleKind<>("launched JVM", Process.class);
	/**
	 * An open execution session.
	 */
	public static final HandleKind<ExecutionSession> SESSION = new HandleKind<>("execution session", ExecutionSession.class);
	/**
	 * A prepared process target.
	 */
	public static final HandleKind<ProcessTarget> TARGET = new HandleKind<>("process target", ProcessTarget.class);
	/**
	 * A running process execution.
	 */
	public static final HandleKind<ProcessExecution> EXECUTION = new HandleKind<>("process execution", ProcessExecution.class);
	/**
	 * A prepared workspace.
	 */
	public static final HandleKind<PreparedWorkspace> WORKSPACE = new HandleKind<>("prepared workspace", PreparedWorkspace.class);

	private final @NotNull String description;
	/**
	 * The type of the objects of this kind.
	 *
	 * @return held type
	 */
	@Getter
	private final @NotNull Class<T> type;

	@Override
	public String toString() {
		return description;
	}
}

package me.whereareiam.anvil.runner.command.type;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.NotNull;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Commands supported by an interactive foreground scenario session.
 */
@Getter
@RequiredArgsConstructor
public enum RunnerCommandType {
	QUIT("quit", "quit"),
	EXIT("exit", "exit"),
	STATUS("status", "status"),
	LIST("list", "list"),
	START("start", "start <scenario>"),
	RESTART("restart", "restart"),
	LOGS("logs", "logs <process> [lines]"),
	SEND("send", "send <process> <command>"),
	ACTIONS("actions", "actions"),
	ACTION("action", "action <id> <scenario|process|player> <target> [JSON inputs]"),
	STOP("stop", "stop"),
	UNKNOWN("", "");

	private static final Map<String, RunnerCommandType> BY_TOKEN = byToken();

	private final String token;
	private final String usage;

	/**
	 * Resolves a command token, returning {@link #UNKNOWN} for unsupported input.
	 *
	 * @param token command token
	 * @return matching command or {@link #UNKNOWN}
	 */
	public static @NotNull RunnerCommandType fromToken(@NotNull String token) {
		return BY_TOKEN.getOrDefault(token, UNKNOWN);
	}

	/**
	 * Returns the help line displayed when an interactive session starts.
	 *
	 * @return command help
	 */
	public static @NotNull String help() {
		return "Commands: " + String.join(", ",
				STATUS.usage,
				LIST.usage,
				START.usage,
				RESTART.usage,
				LOGS.usage,
				SEND.usage,
				ACTIONS.usage,
				ACTION.usage,
				STOP.usage,
				QUIT.usage
		);
	}

	private static @NotNull Map<String, RunnerCommandType> byToken() {
		Map<String, RunnerCommandType> result = new LinkedHashMap<>();
		for (RunnerCommandType command : values()) result.put(command.token, command);

		return Map.copyOf(result);
	}
}

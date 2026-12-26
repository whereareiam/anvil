package me.whereareiam.anvil.runner.command.model;

import lombok.Builder;
import lombok.Value;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Parsed startup arguments for one foreground runner invocation.
 */
@Value
@Builder
public class RunnerArguments {
	@Builder.Default
	boolean list = false;
	@Builder.Default
	boolean download = false;
	@Nullable
	String scenario;
	@Nullable
	String definition;
}

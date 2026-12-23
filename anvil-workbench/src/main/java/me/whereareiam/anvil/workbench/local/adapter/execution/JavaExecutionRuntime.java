package me.whereareiam.anvil.workbench.local.adapter.execution;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.api.java.model.JavaRequirement;
import me.whereareiam.anvil.api.java.model.JavaSource;
import me.whereareiam.anvil.environment.execution.api.process.model.ProcessRequest;
import me.whereareiam.anvil.environment.execution.api.runtime.LocalRuntimePreparation;
import me.whereareiam.anvil.environment.execution.api.runtime.RuntimeValidator;
import me.whereareiam.anvil.environment.provisioning.java.api.JavaProvisioner;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.nio.file.Path;

/**
 * Translates local execution requirements and container probes to the scoped Java provisioning API.
 */
@RequiredArgsConstructor
public final class JavaExecutionRuntime implements LocalRuntimePreparation, RuntimeValidator {
	private final @NotNull JavaProvisioner java;

	@Override
	public @NotNull Path executable(@NotNull ProcessRequest request, @Nullable JavaSource source) {
		return java.resolve(request.javaSelection().requirement(), source);
	}

	@Override
	public void validate(@NotNull String properties, @NotNull JavaRequirement requirement) {
		var installation = java.inspect(properties, Path.of("java"));
		java.validate(installation, requirement);
	}
}

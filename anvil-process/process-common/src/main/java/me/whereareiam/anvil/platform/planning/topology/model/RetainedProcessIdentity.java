package me.whereareiam.anvil.platform.planning.topology.model;

import lombok.Builder;
import lombok.Singular;
import lombok.Value;
import me.whereareiam.anvil.api.java.model.JavaSelection;
import me.whereareiam.anvil.api.process.model.MinecraftProcess;
import me.whereareiam.anvil.api.workspace.model.WorkspacePlan;
import me.whereareiam.anvil.platform.api.type.ForwardingMode;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * One process of a {@link RetainedIdentity} as it would run: its declaration with its workspace, Java and arguments,
 * and the negotiated forwarding mode. The forwarding secret is left out, because a scenario adopts the one its
 * processes already run with.
 */
@Value
@Builder
public class RetainedProcessIdentity {
	/**
	 * The process's declaration.
	 */
	@NotNull MinecraftProcess declaration;

	/**
	 * The workspace the process runs in.
	 */
	@NotNull WorkspacePlan workspace;

	/**
	 * The Java the process runs on.
	 */
	@NotNull JavaSelection javaSelection;

	/**
	 * The negotiated forwarding mode.
	 */
	@NotNull ForwardingMode forwarding;

	/**
	 * Whether the proxy in front of the process authenticates players online.
	 */
	boolean proxyOnlineMode;

	/**
	 * The process's JVM arguments.
	 */
	@NotNull @Singular("jvmArgument") List<String> jvmArguments;

	/**
	 * The process's program arguments.
	 */
	@NotNull @Singular("programArgument") List<String> programArguments;
}

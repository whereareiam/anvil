package me.whereareiam.anvil.agent.bukkit.startup;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.lang.instrument.Instrumentation;

/**
 * Java agent that starts with the JVM of a Paper or Spigot server and repairs the server's classes as they load.
 * It is no plugin: what it repairs runs before the server loads any.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class StartupAgent {
	/**
	 * Called by the JVM before the server's main class.
	 *
	 * @param arguments unused agent options
	 * @param instrumentation the JVM's class loading
	 */
	public static void premain(String arguments, Instrumentation instrumentation) {
		instrumentation.addTransformer(new DataPackReloadRepair());
	}
}

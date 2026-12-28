package me.whereareiam.anvil.agent.bukkit.startup;

import lombok.Value;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import java.lang.instrument.ClassFileTransformer;
import java.security.ProtectionDomain;
import java.util.Set;

/**
 * Keeps a server from hanging at {@code Reloading ResourceManager} while it starts.
 *
 * <p>A server up to Minecraft 1.18.2 reads its data packs on its worker threads, and each of them removes the listener it
 * prepared from one {@code HashSet}; whoever finds the set empty lets the server go on. When two threads remove at
 * once, the set can lose one change of its size. It then holds nothing but never reports itself empty, and the main
 * thread waits forever. The repair creates that set as a concurrent one and changes nothing else.</p>
 */
final class DataPackReloadRepair implements ClassFileTransformer {
	/**
	 * The reload's class in Spigot's names: with the version package of 1.16.5, and without it since 1.17.
	 */
	private static final Set<String> RELOADS = Set.of(
			"net/minecraft/server/v1_16_R3/Reloadable",
			"net/minecraft/server/packs/resources/Reloadable");
	private static final Call PLAIN = new Call("com/google/common/collect/Sets", "newHashSet", "(Ljava/lang/Iterable;)Ljava/util/HashSet;");
	private static final Call CONCURRENT = new Call(PLAIN.owner, "newConcurrentHashSet", "(Ljava/lang/Iterable;)Ljava/util/Set;");

	@Override
	public byte @Nullable [] transform(
			@Nullable ClassLoader loader,
			@NotNull String name,
			@Nullable Class<?> redefined,
			@Nullable ProtectionDomain domain,
			byte @NotNull [] bytes
	) {
		if (!RELOADS.contains(name)) return null;

		ClassReader reload = new ClassReader(bytes);
		ClassWriter repaired = new ClassWriter(reload, 0);
		SetCreations creations = new SetCreations(repaired);
		reload.accept(creations, 0);
		if (creations.replaced == 1) return repaired.toByteArray();

		// The JVM swallows whatever a transformer throws, so an unknown server says so in its log.
		System.err.println("[Anvil] " + name + " creates " + creations.replaced + " sets instead of 1; "
				+ "this server can hang while it reads its data packs");

		return null;
	}

	/**
	 * Replaces Guava's plain set by its concurrent one, which takes the same elements.
	 */
	private static final class SetCreations extends ClassVisitor {
		private int replaced;

		private SetCreations(ClassWriter target) {
			super(Opcodes.ASM9, target);
		}

		@Override
		public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
			return new MethodVisitor(Opcodes.ASM9, super.visitMethod(access, name, descriptor, signature, exceptions)) {
				@Override
				public void visitMethodInsn(int opcode, String owner, String method, String type, boolean onInterface) {
					Call call = new Call(owner, method, type);
					if (call.equals(PLAIN)) {
						replaced++;
						call = CONCURRENT;
					}

					super.visitMethodInsn(opcode, call.owner, call.name, call.descriptor, onInterface);
				}
			};
		}
	}

	/**
	 * A static method as a class file names it. Written out because Java 11 has no records.
	 */
	@Value
	private static class Call {
		String owner;
		String name;
		String descriptor;
	}
}

package me.whereareiam.anvil.agent.bukkit.startup;

import com.google.common.collect.Sets;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DataPackReloadRepairTest {
	private static final String RELOAD = "net/minecraft/server/packs/resources/Reloadable";

	private final DataPackReloadRepair repair = new DataPackReloadRepair();

	@Test
	void letsTheWorkersShareTheSetOfAReload() throws Exception {
		List<String> listeners = List.of("tags", "recipes", "functions");

		Object preparing = preparing(repair.transform(null, RELOAD, null, null, bytes(Reload.class)), listeners);

		assertInstanceOf(HashSet.class, new Reload(listeners).preparing, "The server's own set is the plain one");
		assertEquals(Sets.newConcurrentHashSet().getClass(), preparing.getClass());
		assertEquals(Set.copyOf(listeners), preparing);
	}

	@Test
	void leavesEveryOtherClassAsItIs() throws Exception {
		assertNull(repair.transform(null, "net/minecraft/server/packs/resources/ReloadableProfiled", null, null, bytes(Reload.class)));
	}

	@Test
	void saysWhenAServersReloadIsNotTheOneItKnows() throws Exception {
		PrintStream original = System.err;
		ByteArrayOutputStream log = new ByteArrayOutputStream();
		System.setErr(new PrintStream(log, true));
		try {
			assertNull(repair.transform(null, RELOAD, null, null, bytes(Object.class)));
		} finally {
			System.setErr(original);
		}

		assertTrue(log.toString().contains("can hang while it reads its data packs"), log.toString());
	}

	private static byte[] bytes(Class<?> type) throws IOException {
		try (InputStream file = type.getResourceAsStream("/" + type.getName().replace('.', '/') + ".class")) {
			return Objects.requireNonNull(file).readAllBytes();
		}
	}

	/**
	 * Loads the class beside the test's own and returns the set it creates.
	 */
	private static Object preparing(byte[] reload, List<String> listeners) throws ReflectiveOperationException {
		Class<?> repaired = new ClassLoader(DataPackReloadRepairTest.class.getClassLoader()) {
			private Class<?> define() {
				return defineClass(null, reload, 0, reload.length);
			}
		}.define();

		return repaired.getField("preparing").get(repaired.getConstructor(List.class).newInstance(listeners));
	}

	/**
	 * Creates its set as the server's reload does.
	 */
	public static class Reload {
		public final Set<String> preparing;

		public Reload(List<String> listeners) {
			this.preparing = Sets.newHashSet(listeners);
		}
	}
}

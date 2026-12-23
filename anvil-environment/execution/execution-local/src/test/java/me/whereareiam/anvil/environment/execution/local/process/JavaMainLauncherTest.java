package me.whereareiam.anvil.environment.execution.local.process;

import me.whereareiam.anvil.environment.execution.api.model.JavaMainLaunch;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JavaMainLauncherTest {
	@TempDir
	Path directory;
	private Path work;
	private JavaMainLauncher launcher;

	@BeforeEach
	void createTheWorkDirectory() throws IOException {
		work = Files.createDirectories(directory.resolve("work #1"));
		launcher = new JavaMainLauncher(work);
	}

	@Test
	void refusesAJvmThatNeedsANewerJavaThanItsOwn() {
		int current = Runtime.version().feature();
		var launch = JavaMainLaunch.builder().mainClass("example.Worker").javaVersion(current + 4).build();

		var failure = assertThrows(IllegalStateException.class, () -> launcher.start(launch));
		assertEquals("example.Worker requires Java " + (current + 4) + ", but local execution runs it on Java " + current,
				failure.getMessage());
	}

	@Test
	void launchesAWorkerWithAnOrderedClasspathLongerThanTheWindowsCommandLineLimit() throws Exception {
		List<Path> entries = new ArrayList<>();
		for (int index = 0; index < 512; index++)
			entries.add(directory.resolve("player's test #1").resolve("protocol-dependencies/netty\\transport-" + index + ".jar"));
		if (File.separatorChar == '/') entries.add(directory.resolve("a\"b\nc\rd\te\ff"));
		entries.add(classes());

		String expected = String.join(File.pathSeparator, entries.stream().map(Path::toString).toList());
		assertTrue(expected.length() > 32_767);

		Path report = directory.resolve("class path.txt");
		Process worker = launcher.start(JavaMainLaunch.builder()
				.classpath(entries)
				.jvmArgument("-Dworker.name=Test player")
				.mainClass(ClasspathWorker.class.getName())
				.argument(report.toString())
				.build());
		assertEquals(1, workFiles().size());

		worker.getOutputStream().close();
		assertTrue(worker.waitFor(10, TimeUnit.SECONDS));
		assertEquals(0, worker.exitValue(), () -> worker.errorReader().lines().collect(Collectors.joining("\n")));
		assertEquals("Test player", worker.inputReader().readLine());
		assertEquals(expected, Files.readString(report));
		await().until(() -> workFiles().isEmpty());
	}

	@Test
	void removesTheClasspathFileWhenTheWorkerCannotStart() throws IOException {
		var launch = JavaMainLaunch.builder().mainClass("example.Worker").argument("invalid\0argument").build();

		assertThrows(IOException.class, () -> launcher.start(launch));
		assertTrue(workFiles().isEmpty());
	}

	private List<Path> workFiles() throws IOException {
		try (var files = Files.list(work)) {
			return files.toList();
		}
	}

	private static Path classes() throws URISyntaxException {
		return Path.of(ClasspathWorker.class.getProtectionDomain().getCodeSource().getLocation().toURI());
	}

	/**
	 * Stays alive until its caller closes stdin, then reports what the Java launcher supplied.
	 */
	public static class ClasspathWorker {
		public static void main(String[] args) throws IOException {
			System.in.read();
			Files.writeString(Path.of(args[0]), System.getProperty("java.class.path"));
			System.out.println(System.getProperty("worker.name"));
		}
	}
}

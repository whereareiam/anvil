package me.whereareiam.anvil.workbench.server.session;

import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class HandlesTest {
	private final Handles handles = new Handles();
	private final Process process = new EndedProcess();
	private final List<Integer> released = new ArrayList<>();

	@Test
	void releasesTheNewestObjectFirst() {
		for (int number = 0; number < 20; number++) register(number);

		assertEquals(List.of(), handles.releaseAll());
		assertEquals(List.of(19, 18, 17, 16, 15, 14, 13, 12, 11, 10, 9, 8, 7, 6, 5, 4, 3, 2, 1, 0), released);
	}

	@Test
	void releasesEveryObjectAlthoughOneFails() {
		IllegalStateException failure = new IllegalStateException("stuck");
		register(1);
		handles.register(HandleKind.LAUNCHED, process, () -> {
			throw failure;
		});
		register(2);

		assertSame(failure, handles.releaseAll().getFirst());
		assertEquals(List.of(2, 1), released);
	}

	@Test
	void releasesAnObjectThatArrivesAfterTheSessionEnded() {
		handles.releaseAll();

		assertThrows(IllegalStateException.class, () -> register(1));
		assertEquals(List.of(1), released);
	}

	@Test
	void leavesAnObjectItsEngineReleasedAlone() {
		String handle = handles.register(HandleKind.LAUNCHED, process, () -> released.add(1));

		assertSame(process, handles.remove(handle, HandleKind.LAUNCHED));
		assertThrows(IllegalArgumentException.class, () -> handles.get(handle, HandleKind.LAUNCHED));
		handles.releaseAll();
		assertEquals(List.of(), released);
	}

	private void register(int number) {
		handles.register(HandleKind.LAUNCHED, process, () -> released.add(number));
	}

	/**
	 * A process that has ended; the handles only keep it.
	 */
	private static final class EndedProcess extends Process {
		@Override
		public OutputStream getOutputStream() {
			return OutputStream.nullOutputStream();
		}

		@Override
		public InputStream getInputStream() {
			return InputStream.nullInputStream();
		}

		@Override
		public InputStream getErrorStream() {
			return InputStream.nullInputStream();
		}

		@Override
		public int waitFor() {
			return 0;
		}

		@Override
		public int exitValue() {
			return 0;
		}

		@Override
		public void destroy() {
		}
	}
}

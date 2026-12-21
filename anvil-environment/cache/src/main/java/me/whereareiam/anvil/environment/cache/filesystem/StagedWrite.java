package me.whereareiam.anvil.environment.cache.filesystem;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.environment.cache.api.CacheWrite;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.UUID;

/**
 * Owns one staged path and the backup needed when replacing an arbitrary file or directory.
 *
 * <p>Callers hold the relevant cache-entry lease through commit and close. File publication uses
 * direct replacement; path publication moves the previous contents aside and attempts rollback
 * after failure. A failed rollback retains its backup. Process crashes are not recovered here.</p>
 */
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
final class StagedWrite implements CacheWrite {
	private final @NotNull Path path;
	private final @NotNull Path target;
	private final @NotNull Publication publication;
	private final @NotNull Thread owner = Thread.currentThread();

	private @Nullable Path previous;
	private boolean committed;
	private boolean closed;

	static @NotNull StagedWrite file(@NotNull Path path, @NotNull Path target) {
		return new StagedWrite(path, target, Publication.FILE);
	}

	static @NotNull StagedWrite replacement(@NotNull Path path, @NotNull Path target) {
		return new StagedWrite(path, target, Publication.PATH);
	}

	@Override
	public @NotNull Path path() {
		return path;
	}

	@Override
	public void commit() throws IOException {
		ensureOwner();
		if (closed) throw new IllegalStateException("Staged cache write is closed");
		if (committed) return;

		if (publication == Publication.FILE) {
			replaceFile();
			committed = true;
			return;
		}

		if (Files.exists(target, LinkOption.NOFOLLOW_LINKS)) {
			Path backup = target.resolveSibling(target.getFileName() + ".previous-" + UUID.randomUUID());
			move(target, backup);
			previous = backup;
		}

		CleanupFailures.undoing(this::restorePrevious, () -> {
			move(path, target);
			committed = true;
		});
	}

	@Override
	public void close() throws IOException {
		if (closed) return;
		ensureOwner();
		closed = true;

		Throwable failure = CleanupFailures.attempt(() -> delete(path), null);
		Path replaced = previous;
		if (committed && replaced != null) failure = CleanupFailures.attempt(() -> delete(replaced), failure);
		switch (failure) {
			case null -> { }
			case IOException checked -> throw checked;
			case RuntimeException unchecked -> throw unchecked;
			case Error fatal -> throw fatal;
			default -> throw new IllegalStateException("Cleanup of a cache write failed", failure);
		}
	}

	private void ensureOwner() {
		if (Thread.currentThread() != owner)
			throw new IllegalStateException("Cache write must be used on the thread that opened its entry");
	}

	private void replaceFile() throws IOException {
		try {
			Files.move(path, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
		} catch (AtomicMoveNotSupportedException ignored) {
			Files.move(path, target, StandardCopyOption.REPLACE_EXISTING);
		}
	}

	private void move(Path source, Path destination) throws IOException {
		try {
			Files.move(source, destination, StandardCopyOption.ATOMIC_MOVE);
		} catch (AtomicMoveNotSupportedException ignored) {
			Files.move(source, destination);
		}
	}

	/**
	 * Moves the replaced contents back after a failed publication; a failed move keeps the backup.
	 */
	private void restorePrevious() throws IOException {
		if (previous == null) return;

		move(previous, target);
		previous = null;
	}

	private void delete(Path target) throws IOException {
		if (Files.notExists(target, LinkOption.NOFOLLOW_LINKS)) return;

		Files.walkFileTree(target, new SimpleFileVisitor<>() {
			@Override
			public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) throws IOException {
				Files.delete(file);

				return FileVisitResult.CONTINUE;
			}

			@Override
			public FileVisitResult postVisitDirectory(Path directory, IOException failure) throws IOException {
				if (failure != null) throw failure;
				Files.delete(directory);

				return FileVisitResult.CONTINUE;
			}
		});
	}

	private enum Publication {
		FILE,
		PATH
	}
}

package me.whereareiam.anvil.environment.provisioning.java.type;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.NotNull;

/**
 * The C library a Linux JDK links against, with the word Java catalogs file packages under.
 */
@Getter
@RequiredArgsConstructor
public enum Libc {
	/**
	 * The GNU C library most Linux distributions use.
	 */
	GLIBC("glibc"),
	/**
	 * musl, which distributions such as Alpine use.
	 */
	MUSL("musl");

	/**
	 * The word Java catalogs file the C library's packages under.
	 */
	private final @NotNull String word;
}

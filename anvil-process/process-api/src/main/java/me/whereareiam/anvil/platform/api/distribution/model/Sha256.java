package me.whereareiam.anvil.platform.api.distribution.model;

import lombok.AccessLevel;
import lombok.EqualsAndHashCode;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * The SHA-256 of a distribution's JAR, which names its content. Two are equal when they name the same content, whatever
 * the case their digits were written in.
 *
 * <p>A SHA-256 is checked once, when it is created: text becomes one through {@link #parse(String)}, and
 * {@link #of(Path)} computes that of a file. {@link #toString()} writes it in lower case, so it can also name the
 * directory that holds what was made from one JAR.</p>
 *
 * <pre>{@code
 * Sha256 content = Sha256.of(installer);
 * boolean expected = content.equals(Sha256.parse(distribution.sha256()));
 * Path installation = context.cacheDirectory().resolve("distributions/example").resolve(content.toString());
 * }</pre>
 */
@EqualsAndHashCode
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
public final class Sha256 {
	private static final Pattern TEXT = Pattern.compile("[a-fA-F0-9]{64}");

	private final @NotNull String digits;

	/**
	 * Reads a SHA-256 as a declaration or a publisher writes it.
	 *
	 * @param text 64 hexadecimal digits, in either case
	 * @return the SHA-256
	 * @throws IllegalArgumentException when the text is no SHA-256
	 */
	public static @NotNull Sha256 parse(@NotNull String text) {
		if (!TEXT.matcher(text).matches()) throw new IllegalArgumentException("a SHA-256 has 64 hexadecimal digits: " + text);

		return new Sha256(text.toLowerCase(Locale.ROOT));
	}

	/**
	 * Computes the SHA-256 of a file's content.
	 *
	 * @param file existing file on the machine of this JVM
	 * @return the SHA-256 of its content
	 * @throws IOException when the file cannot be read
	 */
	public static @NotNull Sha256 of(@NotNull Path file) throws IOException {
		MessageDigest digest = digest();
		try (InputStream content = new DigestInputStream(Files.newInputStream(file), digest)) {
			content.transferTo(OutputStream.nullOutputStream());
		}

		return new Sha256(HexFormat.of().formatHex(digest.digest()));
	}

	private static MessageDigest digest() {
		try {
			return MessageDigest.getInstance("SHA-256");
		} catch (NoSuchAlgorithmException failure) {
			throw new IllegalStateException("SHA-256 is unavailable", failure);
		}
	}

	/**
	 * Returns the 64 hexadecimal digits, in lower case.
	 *
	 * @return the digits
	 */
	@Override
	public @NotNull String toString() {
		return digits;
	}
}

package me.whereareiam.anvil.platform;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import me.whereareiam.anvil.platform.api.exception.PlatformException;
import org.jetbrains.annotations.NotNull;

import java.util.regex.Pattern;

/**
 * How a platform that numbers its builds writes their numbers, such as Paper's {@code 133} or BungeeCord's
 * {@code 2119}: up to nine digits, without a sign or a leading zero. A provider reads the build a declaration names
 * through it, once when it validates the declaration and once more when it locates the build.
 *
 * <pre>{@code
 * int build = BuildNumber.parse("Paper", "133");
 * }</pre>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class BuildNumber {
	private static final Pattern TEXT = Pattern.compile("[1-9][0-9]{0,8}");

	/**
	 * Reads a build number.
	 *
	 * @param platform name of the platform in the failure, such as {@code Paper}
	 * @param text the build as a declaration or a publisher names it
	 * @return the number
	 * @throws PlatformException when the text is no build number
	 */
	public static int parse(@NotNull String platform, @NotNull String text) {
		if (!TEXT.matcher(text).matches()) throw new PlatformException(platform + " build must be a positive build number: " + text);

		return Integer.parseInt(text);
	}
}

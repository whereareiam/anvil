package me.whereareiam.anvil.platform;

import me.whereareiam.anvil.platform.api.exception.PlatformException;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class BuildNumberTest {
	@ParameterizedTest
	@ValueSource(ints = {1, 133, 2119, 999_999_999})
	void readsABuildNumber(int number) {
		assertEquals(number, BuildNumber.parse("Paper", Integer.toString(number)));
	}

	@ParameterizedTest
	@ValueSource(strings = {"", "0", "0133", "-1", "+133", " 133", "1000000000", "latest", "133/.."})
	void refusesTextThatIsNoBuildNumber(String text) {
		PlatformException refused = assertThrows(PlatformException.class, () -> BuildNumber.parse("Paper", text));

		assertEquals("Paper build must be a positive build number: " + text, refused.getMessage());
	}
}

package me.whereareiam.anvil.tooling.api.type.action;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.NotNull;

import java.math.BigDecimal;
import java.util.List;

/**
 * Scalar input types rendered by tooling clients and validated before invocation.
 */
@Getter
@RequiredArgsConstructor
public enum ActionInputType {
	/**
	 * Plain text; required values must contain a non-whitespace character.
	 */
	TEXT("text"),
	/**
	 * A signed 64-bit integer.
	 */
	INTEGER("integer"),
	/**
	 * An arbitrary-precision decimal number.
	 */
	DECIMAL("decimal"),
	/**
	 * True or false, accepted without case sensitivity.
	 */
	BOOLEAN("boolean"),
	/**
	 * An exact member of the input's declared choices.
	 */
	CHOICE("choice");

	/**
	 * The word tooling clients and the terminal show for the constant.
	 */
	private final @NotNull String word;

	/**
	 * Checks that a supplied value is in this type's scalar format.
	 *
	 * @param value   the supplied value
	 * @param choices the input's declared choices, which only a choice input reads
	 * @throws IllegalArgumentException when the value is not in this type's format
	 */
	public void check(@NotNull String value, @NotNull List<String> choices) {
		switch (this) {
			case TEXT -> { }
			case INTEGER -> Long.parseLong(value);
			case DECIMAL -> new BigDecimal(value);
			case BOOLEAN -> {
				if (!value.equalsIgnoreCase("true") && !value.equalsIgnoreCase("false"))
					throw new IllegalArgumentException("Not a boolean");
			}
			case CHOICE -> {
				if (!choices.contains(value)) throw new IllegalArgumentException("Not a declared choice");
			}
		}
	}
}

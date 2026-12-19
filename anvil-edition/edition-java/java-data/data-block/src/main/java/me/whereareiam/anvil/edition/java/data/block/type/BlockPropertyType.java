package me.whereareiam.anvil.edition.java.data.block.type;

/**
 * What kind of values a block's state property takes, which decides how its values are read.
 */
public enum BlockPropertyType {
	/**
	 * A boolean property, such as {@code waterlogged}, whose values are {@code true, false} in this order.
	 */
	BOOL,
	/**
	 * An integer property, such as leaves' {@code distance}, whose values count up from its lowest value.
	 */
	INT,
	/**
	 * An enumerated property, such as a stair's {@code facing}, whose values are names.
	 */
	ENUM
}

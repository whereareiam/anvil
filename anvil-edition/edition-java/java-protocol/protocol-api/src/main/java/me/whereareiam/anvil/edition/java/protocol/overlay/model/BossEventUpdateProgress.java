package me.whereareiam.anvil.edition.java.protocol.overlay.model;

import lombok.Value;

/**
 * Changes how full a boss bar is.
 */
@Value
public class BossEventUpdateProgress implements BossEventOperation {
	/**
	 * How full the bar is, from {@code 0} to {@code 1}.
	 */
	float progress;
}

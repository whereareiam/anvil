package me.whereareiam.anvil.player.api.text.hover.model;

/**
 * What the game shows while the pointer is over text.
 */
public sealed interface TextHover permits ShowTextHover, ShowItemHover, ShowEntityHover {
}

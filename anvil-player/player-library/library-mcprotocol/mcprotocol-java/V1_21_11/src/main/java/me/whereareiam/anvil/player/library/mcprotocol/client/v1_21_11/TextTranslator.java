package me.whereareiam.anvil.player.library.mcprotocol.client.v1_21_11;

import me.whereareiam.anvil.player.api.model.Key;
import me.whereareiam.anvil.player.api.text.content.model.PlayerHeadContent;
import me.whereareiam.anvil.player.api.text.content.model.SpriteContent;
import me.whereareiam.anvil.player.api.text.content.model.TextContent;
import me.whereareiam.anvil.player.api.text.model.ShadowColor;
import me.whereareiam.anvil.player.library.mcprotocol.adventure.ComponentTranslator;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.ComponentLike;
import net.kyori.adventure.text.NBTComponent;
import net.kyori.adventure.text.ObjectComponent;
import net.kyori.adventure.text.SelectorComponent;
import net.kyori.adventure.text.TranslatableComponent;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.Style;
import net.kyori.adventure.text.object.PlayerHeadObjectContents;
import net.kyori.adventure.text.object.SpriteObjectContents;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Translates the Adventure components of the MCProtocolLib releases from 1.21.11 on, Adventure 4.25 and 5, to the
 * protocol's text: a click's value is a typed payload, styles have shadow colours, and object components draw sprites
 * and player heads, besides the arguments, fallbacks and separators of earlier releases.
 */
public final class TextTranslator extends ComponentTranslator {
	@Override
	protected @NotNull List<? extends ComponentLike> arguments(@NotNull TranslatableComponent translation) {
		return translation.arguments();
	}

	@Override
	protected @Nullable String clickValue(@NotNull ClickEvent click) {
		return switch (click.payload()) {
			case ClickEvent.Payload.Text text -> text.value();
			case ClickEvent.Payload.Int page -> Integer.toString(page.integer());
			case ClickEvent.Payload.Custom custom -> custom.key().asString();
			default -> null;
		};
	}

	@Override
	protected @Nullable String fallback(@NotNull TranslatableComponent translation) {
		return translation.fallback();
	}

	@Override
	protected @Nullable Component separator(@NotNull SelectorComponent selector) {
		return selector.separator();
	}

	@Override
	protected @Nullable Component separator(@NotNull NBTComponent<?, ?> nbt) {
		return nbt.separator();
	}

	@Override
	protected @Nullable ShadowColor shadowColor(@NotNull Style style) {
		return style.shadowColor() == null ? null : new ShadowColor(style.shadowColor().value());
	}

	@Override
	protected @Nullable TextContent content(@NotNull Component component) {
		if (!(component instanceof ObjectComponent object)) return null;
		if (object.contents() instanceof SpriteObjectContents sprite)
			return new SpriteContent(Key.parse(sprite.atlas().asString()),
					Key.parse(sprite.sprite().asString()));
		if (!(object.contents() instanceof PlayerHeadObjectContents head)) return null;

		return new PlayerHeadContent(head.name(), head.id(), head.texture() == null ? null : head.texture().asString(), head.hat());
	}
}

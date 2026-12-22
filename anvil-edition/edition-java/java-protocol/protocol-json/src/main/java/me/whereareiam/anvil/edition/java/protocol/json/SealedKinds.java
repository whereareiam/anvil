package me.whereareiam.anvil.edition.java.protocol.json;

import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.databind.DatabindContext;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.annotation.JsonTypeIdResolver;
import com.fasterxml.jackson.databind.introspect.ClassIntrospector;
import com.fasterxml.jackson.databind.jsontype.impl.TypeIdResolverBase;
import me.whereareiam.anvil.edition.java.protocol.JavaProtocol;
import me.whereareiam.anvil.player.api.text.click.model.TextClick;
import me.whereareiam.anvil.player.api.text.content.model.TextContent;
import me.whereareiam.anvil.player.api.text.content.nbt.model.NbtSource;
import me.whereareiam.anvil.player.api.text.hover.model.TextHover;
import org.jetbrains.annotations.Nullable;

import java.util.Set;

/**
 * Mixes {@link SealedKind} into every sealed type of the protocol's values, those of the Java protocol and the
 * text it carries, so their members, which inherit it, are written with their kind; the sealed types of whoever
 * writes them alongside, such as a worker's messages, keep their own form.
 */
final class SealedKinds implements ClassIntrospector.MixInResolver {
	private static final String PROTOCOL_PACKAGE = JavaProtocol.class.getPackageName();
	private static final Set<Class<?>> TEXT_TYPES = Set.of(TextContent.class, NbtSource.class, TextClick.class, TextHover.class);

	@Override
	public Class<?> findMixInClassFor(Class<?> type) {
		return type.isSealed() && (TEXT_TYPES.contains(type) || protocolValue(type)) ? SealedKind.class : null;
	}

	private static boolean protocolValue(Class<?> type) {
		return type.getPackageName().startsWith(PROTOCOL_PACKAGE);
	}

	@Override
	public ClassIntrospector.MixInResolver copy() {
		return this;
	}

	/**
	 * Gives every sealed type the {@code kind} member, which names each member by its class's simple name.
	 */
	@JsonTypeInfo(use = JsonTypeInfo.Id.CUSTOM, property = JavaProtocolJson.KIND)
	@JsonTypeIdResolver(SealedKindResolver.class)
	interface SealedKind {
	}

	/**
	 * Names a member of a sealed type by its class's simple name and finds it among the sealed type's members, and
	 * those of the sealed types among them, by that name.
	 */
	static final class SealedKindResolver extends TypeIdResolverBase {
		private JavaType sealed;

		@Override
		public void init(JavaType sealed) {
			this.sealed = sealed;
		}

		@Override
		public String idFromValue(Object value) {
			return value.getClass().getSimpleName();
		}

		@Override
		public String idFromValueAndType(Object value, Class<?> type) {
			return type.getSimpleName();
		}

		@Override
		public JavaType typeFromId(DatabindContext context, String id) {
			Class<?> member = member(sealed.getRawClass(), id);
			return member == null ? null : context.constructSpecializedType(sealed, member);
		}

		@Override
		public JsonTypeInfo.Id getMechanism() {
			return JsonTypeInfo.Id.CUSTOM;
		}

		private static @Nullable Class<?> member(Class<?> type, String id) {
			if (!type.isSealed()) return type.getSimpleName().equals(id) ? type : null;

			for (Class<?> permitted : type.getPermittedSubclasses()) {
				Class<?> member = member(permitted, id);
				if (member != null) return member;
			}

			return null;
		}
	}
}

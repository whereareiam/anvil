package me.whereareiam.anvil.edition.java.protocol.json;

import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.databind.DatabindContext;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.annotation.JsonTypeIdResolver;
import com.fasterxml.jackson.databind.introspect.ClassIntrospector;
import com.fasterxml.jackson.databind.jsontype.impl.TypeIdResolverBase;
import org.jetbrains.annotations.Nullable;

/**
 * Mixes {@link SealedKind} into every sealed type, whoever owns it, so its members, which inherit it, are written with
 * their kind: the Java protocol's values, the text they carry and the values of any capability. A sealed type that
 * declares a form of its own with {@link JsonTypeInfo}, such as a worker's messages, keeps it.
 */
final class SealedKinds implements ClassIntrospector.MixInResolver {
	@Override
	public Class<?> findMixInClassFor(Class<?> type) {
		return type.isSealed() && !type.isAnnotationPresent(JsonTypeInfo.class) ? SealedKind.class : null;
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

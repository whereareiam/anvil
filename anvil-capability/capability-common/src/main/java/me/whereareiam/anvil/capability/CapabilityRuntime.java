package me.whereareiam.anvil.capability;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.api.capability.Capability;
import me.whereareiam.anvil.capability.api.CapabilityContext;
import me.whereareiam.anvil.capability.api.CapabilityProvider;
import me.whereareiam.anvil.capability.api.event.CapabilityEvent;
import me.whereareiam.anvil.capability.api.event.lifecycle.Closed;
import me.whereareiam.anvil.capability.api.exception.CapabilityException;
import me.whereareiam.anvil.capability.api.model.CapabilityDescriptor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * Validates and composes capability providers for one kind of owner.
 * Each composition receives its own capability instances and cleanup lifetime.
 *
 * @param <C> capabilities belonging to the owner
 * @param <X> owner-specific provider context
 */
public final class CapabilityRuntime<C extends Capability, X extends CapabilityContext<C>> {
	private final List<CapabilityProvider<? extends C, ? super X>> providers;
	private final Set<Class<? extends CapabilityEvent>> events;

	/**
	 * Validates identities, owner types, and dependencies before ordering providers, for an owner that reports only
	 * {@link Closed}.
	 *
	 * @param ownerType capability marker belonging to this owner
	 * @param providers providers for this owner
	 */
	public CapabilityRuntime(
			@NotNull Class<C> ownerType,
			@NotNull Collection<? extends CapabilityProvider<? extends C, ? super X>> providers
	) {
		this(ownerType, providers, Set.of());
	}

	/**
	 * Validates identities, owner types, and dependencies before ordering providers.
	 *
	 * @param ownerType capability marker belonging to this owner
	 * @param providers providers for this owner
	 * @param events the lifecycle events each composed owner reports besides {@link Closed}
	 */
	public CapabilityRuntime(
			@NotNull Class<C> ownerType,
			@NotNull Collection<? extends CapabilityProvider<? extends C, ? super X>> providers,
			@NotNull Set<Class<? extends CapabilityEvent>> events
	) {
		this.providers = validateAndOrder(ownerType, providers);
		this.events = Set.copyOf(events);
	}

	/**
	 * Returns immutable provider descriptors in dependency order.
	 *
	 * @return ordered provider descriptors
	 */
	public @NotNull List<CapabilityDescriptor> providers() {
		return providers.stream().map(CapabilityProvider::descriptor).toList();
	}

	/**
	 * Creates a capability set, adapting a restricted dependency context for each provider.
	 * Registered cleanup is rolled back if either context or capability creation fails.
	 *
	 * @param ownerDescription owner identity used in failure diagnostics
	 * @param contextFactory supplies the owner's services around each restricted context
	 * @return composed capabilities and their cleanup lifetime
	 */
	public @NotNull CapabilitySet<C> compose(
			@NotNull String ownerDescription,
			@NotNull Function<CapabilityContext<C>, X> contextFactory
	) {
		return compose(ownerDescription, Map.of(), contextFactory);
	}

	/**
	 * Creates a capability set without the providers this owner cannot support. A provider listed in
	 * {@code unavailable}, and every provider requiring a capability skipped this way, is not created;
	 * the set reports the recorded reason when its capability is requested.
	 *
	 * @param ownerDescription owner identity used in failure diagnostics
	 * @param unavailable reasons keyed by the provider IDs to skip
	 * @param contextFactory supplies the owner's services around each restricted context
	 * @return composed capabilities, skipped capabilities with their reasons, and the cleanup lifetime
	 */
	public @NotNull CapabilitySet<C> compose(
			@NotNull String ownerDescription,
			@NotNull Map<String, String> unavailable,
			@NotNull Function<CapabilityContext<C>, X> contextFactory
	) {
		CapabilitySet<C> capabilities = new CapabilitySet<>(ownerDescription, events);
		CleanupFailures.undoing(capabilities::close, () -> createAll(capabilities, ownerDescription, unavailable,
				contextFactory));

		return capabilities;
	}

	private void createAll(
			CapabilitySet<C> capabilities,
			String ownerDescription,
			Map<String, String> unavailable,
			Function<CapabilityContext<C>, X> contextFactory
	) {
		for (CapabilityProvider<? extends C, ? super X> provider : providers) {
			String reason = unavailableReason(provider, unavailable, capabilities);
			if (reason != null) {
				capabilities.unavailable(provider.capability(), reason);
				continue;
			}

			create(provider, capabilities, ownerDescription, contextFactory);
		}
	}

	private @Nullable String unavailableReason(
			CapabilityProvider<? extends C, ? super X> provider,
			Map<String, String> unavailable,
			CapabilitySet<C> capabilities
	) {
		CapabilityDescriptor descriptor = provider.descriptor();
		String reason = unavailable.get(descriptor.id());
		if (reason != null) return reason;

		for (Class<? extends Capability> dependency : descriptor.requiredCapabilities()) {
			String missing = capabilities.unavailable().get(dependency);
			if (missing != null) return "requires " + dependency.getName() + ", which is unavailable: " + missing;
		}

		return null;
	}

	private <T extends C> void create(
			CapabilityProvider<T, ? super X> provider,
			CapabilitySet<C> capabilities,
			String ownerDescription,
			Function<CapabilityContext<C>, X> contextFactory
	) {
		CapabilityDescriptor descriptor = provider.descriptor();
		try {
			X context = contextFactory.apply(capabilities.context(descriptor.id(), dependencies(descriptor)));
			T capability = provider.create(context);
			if (!provider.capability().isInstance(capability))
				throw new CapabilityException("Provider '" + descriptor.id() + "' for " + ownerDescription
						+ " returned " + (capability == null ? "null" : capability.getClass().getName())
						+ " instead of " + provider.capability().getName());
			capabilities.add(provider.capability(), capability);
		} catch (CapabilityException exception) {
			throw exception;
		} catch (RuntimeException exception) {
			throw new CapabilityException("Could not create provider '" + descriptor.id()
					+ "' for " + ownerDescription, exception);
		}
	}

	private List<CapabilityProvider<? extends C, ? super X>> validateAndOrder(
			Class<C> ownerType,
			Collection<? extends CapabilityProvider<? extends C, ? super X>> candidates
	) {
		Map<String, CapabilityProvider<? extends C, ? super X>> byId = new LinkedHashMap<>();
		Map<Class<? extends Capability>, String> byCapability = new LinkedHashMap<>();
		for (CapabilityProvider<? extends C, ? super X> provider : candidates) {
			CapabilityDescriptor descriptor = provider.descriptor();
			if (descriptor.id().isBlank())
				throw new CapabilityException("Anvil provider ID must not be blank: " + provider.getClass().getName());
			if (descriptor.apiVersion() != CapabilityDescriptor.CURRENT_API_VERSION)
				throw new CapabilityException("Provider '" + descriptor.id() + "' targets API "
						+ descriptor.apiVersion() + " but Anvil supports " + CapabilityDescriptor.CURRENT_API_VERSION);
			validateOwnerType(ownerType, provider.capability(), descriptor.id());
			for (Class<? extends Capability> dependency : dependencies(descriptor))
				validateOwnerType(ownerType, dependency, descriptor.id());

			CapabilityProvider<? extends C, ? super X> duplicate = byId.putIfAbsent(descriptor.id(), provider);
			if (duplicate != null)
				throw new CapabilityException("Duplicate Anvil provider ID '" + descriptor.id() + "': "
						+ duplicate.getClass().getName() + " and " + provider.getClass().getName());
			String capabilityOwner = byCapability.putIfAbsent(provider.capability(), descriptor.id());
			if (capabilityOwner != null)
				throw new CapabilityException("Capability " + provider.capability().getName()
						+ " is provided by both '" + capabilityOwner + "' and '" + descriptor.id() + "'");
		}

		for (CapabilityProvider<? extends C, ? super X> provider : byId.values()) {
			Set<Class<? extends Capability>> missing = new LinkedHashSet<>(provider.descriptor().requiredCapabilities());
			missing.removeAll(byCapability.keySet());
			if (!missing.isEmpty())
				throw new CapabilityException("Provider '" + provider.descriptor().id()
						+ "' requires missing capabilities " + missing.stream().map(Class::getName).toList());
		}

		ProviderOrder order = new ProviderOrder(byId, byCapability);
		for (String id : byId.keySet())
			order.visit(id);

		return List.copyOf(order.ordered);
	}

	/**
	 * Returns the capabilities a provider is created after and may retrieve: its required ones, then its optional
	 * ones.
	 */
	private static Set<Class<? extends Capability>> dependencies(CapabilityDescriptor descriptor) {
		Set<Class<? extends Capability>> dependencies = new LinkedHashSet<>(descriptor.requiredCapabilities());
		dependencies.addAll(descriptor.optionalCapabilities());
		return dependencies;
	}

	private void validateOwnerType(Class<C> ownerType, Class<? extends Capability> type, String providerId) {
		if (!ownerType.isAssignableFrom(type))
			throw new CapabilityException("Provider '" + providerId + "' declares capability " + type.getName()
					+ " outside owner type " + ownerType.getName());
	}

	/**
	 * Orders providers so that each comes after the providers of the capabilities it depends on, failing on a cycle
	 * with the path that closes it.
	 */
	@RequiredArgsConstructor
	private final class ProviderOrder {
		private final @NotNull Map<String, CapabilityProvider<? extends C, ? super X>> providers;
		private final @NotNull Map<Class<? extends Capability>, String> capabilityOwners;
		private final List<CapabilityProvider<? extends C, ? super X>> ordered = new ArrayList<>();
		private final Set<String> complete = new LinkedHashSet<>();
		private final Set<String> active = new LinkedHashSet<>();
		private final Deque<String> path = new ArrayDeque<>();

		private void visit(String id) {
			if (complete.contains(id)) return;
			if (!active.add(id)) {
				path.addLast(id);
				throw new CapabilityException("Cyclic Anvil capability-provider dependency: " + String.join(" -> ", path));
			}

			path.addLast(id);
			CapabilityProvider<? extends C, ? super X> provider = providers.get(id);
			for (Class<? extends Capability> dependency : dependencies(provider.descriptor())) {
				String owner = capabilityOwners.get(dependency);
				if (owner != null) visit(owner);
			}

			path.removeLast();
			active.remove(id);
			complete.add(id);
			ordered.add(provider);
		}
	}
}

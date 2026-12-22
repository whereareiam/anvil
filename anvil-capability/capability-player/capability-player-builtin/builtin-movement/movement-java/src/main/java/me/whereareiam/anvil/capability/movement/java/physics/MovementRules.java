package me.whereareiam.anvil.capability.movement.java.physics;

import lombok.Getter;
import me.whereareiam.anvil.api.version.model.MinecraftVersion;
import me.whereareiam.anvil.edition.java.physics.EntityRules;
import org.jetbrains.annotations.NotNull;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.Set;

/**
 * How the vanilla client of one Minecraft version moves its player: the {@link ClientBehaviour behaviours} its version
 * has, which the player's simulation asks for wherever versions differ, and the {@link EntityRules} its entities move
 * by.
 */
public final class MovementRules {
	@Getter
	private final @NotNull MinecraftVersion version;
	private final @NotNull Set<ClientBehaviour> behaviours;
	/**
	 * How the client's entities move, its player's body among them: the entity rules of the client's version.
	 */
	@Getter
	private final @NotNull EntityRules entity;

	/**
	 * Collects the behaviours of a client version.
	 *
	 * @param version the client's Minecraft version
	 */
	public MovementRules(@NotNull MinecraftVersion version) {
		this.version = version;
		this.behaviours = EnumSet.noneOf(ClientBehaviour.class);
		this.entity = new EntityRules(version);
		Arrays.stream(ClientBehaviour.values()).filter(behaviour -> behaviour.appliesTo(version)).forEach(behaviours::add);
	}

	/**
	 * Tells whether the client behaves so.
	 *
	 * @param behaviour the behaviour
	 * @return whether the client's version has it
	 */
	public boolean has(@NotNull ClientBehaviour behaviour) {
		return behaviours.contains(behaviour);
	}
}

package me.hazch.pvpclient.performance.render;

import java.util.function.Supplier;

import me.hazch.pvpclient.performance.cache.KeyedCache;
import net.minecraft.entity.Entity;
import net.minecraft.entity.living.player.PlayerEntity;
import net.minecraft.scoreboard.team.Team;
import net.minecraft.text.Text;

/**
 * {@code PlayerEntity#getDisplayName} builds four text objects, an NBT compound, a UUID string and the NBT
 * string for a hover event that a name tag never shows, for every player on every frame. A player's display
 * name only depends on their team decoration and name, so it is rebuilt only when that string changes. Armor
 * stands, which servers use as floating text holograms, use the base {@code Entity#getDisplayName} (the name plus
 * a hover event built from NBT), so theirs only depends on {@code getName()}.
 */
public final class NameTags {

	/** Implemented on players and armor stands by a mixin. */
	public interface Holder {
		KeyedCache<String, Text> pvpclient$displayNameCache();
	}

	private NameTags() {
	}

	public static Text displayName(Entity entity, Supplier<Text> vanilla) {
		if (entity instanceof Holder holder) {
			String key = entity instanceof PlayerEntity player
				? Team.getMemberDisplayName(player.getScoreboardTeam(), player.getName())
				: entity.getName();
			return holder.pvpclient$displayNameCache().get(key, vanilla);
		}
		return vanilla.get();
	}
}

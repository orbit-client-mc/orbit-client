package me.hazch.pvpclient.performance.world;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.living.player.PlayerEntity;

/**
 * Vanilla rebuilds the set of "ticking" chunks every tick as the square of view-distance chunks around
 * <em>every</em> player in the world: with 100 players and render distance 19 that is ~150,000 HashSet inserts
 * per tick. On the client the set only feeds ambient cave sounds and light re-checks (at most 10 chunks per
 * tick), which only matter around the local player, so the client world builds it from that player alone.
 */
public final class TickingChunks {

	private TickingChunks() {
	}

	public static List<PlayerEntity> playersForClientWorld() {
		PlayerEntity player = Minecraft.getInstance().player;
		return player == null ? List.of() : List.of(player);
	}
}

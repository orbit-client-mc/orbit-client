package me.hazch.pvpclient.performance.mixin.gui;

import java.util.Collection;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import me.hazch.pvpclient.performance.cache.ClientTicks;
import me.hazch.pvpclient.performance.cache.KeyedCache;
import net.minecraft.client.gui.GameGui;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.scoreboard.ScoreboardObjective;
import net.minecraft.scoreboard.ScoreboardScore;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The sidebar re-collects and sorts the objective's scores on every frame. The sorted collection is reused
 * for the rest of the client tick; the score objects themselves are live, so the numbers never lag.
 */
@Mixin(GameGui.class)
abstract class GameGuiMixin {

	@Unique
	private final KeyedCache<KeyedCache.TickKey, Collection<ScoreboardScore>> pvpclient$sidebar = new KeyedCache<>();

	@WrapOperation(
		method = "renderScoreboardObjective",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/scoreboard/Scoreboard;getScores(Lnet/minecraft/scoreboard/ScoreboardObjective;)Ljava/util/Collection;")
	)
	private Collection<ScoreboardScore> pvpclient$sortOncePerTick(Scoreboard scoreboard, ScoreboardObjective objective,
		Operation<Collection<ScoreboardScore>> original) {
		KeyedCache.TickKey key = new KeyedCache.TickKey(ClientTicks.current(), objective);
		return pvpclient$sidebar.get(key, () -> original.call(scoreboard, objective));
	}
}

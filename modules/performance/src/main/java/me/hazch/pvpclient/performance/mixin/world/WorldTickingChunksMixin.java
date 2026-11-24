package me.hazch.pvpclient.performance.mixin.world;

import java.util.List;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import me.hazch.pvpclient.performance.world.TickingChunks;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.living.player.PlayerEntity;
import net.minecraft.world.World;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Slice;

/** Client world: ticking chunks only around the local player (see {@link TickingChunks}). */
@Mixin(World.class)
abstract class WorldTickingChunksMixin {

	@ModifyExpressionValue(
		method = "purgeTickingChunks",
		at = @At(value = "FIELD", target = "Lnet/minecraft/world/World;players:Ljava/util/List;", opcode = Opcodes.GETFIELD),
		slice = @Slice(to = @At(value = "INVOKE", target = "Lnet/minecraft/util/profiler/Profiler;pop()V", ordinal = 0))
	)
	private List<PlayerEntity> pvpclient$onlyLocalPlayer(List<PlayerEntity> players) {
		return (Object) this instanceof ClientWorld ? TickingChunks.playersForClientWorld() : players;
	}
}

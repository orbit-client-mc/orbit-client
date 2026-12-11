package me.hazch.pvpclient.performance.mixin.world;

import net.minecraft.client.world.chunk.ClientChunkCache;
import net.minecraft.util.Long2ObjectHashMap;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.chunk.WorldChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Every block, light and entity lookup on the client goes through {@code getChunk}, which hashes into the
 * vanilla long map each time; consecutive lookups are nearly always in the same chunk. The last chunk found is
 * kept in one volatile field and recognised by its own coordinates, so a hit allocates nothing and a reader on
 * another thread can never pair a key with the wrong chunk. Loading or unloading any chunk clears it.
 */
@Mixin(ClientChunkCache.class)
abstract class ClientChunkCacheMixin {

	@Shadow
	private Long2ObjectHashMap<WorldChunk> chunksByPos;

	@Shadow
	private WorldChunk empty;

	@Unique
	private volatile WorldChunk pvpclient$lastChunk;

	/**
	 * @author hazch
	 * @reason one-entry cache in front of the chunk map (vanilla behaviour otherwise unchanged)
	 */
	@Overwrite
	public WorldChunk getChunk(int chunkX, int chunkZ) {
		WorldChunk last = pvpclient$lastChunk;
		if (last != null && last.chunkX == chunkX && last.chunkZ == chunkZ) {
			return last;
		}
		WorldChunk chunk = chunksByPos.get(ChunkPos.toLong(chunkX, chunkZ));
		if (chunk == null) {
			return empty;
		}
		pvpclient$lastChunk = chunk;
		return chunk;
	}

	@Inject(method = "loadChunk", at = @At("RETURN"))
	private void pvpclient$forgetOnLoad(int chunkX, int chunkZ, CallbackInfoReturnable<WorldChunk> cir) {
		pvpclient$lastChunk = null;
	}

	@Inject(method = "unloadChunk", at = @At("RETURN"))
	private void pvpclient$forgetOnUnload(int chunkX, int chunkZ, CallbackInfo ci) {
		pvpclient$lastChunk = null;
	}
}

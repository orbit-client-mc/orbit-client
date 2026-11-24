package me.hazch.pvpclient.security.mixin.network;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import me.hazch.pvpclient.security.SecurityLog;
import me.hazch.pvpclient.security.guard.ExplosionGuard;
import me.hazch.pvpclient.security.guard.ParticleLimits;
import me.hazch.pvpclient.security.guard.ResourcePackPolicy;
import me.hazch.pvpclient.security.guard.StatusEffectGuard;
import net.minecraft.client.Minecraft;
import net.minecraft.client.network.handler.ClientPlayNetworkHandler;
import net.minecraft.entity.living.effect.StatusEffect;
import net.minecraft.network.Connection;
import net.minecraft.network.packet.c2s.play.ResourcePackC2SPacket;
import net.minecraft.network.packet.s2c.play.EntityStatusEffectS2CPacket;
import net.minecraft.network.packet.s2c.play.ExplosionS2CPacket;
import net.minecraft.network.packet.s2c.play.ResourcePackS2CPacket;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Server-to-client packet guards. Each handler only asks a guard and either lets vanilla continue or drops
 * the packet. HEAD injects may run on the Netty thread before vanilla re-schedules onto the main thread,
 * so they read packet fields only.
 */
@Mixin(ClientPlayNetworkHandler.class)
abstract class ClientPlayNetworkHandlerMixin {

	@Shadow
	@Final
	private Connection connection;

	@Shadow
	private Minecraft minecraft;

	@Inject(method = "handleResourcePack", at = @At("HEAD"), cancellable = true)
	private void pvpclient$checkResourcePackUrl(ResourcePackS2CPacket packet, CallbackInfo ci) {
		boolean singleplayer = minecraft.isIntegratedServerRunning();
		if (ResourcePackPolicy.evaluate(packet.getUrl(), singleplayer) == ResourcePackPolicy.Verdict.REJECT) {
			SecurityLog.rejected("resource-pack", "unsupported or unsafe resource pack URL");
			connection.send(new ResourcePackC2SPacket(packet.getHash(), ResourcePackC2SPacket.Response.FAILED_DOWNLOAD));
			ci.cancel();
		}
	}

	@ModifyExpressionValue(
		method = "handleParticle",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/network/packet/s2c/play/ParticleS2CPacket;getCount()I")
	)
	private int pvpclient$clampParticleCount(int count) {
		return ParticleLimits.clampCount(count);
	}

	@Inject(method = "handleExplosion", at = @At("HEAD"), cancellable = true)
	private void pvpclient$checkExplosion(ExplosionS2CPacket packet, CallbackInfo ci) {
		boolean sane = ExplosionGuard.isSane(
			packet.getX(), packet.getY(), packet.getZ(), packet.getPower(),
			packet.getPlayerVelocityX(), packet.getPlayerVelocityY(), packet.getPlayerVelocityZ(),
			packet.getDamagedBlocks().size()
		);
		if (!sane) {
			SecurityLog.rejected("explosion", "non-finite or oversized explosion packet");
			ci.cancel();
		}
	}

	@ModifyExpressionValue(
		method = "handleExplosion",
		at = {
			@At(value = "INVOKE", target = "Lnet/minecraft/network/packet/s2c/play/ExplosionS2CPacket;getPlayerVelocityX()F"),
			@At(value = "INVOKE", target = "Lnet/minecraft/network/packet/s2c/play/ExplosionS2CPacket;getPlayerVelocityY()F"),
			@At(value = "INVOKE", target = "Lnet/minecraft/network/packet/s2c/play/ExplosionS2CPacket;getPlayerVelocityZ()F")
		}
	)
	private float pvpclient$clampExplosionKnockback(float velocity) {
		return ExplosionGuard.clampVelocity(velocity);
	}

	@Inject(method = "handleEntityStatusEffect", at = @At("HEAD"), cancellable = true)
	private void pvpclient$checkStatusEffect(EntityStatusEffectS2CPacket packet, CallbackInfo ci) {
		if (!StatusEffectGuard.isRegistered(packet.getEffect(), StatusEffect.BY_ID)) {
			SecurityLog.rejected("status-effect", "unknown status effect id {}", packet.getEffect());
			ci.cancel();
		}
	}
}

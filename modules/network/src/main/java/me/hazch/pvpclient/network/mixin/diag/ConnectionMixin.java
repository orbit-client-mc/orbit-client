package me.hazch.pvpclient.network.mixin.diag;

import io.netty.channel.ChannelHandlerContext;
import me.hazch.pvpclient.network.diag.NetStats;
import net.minecraft.client.network.handler.ClientPlayNetworkHandler;
import net.minecraft.network.Connection;
import net.minecraft.network.handler.PacketHandler;
import net.minecraft.network.packet.Packet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Timestamps every play packet the client receives, on the network thread (see {@link NetStats}). */
@Mixin(Connection.class)
abstract class ConnectionMixin {

	@Shadow
	private PacketHandler listener;

	@Inject(method = "channelRead0(Lio/netty/channel/ChannelHandlerContext;Lnet/minecraft/network/packet/Packet;)V", at = @At("HEAD"))
	private void pvpclient$timestamp(ChannelHandlerContext ctx, Packet<?> packet, CallbackInfo ci) {
		if (listener instanceof ClientPlayNetworkHandler) {
			NetStats.INSTANCE.onPacket(this, packet, System.nanoTime());
		}
	}
}

package me.hazch.pvpclient.mixin;

import io.netty.channel.ChannelHandlerContext;
import me.hazch.pvpclient.network.diag.NetMeasuring;
import me.hazch.pvpclient.network.diag.NetPackets;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketListener;
import net.minecraft.network.protocol.Packet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Timestamps every play packet the client receives, on the network thread (see {@link NetPackets}), while the
 * diagnostics are shown.
 */
@Mixin(Connection.class)
abstract class NetDiagConnectionMixin {

	@Shadow
	private volatile PacketListener packetListener;

	@Inject(method = "channelRead0(Lio/netty/channel/ChannelHandlerContext;Lnet/minecraft/network/protocol/Packet;)V",
		at = @At("HEAD"))
	private void pvpclient$timestamp(ChannelHandlerContext context, Packet<?> packet, CallbackInfo info) {
		if (NetMeasuring.isActive() && packetListener instanceof ClientPacketListener) {
			NetPackets.onPacket(this, packet, System.nanoTime());
		}
	}
}

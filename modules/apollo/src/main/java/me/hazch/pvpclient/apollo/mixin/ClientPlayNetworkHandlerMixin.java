package me.hazch.pvpclient.apollo.mixin;

import me.hazch.pvpclient.apollo.ApolloSession;
import net.minecraft.client.network.handler.ClientPlayNetworkHandler;
import net.minecraft.network.packet.s2c.play.CustomPayloadS2CPacket;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPlayNetworkHandler.class)
abstract class ClientPlayNetworkHandlerMixin {

	@Inject(method = "handleLogin", at = @At("TAIL"))
	private void pvpclient$joinApollo(CallbackInfo ci) {
		ApolloSession.join((ClientPlayNetworkHandler) (Object) this);
	}

	/** After the switch to the game thread: the network thread's call leaves through it. */
	@Inject(method = "handleCustomPayload", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/network/PacketUtils;ensureOnSameThread(Lnet/minecraft/network/packet/Packet;"
			+ "Lnet/minecraft/network/handler/PacketHandler;Lnet/minecraft/util/BlockableEventLoop;)V",
		shift = At.Shift.AFTER))
	private void pvpclient$readApollo(CustomPayloadS2CPacket packet, CallbackInfo ci) {
		ApolloSession.receive((ClientPlayNetworkHandler) (Object) this, packet);
	}

	@Inject(method = "onDisconnect", at = @At("HEAD"))
	private void pvpclient$leaveApollo(Text reason, CallbackInfo ci) {
		ApolloSession.left((ClientPlayNetworkHandler) (Object) this);
	}
}

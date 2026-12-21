package me.hazch.pvpclient.mixin;

import me.hazch.pvpclient.waypoints.ServerTransfers;
import net.minecraft.client.multiplayer.ClientHandshakePacketListenerImpl;
import net.minecraft.network.Connection;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Notes the connections opened by a server transfer. The game hands them the server list entry of the server that
 * transferred the player, so that entry must not decide their waypoints or Apollo (see {@link ServerTransfers}).
 */
@Mixin(ClientHandshakePacketListenerImpl.class)
abstract class ServerTransferMixin {

	@Shadow
	@Final
	private Connection connection;

	@Shadow
	@Final
	private boolean wasTransferredTo;

	@Inject(method = "<init>", at = @At("RETURN"))
	private void pvpclient$noteTransfer(CallbackInfo info) {
		if (wasTransferredTo) {
			ServerTransfers.arrived(connection);
		}
	}
}

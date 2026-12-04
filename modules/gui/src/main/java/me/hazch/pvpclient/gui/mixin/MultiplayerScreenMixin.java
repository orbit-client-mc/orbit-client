package me.hazch.pvpclient.gui.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.menu.TitleScreen;
import net.minecraft.client.gui.screen.menu.multiplayer.MultiplayerScreen;
import net.minecraft.client.options.ServerListEntry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Joining a server from the list opened over a game leaves that game first, as "Disconnect" does. Vanilla only
 * expects to join from the main menu: it unloads the world without closing its connection, so the old server would
 * still count the player as online. Join, Direct Connect and LAN games all end here.
 */
@Mixin(MultiplayerScreen.class)
abstract class MultiplayerScreenMixin {

	@Shadow
	private Screen parent;

	@Inject(method = "connect(Lnet/minecraft/client/options/ServerListEntry;)V", at = @At("HEAD"))
	private void pvpclient$leaveFirst(ServerListEntry server, CallbackInfo ci) {
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.world != null) {
			minecraft.world.disconnect();
			minecraft.setWorld(null);
			// The pause menu the list came from needs a world, so "Cancel" now leads to the main menu.
			parent = new TitleScreen();
		}
	}
}

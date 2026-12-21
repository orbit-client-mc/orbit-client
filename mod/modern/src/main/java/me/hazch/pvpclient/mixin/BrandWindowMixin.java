package me.hazch.pvpclient.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.platform.IconSet;
import com.mojang.blaze3d.platform.Window;
import me.hazch.pvpclient.brand.Brand;
import me.hazch.pvpclient.brand.WindowIcon;
import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.PackMetadataResources;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * The window and taskbar say "Orbit client 26.3" (then, as in vanilla, where the player is), and show the Orbit
 * icon.
 */
@Mixin(Minecraft.class)
abstract class BrandWindowMixin {

	@ModifyArg(method = "createTitle", at = @At(value = "INVOKE",
		target = "Ljava/lang/StringBuilder;<init>(Ljava/lang/String;)V"))
	private String pvpclient$titleName(String name) {
		return Brand.NAME;
	}

	/** The game marks a modded title with "*"; the client's own name already says it. */
	@ModifyExpressionValue(method = "createTitle", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/util/ModCheck;shouldReportAsModified()Z"))
	private boolean pvpclient$noModdedMark(boolean modded) {
		return false;
	}

	@WrapOperation(method = "<init>", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/Window;setIcon("
		+ "Lnet/minecraft/server/packs/PackMetadataResources;Lcom/mojang/blaze3d/platform/IconSet;)V"))
	private void pvpclient$windowIcon(Window window, PackMetadataResources resources, IconSet icons,
			Operation<Void> original) {
		if (!WindowIcon.apply(window)) {
			original.call(window, resources, icons);
		}
	}
}

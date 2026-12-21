package me.hazch.pvpclient.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import me.hazch.pvpclient.brand.Brand;
import me.hazch.pvpclient.brand.BrandBadge;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.TitleScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * "· Orbit client" after the version in the title screen's bottom-left corner, and the Orbit badge under the logo,
 * both fading in with the version line.
 */
@Mixin(TitleScreen.class)
abstract class BrandTitleScreenMixin {

	@WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;text(Lnet/minecraft/client/gui/Font;Ljava/lang/String;III)V"))
	private void pvpclient$brandVersionLine(GuiGraphicsExtractor graphics, Font font, String version, int x, int y,
			int color, Operation<Void> original) {
		original.call(graphics, font, version + Brand.VERSION_SUFFIX, x, y, color);
		BrandBadge.drawOnTitleScreen(graphics, color);
	}
}

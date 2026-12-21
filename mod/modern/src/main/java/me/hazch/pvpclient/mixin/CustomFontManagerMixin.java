package me.hazch.pvpclient.mixin;

import java.util.List;
import java.util.concurrent.Executor;

import com.mojang.datafixers.util.Pair;
import me.hazch.pvpclient.font.FontInjection;
import net.minecraft.client.gui.font.FontManager;
import net.minecraft.client.gui.font.providers.GlyphProviderDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Gives the game the custom font: as each font reload starts, {@link FontInjection} decides what to add, and then the
 * chosen font goes after the default font's definitions from the resource packs, where it has the first say.
 */
@Mixin(FontManager.class)
abstract class CustomFontManagerMixin {

	@Inject(method = "prepare", at = @At("HEAD"))
	private void pvpclient$chooseTheCustomFont(ResourceManager manager, Executor executor,
			CallbackInfoReturnable<?> info) {
		FontInjection.prepare((FontManager) (Object) this, manager);
	}

	// The list's first type is a private record of the game's; only its entries' ids are copied.
	@Inject(method = "loadResourceStack", at = @At("RETURN"))
	private static void pvpclient$addTheCustomFont(List<Resource> resources, Identifier fontName,
			CallbackInfoReturnable<List<Pair<Object, GlyphProviderDefinition.Conditional>>> info) {
		FontInjection.addTo(fontName, info.getReturnValue());
	}
}

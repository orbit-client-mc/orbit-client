package me.hazch.pvpclient.performance.mixin.gui;

import java.util.List;
import me.hazch.pvpclient.performance.pack.PackFolderWatch;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screen.menu.resourcepacks.CustomResourcePackEntry;
import net.minecraft.client.gui.screen.menu.resourcepacks.ResourcePackEntry;
import net.minecraft.client.gui.screen.menu.resourcepacks.ResourcePacksScreen;
import net.minecraft.client.resource.pack.ResourcePacks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The resource pack screen picks up packs copied into or deleted from the folder while it is open (see
 * {@link PackFolderWatch}), instead of only when it is opened again. The repository is rescanned as reopening the screen
 * would; new packs are added to the available list and deleted ones leave it. The selected list and the user's unsaved
 * moves are left as they are, as vanilla keeps them on reopening.
 */
@Mixin(ResourcePacksScreen.class)
abstract class ResourcePacksScreenRefreshMixin {

	@Shadow
	private List<ResourcePackEntry> availablePacks;
	@Shadow
	private List<ResourcePackEntry> selectedPacks;

	@Unique
	private PackFolderWatch pvpclient$watch;

	@Inject(method = "init()V", at = @At("RETURN"))
	private void pvpclient$watchFolder(CallbackInfo info) {
		if (pvpclient$watch == null) {
			pvpclient$watch = new PackFolderWatch(Minecraft.getInstance().getResourcePacks().getDirectory(), System.nanoTime());
		}
	}

	@Inject(method = "render(IIF)V", at = @At("HEAD"))
	private void pvpclient$refreshPacks(int mouseX, int mouseY, float tickDelta, CallbackInfo info) {
		PackFolderWatch watch = pvpclient$watch;
		if (watch == null || availablePacks == null || !watch.poll(System.nanoTime())) {
			return;
		}
		ResourcePacks packs = Minecraft.getInstance().getResourcePacks();
		packs.reload();
		List<ResourcePacks.UnopenedPack> found = packs.getAvailablePacks();
		availablePacks.removeIf(entry -> entry instanceof CustomResourcePackEntry custom && !found.contains(custom.getPack()));
		for (ResourcePacks.UnopenedPack pack : found) {
			if (!pvpclient$listed(pack)) {
				availablePacks.add(new CustomResourcePackEntry((ResourcePacksScreen) (Object) this, pack));
			}
		}
	}

	@Unique
	private boolean pvpclient$listed(ResourcePacks.UnopenedPack pack) {
		return pvpclient$contains(availablePacks, pack) || pvpclient$contains(selectedPacks, pack);
	}

	@Unique
	private static boolean pvpclient$contains(List<ResourcePackEntry> entries, ResourcePacks.UnopenedPack pack) {
		for (ResourcePackEntry entry : entries) {
			if (entry instanceof CustomResourcePackEntry custom && custom.getPack().equals(pack)) {
				return true;
			}
		}
		return false;
	}
}

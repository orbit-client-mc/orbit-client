package me.hazch.pvpclient.probe;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;

/**
 * Holograms are mostly invisible armor stands that carry nothing: the game still prepares their whole body every
 * frame (rotations, animation, the item of every slot) and walks their layers, to draw only the name. For those,
 * the short path prepares and submits what every entity has (position, light, name, leash, fire, hitbox) and stops.
 *
 * <p>An experiment under the meter, not a feature yet: it runs only while {@code /orbit medir soportes} does.
 */
public final class BareStands {

	private BareStands() {
	}

	/**
	 * @param renderer the stand's renderer: not eligible when another mod draws something of its own on armor stands
	 */
	public static boolean takesShortPath(ArmorStand stand, BaseEntityRendering renderer) {
		CostProbe probe = CostProbes.BARE_STANDS;
		if (!probe.isHeld()) {
			return false;
		}
		probe.consider();
		return renderer.pvpclient$hasOnlyGameLayers() && hasNothingToDraw(stand, Minecraft.getInstance())
				&& probe.shouldSkip();
	}

	/**
	 * The game draws the body of an invisible stand when the viewer may see invisible entities (a spectator, or a
	 * team mate where the team allows it), and its silhouette when it glows; its layers draw what it wears or holds.
	 */
	private static boolean hasNothingToDraw(ArmorStand stand, Minecraft minecraft) {
		LocalPlayer viewer = minecraft.player;
		if (viewer == null || !stand.isInvisibleTo(viewer) || minecraft.shouldEntityAppearGlowing(stand)) {
			return false;
		}
		for (EquipmentSlot slot : EquipmentSlot.VALUES) {
			if (!stand.getItemBySlot(slot).isEmpty()) {
				return false;
			}
		}
		return true;
	}
}

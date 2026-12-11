package me.hazch.pvpclient.performance.culling;

/**
 * When an armor stand draws nothing but its name tag. Servers use invisible, unequipped armor stands as floating text, and a lobby
 * can have hundreds in view. Vanilla runs the whole living-entity renderer for each (matrices, animation of a model that is not
 * drawn, every equipment layer) to end with just the label, so such a stand can go straight to its label. The conditions are the
 * ones under which the vanilla renderer draws no model, no layer, no shadow, no fire and no hit box.
 */
public final class LabelOnly {

	private LabelOnly() {
	}

	/**
	 * @param ticks the entity's age in ticks; 0 means its previous position is not set yet, so it is drawn the usual way
	 * @param invisible the entity is invisible
	 * @param invisibleToViewer the viewer is not a spectator and so does not see invisible entities as a faint model
	 * @param burning fire is drawn on invisible entities too
	 * @param equipped something is worn or held, which the equipment layers draw even on an invisible entity
	 */
	public static boolean drawsNothingButLabel(int ticks, boolean invisible, boolean invisibleToViewer, boolean burning,
			boolean equipped) {
		return ticks != 0 && invisible && invisibleToViewer && !burning && !equipped;
	}

	/**
	 * Whether a label-only entity (a hologram, or something hidden behind blocks) still draws its label in this pass. The main view
	 * shows it, as vanilla does. A shader pack's shadow map does not: a label casts no useful shadow there, and the batch of name tags
	 * is only open in the main view, so each label would be drawn on its own, a few microseconds apiece, into the map.
	 *
	 * @param shadowPass the draw is the pack's shadow pass, the only caller that asks to hide the hit box
	 */
	public static boolean drawsLabel(boolean shadowPass) {
		return !shadowPass;
	}
}

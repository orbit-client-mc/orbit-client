package me.hazch.pvpclient.visual.animation;

import net.minecraft.item.UseAction;

/** Vanilla use actions as {@link OldAnimations.Use} (outside the mixin: enum switches need a helper class). */
public final class UseActions {

	private UseActions() {
	}

	public static OldAnimations.Use of(UseAction action) {
		return switch (action) {
			case BLOCK -> OldAnimations.Use.BLOCK;
			case EAT, DRINK -> OldAnimations.Use.EAT;
			case BOW -> OldAnimations.Use.BOW;
			case NONE -> OldAnimations.Use.NONE;
		};
	}
}

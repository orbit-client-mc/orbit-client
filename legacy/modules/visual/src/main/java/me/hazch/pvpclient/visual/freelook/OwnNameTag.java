package me.hazch.pvpclient.visual.freelook;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.living.player.LocalClientPlayerEntity;
import net.minecraft.entity.living.LivingEntity;
import net.minecraft.scoreboard.team.AbstractTeam;

/**
 * Your own name tag while freelook is on, which the game never draws. It is the one the server describes: your
 * team's prefix, suffix and colour (and the score below the name) come from the same drawing as everyone else's,
 * and the team's visibility rule applies to you as to any teammate. Render thread only.
 */
public final class OwnNameTag {

	/** True while the player's figure in the inventory is being drawn, which has no name tag. */
	private static boolean drawingPreview;

	private OwnNameTag() {
	}

	/** Whether to draw a tag the game would leave out: the local player's own, seen from the freelook camera. */
	public static boolean isShown(LivingEntity entity) {
		Minecraft minecraft = Minecraft.getInstance();
		LocalClientPlayerEntity player = minecraft.player;
		if (!Freelook.active() || drawingPreview || player == null || entity != player || minecraft.getCamera() != player) {
			return false;
		}
		AbstractTeam team = player.getScoreboardTeam();
		return isSeenByTeammates(team == null ? null : team.getNameTagVisibility())
			&& Minecraft.isDisplayGui() && !player.isInvisibleTo(player) && player.rider == null;
	}

	/** Whether a team's rule lets its own members see each other's name tags. Null: no team, so no rule. */
	static boolean isSeenByTeammates(AbstractTeam.Visibility rule) {
		return rule != AbstractTeam.Visibility.NEVER && rule != AbstractTeam.Visibility.HIDE_FOR_OWN_TEAM;
	}

	public static void beginPreview() {
		drawingPreview = true;
	}

	public static void endPreview() {
		drawingPreview = false;
	}
}

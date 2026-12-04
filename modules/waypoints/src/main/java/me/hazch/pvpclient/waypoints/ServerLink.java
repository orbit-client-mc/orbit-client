package me.hazch.pvpclient.waypoints;

import java.util.Optional;

import net.minecraft.client.Minecraft;

/** A button of the waypoint screen offered by whatever can bring a server's waypoints. */
public interface ServerLink {

	/** Its text for the world being played; empty to show no button there. */
	Optional<String> label(Minecraft minecraft);

	/** The player pressed it. @return a line to show them */
	String press(Minecraft minecraft);
}

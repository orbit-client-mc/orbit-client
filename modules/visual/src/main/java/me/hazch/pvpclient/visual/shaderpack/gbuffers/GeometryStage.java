package me.hazch.pvpclient.visual.shaderpack.gbuffers;

import java.util.ArrayList;
import java.util.List;

/**
 * The geometry programs of the OptiFine format, each with the one that stands in when a pack does not ship it: a pack that
 * leaves out {@code gbuffers_entities} has its entities drawn by {@code gbuffers_textured_lit}, then {@code gbuffers_textured},
 * then {@code gbuffers_basic}. A stage is the program a piece of the world is drawn with, not what is being drawn: particles
 * and the sun both end up on {@link #TEXTURED} when the pack has nothing more specific.
 */
public enum GeometryStage {

	BASIC("basic", null),
	/** Lines: the selection box, the leash. */
	LINES("line", BASIC),
	/** Particles, and whatever else is a flat textured shape. */
	TEXTURED("textured", BASIC),
	/** Lit particles and the world border. */
	TEXTURED_LIT("textured_lit", TEXTURED),
	/** The sky colour, the horizon and the stars. */
	SKY_BASIC("skybasic", BASIC),
	/** The sun and the moon. */
	SKY_TEXTURED("skytextured", TEXTURED),
	CLOUDS("clouds", TEXTURED),
	TERRAIN("terrain", TEXTURED_LIT),
	WATER("water", TERRAIN),
	/** The cracks drawn on a block being mined. */
	DAMAGED_BLOCK("damagedblock", TERRAIN),
	/** Block entities: chests, signs, banners... */
	BLOCK("block", TERRAIN),
	BEACON_BEAM("beaconbeam", TEXTURED),
	ENTITIES("entities", TEXTURED_LIT),
	ENTITIES_GLOWING("entities_glowing", ENTITIES),
	ARMOR_GLINT("armor_glint", TEXTURED),
	/** The glowing eyes of spiders, endermen and the dragon. */
	SPIDER_EYES("spidereyes", TEXTURED),
	HAND("hand", TEXTURED_LIT),
	HAND_WATER("hand_water", HAND),
	WEATHER("weather", TEXTURED_LIT);

	/** Every geometry program of a pack starts with this. */
	public static final String PREFIX = "gbuffers_";

	private final String programName;
	private final GeometryStage fallback;

	GeometryStage(String suffix, GeometryStage fallback) {
		this.programName = PREFIX + suffix;
		this.fallback = fallback;
	}

	/** The name of this stage's own program, such as {@code gbuffers_entities}. */
	public String programName() {
		return programName;
	}

	/** This stage's program, then the one that stands in for it, and so on down to {@code gbuffers_basic}. */
	public List<String> programChain() {
		List<String> chain = new ArrayList<>();
		for (GeometryStage stage = this; stage != null; stage = stage.fallback) {
			chain.add(stage.programName);
		}
		return List.copyOf(chain);
	}
}

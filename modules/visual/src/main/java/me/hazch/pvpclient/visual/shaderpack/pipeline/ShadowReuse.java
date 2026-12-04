package me.hazch.pvpclient.visual.shaderpack.pipeline;

/**
 * Whether the shadow map drawn a frame or two ago can stand in for this frame's. Drawing it is the most expensive thing a pack
 * does (the world again, from the light, and the entities with it), and the sun and the terrain hardly change between two frames,
 * so it can be drawn every few frames, the ones between keeping the last map. The pack is then told the matrices that map was
 * drawn with ({@link #mapSeenFrom}), so that what it looks up is still right for a player who has moved a little since.
 *
 * <p>The map is drawn anew when it would show: another world, a player who has gone far from where it was drawn, a light that
 * has turned more than a tick or so (the time was set, the sun became the moon), or when the interval is up.
 */
public final class ShadowReuse {

	/** How far from where the map was drawn the player may be, in blocks, before it is drawn again. */
	static final double MAX_DRIFT = 8.0;
	/** How far the light may turn, as {@link ShadowView#shadowAngle()} (a whole day is 1), before the map is drawn again. */
	static final float MAX_ANGLE_STEP = 0.002F;

	private ShadowView drawn;
	private Object world;
	private int framesSinceDrawn;

	/**
	 * Whether this frame can go without drawing the map. When it can, the frame is counted; when it cannot, the caller draws the map
	 * and says so with {@link #drew}.
	 *
	 * @param world    something that is the same object for as long as the world is the same
	 * @param fresh    the view this frame would draw the map with
	 * @param interval a map is drawn every this many frames; 1 or less draws it every frame
	 */
	public boolean canReuse(Object world, ShadowView fresh, int interval) {
		if (drawn == null || world != this.world || interval <= 1 || framesSinceDrawn + 1 >= interval || movedTooFar(fresh)
				|| lightTurnedTooFar(fresh)) {
			return false;
		}
		framesSinceDrawn++;
		return true;
	}

	/** The map of this frame is drawn, with this view. */
	public void drew(Object world, ShadowView view) {
		this.drawn = view;
		this.world = world;
		this.framesSinceDrawn = 0;
	}

	/** The view of the map that is held, from the eyes now at the given place; null when no map has been drawn. */
	public ShadowView mapSeenFrom(double x, double y, double z) {
		return drawn == null ? null : drawn.seenFrom(x, y, z);
	}

	private boolean movedTooFar(ShadowView fresh) {
		double dx = fresh.eyeX() - drawn.eyeX();
		double dy = fresh.eyeY() - drawn.eyeY();
		double dz = fresh.eyeZ() - drawn.eyeZ();
		return dx * dx + dy * dy + dz * dz > MAX_DRIFT * MAX_DRIFT;
	}

	private boolean lightTurnedTooFar(ShadowView fresh) {
		return Math.abs(fresh.shadowAngle() - drawn.shadowAngle()) > MAX_ANGLE_STEP;
	}
}

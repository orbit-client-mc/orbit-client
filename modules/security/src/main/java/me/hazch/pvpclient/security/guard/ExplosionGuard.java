package me.hazch.pvpclient.security.guard;

/** Validates explosion packets: NaN/Infinity values or huge block lists freeze or corrupt the client. */
public final class ExplosionGuard {

	/** Beyond the world border (30M blocks) nothing legitimate can explode. */
	public static final double MAX_COORDINATE = 3.0E7;
	/** Explosion knockback added to the player, in blocks per tick. */
	public static final float MAX_VELOCITY = 10.0f;
	/** A power-4 TNT touches a few hundred blocks; this leaves room for custom large explosions. */
	public static final int MAX_AFFECTED_BLOCKS = 16_384;

	private ExplosionGuard() {
	}

	public static boolean isSane(double x, double y, double z, float power, float velocityX, float velocityY, float velocityZ, int affectedBlocks) {
		return isCoordinate(x) && isCoordinate(y) && isCoordinate(z)
			&& Float.isFinite(power)
			&& Float.isFinite(velocityX) && Float.isFinite(velocityY) && Float.isFinite(velocityZ)
			&& affectedBlocks >= 0 && affectedBlocks <= MAX_AFFECTED_BLOCKS;
	}

	public static float clampVelocity(float velocity) {
		return Math.max(-MAX_VELOCITY, Math.min(MAX_VELOCITY, velocity));
	}

	private static boolean isCoordinate(double value) {
		return Double.isFinite(value) && Math.abs(value) <= MAX_COORDINATE;
	}
}

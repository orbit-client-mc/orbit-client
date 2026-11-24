package me.hazch.pvpclient.security.guard;

/** An unknown status effect id makes vanilla crash on every tick (null effect in the entity's map). */
public final class StatusEffectGuard {

	private StatusEffectGuard() {
	}

	public static boolean isRegistered(int id, Object[] registry) {
		return id >= 0 && id < registry.length && registry[id] != null;
	}
}

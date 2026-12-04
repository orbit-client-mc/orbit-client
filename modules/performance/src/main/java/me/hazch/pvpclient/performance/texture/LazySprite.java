package me.hazch.pvpclient.performance.texture;

/** An animated atlas sprite whose frame uploads may wait until it is drawn; implemented on the sprite by a mixin. */
public interface LazySprite {

	/** Whether its uploads may wait: an item texture with vanilla's own animation code. */
	boolean pvpclient$isLazy();

	void pvpclient$setLazy(boolean lazy);

	/** The atlas tick in which an item drawn with it was last seen. */
	int pvpclient$lastDrawnTick();

	void pvpclient$setLastDrawnTick(int tick);

	/** Whether a frame vanilla would have uploaded is still waiting. */
	boolean pvpclient$hasPending();

	/** Uploads the waiting frame into the bound texture, as vanilla's tick would have. */
	void pvpclient$uploadPending();
}

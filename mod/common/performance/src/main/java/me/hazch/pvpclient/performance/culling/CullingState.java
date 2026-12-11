package me.hazch.pvpclient.performance.culling;

/** Last occlusion result of an entity, stored on the entity itself (mixed into {@code Entity}). Render thread only. */
public interface CullingState {

	boolean pvpclient$hasCullResult();

	boolean pvpclient$isCulled();

	long pvpclient$cullCheckedAt();

	void pvpclient$setCullResult(boolean culled, long checkedAt);

	/** The inputs of the last test, created on first use. */
	CullQuery pvpclient$cullQuery();
}

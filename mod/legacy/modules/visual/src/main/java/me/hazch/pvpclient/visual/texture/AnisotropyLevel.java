package me.hazch.pvpclient.visual.texture;

/** Anisotropic filtering levels offered on the card. */
public enum AnisotropyLevel {
	X2(2),
	X4(4),
	X8(8),
	X16(16);

	private final int samples;

	AnisotropyLevel(int samples) {
		this.samples = samples;
	}

	public int samples() {
		return samples;
	}

	public String label() {
		return samples + "x";
	}

	/** The level to set on a texture: the wanted one, limited to what the GPU supports (at least 1, i.e. off). */
	public static float clamp(float wanted, float gpuMax) {
		return Math.max(1.0F, Math.min(wanted, gpuMax));
	}
}

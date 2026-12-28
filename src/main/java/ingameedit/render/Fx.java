package ingameedit.render;

/** Values for the shaders, see fx.glsl. The defaults change nothing. */
public final class Fx {
	public float frameBlend;
	public float zoom = 1;
	public float rotation;
	public boolean mirror;
	public float shiftX;
	public float shiftY;
	public float outAspect = 1;
	public float inAspect = 1;
	public float blurX;
	public float blurY;
	public float radialBlur;
	public float chroma;
	public float saturation = 1;
	public float contrast = 1;
	public float brightness = 1;
	public float invert;
	public int tint = 0xFFFFFF;
	public float tintAmount;
	public float fisheye;
	public float vignette;
	public float flash;
	public float fade;
	public float nearGlow;
	public float wideGlow;
	public float glowThreshold;
	public float time;
	public float grain;
	/** Rows of big pixels, 0 = off. */
	public float pixels;
	/** Height of the black bars at the top and bottom. */
	public float bars;
	public float scanlines;
	/** Teal shadows and orange highlights. */
	public float split;
	float stepX;
	float stepY;
}
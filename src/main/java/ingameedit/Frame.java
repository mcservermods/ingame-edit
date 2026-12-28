package ingameedit;

import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.textures.TextureFormat;

/** One recorded picture. It stays on the graphics card, so recording never has to read pixels back. */
public final class Frame implements AutoCloseable {
	public final int width;
	public final int height;
	public final GpuTextureView view;
	private final GpuTexture texture;

	/** Seconds on the recorder's clock. */
	double time;
	/** How many clips use this frame, plus one while it is in the rolling buffer. */
	int uses;

	Frame(GpuDevice device, int width, int height) {
		this.width = width;
		this.height = height;
		texture = device.createTexture("In-game edit frame",
			GpuTexture.USAGE_RENDER_ATTACHMENT | GpuTexture.USAGE_TEXTURE_BINDING, TextureFormat.RGBA8, width, height, 1, 1);
		view = device.createTextureView(texture);
	}

	public float aspect() {
		return width / (float) height;
	}

	double megabytes() {
		return width * (double) height * 4 / 1e6;
	}

	@Override
	public void close() {
		view.close();
		texture.close();
	}
}
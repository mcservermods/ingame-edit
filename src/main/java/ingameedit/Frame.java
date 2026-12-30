package ingameedit;

import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.mojang.renderpearl.api.GpuFormat;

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
			GpuTexture.USAGE_RENDER_ATTACHMENT | GpuTexture.USAGE_TEXTURE_BINDING, GpuFormat.RGBA8_UNORM, width, height, 1, 1);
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
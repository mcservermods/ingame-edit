package ingameedit;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTextureView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.Identifier;

/** Lets the game's menus draw pictures that belong to someone else, such as recorded frames. */
final class ViewTexture implements AutoCloseable {
	private final Identifier id;
	private final Holder holder = new Holder();

	private static final class Holder extends AbstractTexture {
		private Holder() {
			sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
		}

		@Override
		public void close() {
			textureView = null; // Not ours to close.
		}

		private void show(GpuTextureView view) {
			textureView = view;
		}
	}

	ViewTexture(String name) {
		id = InGameEdit.id("view/" + name);
		Minecraft.getInstance().getTextureManager().register(id, holder);
	}

	/** Can be used for any number of pictures in a row. */
	void draw(GuiGraphics graphics, GpuTextureView view, int left, int top, int right, int bottom) {
		holder.show(view);
		// Pictures from the graphics card start with the bottom row.
		graphics.blit(id, left, top, right, bottom, 0, 1, 1, 0);
	}

	/** Shows a slice from the middle if the picture is wider than the space for it. */
	void drawSlice(GuiGraphics graphics, Frame frame, int left, int top, int right, int bottom) {
		float share = Math.min(1, (right - left) / (float) (bottom - top) / frame.aspect());
		holder.show(frame.view);
		graphics.blit(id, left, top, right, bottom, 0.5f - share / 2, 0.5f + share / 2, 1, 0);
	}

	@Override
	public void close() {
		Minecraft.getInstance().getTextureManager().release(id);
	}
}

package ingameedit;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Draws pictures from the graphics card, such as recorded frames, in the game's menus. They start with the bottom row. */
final class Pictures {
	private Pictures() {
	}

	static void draw(GuiGraphicsExtractor graphics, GpuTextureView view, int left, int top, int right, int bottom) {
		draw(graphics, view, left, top, right, bottom, 1);
	}

	/** Shows a slice from the middle if the picture is wider than the space for it. */
	static void drawSlice(GuiGraphicsExtractor graphics, Frame frame, int left, int top, int right, int bottom) {
		float share = Math.min(1, (right - left) / (float) (bottom - top) / frame.aspect());
		draw(graphics, frame.view, left, top, right, bottom, share);
	}

	private static void draw(GuiGraphicsExtractor graphics, GpuTextureView view, int left, int top, int right, int bottom,
							 float share) {
		graphics.blit(view, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR), left, top, right, bottom,
			0.5f - share / 2, 0.5f + share / 2, 1, 0);
	}
}

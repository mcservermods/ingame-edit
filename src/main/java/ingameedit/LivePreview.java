package ingameedit;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.renderpearl.api.GpuFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.List;

/** Shows a clip in a menu with the real effects of a style. */
final class LivePreview implements AutoCloseable {
	private static final int MAX_HEIGHT = 540;

	private final Edit edit;
	private final int index;
	private final long started = System.nanoTime();
	private TextureTarget target;
	private boolean drawn;

	LivePreview(List<Clip> clips, int index, Style style) {
		edit = Edit.preview(Minecraft.getInstance(), clips, InGameEdit.config(), style, index * 31L + style.ordinal());
		this.index = index;
	}

	/** @param update false shows the last picture again, which costs nearly nothing */
	void draw(GuiGraphicsExtractor graphics, int left, int top, int right, int bottom, boolean update) {
		if (update || !drawn) {
			double scale = Minecraft.getInstance().getWindow().getGuiScale();
			scale *= Math.min(1, MAX_HEIGHT / ((bottom - top) * scale));
			int wide = Math.max(2, (int) ((right - left) * scale));
			int high = Math.max(2, (int) ((bottom - top) * scale));
			if (target == null || target.width != wide || target.height != high) {
				if (target != null) {
					target.destroyBuffers();
				}
				target = new TextureTarget("In-game edit preview", wide, high, GpuFormat.RGBA8_UNORM, null);
			}
			edit.preview(target, index, (System.nanoTime() - started) / 1e9);
			drawn = true;
		}
		Pictures.draw(graphics, target.getColorTextureView(), left, top, right, bottom);
	}

	@Override
	public void close() {
		edit.close();
		if (target != null) {
			target.destroyBuffers();
			target = null;
		}
	}
}

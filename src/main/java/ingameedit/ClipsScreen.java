package ingameedit;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTextureView;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Shows all clips as moving previews. Deleted ones can be brought back until the screen closes. */
public final class ClipsScreen extends Screen {
	private static final int TOP = 30;
	private static final int BOTTOM = 34;
	private static final int GAP = 6;
	private static final int DELETE_HEIGHT = 16;
	private static final int FOOTER_WIDTH = 120;

	private final Recorder recorder;
	private final List<Clip> clips;
	private final Set<Integer> deleted = new HashSet<>();
	private final long opened = System.nanoTime();

	private int columns = 1;
	private int previewWidth;
	private int previewHeight;
	private Button watch;

	/** Lets the game's menu drawing show a recorded frame. The frame still belongs to the recorder. */
	private static final class Preview extends AbstractTexture {
		private Preview() {
			sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
		}

		private void show(GpuTextureView view) {
			textureView = view;
		}

		@Override
		public void close() {
			textureView = null;
		}
	}

	private Preview[] previews = {};

	ClipsScreen(Recorder recorder) {
		super(Component.translatable("ingameedit.clips"));
		this.recorder = recorder;
		clips = recorder.clips();
	}

	private static Identifier previewId(int index) {
		return InGameEdit.id("preview/" + index);
	}

	@Override
	public void added() {
		super.added();
		previews = new Preview[clips.size()];
		for (int i = 0; i < previews.length; i++) {
			previews[i] = new Preview();
			minecraft.getTextureManager().register(previewId(i), previews[i]);
		}
	}

	@Override
	protected void init() {
		layout();
		for (int i = 0; i < clips.size(); i++) {
			int index = i;
			addRenderableWidget(Button.builder(deleteText(i), button -> {
				if (!deleted.remove(index)) {
					deleted.add(index);
				}
				button.setMessage(deleteText(index));
				watch.active = kept() > 0;
			}).bounds(x(i), y(i) + previewHeight + 1, previewWidth, DELETE_HEIGHT).build());
		}
		int footer = height - BOTTOM + 8;
		watch = addRenderableWidget(Button.builder(Component.translatable("ingameedit.watch"), button -> {
			onClose();
			InGameEdit.play(minecraft);
		}).bounds(width / 2 - FOOTER_WIDTH - 2, footer, FOOTER_WIDTH, 20).build());
		watch.active = kept() > 0;
		addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> onClose())
			.bounds(width / 2 + 2, footer, FOOTER_WIDTH, 20).build());
	}

	private Component deleteText(int index) {
		return Component.translatable(deleted.contains(index) ? "ingameedit.undo" : "ingameedit.delete");
	}

	private int kept() {
		return clips.size() - deleted.size();
	}

	/** Picks the number of columns that makes the previews largest. */
	private void layout() {
		previewWidth = 0;
		if (clips.isEmpty()) {
			return;
		}
		float aspect = clips.getFirst().frames().getFirst().aspect();
		for (int c = 1; c <= clips.size(); c++) {
			int rows = (clips.size() + c - 1) / c;
			int maxWidth = (width - 20 - (c - 1) * GAP) / c;
			int maxHeight = (height - TOP - BOTTOM - (rows - 1) * GAP) / rows - DELETE_HEIGHT - 1;
			int w = Math.min(maxWidth, (int) (maxHeight * aspect));
			if (w > previewWidth) {
				previewWidth = w;
				columns = c;
			}
		}
		// Not gigantic when there are only one or two clips.
		previewWidth = Math.max(1, Math.min(previewWidth, Math.min(width / 2, (int) (height / 2 * aspect))));
		previewHeight = Math.max(1, Math.round(previewWidth / aspect));
	}

	private int x(int index) {
		int row = index / columns;
		int inRow = Math.min(columns, clips.size() - row * columns);
		int rowWidth = inRow * previewWidth + (inRow - 1) * GAP;
		return (width - rowWidth) / 2 + index % columns * (previewWidth + GAP);
	}

	private int y(int index) {
		int rows = (clips.size() + columns - 1) / columns;
		int cell = previewHeight + 1 + DELETE_HEIGHT + GAP;
		int free = height - TOP - BOTTOM - rows * cell + GAP;
		return TOP + Math.max(0, free / 2) + index / columns * cell;
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		super.render(graphics, mouseX, mouseY, partialTick);
		Component heading = clips.isEmpty() ? title : Component.translatable("ingameedit.clips_count", kept());
		graphics.drawCenteredString(font, heading, width / 2, 12, 0xFFFFFFFF);
		if (clips.isEmpty()) {
			int line = height / 2 - 20;
			for (var text : font.split(Component.translatable("ingameedit.no_clips"), Math.min(width - 20, 300))) {
				graphics.drawCenteredString(font, text, width / 2, line, 0xFFB8B8B8);
				line += font.lineHeight + 1;
			}
			return;
		}
		for (int i = 0; i < clips.size(); i++) {
			preview(graphics, i);
		}
	}

	private void preview(GuiGraphics graphics, int index) {
		Clip clip = clips.get(index);
		int left = x(index);
		int top = y(index);
		int right = left + previewWidth;
		int bottom = top + previewHeight;
		boolean gone = deleted.contains(index);

		double length = Math.max(0.1, clip.end() - clip.start());
		double time = gone ? 0 : (System.nanoTime() - opened) / 1e9 % length;
		previews[index].show(clip.frames().get((int) clip.frameAt(clip.start() + time)).view);
		// Recorded frames start with the bottom row.
		graphics.blit(previewId(index), left, top, right, bottom, 0, 1, 1, 0);

		if (gone) {
			graphics.fill(left, top, right, bottom, 0xC8101014);
			label(graphics, Component.translatable("ingameedit.deleted").getString(), left, (top + bottom - font.lineHeight) / 2, 0xFFFF5555);
		} else if (previewHeight >= 30) {
			graphics.fill(left, bottom - font.lineHeight - 3, right, bottom, 0x90000000);
			label(graphics, name(clip), left, bottom - font.lineHeight - 1, 0xFFFFFFFF);
		}
	}

	private static String name(Clip clip) {
		List<String> words = clip.words();
		if (words.isEmpty()) {
			return Component.translatable("ingameedit.manual").getString();
		}
		// The edit says "Zombie DELETED", which would be confusing next to a delete button.
		return List.of("DELETED", "ELIMINATED", "DEFEATED").contains(words.getLast())
			? Component.translatable("ingameedit.kill", words.getFirst()).getString() : String.join(" ", words);
	}

	private void label(GuiGraphics graphics, String text, int left, int y, int color) {
		String shown = font.plainSubstrByWidth(text, previewWidth - 4);
		graphics.drawString(font, shown, left + (previewWidth - font.width(shown)) / 2, y, color);
	}

	@Override
	public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		graphics.fill(0, 0, width, height, 0xFF101014);
	}

	@Override
	public void removed() {
		for (int i = 0; i < previews.length; i++) {
			minecraft.getTextureManager().release(previewId(i));
		}
		previews = new Preview[0];
		deleted.forEach(index -> recorder.delete(clips.get(index)));
		deleted.clear();
	}
}

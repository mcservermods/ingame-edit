package ingameedit;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Shows all clips as moving previews. Deleted ones can be brought back until the player leaves for the game. */
public final class ClipsScreen extends Screen {
	private static final int TOP = 26;
	private static final int BOTTOM = 32;
	private static final int GAP = 6;
	private static final int ROW = 16;
	/** Two rows of buttons under each preview. */
	private static final int BUTTONS = 2 * ROW + 1;

	private final Recorder recorder = InGameEdit.recorder();
	private final Config config = InGameEdit.config();
	private List<Clip> clips = recorder.clips();
	private final Set<Clip> deleted = new HashSet<>();
	private final long opened = System.nanoTime();

	private int columns = 1;
	private int previewWidth;
	private int previewHeight;
	private Button watch;
	private ViewTexture texture;
	/** The player went on to another menu and will be back. */
	private boolean away;

	ClipsScreen() {
		super(Component.translatable("ingameedit.clips"));
	}

	@Override
	public void added() {
		super.added();
		away = false;
		texture = new ViewTexture("clips");
	}

	@Override
	protected void init() {
		clips = recorder.clips();
		layout();
		for (int i = 0; i < clips.size(); i++) {
			Clip clip = clips.get(i);
			int x = x(i);
			int y = y(i) + previewHeight + 1;
			int arrow = Math.min(16, previewWidth / 5);
			small("<", x, y, arrow, i > 0, () -> move(clip, -1));
			small(">", x + previewWidth - arrow, y, arrow, i < clips.size() - 1, () -> move(clip, 1));
			Button edit = addRenderableWidget(Button.builder(Component.translatable("ingameedit.edit"), button -> open(new ClipEditScreen(this, clip)))
				.bounds(x + arrow, y, previewWidth - 2 * arrow, ROW).build());
			edit.active = !deleted.contains(clip);
			addRenderableWidget(Button.builder(deleteText(clip), button -> {
				if (!deleted.remove(clip)) {
					deleted.add(clip);
				}
				button.setMessage(deleteText(clip));
				edit.active = !deleted.contains(clip);
				watch.active = kept() > 0;
			}).bounds(x, y + ROW, previewWidth, ROW).build());
		}

		int wide = Math.min(100, (width - 20 - 3 * 4) / 4);
		int left = (width - 4 * wide - 3 * 4) / 2;
		watch = footer(Component.translatable("ingameedit.watch"), left, wide, () -> {
			deleteNow();
			InGameEdit.playFromMenu(minecraft, null);
		});
		watch.active = kept() > 0;
		footer(Component.translatable("ingameedit.styles"), left + wide + 4, wide, () -> open(new StylesScreen(this)));
		footer(Component.translatable("ingameedit.settings"), left + 2 * (wide + 4), wide, () -> open(new SettingsScreen(this)));
		footer(CommonComponents.GUI_DONE, left + 3 * (wide + 4), wide, this::onClose);
	}

	private void small(String text, int x, int y, int wide, boolean active, Runnable action) {
		Button button = addRenderableWidget(Button.builder(Component.literal(text), pressed -> action.run())
			.bounds(x, y, wide, ROW).tooltip(Tooltip.create(Component.translatable("ingameedit.move"))).build());
		button.active = active;
	}

	private Button footer(Component text, int x, int wide, Runnable action) {
		return addRenderableWidget(Button.builder(text, button -> action.run()).bounds(x, height - BOTTOM + 7, wide, 20).build());
	}

	private void open(Screen next) {
		away = true;
		minecraft.setScreen(next);
	}

	/** Whoever moves clips wants to see them in that order. */
	private void move(Clip clip, int step) {
		recorder.move(clip, step);
		if (!config.myOrder) {
			config.myOrder = true;
			config.save();
		}
		rebuildWidgets();
	}

	private Component deleteText(Clip clip) {
		return Component.translatable(deleted.contains(clip) ? "ingameedit.undo" : "ingameedit.delete");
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
			int maxHeight = (height - TOP - BOTTOM - (rows - 1) * GAP) / rows - BUTTONS - 1;
			int w = Math.min(maxWidth, (int) (maxHeight * aspect));
			if (w > previewWidth) {
				previewWidth = w;
				columns = c;
			}
		}
		// Not gigantic when there are only one or two clips.
		previewWidth = Math.max(24, Math.min(previewWidth, Math.min(width / 2, (int) (height / 2 * aspect))));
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
		int cell = previewHeight + 1 + BUTTONS + GAP;
		int free = height - TOP - BOTTOM - rows * cell + GAP;
		return TOP + Math.max(0, free / 2) + index / columns * cell;
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		super.render(graphics, mouseX, mouseY, partialTick);
		Component heading = clips.isEmpty() ? title : Component.translatable("ingameedit.clips_count", kept());
		graphics.drawCenteredString(font, heading, width / 2, 10, 0xFFFFFFFF);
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
		boolean gone = deleted.contains(clip);

		double length = Math.max(0.1, clip.end() - clip.start());
		double time = gone ? 0 : (System.nanoTime() - opened) / 1e9 % length;
		texture.draw(graphics, clip.frames().get((int) clip.frameAt(clip.start() + time)).view, left, top, right, bottom);

		if (gone) {
			graphics.fill(left, top, right, bottom, 0xC8101014);
			label(graphics, Component.translatable("ingameedit.deleted").getString(), left, (top + bottom - font.lineHeight) / 2, 0xFFFF5555);
		} else if (previewHeight >= 30) {
			graphics.fill(left, bottom - font.lineHeight - 3, right, bottom, 0x90000000);
			label(graphics, (clip.favorite ? "\u2605 " : "") + name(clip).getString(), left, bottom - font.lineHeight - 1,
				clip.edited() ? 0xFFFFE27A : 0xFFFFFFFF);
		}
	}

	static Component name(Clip clip) {
		return clip.subject() != null ? Component.translatable("ingameedit.kill", clip.subject())
			: Component.translatable("ingameedit.moment." + clip.moment().name().toLowerCase(Locale.ROOT));
	}

	private void label(GuiGraphics graphics, String text, int left, int y, int color) {
		String shown = font.plainSubstrByWidth(text, previewWidth - 4);
		graphics.drawString(font, shown, left + (previewWidth - font.width(shown)) / 2, y, color);
	}

	@Override
	public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		graphics.fill(0, 0, width, height, 0xFF101014);
	}

	void deleteNow() {
		deleted.forEach(recorder::delete);
		deleted.clear();
	}

	@Override
	public void removed() {
		texture.close();
		if (!away) {
			deleteNow();
		}
	}
}

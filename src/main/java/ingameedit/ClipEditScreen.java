package ingameedit;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;

/** Changes one clip: what part of it is shown, how fast, with which words and how it looks. Changes apply at once. */
public final class ClipEditScreen extends MenuScreen {
	private static final int MARGIN = 8;
	private static final int TOP = 18;
	private static final int FOOTER = 26;
	private static final int GAP = 6;
	private static final int ROWS = 6;

	private final Clip clip;
	/** With "surprise me", the preview has to pick something. */
	private final Style style;
	private ViewTexture texture;
	private LivePreview preview;
	private TrimBar bar;
	private Button wordsButton;
	private EditBox firstWord;
	private EditBox hitWord;
	private int previewLeft;
	private int previewTop;
	private int previewWidth;
	private int previewHeight;

	ClipEditScreen(Screen parent, Clip clip) {
		super(Component.translatable("ingameedit.edit_clip"), parent);
		this.clip = clip;
		Style chosen = Style.byId(config.style);
		style = chosen == null ? Style.PHONK : chosen;
	}

	public Clip clip() {
		return clip;
	}

	@Override
	public void added() {
		super.added();
		texture = new ViewTexture("clip");
		preview = new LivePreview("live", List.of(clip), 0, style);
	}

	@Override
	protected void init() {
		int barHeight = Math.clamp(height / 6, 36, 64);
		int barTop = height - FOOTER - barHeight - 2;
		int area = barTop - TOP - GAP;
		int inner = width - 2 * MARGIN;

		int controls = Math.clamp(inner * 2 / 5, 140, 220);
		int left = inner - controls - GAP;
		int row = Math.clamp(area / ROWS, 17, 24);
		int high = Math.min(20, row - 1);
		float aspect = clip.frames().getFirst().aspect();
		previewHeight = Math.max(1, Math.min(area - high - GAP, (int) (left / aspect)));
		previewWidth = Math.max(1, Math.round(previewHeight * aspect));
		previewLeft = MARGIN + (left - previewWidth) / 2;
		previewTop = TOP + Math.max(0, (area - previewHeight - high - GAP) / 2);

		int third = (left - 4) / 3;
		int below = previewTop + previewHeight + GAP;
		toggle(MARGIN, below, third, high, "ingameedit.favorite", clip.favorite, on -> clip.favorite = on)
			.setTooltip(Tooltip.create(Component.translatable("ingameedit.favorite.tip")));
		toggle(MARGIN + third + 2, below, third, high, "ingameedit.flip", clip.flip, on -> clip.flip = on);
		button(Component.translatable("ingameedit.new_words"), MARGIN + 2 * (third + 2), below, third, high, this::newWords)
			.setTooltip(Tooltip.create(Component.translatable("ingameedit.new_words.tip")));

		int x = width - MARGIN - controls;
		int y = TOP + Math.max(0, (area - ROWS * row) / 2);
		wordsButton = cycle(x, y, controls, high, List.of(Clip.Words.values()), clip.words, ClipEditScreen::wordsLabel,
			words -> clip.words = words);
		firstWord = wordBox(x, y + row, controls, high, "ingameedit.first_word", clip.firstWord);
		hitWord = wordBox(x, y + 2 * row, controls, high, "ingameedit.hit_word", clip.hitWord);
		addRenderableWidget(new Slider(x, y + 3 * row, controls, high, Clip.SPEEDS.length - 1, indexOf(Clip.SPEEDS, clip.speed),
			step -> Component.translatable("ingameedit.speed", Clip.SPEEDS[step] == 0
				? Component.translatable("ingameedit.speed.whole") : Component.literal(number(Clip.SPEEDS[step]) + "x")),
			step -> clip.speed = Clip.SPEEDS[step]));
		cycle(x, y + 4 * row, controls, high, List.of(Clip.Look.values()), clip.look,
			look -> Component.translatable("ingameedit.look", Component.translatable("ingameedit.look." + look.id())),
			look -> clip.look = look);
		addRenderableWidget(new Slider(x, y + 5 * row, controls, high, Clip.ZOOMS.length - 1, indexOf(Clip.ZOOMS, clip.zoom),
			step -> Component.translatable("ingameedit.zoom", number(Clip.ZOOMS[step]) + "x"),
			step -> clip.zoom = Clip.ZOOMS[step]));

		bar = addRenderableWidget(new TrimBar(font, clip, texture, MARGIN, barTop, inner, barHeight));

		int wide = Math.min(120, (inner - 4) / 2);
		button(Component.translatable("ingameedit.reset"), width / 2 - wide - 2, height - FOOTER + 3, wide, 20, () -> {
			clip.reset();
			rebuildWidgets();
		});
		button(CommonComponents.GUI_DONE, width / 2 + 2, height - FOOTER + 3, wide, 20, this::onClose);
	}

	private static Component wordsLabel(Clip.Words words) {
		return Component.translatable("ingameedit.words", Component.translatable("ingameedit.words." + words.id()));
	}

	private EditBox wordBox(int x, int y, int wide, int high, String hint, String value) {
		EditBox box = new EditBox(font, x + 1, y + 1, wide - 2, high - 2, Component.translatable(hint));
		box.setMaxLength(Clip.MAX_WORD);
		box.setHint(Component.translatable(hint));
		box.setValue(value);
		box.setResponder(text -> typed());
		return addRenderableWidget(box);
	}

	private void typed() {
		clip.firstWord = firstWord.getValue();
		clip.hitWord = hitWord.getValue();
		if (clip.words != Clip.Words.OWN) {
			clip.words = Clip.Words.OWN;
			// The button has to continue from here.
			int x = wordsButton.getX();
			int y = wordsButton.getY();
			int wide = wordsButton.getWidth();
			int high = wordsButton.getHeight();
			removeWidget(wordsButton);
			wordsButton = cycle(x, y, wide, high, List.of(Clip.Words.values()), clip.words, ClipEditScreen::wordsLabel,
				words -> clip.words = words);
		}
	}

	/** Fills in a random phrase that fits the moment. */
	private void newWords() {
		List<String> words = new Phrases(style, ThreadLocalRandom.current().nextLong()).clip(clip.moment(), clip.subject());
		firstWord.setValue(words.size() > 1 ? shorten(words.getFirst()) : "");
		hitWord.setValue(shorten(words.getLast()));
		typed();
	}

	private static String shorten(String word) {
		return word.length() > Clip.MAX_WORD ? word.substring(0, Clip.MAX_WORD).strip() : word;
	}

	private static int indexOf(float[] values, float value) {
		for (int i = 0; i < values.length; i++) {
			if (values[i] == value) {
				return i;
			}
		}
		return 0;
	}

	private static String number(float value) {
		return value == (int) value ? String.valueOf((int) value) : String.format(Locale.ROOT, "%s", value);
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		super.render(graphics, mouseX, mouseY, partialTick);
		graphics.drawCenteredString(font, ClipsScreen.name(clip), width / 2, 5, 0xFFFFFFFF);
		int right = previewLeft + previewWidth;
		int bottom = previewTop + previewHeight;
		double dragged = bar.draggedTime();
		if (Double.isNaN(dragged)) {
			preview.draw(graphics, previewLeft, previewTop, right, bottom, true);
		} else {
			// The plain picture under the handle, to find the exact moment.
			Frame frame = clip.frames().get((int) Math.round(clip.frameAt(dragged)));
			texture.draw(graphics, frame.view, previewLeft, previewTop, right, bottom);
		}
	}

	@Override
	public void removed() {
		preview.close();
		texture.close();
	}
}

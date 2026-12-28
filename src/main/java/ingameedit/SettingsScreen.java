package ingameedit;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;

/** The settings that matter while playing. They apply to the next clip. */
public final class SettingsScreen extends MenuScreen {
	private static final double STEP = 0.25;
	private static final int LAST_SECOND = 10;

	SettingsScreen(Screen parent) {
		super(Component.translatable("ingameedit.settings"), parent);
	}

	@Override
	protected void init() {
		int wide = Math.min(200, (width - 24) / 2);
		int row = Math.clamp((height - 100) / 5, 22, 28);
		int left = width / 2 - wide - 2;
		int right = width / 2 + 2;
		int y = 28;

		tip(seconds(left, y, wide, "ingameedit.before", config.secondsBefore, value -> config.secondsBefore = value), "before");
		tip(seconds(right, y, wide, "ingameedit.after", config.secondsAfter, value -> config.secondsAfter = value), "after");
		y += row;
		tip(cycle(left, y, wide, 20, with(config.clipHeight, 240, 360, 480, 720), config.clipHeight,
			value -> Component.translatable("ingameedit.quality", value), value -> config.clipHeight = value), "quality");
		addRenderableWidget(new Slider(right, y, wide, 20, 12, config.maxClips - 1,
			step -> Component.translatable("ingameedit.max_clips", step + 1), step -> config.maxClips = step + 1));
		y += row;
		tip(cycle(left, y, wide, 20, List.of(false, true), config.myOrder,
			mine -> Component.translatable("ingameedit.order", Component.translatable(mine ? "ingameedit.order.mine" : "ingameedit.order.best")),
			mine -> config.myOrder = mine), "order");
		tip(toggle(right, y, wide, 20, "ingameedit.auto_clip", config.autoClip, on -> config.autoClip = on), "auto_clip");
		y += row;
		toggle(left, y, wide, 20, "ingameedit.show_words", config.words, on -> config.words = on);
		tip(toggle(right, y, wide, 20, "ingameedit.reduce_flashes", config.reduceFlashes, on -> config.reduceFlashes = on), "reduce_flashes");
		y += row;
		addRenderableWidget(new Slider(left, y, wide, 20, 20, Math.round(config.volume * 20),
			step -> Component.translatable("ingameedit.volume", step * 5), step -> config.volume = step / 20f));
		cycle(right, y, wide, 20, with(config.clipFps, 30, 60), config.clipFps,
			value -> Component.translatable("ingameedit.clip_fps", value), value -> config.clipFps = value);

		button(CommonComponents.GUI_DONE, width / 2 - 100, height - 26, 200, 20, this::onClose);
	}

	private interface Seconds {
		void set(double value);
	}

	private Slider seconds(int x, int y, int wide, String key, double value, Seconds changed) {
		return addRenderableWidget(new Slider(x, y, wide, 20, (int) (LAST_SECOND / STEP) - 1, (int) Math.round(value / STEP) - 1,
			step -> Component.translatable(key, String.format(Locale.ROOT, "%.2f", (step + 1) * STEP)),
			step -> changed.set((step + 1) * STEP)));
	}

	private static void tip(AbstractWidget widget, String key) {
		widget.setTooltip(Tooltip.create(Component.translatable("ingameedit." + key + ".tip")));
	}

	/** The usual values plus the current one, which may come from the settings file. */
	private static List<Integer> with(int current, Integer... usual) {
		TreeSet<Integer> values = new TreeSet<>(List.of(usual));
		values.add(current);
		return new ArrayList<>(values);
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		super.render(graphics, mouseX, mouseY, partialTick);
		graphics.drawCenteredString(font, title, width / 2, 10, 0xFFFFFFFF);
		var window = minecraft.getWindow();
		Recorder.Capacity capacity = Recorder.capacity(config, window.getWidth() / (double) Math.max(1, window.getHeight()));
		Component text = Component.translatable(capacity.height() < config.clipHeight / 2 * 2 ? "ingameedit.capacity_lower"
			: "ingameedit.capacity", capacity.clips(), capacity.megabytes(), capacity.height());
		int line = height - 54;
		for (var part : font.split(text, width - 20)) {
			graphics.drawCenteredString(font, part, width / 2, line, capacity.clips() < config.maxClips ? 0xFFFFD27A : 0xFFB8B8B8);
			line += font.lineHeight + 1;
		}
	}

	@Override
	public void removed() {
		config.save();
	}
}

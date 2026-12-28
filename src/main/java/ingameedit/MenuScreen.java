package ingameedit;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/** What the mod's menus have in common. */
abstract class MenuScreen extends Screen {
	/** Where closing this menu leads, null = back to the game. */
	protected final Screen parent;
	protected final Config config = InGameEdit.config();

	MenuScreen(Component title, Screen parent) {
		super(title);
		this.parent = parent;
	}

	protected Button button(Component text, int x, int y, int wide, int high, Runnable action) {
		return addRenderableWidget(Button.builder(text, pressed -> action.run()).bounds(x, y, wide, high).build());
	}

	/** A button that goes through all values. With shift it goes backwards. */
	protected <T> Button cycle(int x, int y, int wide, int high, List<T> values, T value, Function<T, Component> label,
							   Consumer<T> changed) {
		int[] index = {Math.max(0, values.indexOf(value))};
		return addRenderableWidget(Button.builder(label.apply(value), pressed -> {
			index[0] = Math.floorMod(index[0] + (minecraft.hasShiftDown() ? -1 : 1), values.size());
			pressed.setMessage(label.apply(values.get(index[0])));
			changed.accept(values.get(index[0]));
		}).bounds(x, y, wide, high).build());
	}

	protected Button toggle(int x, int y, int wide, int high, String key, boolean value, Consumer<Boolean> changed) {
		return cycle(x, y, wide, high, List.of(false, true), value,
			on -> Component.translatable(key, Component.translatable(on ? "options.on" : "options.off")), changed);
	}

	@Override
	public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		graphics.fill(0, 0, width, height, 0xFF101014);
	}

	@Override
	public void onClose() {
		minecraft.setScreen(parent);
	}
}

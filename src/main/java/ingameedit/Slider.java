package ingameedit;

import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.util.function.IntConsumer;
import java.util.function.IntFunction;

/** A slider with a fixed number of steps. */
final class Slider extends AbstractSliderButton {
	private final int last;
	private final IntFunction<Component> label;
	private final IntConsumer changed;

	/**
	 * @param last  number of the last step, the first is 0
	 * @param label text for a step
	 */
	Slider(int x, int y, int width, int height, int last, int step, IntFunction<Component> label, IntConsumer changed) {
		super(x, y, width, height, CommonComponents.EMPTY, Math.clamp(step / (double) last, 0, 1));
		this.last = last;
		this.label = label;
		this.changed = changed;
		updateMessage();
	}

	private int step() {
		return (int) Math.round(value * last);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (canChangeValue && (event.isLeft() || event.isRight())) {
			setValue((step() + (event.isLeft() ? -1 : 1)) / (double) last);
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	protected void updateMessage() {
		setMessage(label.apply(step()));
	}

	@Override
	protected void applyValue() {
		value = step() / (double) last;
		changed.accept(step());
	}
}

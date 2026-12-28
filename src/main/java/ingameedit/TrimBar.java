package ingameedit;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.network.chat.Component;

import java.util.List;

/** The whole recording as a film strip, with handles for the start, the hit and the end of the clip. */
final class TrimBar extends AbstractWidget {
	enum Handle {
		START, HIT, END
	}

	private static final int EDGE = 4;

	private final Font font;
	private final Clip clip;
	private final ViewTexture texture;
	private Handle selected = Handle.HIT;
	private boolean dragging;

	TrimBar(Font font, Clip clip, ViewTexture texture, int x, int y, int width, int height) {
		super(x, y, width, height, Component.translatable("ingameedit.trim"));
		this.font = font;
		this.clip = clip;
		this.texture = texture;
	}

	/** The recorded time under the handle that the player drags right now, or NaN. */
	double draggedTime() {
		return dragging ? time(selected) : Double.NaN;
	}

	private double time(Handle handle) {
		return switch (handle) {
			case START -> clip.start();
			case HIT -> clip.event();
			case END -> clip.end();
		};
	}

	private void move(Handle handle, double time) {
		switch (handle) {
			case START -> clip.trimStart(time);
			case HIT -> clip.moveEvent(time);
			case END -> clip.trimEnd(time);
		}
	}

	private int innerWidth() {
		return width - 2 * EDGE;
	}

	private int toX(double time) {
		return getX() + EDGE + (int) Math.round((time - clip.firstTime()) / (clip.lastTime() - clip.firstTime()) * innerWidth());
	}

	private double toTime(double x) {
		return clip.firstTime() + (x - getX() - EDGE) / innerWidth() * (clip.lastTime() - clip.firstTime());
	}

	@Override
	public void onClick(MouseButtonEvent event, boolean doubleClick) {
		// The outer handles win when the hit lies on top of them and the mouse is on their side.
		double x = event.x();
		double start = Math.abs(x - toX(clip.start()));
		double end = Math.abs(x - toX(clip.end()));
		double hit = Math.abs(x - toX(clip.event()));
		if (x <= toX(clip.start()) + 1) {
			selected = Handle.START;
		} else if (x >= toX(clip.end()) - 1) {
			selected = Handle.END;
		} else if (hit <= start && hit <= end) {
			selected = Handle.HIT;
		} else {
			selected = start < end ? Handle.START : Handle.END;
		}
		dragging = true;
		move(selected, toTime(x));
	}

	@Override
	protected void onDrag(MouseButtonEvent event, double dx, double dy) {
		if (dragging) {
			move(selected, toTime(event.x()));
		}
	}

	@Override
	public void onRelease(MouseButtonEvent event) {
		dragging = false;
	}

	@Override
	public void playDownSound(SoundManager sounds) {
	}

	/** Left and right move the last used handle by one frame. */
	@Override
	public boolean keyPressed(KeyEvent event) {
		if (!event.isLeft() && !event.isRight()) {
			return false;
		}
		double frame = (clip.lastTime() - clip.firstTime()) / (clip.frames().size() - 1);
		move(selected, time(selected) + (event.isLeft() ? -frame : frame));
		return true;
	}

	@Override
	protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		int left = getX() + EDGE;
		int right = left + innerWidth();
		int top = getY() + 2;
		int bottom = getBottom() - font.lineHeight - 3;
		List<Frame> frames = clip.frames();
		int slots = Math.max(1, Math.round(innerWidth() / ((bottom - top) * 1.4f)));
		for (int i = 0; i < slots; i++) {
			Frame frame = frames.get(Math.min(frames.size() - 1, (int) ((i + 0.5) * frames.size() / slots)));
			texture.drawSlice(graphics, frame, left + innerWidth() * i / slots, top, left + innerWidth() * (i + 1) / slots, bottom);
		}
		int start = toX(clip.start());
		int end = toX(clip.end());
		int hit = toX(clip.event());
		graphics.fill(left, top, start, bottom, 0xC0101014);
		graphics.fill(end, top, right, bottom, 0xC0101014);
		// A frame around the part that is kept.
		graphics.fill(start, top - 2, end, top, 0xFFFFFFFF);
		graphics.fill(start, bottom, end, bottom + 2, 0xFFFFFFFF);
		handle(graphics, start - 3, start, top, bottom, Handle.START, 0xFFFFFFFF);
		handle(graphics, end, end + 3, top, bottom, Handle.END, 0xFFFFFFFF);
		handle(graphics, hit - 1, hit + 1, top, bottom, Handle.HIT, 0xFFFF4A4A);

		int y = bottom + 4;
		String hitText = Component.translatable("ingameedit.trim.hit").getString();
		int hitWidth = font.width(hitText);
		int hitLeft = Math.clamp(hit - hitWidth / 2, getX(), Math.max(getX(), getRight() - hitWidth));
		graphics.drawString(font, hitText, hitLeft, y, 0xFFFF7A7A);
		String length = Component.translatable("ingameedit.trim.length", String.format(java.util.Locale.ROOT, "%.1f",
			clip.end() - clip.start())).getString();
		// Next to the word at the hit, on the side with more room.
		boolean onLeft = hitLeft - getX() > getRight() - hitLeft - hitWidth;
		graphics.drawString(font, length, onLeft ? getX() + 1 : getRight() - font.width(length) - 1, y, 0xFFB8B8B8);
	}

	private void handle(GuiGraphics graphics, int left, int right, int top, int bottom, Handle handle, int color) {
		boolean active = handle == selected && (dragging || isFocused());
		graphics.fill(left, top - 2, right, bottom + 2, active ? 0xFFFFE14A : color);
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		defaultButtonNarrationText(output);
	}
}

package ingameedit;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import ingameedit.render.Passes;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Keeps the last few seconds of gameplay and saves the parts around highlights. */
public final class Recorder {
	/** Seconds kept before and after a highlight. */
	private static final double MARGIN = 0.75;
	private static final double ROLLING_SECONDS = 3.0;
	private static final int MIN_FRAMES = 6;

	private final Config config;
	private final double interval;
	/** Oldest first. */
	private final ArrayDeque<Frame> rolling = new ArrayDeque<>();
	private final ArrayDeque<Frame> free = new ArrayDeque<>();
	private final List<Clip> clips = new ArrayList<>();
	private Pending pending;
	/** Only runs while recording, so menus leave no gap in a clip. */
	private double clock;
	private long lastNanos;
	private double sinceFrame;

	private record Pending(double event, int score, List<String> words, ItemStack weapon) {
	}

	Recorder(Config config) {
		this.config = config;
		interval = 1.0 / config.clipFps;
	}

	public int clipCount() {
		return Math.min(config.maxClips, clips.size() + (pending != null ? 1 : 0));
	}

	/** Called every frame after the world was drawn and before the HUD is. */
	public void capture(RenderTarget screen) {
		long now = System.nanoTime();
		double elapsed = Math.min((now - lastNanos) / 1e9, 0.1);
		lastNanos = now;
		clock += elapsed;
		sinceFrame += elapsed;
		if (sinceFrame < interval) {
			return;
		}
		sinceFrame = Math.min(sinceFrame - interval, interval);

		// Even numbers, never larger than the screen.
		int height = Math.min(config.clipHeight, screen.height) / 2 * 2;
		int width = (int) Math.round(height * (screen.width / (double) screen.height) / 2) * 2;
		if (width < 2 || height < 2) {
			return;
		}
		Frame frame = obtain(width, height);
		frame.time = clock;
		Passes.capture(screen.getColorTextureView(), frame.view);
		rolling.addLast(frame);

		if (pending != null && clock >= pending.event + MARGIN) {
			finishPending();
		}
	}

	private Frame obtain(int width, int height) {
		while (rolling.size() >= ROLLING_SECONDS * config.clipFps) {
			release(rolling.removeFirst());
		}
		Frame frame = free.pollFirst();
		if (frame != null && (frame.width != width || frame.height != height)) {
			// The window was resized: drop all spare frames of the old size.
			frame.close();
			free.forEach(Frame::close);
			free.clear();
			frame = null;
		}
		if (frame == null) {
			frame = new Frame(RenderSystem.getDevice(), width, height);
		}
		frame.uses = 1;
		return frame;
	}

	private void release(Frame frame) {
		if (--frame.uses == 0) {
			free.addLast(frame);
		}
	}

	/** Saves what just happened, for a player who pressed the key after the fact. */
	public boolean clipPast(int score, ItemStack weapon) {
		if (rolling.size() < MIN_FRAMES) {
			return false;
		}
		if (pending != null) {
			finishPending();
		}
		pending = new Pending(clock - MARGIN, score, List.of(), weapon.copy());
		finishPending();
		return true;
	}

	/** Completes a highlight that was cut short, for example by the death screen. */
	public void recordingStopped() {
		if (pending != null) {
			finishPending();
		}
	}

	/** Remembers this moment. If another one is still being recorded, the better of the two wins. */
	public void highlight(int score, List<String> words, ItemStack weapon) {
		if (rolling.isEmpty()) {
			return;
		}
		if (pending != null) {
			if (score > pending.score) {
				pending = new Pending(pending.event, score, words, weapon.copy());
			}
			return;
		}
		pending = new Pending(clock, score, words, weapon.copy());
	}

	private void finishPending() {
		Pending done = pending;
		pending = null;
		Clip clip = cut(done.event - MARGIN, done.event + MARGIN, done);
		if (clip == null) {
			return;
		}
		clips.add(clip);
		if (clips.size() > config.maxClips) {
			// min() returns the first of equals, which is the oldest.
			Clip worst = clips.stream().min(Comparator.comparingInt(Clip::score)).orElseThrow();
			clips.remove(worst);
			worst.frames().forEach(this::release);
		}
	}

	private Clip cut(double from, double to, Pending info) {
		List<Frame> frames = rolling.stream().filter(f -> f.time >= from && f.time <= to).toList();
		if (frames.size() < MIN_FRAMES) {
			return null;
		}
		frames.forEach(f -> f.uses++);
		return new Clip(frames, info.event, info.score, info.words, info.weapon);
	}

	/** All saved highlights in the order they happened. */
	public List<Clip> clips() {
		if (pending != null) {
			finishPending();
		}
		return List.copyOf(clips);
	}

	/** Forgets a clip. Does nothing if it is already gone. */
	void delete(Clip clip) {
		if (clips.remove(clip)) {
			clip.frames().forEach(this::release);
		}
	}

	/**
	 * Clips in the order they happened. Without any highlight, the last few seconds are cut into clips instead;
	 * those belong to the rolling buffer, which does not change while an edit plays.
	 */
	public List<Clip> clipsForEdit() {
		if (pending != null) {
			finishPending();
		}
		if (!clips.isEmpty()) {
			return List.copyOf(clips);
		}
		List<Frame> all = List.copyOf(rolling);
		if (all.size() < MIN_FRAMES) {
			return List.of();
		}
		List<Clip> parts = new ArrayList<>();
		int count = Math.clamp(all.size() / (int) (config.clipFps * 0.9), 1, 3);
		ItemStack held = Highlights.heldItem();
		for (int i = 0; i < count; i++) {
			List<Frame> frames = all.subList(all.size() * i / count, all.size() * (i + 1) / count);
			double middle = (frames.getFirst().time + frames.getLast().time) / 2;
			parts.add(new Clip(frames, middle, 0, i == 0 ? List.of("MAIN", "CHARACTER") : List.of(), held));
		}
		return parts;
	}
}
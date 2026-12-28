package ingameedit;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import ingameedit.render.Passes;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** Keeps the last few seconds of gameplay and saves the parts around highlights. */
public final class Recorder {
	/** Highlights closer together than this become one clip. */
	private static final double MERGE = 0.75;
	/** Without highlights, an edit uses this many seconds. */
	private static final double MIN_ROLLING = 3;
	/** Video memory for everything that is recorded, in megabytes. Beyond this the weakest clip makes room. */
	public static final int MEMORY_LIMIT = 1200;
	private static final int MIN_FRAMES = 6;

	private final Config config;
	/** Oldest first. */
	private final ArrayDeque<Frame> rolling = new ArrayDeque<>();
	private final ArrayDeque<Frame> free = new ArrayDeque<>();
	private final List<Clip> clips = new ArrayList<>();
	/** Highlights whose last seconds are still being recorded, oldest first. */
	private final List<Pending> pending = new ArrayList<>();
	/** Only runs while recording, so menus leave no gap in a clip. */
	private double clock;
	private long lastNanos;
	private double sinceFrame;

	private record Pending(double event, int score, Moment moment, String subject, ItemStack weapon) {
	}

	Recorder(Config config) {
		this.config = config;
	}

	public int clipCount() {
		return Math.min(config.maxClips, clips.size() + pending.size());
	}

	/** Called every frame after the world was drawn and before the HUD is. */
	public void capture(RenderTarget screen) {
		long now = System.nanoTime();
		double elapsed = Math.min((now - lastNanos) / 1e9, 0.1);
		lastNanos = now;
		clock += elapsed;
		sinceFrame += elapsed;
		double interval = 1.0 / config.clipFps;
		if (sinceFrame < interval) {
			return;
		}
		sinceFrame = Math.min(sinceFrame - interval, interval);

		// Even numbers, never larger than the screen.
		int height = Math.min(capacity(config, screen.width / (double) screen.height).height, screen.height) / 2 * 2;
		int width = (int) Math.round(height * (screen.width / (double) screen.height) / 2) * 2;
		if (width < 2 || height < 2) {
			return;
		}
		Frame frame = obtain(width, height);
		frame.time = clock;
		Passes.capture(screen.getColorTextureView(), frame.view);
		rolling.addLast(frame);

		while (!pending.isEmpty() && clock >= pending.getFirst().event + config.secondsAfter) {
			finish(pending.removeFirst());
		}
	}

	private static double rollingFrames(Config config) {
		return Math.max(MIN_ROLLING, config.secondsBefore + config.secondsAfter + 0.25) * config.clipFps;
	}

	/** What fits into the video memory: number of clips, megabytes for all of them, and height of the frames. */
	public record Capacity(int clips, int megabytes, int height) {
	}

	/** Very long clips have to be recorded at a lower resolution than the settings ask for. */
	public static Capacity capacity(Config config, double aspect) {
		double rolling = rollingFrames(config);
		// The rolling buffer and one clip always have to fit.
		double tallest = Math.sqrt(MEMORY_LIMIT * 1e6 / (4 * aspect * 2 * rolling));
		int height = (int) Math.min(config.clipHeight, tallest) / 2 * 2;
		double frame = height * height * aspect * 4 / 1e6;
		double clip = (config.secondsBefore + config.secondsAfter) * config.clipFps * frame;
		int count = Math.clamp((int) ((MEMORY_LIMIT - rolling * frame) / clip), 1, config.maxClips);
		return new Capacity(count, (int) Math.round(rolling * frame + count * clip), height);
	}

	private Frame obtain(int width, int height) {
		while (rolling.size() >= rollingFrames(config)) {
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
		finishAll();
		double event = Math.max(rolling.getFirst().time, clock - config.secondsAfter);
		finish(new Pending(event, score, Moment.MANUAL, null, weapon.copy()));
		return true;
	}

	/** Completes highlights that were cut short, for example by the death screen. */
	public void recordingStopped() {
		finishAll();
	}

	/** Remembers this moment. If another one happened just before, the better of the two wins. */
	public void highlight(int score, Moment moment, String subject, ItemStack weapon) {
		if (rolling.isEmpty()) {
			return;
		}
		if (!pending.isEmpty() && clock - pending.getLast().event < MERGE) {
			Pending last = pending.getLast();
			if (score > last.score) {
				pending.set(pending.size() - 1, new Pending(last.event, score, moment, subject, weapon.copy()));
			}
			return;
		}
		pending.add(new Pending(clock, score, moment, subject, weapon.copy()));
	}

	private void finishAll() {
		while (!pending.isEmpty()) {
			finish(pending.removeFirst());
		}
	}

	private void finish(Pending done) {
		Clip clip = cut(done.event - config.secondsBefore, done.event + config.secondsAfter, done);
		if (clip == null) {
			return;
		}
		clips.add(clip);
		double budget = MEMORY_LIMIT - rollingFrames(config) * clip.frames().getLast().megabytes();
		while (clips.size() > config.maxClips || clips.size() > 1 && memory() > budget) {
			// min() returns the first of equals, which is the oldest.
			delete(clips.stream().min(Comparator.comparingInt(Clip::score)).orElseThrow());
		}
	}

	/** Megabytes that all clips use. Frames that are part of two clips count once. */
	private double memory() {
		return clips.stream().flatMap(clip -> clip.frames().stream()).distinct()
			.mapToDouble(Frame::megabytes).sum();
	}

	private Clip cut(double from, double to, Pending info) {
		List<Frame> frames = rolling.stream().filter(f -> f.time >= from && f.time <= to).toList();
		if (frames.size() < MIN_FRAMES) {
			return null;
		}
		frames.forEach(f -> f.uses++);
		return new Clip(frames, info.event, info.score, info.moment, info.subject, info.weapon);
	}

	/** All saved highlights, oldest first unless the player moved them. */
	public List<Clip> clips() {
		finishAll();
		return List.copyOf(clips);
	}

	/** Changes the order in which clips are kept. step is -1 or 1. */
	void move(Clip clip, int step) {
		int from = clips.indexOf(clip);
		int to = from + step;
		if (from >= 0 && to >= 0 && to < clips.size()) {
			Collections.swap(clips, from, to);
		}
	}

	/** Forgets a clip. Does nothing if it is already gone. */
	void delete(Clip clip) {
		if (clips.remove(clip)) {
			clip.frames().forEach(this::release);
		}
	}

	/**
	 * All clips. Without any highlight, the last few seconds are cut into clips instead;
	 * those belong to the rolling buffer, which does not change while an edit plays.
	 */
	public List<Clip> clipsForEdit() {
		finishAll();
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
			parts.add(new Clip(frames, middle, 0, Moment.MANUAL, null, held));
		}
		return parts;
	}
}
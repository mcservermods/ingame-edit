package ingameedit;

import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Locale;

/** A recorded moment, together with everything the player changed about it in the clip editor. */
public final class Clip {
	/** Colours of one clip. AUTO follows the style of the edit. */
	public enum Look {
		AUTO, CLEAN, NOIR, WARM, COLD, RED, NEON, DREAM, PIXEL;

		public String id() {
			return name().toLowerCase(Locale.ROOT);
		}
	}

	/** Which words appear over the clip. */
	public enum Words {
		/** Phrases that fit the style. */
		AUTO,
		/** What the player typed. */
		OWN,
		NONE;

		public String id() {
			return name().toLowerCase(Locale.ROOT);
		}
	}

	/** Speeds to choose from. 0 squeezes the whole clip into its place in the edit. */
	public static final float[] SPEEDS = {0.25f, 0.5f, 0.75f, 1, 1.5f, 2, 3, 0};
	public static final float[] ZOOMS = {1, 1.25f, 1.5f, 2, 2.5f};
	/** The shortest part that can be left after trimming, in seconds. */
	public static final double MIN_LENGTH = 0.3;
	static final int MAX_WORD = 20;

	private final List<Frame> frames;
	private final double originalEvent;
	private final int score;
	private final Moment moment;
	private final String subject;
	private final ItemStack weapon;

	private double start;
	private double end;
	private double event;
	public float speed = 1;
	public float zoom = 1;
	public Look look = Look.AUTO;
	public boolean flip;
	/** Favourites play where the music hits hardest and are never pushed out by new clips. */
	public boolean favorite;
	public Words words = Words.AUTO;
	public String firstWord = "";
	public String hitWord = "";

	/**
	 * @param frames  recorded frames in order
	 * @param event   time of the highlight on the same clock as the frames
	 * @param subject name of whoever was beaten, or null
	 * @param weapon  what the player held, may be empty
	 */
	Clip(List<Frame> frames, double event, int score, Moment moment, String subject, ItemStack weapon) {
		this.frames = List.copyOf(frames);
		this.originalEvent = Math.clamp(event, frames.getFirst().time, frames.getLast().time);
		this.score = score;
		this.moment = moment;
		this.subject = subject;
		this.weapon = weapon;
		reset();
	}

	/** Undoes everything from the clip editor. */
	public void reset() {
		start = firstTime();
		end = lastTime();
		event = originalEvent;
		speed = 1;
		zoom = 1;
		look = Look.AUTO;
		flip = false;
		favorite = false;
		words = Words.AUTO;
		firstWord = "";
		hitWord = "";
	}

	public boolean edited() {
		return start != firstTime() || end != lastTime() || event != originalEvent || speed != 1 || zoom != 1
			|| look != Look.AUTO || flip || favorite || words != Words.AUTO;
	}

	public List<Frame> frames() {
		return frames;
	}

	/** Higher is better. Clips that the player cared about beat all others. */
	public int score() {
		return score + (favorite ? 1000 : edited() ? 500 : 0);
	}

	public Moment moment() {
		return moment;
	}

	public String subject() {
		return subject;
	}

	public ItemStack weapon() {
		return weapon;
	}

	/** First recorded moment, no matter how the clip is trimmed. */
	public double firstTime() {
		return frames.getFirst().time;
	}

	public double lastTime() {
		return frames.getLast().time;
	}

	/** Where the trimmed clip starts. */
	public double start() {
		return start;
	}

	public double end() {
		return end;
	}

	/** The moment that lands on the beat. */
	public double event() {
		return event;
	}

	public void trimStart(double time) {
		start = Math.clamp(time, firstTime(), Math.max(firstTime(), end - MIN_LENGTH));
		event = Math.clamp(event, start, end);
	}

	public void trimEnd(double time) {
		end = Math.clamp(time, Math.min(lastTime(), start + MIN_LENGTH), lastTime());
		event = Math.clamp(event, start, end);
	}

	public void moveEvent(double time) {
		event = Math.clamp(time, start, end);
	}

	/** Index of the frame before the given time, plus how far it is towards the next one. */
	public double frameAt(double time) {
		int last = frames.size() - 1;
		if (time <= frames.getFirst().time) {
			return 0;
		}
		for (int i = 0; i < last; i++) {
			double a = frames.get(i).time;
			double b = frames.get(i + 1).time;
			if (time < b) {
				return i + (time - a) / (b - a);
			}
		}
		return last;
	}
}

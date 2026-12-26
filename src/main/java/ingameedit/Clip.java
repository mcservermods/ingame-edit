package ingameedit;

import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * A recorded moment.
 *
 * @param frames recorded frames in order
 * @param event  time of the highlight on the same clock as the frames
 * @param words  words to show over the clip, one per beat, possibly none
 * @param weapon what the player held, may be empty
 */
public record Clip(List<Frame> frames, double event, int score, List<String> words, ItemStack weapon) {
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

	public double start() {
		return frames.getFirst().time;
	}

	public double end() {
		return frames.getLast().time;
	}
}
package ingameedit;

/**
 * The structure of the edit, measured in beats so that it fits any song.
 */
public final class Timeline {
	/** End of the black intro, start of the first clip. */
	public static final double DROP = 8;
	/** White background with the sword evolution. */
	public static final double BREAK = 20;
	public static final double SECOND_DROP = 24;
	/** White flash that fades to black. */
	public static final double OUTRO = 34;
	public static final double END = 37;

	public static final int EVOLUTION_STEPS = 5;

	/** Beats where the intro switches to another item. The last one flies off to the right. */
	public static final double[] INTRO_SWAPS = {
		0, 1.5, 2, 2.25, 2.5, 2.75, 3, 3.25, 3.5, 3.75, 4, 4.5, 5, 5.5, 6,
	};
	public static final double INTRO_FLY = 7;

	/** {start beat, length in beats} of every clip. */
	public static final double[][] CUTS = {
		{8, 2}, {10, 2}, {12, 2}, {14, 2}, {16, 2}, {18, 2},
		{24, 2}, {26, 1}, {27, 1}, {28, 2}, {30, 1}, {31, 1}, {32, 2},
	};

	private Timeline() {
	}

	public static double evolutionBeat(int step) {
		return BREAK + step * 0.75;
	}

	/** Index into {@link #CUTS} of the clip on screen, or -1. */
	public static int cutAt(double beat) {
		for (int i = 0; i < CUTS.length; i++) {
			if (beat >= CUTS[i][0] && beat < CUTS[i][0] + CUTS[i][1]) {
				return i;
			}
		}
		return -1;
	}

	/** Index of the last element that is not after the given beat. */
	public static int stepAt(double[] beats, double beat) {
		int step = 0;
		while (step + 1 < beats.length && beats[step + 1] <= beat) {
			step++;
		}
		return step;
	}
}

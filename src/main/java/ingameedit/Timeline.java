package ingameedit;

/**
 * The structure of an edit, measured in beats so that it fits any song.
 *
 * @param drop        end of the intro, start of the first clip
 * @param cuts        {start beat, length in beats} of every clip
 * @param pause       start of the break between the two halves
 * @param secondDrop  end of the break
 * @param outro       end of the last clip
 * @param last        everything is black from here on
 */
public record Timeline(double drop, double[][] cuts, double pause, double secondDrop, double outro, double last) {
	public static final int EVOLUTION_STEPS = 5;

	/** Beats where the intro switches to another item, for an intro of 8 beats. The last item flies off to the right. */
	private static final double[] INTRO_SWAPS = {
		0, 1.5, 2, 2.25, 2.5, 2.75, 3, 3.25, 3.5, 3.75, 4, 4.5, 5, 5.5, 6,
	};

	/** @param first lengths of the cuts before the break, second those after it */
	static Timeline of(double drop, double[] first, double pause, double[] second, double tail) {
		double[][] cuts = new double[first.length + second.length][];
		double beat = drop;
		for (int i = 0; i < first.length; i++) {
			cuts[i] = new double[] {beat, first[i]};
			beat += first[i];
		}
		double pauseStart = beat;
		beat += pause;
		double secondDrop = beat;
		for (int i = 0; i < second.length; i++) {
			cuts[first.length + i] = new double[] {beat, second[i]};
			beat += second[i];
		}
		return new Timeline(drop, cuts, pauseStart, secondDrop, beat, beat + tail);
	}

	/** Length of the soundtrack. */
	public double end() {
		return last + 0.5;
	}

	public double introFly() {
		return drop - 1;
	}

	public int introSteps() {
		return INTRO_SWAPS.length;
	}

	public double introSwap(int step) {
		return INTRO_SWAPS[step] * drop / 8;
	}

	public double evolutionBeat(int step) {
		return pause + step * 0.1875 * (secondDrop - pause);
	}

	/** Index of the clip on screen, or -1. */
	public int cutAt(double beat) {
		for (int i = 0; i < cuts.length; i++) {
			if (beat >= cuts[i][0] && beat < cuts[i][0] + cuts[i][1]) {
				return i;
			}
		}
		return -1;
	}

	/** Index of the first cut after the break. */
	public int secondDropCut() {
		return cutAt(secondDrop + 0.01);
	}
}

package ingameedit.audio;

import ingameedit.Timeline;

/**
 * Finds the tempo and the drop of a song, then cuts out the part that lines up with {@link Timeline}.
 */
public final class BeatFinder {
	private static final int HOP = 512;

	private BeatFinder() {
	}

	/**
	 * @param bpmOverride   tempo to use, or 0 to detect it
	 * @param startOverride second of the song where the edit starts, or a negative number to detect it
	 * @param time          structure of the edit
	 */
	public static Track cut(short[] stereo, int rate, float bpmOverride, float startOverride, Timeline time) {
		int frames = stereo.length / 2;
		int hops = frames / HOP;
		if (hops < 16) {
			throw new IllegalArgumentException("the song is too short");
		}
		double hopSeconds = HOP / (double) rate;

		float[] energy = new float[hops];
		float[] onset = new float[hops];
		double low = 0;
		double previousLow = 0;
		double previousAll = 0;
		double k = 1 - Math.exp(-2 * Math.PI * 150 / rate);
		for (int h = 0; h < hops; h++) {
			double all = 0;
			double bass = 0;
			for (int i = h * HOP; i < (h + 1) * HOP; i++) {
				double v = (stereo[i * 2] + stereo[i * 2 + 1]) / 65536.0;
				low += (v - low) * k;
				all += v * v;
				bass += low * low;
			}
			energy[h] = (float) Math.sqrt(all / HOP);
			double logAll = Math.log1p(1000 * all / HOP);
			double logBass = Math.log1p(1000 * bass / HOP);
			if (h > 0) {
				onset[h] = (float) (Math.max(0, logAll - previousAll) + 2 * Math.max(0, logBass - previousLow));
			}
			previousAll = logAll;
			previousLow = logBass;
		}

		double bpm;
		double phase; // seconds of the first grid beat
		double[] grid = findGrid(onset, hopSeconds, bpmOverride);
		bpm = grid[0];
		phase = grid[1];

		double beat = 60 / bpm;
		double length = frames / (double) rate;
		double start;
		if (startOverride >= 0) {
			start = Math.min(startOverride, Math.max(0, length - 1));
		} else {
			start = findDrop(energy, hopSeconds, phase, beat, length, time) - time.drop() * beat;
		}

		int outFrames = (int) ((time.end() * beat) * rate);
		int from = (int) Math.round(start * rate);
		short[] out = new short[outFrames * 2];
		int fadeIn = rate / 50;
		int fadeOut = (int) ((time.end() - time.outro()) * beat * rate);
		for (int i = 0; i < outFrames; i++) {
			int source = from + i;
			if (source < 0 || source >= frames) {
				continue;
			}
			float gain = Math.min(1f, i / (float) fadeIn) * Math.min(1f, (outFrames - i) / (float) fadeOut);
			out[i * 2] = (short) (stereo[source * 2] * gain);
			out[i * 2 + 1] = (short) (stereo[source * 2 + 1] * gain);
		}
		return new Track(out, rate, (float) bpm);
	}

	private static double[] findGrid(float[] onset, double hopSeconds, float bpmOverride) {
		double mean = 0;
		for (float v : onset) {
			mean += v;
		}
		mean = mean / onset.length + 1e-9;

		double bestScore = -1;
		double bestBpm = bpmOverride > 0 ? bpmOverride : 130;
		double bestPhase = 0;
		// Half a minute from the middle is enough for a steady tempo and keeps the grid from drifting.
		int window = Math.min(onset.length, (int) (40 / hopSeconds));
		int first = (onset.length - window) / 2;
		double from = bpmOverride > 0 ? bpmOverride : 88;
		double to = bpmOverride > 0 ? bpmOverride : 176;
		for (double bpm = from; bpm <= to + 1e-6; bpm += 0.1) {
			double period = 60 / bpm / hopSeconds;
			double lean = bpmOverride > 0 ? 1 : Math.exp(-0.5 * Math.pow(Math.log(bpm / 130) / Math.log(2) / 0.6, 2));
			for (double phase = 0; phase < period; phase += 1) {
				double on = 0;
				double off = 0;
				int count = 0;
				for (double p = first + phase; p < first + window - period; p += period) {
					on += peak(onset, p);
					off += peak(onset, p + period / 2);
					count++;
				}
				if (count == 0) {
					continue;
				}
				double score = (on + 0.35 * off) / count / mean * lean;
				if (score > bestScore) {
					bestScore = score;
					bestBpm = bpm;
					bestPhase = first + phase;
				}
			}
		}
		double period = 60 / bestBpm / hopSeconds;
		return new double[] {bestBpm, (bestPhase % period) * hopSeconds};
	}

	private static double peak(float[] onset, double position) {
		int i = (int) Math.round(position);
		double v = 0;
		for (int d = -1; d <= 1; d++) {
			if (i + d >= 0 && i + d < onset.length) {
				v = Math.max(v, onset[i + d] * (d == 0 ? 1 : 0.8));
			}
		}
		return v;
	}

	/** The drop is the beat with the biggest jump in loudness between the bars before it and the bars after it. */
	private static double findDrop(float[] energy, double hopSeconds, double phase, double beat, double length,
								   Timeline time) {
		double[] sum = new double[energy.length + 1];
		for (int i = 0; i < energy.length; i++) {
			sum[i + 1] = sum[i] + energy[i];
		}
		double best = Double.NEGATIVE_INFINITY;
		double bestTime = phase + Math.ceil((time.drop() * beat - phase) / beat) * beat;
		for (double t = phase; t < length; t += beat) {
			if (t - time.drop() * beat < -0.02) {
				continue;
			}
			if (t + (time.outro() - time.drop()) * beat > length) {
				break;
			}
			double before = average(sum, hopSeconds, t - 6 * beat, t);
			double after = average(sum, hopSeconds, t, t + 8 * beat);
			// The first beat must already be loud, otherwise a drop one beat later scores the same.
			double hit = average(sum, hopSeconds, t, t + beat) - average(sum, hopSeconds, t - beat, t);
			double score = after * 1.2 - before + 0.8 * hit;
			if (score > best) {
				best = score;
				bestTime = t;
			}
		}
		return bestTime;
	}

	private static double average(double[] sum, double hopSeconds, double from, double to) {
		int a = Math.clamp((int) Math.round(from / hopSeconds), 0, sum.length - 1);
		int b = Math.clamp((int) Math.round(to / hopSeconds), 0, sum.length - 1);
		return b > a ? (sum[b] - sum[a]) / (b - a) : 0;
	}
}

package ingameedit.audio;

import ingameedit.Timeline;

import java.util.Random;

/**
 * Generates the built-in soundtrack from scratch, so the mod ships no copyrighted audio.
 * The arrangement follows {@link Timeline}: quiet intro, drop, break, second drop, final hit.
 */
public final class Synth {
	public static final int RATE = 44100;
	public static final float BPM = 132f;

	private static final double BEAT = 60.0 / BPM;
	/** Original two-bar cowbell riff: {beat, semitones above the root}. */
	private static final double[][] RIFF = {
		{0, 12}, {0.75, 12}, {1.5, 15}, {2, 12}, {2.75, 10}, {3.5, 7},
		{4, 8}, {4.75, 8}, {5.5, 12}, {6, 10}, {6.75, 7}, {7.5, 3},
	};
	private static final double ROOT_HZ = 46.25; // F#1

	private final float[] left;
	private final float[] right;
	/** Bass and melody go here so that kicks can duck them. */
	private final float[] ducked;
	private final float[] duck;
	private final Random random = new Random(7);

	private Synth() {
		int length = (int) ((Timeline.END * BEAT + 0.5) * RATE);
		left = new float[length];
		right = new float[length];
		ducked = new float[length];
		duck = new float[length];
		java.util.Arrays.fill(duck, 1f);
	}

	public static Track create() {
		return new Synth().render();
	}

	private Track render() {
		// Intro: riff alone, getting louder, with a tick on every half beat and a riser into the drop.
		riff(0, Timeline.DROP, 0.16, 0.34);
		for (double b = 0; b < Timeline.DROP - 1; b += 0.5) {
			hat(b, 0.10, 0.03);
		}
		impact(0, 0.45);
		riser(Timeline.DROP - 4, Timeline.DROP, 0.34);
		for (double b = Timeline.DROP - 2; b < Timeline.DROP - 0.25; b += b < Timeline.DROP - 1 ? 0.5 : 0.25) {
			clap(b, 0.30);
		}

		drop(Timeline.DROP, Timeline.BREAK);

		// Break: one stab for each silhouette, then a roll back into the beat.
		impact(Timeline.BREAK, 0.5);
		for (int i = 0; i < Timeline.EVOLUTION_STEPS; i++) {
			double b = Timeline.evolutionBeat(i);
			cowbell(b, 12 + i * 2, 0.40);
			cowbell(b, 19 + i * 2, 0.24);
			kick(b, 0.55);
		}
		riser(Timeline.BREAK + 1, Timeline.SECOND_DROP, 0.30);
		for (double b = Timeline.SECOND_DROP - 1; b < Timeline.SECOND_DROP - 0.1; b += 0.125) {
			clap(b, 0.14 + 0.2 * (b - Timeline.SECOND_DROP + 1));
		}

		drop(Timeline.SECOND_DROP, Timeline.OUTRO);

		// Final hit rings out under the white flash.
		impact(Timeline.OUTRO, 0.9);
		kick(Timeline.OUTRO, 1.0);
		bass(Timeline.OUTRO, 0, 2.4, 0.5);
		cowbell(Timeline.OUTRO, 12, 0.4);

		return master();
	}

	private void drop(double from, double to) {
		riff(from, to, 0.42, 0.42);
		impact(from, 0.7);
		int[] bassNotes = {0, 0, 3, -2};
		for (double b = from; b < to - 1e-6; b++) {
			int beat = (int) Math.round(b - from);
			kick(b, 1.0);
			if (beat % 2 == 1) {
				clap(b, 0.55);
			}
			if (beat % 4 == 3) {
				kick(b + 0.5, 0.7);
			}
			int note = bassNotes[(beat / 2) % bassNotes.length];
			bass(b, note, 0.46, 0.55);
			bass(b + 0.5, note, 0.44, 0.48);
			for (int i = 0; i < 4; i++) {
				hat(b + i * 0.25, i == 2 ? 0.20 : 0.09, i == 2 ? 0.09 : 0.025);
			}
		}
	}

	private void riff(double from, double to, double startGain, double endGain) {
		for (double base = from; base < to; base += 8) {
			for (double[] note : RIFF) {
				double b = base + note[0];
				if (b < to - 1e-6) {
					cowbell(b, (int) note[1], startGain + (endGain - startGain) * (b - from) / (to - from));
				}
			}
		}
	}

	private static double hz(double semitones) {
		return ROOT_HZ * Math.pow(2, semitones / 12.0);
	}

	private static int at(double beat) {
		return (int) Math.round(beat * BEAT * RATE);
	}

	private void both(int i, double v) {
		if (i >= 0 && i < left.length) {
			left[i] += (float) v;
			right[i] += (float) v;
		}
	}

	private void kick(double beat, double gain) {
		int start = at(beat);
		int n = (int) (0.30 * RATE);
		double phase = 0;
		for (int i = 0; i < n; i++) {
			double t = i / (double) RATE;
			phase += (46 + 170 * Math.exp(-t * 38)) / RATE;
			double click = t < 0.004 ? (random.nextDouble() - 0.5) * 0.8 : 0;
			double fade = Math.min(1, (n - i) / 800.0);
			both(start + i, (Math.tanh(Math.sin(2 * Math.PI * phase) * 3.2) * Math.exp(-t * 11) * 0.85 + click) * gain * fade);
		}
		int duckLength = (int) (0.20 * RATE);
		for (int i = 0; i < duckLength && start + i < duck.length; i++) {
			float level = (float) (1 - 0.85 * gain * Math.pow(1 - i / (double) duckLength, 1.5));
			duck[start + i] = Math.min(duck[start + i], level);
		}
	}

	private void bass(double beat, int semitones, double beats, double gain) {
		int start = at(beat);
		int n = (int) (beats * BEAT * RATE);
		double phase = 0;
		for (int i = 0; i < n && start + i < ducked.length; i++) {
			double t = i / (double) RATE;
			phase += hz(semitones) * (1 + 0.5 * Math.exp(-t * 60)) / RATE;
			double env = Math.min(1, i / 120.0) * Math.min(1, (n - i) / 900.0) * Math.exp(-t * 0.9);
			double body = Math.tanh(Math.sin(2 * Math.PI * phase) * 4.5 + 0.35 * Math.sin(4 * Math.PI * phase));
			ducked[start + i] += (float) (body * env * gain * 0.62);
		}
	}

	private void cowbell(double beat, int semitones, double gain) {
		int start = at(beat);
		int n = (int) (0.42 * RATE);
		double f = hz(semitones + 24);
		double p1 = 0;
		double p2 = 0;
		double low = 0;
		for (int i = 0; i < n; i++) {
			double t = i / (double) RATE;
			p1 += f / RATE;
			p2 += f * 1.4983 / RATE;
			double raw = Math.tanh(4 * Math.sin(2 * Math.PI * p1)) + 0.75 * Math.tanh(4 * Math.sin(2 * Math.PI * p2));
			low += (raw - low) * 0.10;
			double env = Math.min(1, i / 40.0) * (0.65 * Math.exp(-t * 22) + 0.35 * Math.exp(-t * 7)) * Math.min(1, (n - i) / 600.0);
			double v = (raw - low) * env * gain * 0.55;
			add(ducked, start + i, v);
			// Short stereo echo.
			int echo = start + i + (int) (0.75 * BEAT * RATE);
			if (echo < left.length) {
				left[echo] += (float) (v * 0.22);
			}
			echo += (int) (0.012 * RATE);
			if (echo < right.length) {
				right[echo] += (float) (v * 0.22);
			}
		}
	}

	private static void add(float[] buffer, int i, double v) {
		if (i >= 0 && i < buffer.length) {
			buffer[i] += (float) v;
		}
	}

	private void clap(double beat, double gain) {
		int start = at(beat);
		int n = (int) (0.20 * RATE);
		double low = 0;
		double band = 0;
		for (int i = 0; i < n; i++) {
			double t = i / (double) RATE;
			double noise = random.nextDouble() * 2 - 1;
			low += (noise - low) * 0.45;
			band += (low - band) * 0.12;
			double burst = t < 0.03 ? 0.5 + 0.5 * Math.exp(-(t % 0.01) * 400) : 1;
			both(start + i, (low - band) * burst * Math.exp(-t * 24) * gain * 1.1);
		}
	}

	private void hat(double beat, double gain, double length) {
		int start = at(beat);
		int n = (int) (length * 4 * RATE);
		double previous = 0;
		double pan = random.nextDouble() * 0.4 - 0.2;
		for (int i = 0; i < n; i++) {
			double noise = random.nextDouble() * 2 - 1;
			double high = (noise - previous) * 0.5;
			previous = noise;
			double v = high * Math.exp(-i / (length * RATE)) * gain;
			add(left, start + i, v * (1 - pan));
			add(right, start + i, v * (1 + pan));
		}
	}

	private void riser(double from, double to, double gain) {
		int start = at(from);
		int n = at(to) - start;
		double phase = 0;
		double low = 0;
		for (int i = 0; i < n; i++) {
			double u = i / (double) n;
			double noise = random.nextDouble() * 2 - 1;
			low += (noise - low) * (0.02 + 0.6 * u * u);
			phase += (180 + 900 * u * u) / RATE;
			double v = (low * 0.8 + Math.sin(2 * Math.PI * phase) * 0.22) * u * u * gain;
			// Silence just before the drop makes it hit harder.
			both(start + i, u > 0.96 ? v * (1 - u) / 0.04 : v);
		}
	}

	private void impact(double beat, double gain) {
		int start = at(beat);
		int n = (int) (1.4 * RATE);
		double phase = 0;
		double low = 0;
		for (int i = 0; i < n; i++) {
			double t = i / (double) RATE;
			phase += (34 + 60 * Math.exp(-t * 9)) / RATE;
			double noise = random.nextDouble() * 2 - 1;
			low += (noise - low) * (0.02 + 0.4 * Math.exp(-t * 5));
			double fade = Math.min(1, (n - i) / 4000.0);
			both(start + i, (Math.sin(2 * Math.PI * phase) * Math.exp(-t * 3.5) * 0.5 + low * Math.exp(-t * 4) * 0.5) * gain * fade);
		}
	}

	private Track master() {
		int length = left.length;
		short[] pcm = new short[length * 2];
		int fade = (int) (0.4 * RATE);
		for (int i = 0; i < length; i++) {
			double mid = ducked[i] * duck[i];
			double end = Math.min(1, (length - i) / (double) fade);
			pcm[i * 2] = (short) (Math.tanh((left[i] + mid) * 1.25) * 0.89 * end * Short.MAX_VALUE);
			pcm[i * 2 + 1] = (short) (Math.tanh((right[i] + mid) * 1.25) * 0.89 * end * Short.MAX_VALUE);
		}
		return new Track(pcm, RATE, BPM);
	}
}

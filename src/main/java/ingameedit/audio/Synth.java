package ingameedit.audio;

import java.util.Arrays;
import java.util.Random;

/** Instruments and mixing for the built-in songs, all generated from scratch. Notes are MIDI numbers, times are beats. */
final class Synth {
	static final int RATE = 44100;
	private static final double TAU = 2 * Math.PI;

	private final double beat;
	private final float bpm;
	private final float[] left;
	private final float[] right;
	/** Bass and melody go here so that kicks can duck them. */
	private final float[] duckedLeft;
	private final float[] duckedRight;
	private final float[] duck;
	/** What the reverb gets. */
	private final float[] wet;
	private final Random random = new Random(7);
	/** Panorama of melodic instruments, -1 to 1. */
	double pan;
	/** How much of melodic instruments goes to the reverb. */
	double reverb;

	Synth(float bpm, double beats) {
		this.bpm = bpm;
		beat = 60.0 / bpm;
		int length = (int) ((beats * beat) * RATE);
		left = new float[length];
		right = new float[length];
		duckedLeft = new float[length];
		duckedRight = new float[length];
		duck = new float[length];
		wet = new float[length];
		Arrays.fill(duck, 1f);
	}

	static double hz(double note) {
		return 440 * Math.pow(2, (note - 69) / 12);
	}

	private int at(double beats) {
		return (int) Math.round(beats * beat * RATE);
	}

	private void both(int i, double v) {
		if (i >= 0 && i < left.length) {
			left[i] += (float) v;
			right[i] += (float) v;
		}
	}

	private void melodic(int i, double v) {
		if (i >= 0 && i < left.length) {
			duckedLeft[i] += (float) (v * Math.min(1, 1 - pan));
			duckedRight[i] += (float) (v * Math.min(1, 1 + pan));
			wet[i] += (float) (v * reverb);
		}
	}

	// ---- Drums

	void kick(double at, double gain) {
		int start = at(at);
		int n = (int) (0.30 * RATE);
		double phase = 0;
		for (int i = 0; i < n; i++) {
			double t = i / (double) RATE;
			phase += (46 + 170 * Math.exp(-t * 38)) / RATE;
			double click = t < 0.004 ? (random.nextDouble() - 0.5) * 0.8 : 0;
			double fade = Math.min(1, (n - i) / 800.0);
			both(start + i, (Math.tanh(Math.sin(TAU * phase) * 3.2) * Math.exp(-t * 11) * 0.85 + click) * gain * fade);
		}
		duck(at, gain, 0.20);
	}

	/** Soft kick for quiet songs. */
	void softKick(double at, double gain) {
		int start = at(at);
		int n = (int) (0.35 * RATE);
		double phase = 0;
		for (int i = 0; i < n; i++) {
			double t = i / (double) RATE;
			phase += (44 + 70 * Math.exp(-t * 30)) / RATE;
			both(start + i, Math.sin(TAU * phase) * Math.exp(-t * 10) * Math.min(1, i / 60.0) * Math.min(1, (n - i) / 800.0) * gain);
		}
		duck(at, gain * 0.7, 0.25);
	}

	private void duck(double at, double gain, double seconds) {
		int start = at(at);
		int length = (int) (seconds * RATE);
		for (int i = 0; i < length && start + i < duck.length; i++) {
			float level = (float) Math.max(0, 1 - 0.85 * gain * Math.pow(1 - i / (double) length, 1.5));
			duck[start + i] = Math.min(duck[start + i], level);
		}
	}

	void clap(double at, double gain) {
		int start = at(at);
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

	void snare(double at, double gain, double decay) {
		int start = at(at);
		int n = (int) (Math.min(0.5, 5 / decay) * RATE);
		double phase = 0;
		double low = 0;
		for (int i = 0; i < n; i++) {
			double t = i / (double) RATE;
			double noise = random.nextDouble() * 2 - 1;
			low += (noise - low) * 0.18;
			phase += (185 + 120 * Math.exp(-t * 60)) / RATE;
			double v = (noise - low) * Math.exp(-t * decay) * 0.62 + Math.sin(TAU * phase) * Math.exp(-t * 28) * 0.55;
			v *= gain * Math.min(1, (n - i) / 400.0);
			both(start + i, v);
			if (start + i >= 0 && start + i < wet.length) {
				wet[start + i] += (float) (v * reverb);
			}
		}
	}

	void hat(double at, double gain, double length) {
		int start = at(at);
		int n = (int) (length * 4 * RATE);
		double previous = 0;
		double side = random.nextDouble() * 0.4 - 0.2;
		for (int i = 0; i < n; i++) {
			double noise = random.nextDouble() * 2 - 1;
			double high = (noise - previous) * 0.5;
			previous = noise;
			double v = high * Math.exp(-i / (length * RATE)) * gain;
			if (start + i >= 0 && start + i < left.length) {
				left[start + i] += (float) (v * (1 - side));
				right[start + i] += (float) (v * (1 + side));
			}
		}
	}

	/** Big orchestral drum. */
	void taiko(double at, double gain) {
		int start = at(at);
		int n = (int) (0.9 * RATE);
		double phase = 0;
		double low = 0;
		for (int i = 0; i < n; i++) {
			double t = i / (double) RATE;
			phase += (58 + 62 * Math.exp(-t * 22)) / RATE;
			double noise = random.nextDouble() * 2 - 1;
			low += (noise - low) * 0.11;
			double v = (Math.tanh(1.8 * Math.sin(TAU * phase)) * Math.exp(-t * 5.5) * 0.8 + low * Math.exp(-t * 26) * 1.6)
				* gain * Math.min(1, (n - i) / 2000.0);
			both(start + i, v);
			if (start + i < wet.length) {
				wet[start + i] += (float) (v * 0.30);
			}
		}
		duck(at, gain * 0.5, 0.15);
	}

	/** Noise burst of an old game console. */
	void chipNoise(double at, double gain, double seconds, int hold) {
		int start = at(at);
		int n = (int) (seconds * RATE);
		double value = 0;
		for (int i = 0; i < n; i++) {
			if (i % hold == 0) {
				value = random.nextBoolean() ? 1 : -1;
			}
			// Volume in 16 steps, like the original chips.
			both(start + i, value * Math.ceil(15 * (1 - i / (double) n)) / 15 * gain);
		}
	}

	// ---- Bass

	void bass(double at, double note, double beats, double gain) {
		int start = at(at);
		int n = (int) (beats * beat * RATE);
		double phase = 0;
		for (int i = 0; i < n; i++) {
			double t = i / (double) RATE;
			phase += hz(note) * (1 + 0.5 * Math.exp(-t * 60)) / RATE;
			double env = Math.min(1, i / 120.0) * Math.min(1, (n - i) / 900.0) * Math.exp(-t * 0.9);
			double body = Math.tanh(Math.sin(TAU * phase) * 4.5 + 0.35 * Math.sin(2 * TAU * phase));
			melodic(start + i, body * env * gain * 0.62);
		}
	}

	/** Long 808 bass that can slide to another note. */
	void slide(double at, double from, double to, double beats, double gain) {
		int start = at(at);
		int n = (int) (beats * beat * RATE);
		double phase = 0;
		for (int i = 0; i < n; i++) {
			double t = i / (double) RATE;
			double u = Math.clamp((i / (double) n - 0.35) / 0.3, 0, 1);
			double note = from + (to - from) * u * u * (3 - 2 * u);
			phase += hz(note) * (1 + 0.8 * Math.exp(-t * 50)) / RATE;
			double env = Math.min(1, i / 100.0) * Math.min(1, (n - i) / 1500.0) * Math.exp(-t * 0.7);
			melodic(start + i, Math.tanh(Math.sin(TAU * phase) * 2.6 + 0.2 * Math.sin(3 * TAU * phase)) * env * gain * 0.7);
		}
	}

	/** Two detuned saws through a moving filter. */
	void reese(double at, double note, double beats, double gain) {
		int start = at(at);
		int n = (int) (beats * beat * RATE);
		double a = 0;
		double b = 0.3;
		double sub = 0;
		double low1 = 0;
		double low2 = 0;
		for (int i = 0; i < n; i++) {
			double t = i / (double) RATE;
			a += hz(note + 0.14) / RATE;
			b += hz(note - 0.14) / RATE;
			sub += hz(note) / RATE;
			double cutoff = 0.05 + 0.05 * (0.5 + 0.5 * Math.sin(TAU * t * 2.9));
			low1 += (saw(a) + saw(b) - low1) * cutoff;
			low2 += (low1 - low2) * cutoff;
			double env = Math.min(1, i / 200.0) * Math.min(1, (n - i) / 700.0);
			melodic(start + i, (Math.tanh(low2 * 1.8) * 0.55 + Math.sin(TAU * sub) * 0.55) * env * gain);
		}
	}

	// ---- Melody

	private static double saw(double phase) {
		return 2 * (phase - Math.floor(phase)) - 1;
	}

	void cowbell(double at, double note, double gain) {
		int start = at(at);
		int n = (int) (0.42 * RATE);
		double f = hz(note);
		double p1 = 0;
		double p2 = 0;
		double low = 0;
		for (int i = 0; i < n; i++) {
			double t = i / (double) RATE;
			p1 += f / RATE;
			p2 += f * 1.4983 / RATE;
			double raw = Math.tanh(4 * Math.sin(TAU * p1)) + 0.75 * Math.tanh(4 * Math.sin(TAU * p2));
			low += (raw - low) * 0.10;
			double env = Math.min(1, i / 40.0) * (0.65 * Math.exp(-t * 22) + 0.35 * Math.exp(-t * 7)) * Math.min(1, (n - i) / 600.0);
			double v = (raw - low) * env * gain * 0.55;
			melodic(start + i, v);
			// Short stereo echo.
			int echo = start + i + (int) (0.75 * beat * RATE);
			if (echo < left.length) {
				left[echo] += (float) (v * 0.22);
			}
			echo += (int) (0.012 * RATE);
			if (echo < right.length) {
				right[echo] += (float) (v * 0.22);
			}
		}
	}

	/** Struck string: every overtone dies away faster than the one below. */
	void piano(double at, double note, double gain) {
		int start = at(at);
		double f = hz(note);
		double slow = 1.1 + Math.max(0, note - 50) * 0.045;
		int n = (int) (Math.min(3.2, 5 / slow) * RATE);
		double[] level = {1, 0.52, 0.30, 0.17, 0.10, 0.06};
		double low = 0;
		for (int i = 0; i < n; i++) {
			double t = i / (double) RATE;
			double v = 0;
			for (int h = 1; h <= level.length; h++) {
				double pitch = f * h * (1 + 0.0004 * h * h);
				if (pitch < 9000) {
					v += level[h - 1] * Math.exp(-t * slow * (0.7 + 0.55 * h))
						* (Math.sin(TAU * pitch * t) + 0.5 * Math.sin(TAU * pitch * 1.0012 * t));
				}
			}
			double hammer = (random.nextDouble() * 2 - 1) * Math.exp(-t * 180) * 0.25;
			low += (hammer - low) * 0.2;
			melodic(start + i, (v * 0.42 + low) * Math.min(1, i / 70.0) * Math.min(1, (n - i) / 3000.0) * gain);
		}
	}

	void bell(double at, double note, double gain) {
		int start = at(at);
		double f = hz(note);
		int n = (int) (1.6 * RATE);
		for (int i = 0; i < n; i++) {
			double t = i / (double) RATE;
			double mod = Math.sin(TAU * f * 3.5 * t) * 1.6 * Math.exp(-t * 6);
			double v = Math.sin(TAU * f * t + mod) * Math.exp(-t * 3.4) + 0.25 * Math.sin(TAU * f * 2.76 * t) * Math.exp(-t * 9);
			melodic(start + i, v * Math.min(1, i / 50.0) * Math.min(1, (n - i) / 3000.0) * gain * 0.6);
		}
	}

	/** Wall of detuned saws. brightness 0 to 1. */
	void supersaw(double at, double note, double beats, double gain, double brightness) {
		int start = at(at);
		int n = (int) (beats * beat * RATE);
		double[] detune = {-0.16, -0.09, -0.03, 0.04, 0.10, 0.17};
		double[] phase = {0.1, 0.63, 0.27, 0.81, 0.44, 0.95};
		double lowLeft = 0;
		double lowRight = 0;
		double step = 0.06 + 0.5 * brightness;
		for (int i = 0; i < n; i++) {
			double l = 0;
			double r = 0;
			for (int s = 0; s < detune.length; s++) {
				phase[s] += hz(note + detune[s]) / RATE;
				double v = saw(phase[s]);
				l += s % 2 == 0 ? v : v * 0.35;
				r += s % 2 == 0 ? v * 0.35 : v;
			}
			lowLeft += (l - lowLeft) * step;
			lowRight += (r - lowRight) * step;
			double t = i / (double) RATE;
			double env = Math.min(1, i / 90.0) * Math.min(1, (n - i) / 900.0) * (0.55 + 0.45 * Math.exp(-t * 9)) * gain * 0.21;
			int to = start + i;
			if (to >= 0 && to < left.length) {
				duckedLeft[to] += (float) (lowLeft * env);
				duckedRight[to] += (float) (lowRight * env);
				wet[to] += (float) ((lowLeft + lowRight) * 0.5 * env * reverb);
			}
		}
	}

	/** Soft chord that swells in. attack and release in beats. */
	void pad(double at, double note, double beats, double gain, double attack) {
		int start = at(at);
		int n = (int) (beats * beat * RATE);
		double a = 0;
		double b = 0.37;
		double c = 0.71;
		double low1 = 0;
		double low2 = 0;
		double rise = Math.max(1, attack * beat * RATE);
		for (int i = 0; i < n; i++) {
			double t = i / (double) RATE;
			double drift = 0.03 * Math.sin(TAU * 0.6 * t);
			a += hz(note + 0.07 + drift) / RATE;
			b += hz(note - 0.07) / RATE;
			c += hz(note + 12 - drift) / RATE;
			low1 += (saw(a) + saw(b) + 0.35 * saw(c) - low1) * 0.085;
			low2 += (low1 - low2) * 0.085;
			double env = Math.min(1, i / rise) * Math.min(1, (n - i) / (0.35 * beat * RATE));
			melodic(start + i, low2 * env * gain * 0.42);
		}
	}

	/** Short bowed note. */
	void strings(double at, double note, double beats, double gain) {
		int start = at(at);
		int n = (int) (beats * beat * RATE);
		double a = 0.2;
		double b = 0.6;
		double low1 = 0;
		double low2 = 0;
		for (int i = 0; i < n; i++) {
			double t = i / (double) RATE;
			a += hz(note + 0.06) / RATE;
			b += hz(note - 0.05) / RATE;
			low1 += (saw(a) + saw(b) - low1) * 0.30;
			low2 += (low1 - low2) * 0.30;
			double env = Math.min(1, i / 260.0) * Math.min(1, (n - i) / 1400.0) * (0.45 + 0.55 * Math.exp(-t * 7));
			melodic(start + i, low2 * env * gain * 0.36);
		}
	}

	/** Brass opens up as it gets louder. */
	void brass(double at, double note, double beats, double gain) {
		int start = at(at);
		int n = (int) (beats * beat * RATE);
		double a = 0;
		double b = 0.4;
		double low1 = 0;
		double low2 = 0;
		for (int i = 0; i < n; i++) {
			double t = i / (double) RATE;
			double vibrato = 0.10 * Math.sin(TAU * 5.2 * t) * Math.min(1, t * 1.5);
			a += hz(note + 0.05 + vibrato) / RATE;
			b += hz(note - 0.05 + vibrato) / RATE;
			double env = Math.min(1, t / 0.07) * Math.min(1, (n - i) / 3000.0) * (0.75 + 0.25 * Math.exp(-t * 4));
			double open = 0.07 + 0.30 * env * env;
			low1 += (saw(a) + saw(b) - low1) * open;
			low2 += (low1 - low2) * open;
			melodic(start + i, Math.tanh(low2 * 1.3) * env * gain * 0.5);
		}
	}

	/** Square wave of an old game console. duty is the share of the high half. */
	void square(double at, double note, double beats, double gain, double duty) {
		int start = at(at);
		int n = (int) (beats * beat * RATE);
		double phase = 0;
		for (int i = 0; i < n; i++) {
			double t = i / (double) RATE;
			double vibrato = t > 0.12 ? 0.12 * Math.sin(TAU * 6 * t) : 0;
			phase += hz(note + vibrato) / RATE;
			double v = phase - Math.floor(phase) < duty ? 1 : -1;
			v -= 2 * duty - 1;
			double env = Math.ceil(15 * (0.45 + 0.55 * Math.exp(-t * 6))) / 15 * Math.min(1, (n - i) / 200.0);
			melodic(start + i, v * env * gain * 0.30);
		}
	}

	/** Triangle wave in 16 steps, the bass of old game consoles. */
	void triangle(double at, double note, double beats, double gain) {
		int start = at(at);
		int n = (int) (beats * beat * RATE);
		double phase = 0;
		for (int i = 0; i < n; i++) {
			phase += hz(note) / RATE;
			double u = phase - Math.floor(phase);
			double v = Math.round((u < 0.5 ? 4 * u - 1 : 3 - 4 * u) * 7.5) / 7.5;
			melodic(start + i, v * Math.min(1, i / 60.0) * Math.min(1, (n - i) / 300.0) * gain * 0.6);
		}
	}

	// ---- Effects

	void riser(double from, double to, double gain) {
		int start = at(from);
		int n = at(to) - start;
		double phase = 0;
		double low = 0;
		for (int i = 0; i < n; i++) {
			double u = i / (double) n;
			double noise = random.nextDouble() * 2 - 1;
			low += (noise - low) * (0.02 + 0.6 * u * u);
			phase += (180 + 900 * u * u) / RATE;
			double v = (low * 0.8 + Math.sin(TAU * phase) * 0.22) * u * u * gain;
			// Silence just before the drop makes it hit harder.
			both(start + i, u > 0.96 ? v * (1 - u) / 0.04 : v);
		}
	}

	void impact(double at, double gain) {
		int start = at(at);
		int n = (int) (1.4 * RATE);
		double phase = 0;
		double low = 0;
		for (int i = 0; i < n; i++) {
			double t = i / (double) RATE;
			phase += (34 + 60 * Math.exp(-t * 9)) / RATE;
			double noise = random.nextDouble() * 2 - 1;
			low += (noise - low) * (0.02 + 0.4 * Math.exp(-t * 5));
			double fade = Math.min(1, (n - i) / 4000.0);
			both(start + i, (Math.sin(TAU * phase) * Math.exp(-t * 3.5) * 0.5 + low * Math.exp(-t * 4) * 0.5) * gain * fade);
		}
	}

	/** Quiet noise and clicks of an old record. */
	void crackle(double from, double to, double gain) {
		double low = 0;
		double click = 0;
		for (int i = at(from); i < at(to) && i < left.length; i++) {
			double noise = random.nextDouble() * 2 - 1;
			low += (noise - low) * 0.12;
			if (random.nextInt(RATE / 9) == 0) {
				click = (random.nextDouble() - 0.5) * 3;
			}
			click *= 0.86;
			both(i, (low * 0.35 + click) * gain);
		}
	}

	// ---- Mixing

	/** Four combs and two all-passes per side. seconds is roughly how long the room rings. */
	private void room(double seconds, double level) {
		int[] combs = {1557, 1617, 1491, 1422};
		int[] passes = {225, 556};
		for (int side = 0; side < 2; side++) {
			float[] sum = new float[wet.length];
			for (int length : combs) {
				int size = length + side * 23;
				double feedback = Math.pow(0.001, size / (seconds * RATE));
				float[] ring = new float[size];
				double damped = 0;
				for (int i = 0; i < wet.length; i++) {
					float out = ring[i % size];
					damped += (out - damped) * 0.55;
					ring[i % size] = (float) (wet[i] + damped * feedback);
					sum[i] += out * 0.25f;
				}
			}
			for (int length : passes) {
				int size = length + side * 23;
				float[] ring = new float[size];
				for (int i = 0; i < sum.length; i++) {
					float old = ring[i % size];
					float in = sum[i];
					ring[i % size] = in + old * 0.5f;
					sum[i] = old - in * 0.5f;
				}
			}
			float[] to = side == 0 ? left : right;
			for (int i = 0; i < sum.length; i++) {
				to[i] += (float) (sum[i] * level);
			}
		}
	}

	/**
	 * @param room    seconds of reverb, 0 = none
	 * @param warmth  0 = full brightness, close to 1 = muffled
	 * @param from    the loudest part, which every song brings to the same level
	 */
	Track master(double room, double warmth, double from, double to) {
		if (room > 0) {
			room(room, 0.9);
		}
		int length = left.length;
		double energy = 0;
		int first = at(from);
		int until = Math.min(length, at(to));
		double warmLeft = 0;
		double warmRight = 0;
		for (int i = 0; i < length; i++) {
			double l = left[i] + duckedLeft[i] * duck[i];
			double r = right[i] + duckedRight[i] * duck[i];
			warmLeft += (l - warmLeft) * (1 - warmth);
			warmRight += (r - warmRight) * (1 - warmth);
			left[i] = (float) warmLeft;
			right[i] = (float) warmRight;
			if (i >= first && i < until) {
				energy += (warmLeft * warmLeft + warmRight * warmRight) / 2;
			}
		}
		double drive = 0.52 / Math.sqrt(energy / Math.max(1, until - first) + 1e-9);
		short[] pcm = new short[length * 2];
		int fade = (int) (0.4 * RATE);
		for (int i = 0; i < length; i++) {
			double end = Math.min(1, (length - i) / (double) fade);
			pcm[i * 2] = (short) (Math.tanh(left[i] * drive) * 0.89 * end * Short.MAX_VALUE);
			pcm[i * 2 + 1] = (short) (Math.tanh(right[i] * drive) * 0.89 * end * Short.MAX_VALUE);
		}
		return new Track(pcm, RATE, bpm);
	}
}

package ingameedit.audio;

import ingameedit.Style;
import ingameedit.Timeline;

/**
 * The built-in songs, one for each style. All of them are original and follow the style's {@link Timeline}:
 * intro, drop, break, second drop, final hit. That way the mod ships no copyrighted audio.
 */
public final class Songs {
	private final Timeline time;
	private final Synth s;

	private Songs(Style style) {
		time = style.timeline;
		s = new Synth(style.bpm, time.end());
	}

	public static Track create(Style style) {
		Songs song = new Songs(style);
		return switch (style) {
			case PHONK -> song.phonk();
			case HYPER -> song.hyper();
			case EPIC -> song.epic();
			case MIDNIGHT -> song.midnight();
			case DRILL -> song.drill();
			case ARCADE -> song.arcade();
		};
	}

	/** Something that plays from one beat to another. The second drop may add more. */
	private interface Part {
		void play(double from, double to, boolean second);
	}

	private void drops(Part part) {
		part.play(time.drop(), time.pause(), false);
		part.play(time.secondDrop(), time.outro(), true);
	}

	/** Plays {beat, note, beats} triples again and again, starting at from. */
	private interface Note {
		void play(double beat, double note, double beats, double progress);
	}

	private static void loop(double[][] notes, double length, double from, double to, Note note) {
		for (double base = from; base < to; base += length) {
			for (double[] n : notes) {
				double b = base + n[0];
				if (b >= to - 1e-6) {
					break;
				}
				note.play(b, n[1], n.length > 2 ? Math.min(n[2], to - b) : 0.5, (b - from) / (to - from));
			}
		}
	}

	/** Hits that get closer together and louder, ending at to. */
	private void roll(double from, double to, double gain, boolean clap) {
		for (double b = from; b < to - 0.1; b += b < from + (to - from) / 2 ? 0.25 : 0.125) {
			double g = gain * (0.35 + 0.65 * (b - from) / (to - from));
			if (clap) {
				s.clap(b, g);
			} else {
				s.snare(b, g, 26);
			}
		}
	}

	// ---- Cowbells over a distorted bass, F sharp minor.

	private static final double[][] COWBELLS = {
		{0, 66}, {0.75, 66}, {1.5, 69}, {2, 66}, {2.75, 64}, {3.5, 61},
		{4, 62}, {4.75, 62}, {5.5, 66}, {6, 64}, {6.75, 61}, {7.5, 57},
	};

	private Track phonk() {
		double drop = time.drop();
		loop(COWBELLS, 8, 0, drop, (b, n, l, p) -> s.cowbell(b, n, 0.16 + 0.18 * p));
		for (double b = 0; b < drop - 1; b += 0.5) {
			s.hat(b, 0.10, 0.03);
		}
		s.impact(0, 0.45);
		s.riser(drop - 4, drop, 0.34);
		for (double b = drop - 2; b < drop - 0.25; b += b < drop - 1 ? 0.5 : 0.25) {
			s.clap(b, 0.30);
		}
		drops((from, to, second) -> {
			loop(COWBELLS, 8, from, to, (b, n, l, p) -> s.cowbell(b, n, 0.42));
			s.impact(from, 0.7);
			int[] bass = {30, 30, 33, 28};
			for (double b = from; b < to - 1e-6; b++) {
				int beat = (int) Math.round(b - from);
				s.kick(b, 1.0);
				if (beat % 2 == 1) {
					s.clap(b, 0.55);
				}
				if (beat % 4 == 3) {
					s.kick(b + 0.5, 0.7);
				}
				int note = bass[beat / 2 % bass.length];
				s.bass(b, note, 0.46, 0.55);
				s.bass(b + 0.5, note, 0.44, 0.48);
				for (int i = 0; i < 4; i++) {
					s.hat(b + i * 0.25, i == 2 ? 0.20 : 0.09, i == 2 ? 0.09 : 0.025);
				}
			}
		});
		s.impact(time.pause(), 0.5);
		for (int i = 0; i < Timeline.EVOLUTION_STEPS; i++) {
			double b = time.evolutionBeat(i);
			s.cowbell(b, 66 + i * 2, 0.40);
			s.cowbell(b, 73 + i * 2, 0.24);
			s.kick(b, 0.55);
		}
		s.riser(time.pause() + 1, time.secondDrop(), 0.30);
		roll(time.secondDrop() - 1, time.secondDrop(), 0.34, true);
		s.impact(time.outro(), 0.9);
		s.kick(time.outro(), 1.0);
		s.bass(time.outro(), 30, 2.4, 0.5);
		s.cowbell(time.outro(), 66, 0.4);
		return s.master(0, 0, drop, time.pause());
	}

	// ---- Very fast drums under bright synths, E minor.

	private static final double[][] HYPER_LEAD = {
		{0, 76, 0.7}, {0.75, 79, 0.7}, {1.5, 83, 0.9}, {2.5, 81, 0.45}, {3, 79, 0.45}, {3.5, 78, 0.45},
		{4, 79, 0.7}, {4.75, 76, 0.7}, {5.5, 84, 0.9}, {6.5, 83, 0.45}, {7, 79, 0.45}, {7.5, 76, 0.45},
		{8, 74, 0.7}, {8.75, 79, 0.7}, {9.5, 83, 0.9}, {10.5, 86, 0.45}, {11, 83, 0.45}, {11.5, 79, 0.45},
		{12, 78, 0.7}, {12.75, 81, 0.7}, {13.5, 86, 0.9}, {14.5, 81, 0.45}, {15, 79, 0.45}, {15.5, 78, 0.45},
	};
	private static final int[][] HYPER_CHORDS = {{40, 64, 67, 71}, {36, 64, 67, 72}, {43, 62, 67, 71}, {38, 62, 66, 69}};

	private Track hyper() {
		double drop = time.drop();
		s.reverb = 0.25;
		for (double b = 0; b < drop - 0.6; b += 0.5) {
			int[] chord = HYPER_CHORDS[(int) (b / 4) % 4];
			int step = (int) Math.round(b * 2);
			s.pan = step % 2 == 0 ? -0.4 : 0.4;
			s.supersaw(b, chord[1 + step % 3] + (step % 4 == 3 ? 24 : 12), 0.4, 0.22 + 0.28 * b / drop, 0.1 + 0.7 * b / drop);
		}
		s.pan = 0;
		s.impact(0, 0.4);
		for (double b = 4; b < 8; b++) {
			s.kick(b, 0.6);
		}
		s.riser(4, drop, 0.36);
		roll(8, drop, 0.42, false);
		drops((from, to, second) -> {
			s.impact(from, 0.7);
			loop(HYPER_LEAD, 16, from, to, (b, n, l, p) -> {
				s.supersaw(b, n, l, 0.55, 0.85);
				if (second) {
					s.supersaw(b, n + 12, l, 0.22, 0.9);
				}
			});
			for (double b = from; b < to - 1e-6; b += 4) {
				int[] chord = HYPER_CHORDS[(int) Math.round((b - from) / 4) % 4];
				double left = to - b;
				for (int i = 1; i < chord.length; i++) {
					s.pad(b, chord[i], Math.min(4, left), 0.30, 0.1);
				}
				s.reverb = 0;
				s.reese(b, chord[0] - 12, 1.4, 0.75);
				s.reese(b + 1.5, chord[0] - 12, 0.45, 0.7);
				if (left > 2) {
					s.reese(b + 2, chord[0], 0.45, 0.6);
					s.reese(b + 2.5, chord[0] - 12, 1.4, 0.75);
				}
				s.kick(b, 0.95);
				s.reverb = 0.12;
				s.snare(b + 1, 0.75, 17);
				if (left > 2) {
					s.kick(b + 2.5, 0.9);
					s.snare(b + 3, 0.75, 17);
					s.snare(b + 1.75, 0.16, 30);
					s.snare(b + 3.75, 0.2, 30);
				}
				s.reverb = 0.25;
				for (double h = 0; h < Math.min(4, left); h += 0.5) {
					s.hat(b + h, h % 1 == 0.5 ? 0.20 : 0.11, 0.03);
				}
			}
		});
		s.impact(time.pause(), 0.5);
		for (int i = 0; i < Timeline.EVOLUTION_STEPS; i++) {
			double b = time.evolutionBeat(i);
			int[] notes = {64, 67, 71, 76, 83};
			s.supersaw(b, notes[i], 0.6, 0.5, 0.7);
			s.supersaw(b, notes[i] + 12, 0.6, 0.35, 0.8);
			s.kick(b, 0.6);
		}
		s.riser(time.pause() + 1, time.secondDrop(), 0.34);
		roll(time.secondDrop() - 2, time.secondDrop(), 0.4, false);
		s.impact(time.outro(), 0.9);
		s.kick(time.outro(), 1);
		for (int note : new int[] {40, 64, 67, 71, 76, 83}) {
			s.supersaw(time.outro(), note, 3.2, 0.45, 0.7);
		}
		return s.master(1.3, 0, drop, time.pause());
	}

	// ---- Film trailer: big drums, strings and brass, D minor.

	private static final int[][] EPIC_CHORDS = {{38, 50, 57, 62, 65}, {34, 50, 53, 58, 65}, {41, 53, 57, 60, 65}, {36, 52, 55, 60, 64}};
	private static final double[][] EPIC_HORN = {
		{0, 69, 2}, {2, 74, 1}, {3, 72, 1}, {4, 70, 3}, {7, 69, 1}, {8, 72, 2}, {10, 77, 1}, {11, 76, 1}, {12, 76, 2}, {14, 74, 1}, {15, 72, 1},
	};

	private void ostinato(double from, double to, double startGain, double endGain, double base) {
		int[] steps = {0, 0, 3, 0, 4, 0, 3, 2};
		for (double b = from; b < to - 1e-6; b += 0.25) {
			int[] chord = EPIC_CHORDS[(int) ((b - base) / 4 + 100) % 4];
			int step = (int) Math.round((b - base) * 4 + 800) % 8;
			int note = steps[step] == 0 ? chord[1] : chord[steps[step]];
			double gain = startGain + (endGain - startGain) * (b - from) / (to - from);
			s.pan = -0.25;
			s.strings(b, note + 12, 0.24, gain * (step % 4 == 0 ? 1.25 : 0.85));
			s.pan = 0.25;
			s.strings(b, note, 0.24, gain * 0.9);
			s.pan = 0;
		}
	}

	private Track epic() {
		double drop = time.drop();
		s.reverb = 0.5;
		for (int note : new int[] {38, 45, 50}) {
			s.pad(0, note, drop - 0.3, 0.26, 2.5);
		}
		double[][] piano = {{0, 74}, {1, 69}, {2, 77}, {3, 76}, {4, 74}, {5, 69}, {6, 72}, {6.5, 74}};
		for (double[] n : piano) {
			s.piano(n[0], n[1], 0.42);
		}
		s.taiko(0, 0.7);
		s.taiko(0.4, 0.4);
		s.taiko(4, 0.7);
		s.taiko(4.4, 0.4);
		ostinato(4, drop - 0.5, 0.05, 0.4, 4);
		s.riser(3, drop, 0.30);
		s.taiko(7, 0.6);
		s.taiko(7.25, 0.7);
		s.taiko(7.5, 0.8);
		drops((from, to, second) -> {
			s.impact(from, 0.9);
			ostinato(from, to, 0.42, 0.5, from);
			loop(EPIC_HORN, 16, from, to, (b, n, l, p) -> {
				s.brass(b, n - 12, l * 0.97, 0.70);
				if (second) {
					s.brass(b, n, l * 0.97, 0.42);
				}
			});
			for (double b = from; b < to - 1e-6; b += 4) {
				int[] chord = EPIC_CHORDS[(int) Math.round((b - from) / 4) % 4];
				double length = Math.min(4, to - b);
				for (int i = 0; i < chord.length; i++) {
					s.brass(b, chord[i], length * 0.92, i == 0 ? 0.42 : 0.20);
					s.pad(b, chord[i] + 12, length, 0.18, 0.3);
				}
				double[][] drums = {{0, 1}, {0.75, 0.6}, {1.5, 0.8}, {2, 0.95}, {2.5, 0.45}, {3, 0.8}, {3.25, 0.5}, {3.5, 0.65}, {3.75, 0.7}};
				for (double[] d : drums) {
					if (d[0] < length) {
						s.taiko(b + d[0], d[1]);
					}
				}
				for (double h = 1; h < length; h += 2) {
					s.snare(b + h, 0.45, 12);
					if (second) {
						s.snare(b + h + 0.5, 0.2, 18);
						s.snare(b + h + 0.75, 0.25, 18);
					}
				}
			}
		});
		double pause = time.pause();
		s.impact(pause, 0.6);
		for (int note : new int[] {46, 53, 58, 62}) {
			s.pad(pause, note, 3.8, 0.3, 0.8);
		}
		for (double[] n : new double[][] {{0, 77}, {1, 74}, {2, 70}, {3, 69}}) {
			s.piano(pause + n[0], n[1], 0.55);
		}
		s.riser(pause + 1, time.secondDrop(), 0.32);
		for (double b = time.secondDrop() - 1; b < time.secondDrop() - 0.1; b += 0.25) {
			s.taiko(b, 0.5 + 0.4 * (b - time.secondDrop() + 1));
		}
		double outro = time.outro();
		s.impact(outro, 1);
		s.taiko(outro, 1);
		for (int note : new int[] {38, 50, 57, 62, 66, 69}) {
			s.brass(outro, note, 2.4, 0.45);
			s.pad(outro, note, 2.8, 0.4, 0.05);
		}
		return s.master(2.6, 0, drop, pause);
	}

	// ---- Slow piano with a dusty beat, A minor.

	private static final int[][] NIGHT_CHORDS = {{41, 60, 64, 69}, {40, 59, 62, 67}, {38, 57, 60, 65}, {33, 55, 60, 64}};
	private static final double[][] NIGHT_MELODY = {
		{0, 76, 1.5}, {1.5, 72, 0.5}, {2, 69, 1}, {3, 72, 1}, {4, 71, 2}, {6, 67, 1}, {7, 71, 1},
		{8, 69, 1.5}, {9.5, 72, 0.5}, {10, 77, 1}, {11, 76, 1}, {12, 72, 3}, {15, 76, 1},
	};

	private void nightChords(double from, double to, double gain) {
		for (double b = from; b < to - 1e-6; b += 4) {
			int[] chord = NIGHT_CHORDS[(int) Math.round((b - from) / 4) % 4];
			for (int i = 0; i < chord.length; i++) {
				s.pan = i * 0.2 - 0.3;
				// Not quite together, like a hand on the keys.
				s.piano(b + i * 0.03, chord[i], gain * (i == 0 ? 1.1 : 0.8));
				if (i > 0 && b + 2.5 < to) {
					s.piano(b + 2.5 + i * 0.02, chord[i], gain * 0.55);
				}
			}
			s.pan = 0;
		}
	}

	private Track midnight() {
		double drop = time.drop();
		s.crackle(0, time.outro() + 2, 0.045);
		s.reverb = 0.45;
		nightChords(0, drop, 0.42);
		loop(NIGHT_MELODY, 16, 0, drop, (b, n, l, p) -> s.bell(b, n + 12, 0.10 + 0.08 * p));
		s.riser(drop - 2, drop, 0.10);
		drops((from, to, second) -> {
			nightChords(from, to, 0.46);
			loop(NIGHT_MELODY, 16, from, to, (b, n, l, p) -> {
				s.piano(b, n, 0.62);
				s.bell(b, n + 12, second ? 0.20 : 0.09);
			});
			for (double b = from; b < to - 1e-6; b += 4) {
				int[] chord = NIGHT_CHORDS[(int) Math.round((b - from) / 4) % 4];
				double length = Math.min(4, to - b);
				for (int i = 1; i < chord.length; i++) {
					s.pad(b, chord[i], length, 0.34, 0.6);
				}
				s.reverb = 0;
				s.triangle(b, chord[0], 1.6, 0.62);
				if (length > 2) {
					s.triangle(b + 2.5, chord[0], 1.3, 0.55);
					s.softKick(b + 2.58, 0.75);
				}
				s.softKick(b, 0.95);
				s.reverb = 0.18;
				for (double h = 1; h < length; h += 2) {
					s.snare(b + h, 0.40, 20);
				}
				s.reverb = 0.45;
				for (double h = 0; h < length; h++) {
					s.hat(b + h, 0.10, 0.03);
					s.hat(b + h + 0.58, 0.07, 0.025); // Swing.
				}
			}
		});
		double pause = time.pause();
		for (double[] n : new double[][] {{0, 72}, {0, 65}, {0, 41}, {1.5, 76}, {2, 77}, {3, 79}, {3.5, 76}}) {
			s.piano(pause + n[0], n[1], 0.6);
		}
		s.riser(pause + 2, time.secondDrop(), 0.10);
		double outro = time.outro();
		s.softKick(outro, 1);
		for (int note : new int[] {33, 57, 60, 64, 71, 76}) {
			s.piano(outro + (note - 33) * 0.004, note, 0.55);
			s.pad(outro, note + 12, 2.8, 0.14, 0.2);
		}
		return s.master(2.2, 0.55, drop, pause);
	}

	// ---- Sliding bass, restless hats and a dark bell, C sharp minor.

	private static final double[][] DRILL_BELL = {
		{0, 80}, {0.75, 76}, {1.5, 73}, {2.5, 81}, {3, 80}, {4, 76}, {4.75, 75}, {5.5, 72}, {6.5, 73}, {7.25, 76},
	};

	private Track drill() {
		double drop = time.drop();
		s.reverb = 0.35;
		loop(DRILL_BELL, 8, 0, drop, (b, n, l, p) -> {
			s.bell(b, n, 0.40 + 0.2 * p);
			s.piano(b, n - 12, 0.30);
		});
		s.pad(0, 49, drop - 0.2, 0.4, 2);
		s.pad(0, 56, drop - 0.2, 0.3, 3);
		s.impact(0, 0.5);
		for (double b = 4; b < drop - 1; b += 0.75) {
			s.hat(b, 0.14, 0.02);
		}
		s.riser(3, drop, 0.32);
		s.slide(drop - 1, 49, 37, 0.9, 0.6);
		drops((from, to, second) -> {
			s.impact(from, 0.8);
			loop(DRILL_BELL, 8, from, to, (b, n, l, p) -> {
				s.bell(b, n, 0.42);
				s.piano(b, n - 12, 0.40);
				if (second) {
					s.strings(b, n - 24, 0.45, 0.4);
				}
			});
			for (double b = from; b < to - 1e-6; b += 8) {
				double length = to - b;
				s.reverb = 0;
				double[][] bass = {{0, 37, 37, 1.4}, {1.5, 37, 37, 1.1}, {2.75, 37, 49, 1.2}, {4, 33, 33, 1.4}, {5.5, 33, 45, 0.7}, {6.25, 32, 44, 1.6}};
				for (double[] n : bass) {
					if (n[0] < length) {
						s.kick(b + n[0], 0.95);
						s.slide(b + n[0], n[1], n[2], Math.min(n[3], length - n[0]), 0.95);
					}
				}
				s.reverb = 0.15;
				for (double at : new double[] {2, 7}) {
					if (at < length) {
						s.snare(b + at, 0.75, 16);
						s.clap(b + at, 0.45);
					}
				}
				s.reverb = 0.35;
				for (double h : new double[] {0, 0.75, 1.5, 2, 2.75, 3.5, 3.667, 3.833, 4, 4.75, 5.5, 6, 6.75, 7.25, 7.5, 7.625, 7.75, 7.875}) {
					if (h < length) {
						s.hat(b + h, h == 3.5 || h == 7.5 ? 0.24 : 0.17, 0.02);
					}
				}
				if (length > 5) {
					s.hat(b + 5, 0.16, 0.10);
				}
			}
		});
		double pause = time.pause();
		s.impact(pause, 0.6);
		for (double[] n : new double[][] {{0, 73}, {0.75, 76}, {1.5, 80}, {2.25, 81}, {3, 84}}) {
			s.bell(pause + n[0], n[1], 0.6);
			s.piano(pause + n[0], n[1] - 12, 0.5);
			s.kick(pause + n[0], 0.5);
		}
		s.riser(pause + 1, time.secondDrop(), 0.32);
		s.slide(time.secondDrop() - 1, 37, 49, 0.9, 0.5);
		double outro = time.outro();
		s.impact(outro, 1);
		s.kick(outro, 1);
		s.slide(outro, 49, 25, 3.2, 0.9);
		s.bell(outro, 73, 0.6);
		s.bell(outro, 80, 0.4);
		return s.master(1.8, 0, drop, pause);
	}

	// ---- Old game console, A minor.

	private static final double[][] ARCADE_LEAD = {
		{0, 81}, {0.5, 84}, {1, 88, 1}, {2, 86}, {2.5, 84}, {3, 83}, {3.5, 84},
		{4, 81}, {4.5, 84}, {5, 89, 1}, {6, 88}, {6.5, 86}, {7, 84}, {7.5, 81},
		{8, 79}, {8.5, 84}, {9, 88, 1}, {10, 91, 1}, {11, 88}, {11.5, 86},
		{12, 83}, {12.5, 86}, {13, 91, 1}, {14, 89}, {14.5, 88}, {15, 86}, {15.5, 83},
	};
	private static final int[][] ARCADE_CHORDS = {{45, 69, 72, 76}, {41, 65, 69, 72}, {48, 67, 72, 76}, {43, 67, 71, 74}};

	private void arpeggio(double from, double to, double base, double startGain, double endGain) {
		for (double b = from; b < to - 1e-6; b += 0.25) {
			int[] chord = ARCADE_CHORDS[(int) ((b - base) / 4) % 4];
			int step = (int) Math.round((b - base) * 4);
			s.pan = step % 2 == 0 ? -0.35 : 0.35;
			s.square(b, chord[1 + step % 3], 0.22, startGain + (endGain - startGain) * (b - from) / (to - from), 0.125);
		}
		s.pan = 0;
	}

	private Track arcade() {
		double drop = time.drop();
		// A coin drops in.
		s.square(0, 83, 0.2, 0.7, 0.5);
		s.square(0.2, 88, 1.2, 0.7, 0.5);
		arpeggio(2, drop - 0.5, 0, 0.2, 0.6);
		for (double b = 2; b < drop - 1; b++) {
			s.triangle(b, 45, 0.4, 0.7);
			s.chipNoise(b + 0.5, 0.10, 0.04, 1);
		}
		for (int i = 0; i < 8; i++) {
			s.square(drop - 1 + i * 0.125, 69 + i * 2, 0.12, 0.6, 0.25);
		}
		drops((from, to, second) -> {
			loop(ARCADE_LEAD, 16, from, to, (b, n, l, p) -> {
				s.square(b, n, l * 0.95, 0.85, 0.25);
				if (second) {
					s.pan = 0.4;
					s.square(b, n - 12, l * 0.95, 0.4, 0.5);
					s.pan = 0;
				}
			});
			arpeggio(from, to, from, 0.42, 0.42);
			for (double b = from; b < to - 1e-6; b += 0.5) {
				int half = (int) Math.round((b - from) * 2);
				int root = ARCADE_CHORDS[half / 8 % 4][0];
				s.triangle(b, root - 12 + (half % 2) * 12, 0.45, 1.0);
				if (half % 4 == 0 || half % 8 == 5) {
					s.kick(b, 0.8);
				} else if (half % 4 == 2) {
					s.chipNoise(b, 0.42, 0.14, 5);
				}
				s.chipNoise(b + 0.25, 0.08, 0.03, 1);
				s.chipNoise(b, 0.12, 0.03, 1);
			}
		});
		double pause = time.pause();
		for (int i = 0; i < Timeline.EVOLUTION_STEPS; i++) {
			double b = time.evolutionBeat(i);
			int[] notes = {69, 72, 76, 81, 88};
			s.square(b, notes[i], 0.5, 0.8, 0.5);
			s.square(b, notes[i] - 12, 0.5, 0.5, 0.25);
			s.kick(b, 0.7);
		}
		for (int i = 0; i < 4; i++) {
			s.chipNoise(time.secondDrop() - 1 + i * 0.25, 0.25 + 0.05 * i, 0.08, 4);
		}
		// Victory fanfare.
		double outro = time.outro();
		s.kick(outro, 1);
		s.chipNoise(outro, 0.35, 0.5, 9);
		double[][] fanfare = {{0, 72}, {0.33, 76}, {0.67, 79}, {1, 84, 2.4}};
		for (double[] n : fanfare) {
			double length = n.length > 2 ? n[2] : 0.3;
			s.square(outro + n[0], n[1], length, 0.8, 0.25);
			s.square(outro + n[0], n[1] - 5, length, 0.5, 0.5);
		}
		s.triangle(outro, 48, 3, 0.9);
		return s.master(0, 0, drop, pause);
	}
}

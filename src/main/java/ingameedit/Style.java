package ingameedit;

import java.util.Locale;

/** The kinds of edits to choose from. Each has its own song, cuts, colours and phrases. */
public enum Style {
	PHONK(0xFFB03CFF, 132, Timeline.of(8, new double[] {2, 2, 2, 2, 2, 2}, 4, new double[] {2, 1, 1, 2, 1, 1, 2}, 3.5)) {
		@Override
		void look() {
		}
	},
	HYPER(0xFFFF4FC3, 174, Timeline.of(12, new double[] {2, 2, 1, 1, 2, 2, 1, 1, 2, 2}, 4,
		new double[] {2, 1, 1, 2, 2, 1, 1, 1, 1, 2, 2}, 4.5)) {
		@Override
		void look() {
			intro = Intro.WORDS;
			tints = new int[] {0x35F2FF, 0xFF4FC3, 0, 0x7A5CFF, 0xFFE14A, 0};
			saturation = 1.7f;
			brightness = 1.12f;
			nearGlow = 0.55f;
			wideGlow = 0.42f;
			chroma = 2.2f;
			shake = 1.3f;
			colors(0xFF7DF9FF, 0xFFFF4FC3, 0xFFFFF36B, 0xFFFF3FA0);
			nameFront = 0xFF35F2FF;
			nameSide = 0xFFFF4FC3;
		}
	},
	EPIC(0xFFFFB347, 90, Timeline.of(8, new double[] {4, 2, 2, 4}, 4, new double[] {2, 2, 1, 1, 2, 4}, 3)) {
		@Override
		void look() {
			intro = Intro.TITLE;
			pause = Pause.WORDS;
			tints = new int[] {0xFFC27A, 0, 0x7FD6E8};
			tintStrength = 0.45f;
			saturation = 1.12f;
			contrast = 1.28f;
			brightness = 0.98f;
			nearGlow = 0.30f;
			wideGlow = 0.28f;
			chroma = 0.35f;
			whip = 0.45f;
			shake = 0.55f;
			punch = 0.55f;
			flash = 0.6f;
			inverts = false;
			mirrors = false;
			bars = 0.115f;
			split = 0.75f;
			grain = 0.045f;
			colors(0xFFFFF3DC, 0xFFC79A55, 0xFFFFD27A, 0xFFB0611A);
			nameFront = 0xFFFFE6B8;
			nameSide = 0xFFC07A2C;
		}
	},
	MIDNIGHT(0xFF7C8CFF, 84, Timeline.of(8, new double[] {4, 4, 2, 2}, 4, new double[] {4, 2, 2, 4}, 3)) {
		@Override
		void look() {
			intro = Intro.TITLE;
			pause = Pause.WORDS;
			tints = new int[] {0x8E9BFF};
			tintStrength = 0.35f;
			baseTint = 0.38f;
			saturation = 0.62f;
			contrast = 1.05f;
			brightness = 1.0f;
			nearGlow = 0.50f;
			wideGlow = 0.62f;
			chroma = 0.9f;
			whip = 0.25f;
			shake = 0.12f;
			punch = 0.25f;
			flash = 0.45f;
			inverts = false;
			scanlines = 0.16f;
			grain = 0.085f;
			colors(0xFFF1F0FF, 0xFFA9A6E8, 0xFFFFD9F0, 0xFFC08BD8);
			nameFront = 0xFFE6E4FF;
			nameSide = 0xFF6E6AD8;
		}
	},
	DRILL(0xFFFF3B3B, 142, Timeline.of(8, new double[] {2, 2, 2, 1, 1, 2, 2}, 4, new double[] {2, 1, 1, 2, 1, 1, 2, 2}, 4)) {
		@Override
		void look() {
			pause = Pause.WORDS;
			tints = new int[] {0xFF2030, 0, 0xFFFFFF, 0xFF2030};
			saturation = 0.55f;
			contrast = 1.42f;
			brightness = 1.0f;
			nearGlow = 0.34f;
			wideGlow = 0.22f;
			chroma = 1.5f;
			shake = 2.0f;
			punch = 1.35f;
			colors(0xFFFFFFFF, 0xFF9A9AA2, 0xFFFF2A2A, 0xFF700008);
			nameFront = 0xFFFF2A2A;
			nameSide = 0xFF7A0008;
		}
	},
	ARCADE(0xFF6BE04A, 150, Timeline.of(8, new double[] {2, 2, 2, 2, 1, 1, 2}, 4, new double[] {2, 2, 1, 1, 2, 1, 1, 2}, 4)) {
		@Override
		void look() {
			intro = Intro.WORDS;
			tints = new int[] {0x6BE04A, 0xFFD23C, 0x3CB8FF, 0xFF4A6B};
			tintStrength = 0.8f;
			saturation = 1.6f;
			contrast = 1.2f;
			nearGlow = 0.30f;
			wideGlow = 0.20f;
			chroma = 0.6f;
			pixels = 120;
			scanlines = 0.10f;
			colors(0xFFFFF36B, 0xFFFF9A1F, 0xFF7CFF5A, 0xFF1F9A3A);
			nameFront = 0xFFFFE14A;
			nameSide = 0xFFFF6A1F;
		}
	};

	/** ITEMS: glowing silhouettes. WORDS: big words on the beat. TITLE: a slow, dark shot with the name over it. */
	enum Intro {
		ITEMS, WORDS, TITLE
	}

	/** EVOLUTION: tools line up on white. WORDS: big words over a dark still. */
	enum Pause {
		EVOLUTION, WORDS
	}

	/** Colour of this style in menus. */
	public final int color;
	public final float bpm;
	public final Timeline timeline;

	// The look of the clips. The defaults are those of PHONK.
	Intro intro = Intro.ITEMS;
	Pause pause = Pause.EVOLUTION;
	/** Colours that a cut starts with. 0 = burn in from white instead. */
	int[] tints = {0xE040FF, 0, 0x9BFF3C, 0xFF2030, 0, 0xFF7A10};
	float tintStrength = 1;
	/** How much of the first tint always stays. */
	float baseTint;
	float saturation = 1.45f;
	float contrast = 1.16f;
	float brightness = 1.06f;
	float nearGlow = 0.42f;
	float wideGlow = 0.30f;
	float grain = 0.035f;
	/** Strength of colour fringes, moving cuts, shaking, zooms on the hit and flashes. */
	float chroma = 1;
	float whip = 1;
	float shake = 1;
	float punch = 1;
	float flash = 1;
	boolean inverts = true;
	/** Whether a clip that is shown again may be mirrored. */
	boolean mirrors = true;
	/** Height of the black bars at the top and bottom. */
	float bars;
	float scanlines;
	/** Teal shadows and orange highlights. */
	float split;
	/** Rows of big pixels, 0 = off. */
	float pixels;
	int wordTop = 0xFFFFFFFF;
	int wordBottom = 0xFF8C8C98;
	int hitTop = 0xFFFF3B3B;
	int hitBottom = 0xFF8E0010;
	int nameFront = 0xFF3A35FF;
	int nameSide = 0xFFE23CFF;

	Style(int color, float bpm, Timeline timeline) {
		this.color = color;
		this.bpm = bpm;
		this.timeline = timeline;
		look();
	}

	abstract void look();

	void colors(int wordTop, int wordBottom, int hitTop, int hitBottom) {
		this.wordTop = wordTop;
		this.wordBottom = wordBottom;
		this.hitTop = hitTop;
		this.hitBottom = hitBottom;
	}

	public String id() {
		return name().toLowerCase(Locale.ROOT);
	}

	/** Null for an unknown name. */
	public static Style byId(String id) {
		for (Style style : values()) {
			if (style.id().equals(id)) {
				return style;
			}
		}
		return null;
	}
}

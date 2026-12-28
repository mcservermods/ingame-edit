package ingameedit;

import com.mojang.blaze3d.pipeline.RenderTarget;
import ingameedit.audio.Player;
import ingameedit.audio.Track;
import ingameedit.render.Fx;
import ingameedit.render.MeshBuilder;
import ingameedit.render.Passes;
import ingameedit.render.Solid;
import ingameedit.video.VideoExport;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/** Plays one edit: decides what is on screen at every beat and draws it. */
public final class Edit implements AutoCloseable {
	private static final int WHITE = 0xFFFFFFFF;
	private static final int BLACK = 0xFF000000;
	private static final Item[] FILLER = {
		Items.NETHERITE_AXE, Items.NETHERITE_SWORD, Items.END_CRYSTAL, Items.MACE, Items.TOTEM_OF_UNDYING,
	};
	private static final Item[] EVOLUTION = {
		Items.STICK, Items.STONE_PICKAXE, Items.IRON_AXE, Items.NETHERITE_SWORD, Items.MACE,
	};

	private final Minecraft minecraft;
	private final List<Clip> clips;
	private final int[] clipOfCut;
	private final boolean[] firstUse;
	private final Track track;
	private final Config config;
	private final Style style;
	private final long seed;
	private final Timeline time;
	private final List<List<String>> wordsOfCut = new ArrayList<>();
	private final List<String> introWords;
	private final List<String> pauseWords;
	private final String outroWord;
	private final Player player = new Player();
	private final Passes passes = new Passes();

	private final Map<Character, Solid> font;
	private final List<Solid> introItems = new ArrayList<>();
	private final Solid hero;
	private final List<Solid> evolution = new ArrayList<>();
	private final String name;

	private Fx fx = new Fx();
	private float aspect = 1;
	private double fixedBeat = Double.NaN;

	/** The same seed gives the same words. */
	Edit(Minecraft minecraft, List<Clip> clips, Track track, Config config, Style style, long seed) {
		this.minecraft = minecraft;
		this.clips = clips;
		this.track = track;
		this.config = config;
		this.style = style;
		this.seed = seed;
		time = style.timeline;
		clipOfCut = assign(clips, time, config.myOrder);
		firstUse = new boolean[clipOfCut.length];
		Phrases phrases = new Phrases(style, seed);
		int[] shown = new int[clips.size()];
		for (int i = 0; i < clipOfCut.length; i++) {
			firstUse[i] = shown[clipOfCut[i]]++ == 0;
			wordsOfCut.add(words(clips.get(clipOfCut[i]), shown[clipOfCut[i]] - 1, phrases));
		}
		name = minecraft.getUser().getName().toUpperCase(Locale.ROOT);
		introWords = config.words ? phrases.intro() : List.of(name);
		pauseWords = config.words ? phrases.pause() : List.of();
		outroWord = config.words ? phrases.outro() : "";

		font = Solid.font();
		Solid opening = solid(clips.get(clipOfCut[0]).weapon().getItem());
		hero = style.intro != Style.Intro.ITEMS ? null : opening != null ? opening : solid(Items.END_CRYSTAL);
		Set<Item> items = new LinkedHashSet<>();
		clips.forEach(clip -> items.add(clip.weapon().getItem()));
		items.addAll(Arrays.asList(FILLER));
		for (Item item : items) {
			Solid solid = solid(item);
			if (solid != null && introItems.size() < 6) {
				introItems.add(solid);
			}
		}
		for (Item item : EVOLUTION) {
			evolution.add(solid(item));
		}
	}

	private static Solid solid(Item item) {
		return item == Items.AIR ? null : Solid.item(item);
	}

	/** What the menus show while the player changes something. It has no music of its own. */
	static Edit preview(Minecraft minecraft, List<Clip> clips, Config config, Style style, long seed) {
		return new Edit(minecraft, clips, new Track(new short[0], 44100, style.bpm), config, style, seed);
	}

	private List<String> words(Clip clip, int use, Phrases phrases) {
		if (clip.words == Clip.Words.NONE || !config.words && clip.words == Clip.Words.AUTO) {
			return List.of();
		}
		if (clip.words == Clip.Words.OWN) {
			if (use > 0 || clip.firstWord.isBlank() && clip.hitWord.isBlank()) {
				return List.of();
			}
			return clip.firstWord.isBlank() ? List.of(clip.hitWord) : List.of(clip.firstWord, clip.hitWord);
		}
		// A clip that comes back gets a single word every other time.
		return use == 0 ? phrases.clip(clip.moment(), clip.subject()) : use % 2 == 0 ? List.of(phrases.hype()) : List.of();
	}

	/**
	 * Decides which clip each cut shows.
	 *
	 * @param inOrder play the clips one after the other. Otherwise the best clips go where the music hits hardest,
	 *                and the others fill up without repeating back to back.
	 */
	static int[] assign(List<Clip> clips, Timeline time, boolean inOrder) {
		int[] result = new int[time.cuts().length];
		if (inOrder) {
			for (int i = 0; i < result.length; i++) {
				result[i] = i % clips.size();
			}
			return result;
		}
		Arrays.fill(result, -1);
		int[] uses = new int[clips.size()];
		List<Integer> best = new ArrayList<>();
		for (int i = 0; i < clips.size(); i++) {
			best.add(i);
		}
		best.sort((a, b) -> Integer.compare(clips.get(b).score(), clips.get(a).score()));
		int[] strongCuts = {0, time.secondDropCut(), result.length - 1};
		for (int i = 0; i < strongCuts.length && i < best.size(); i++) {
			result[strongCuts[i]] = best.get(i);
			uses[best.get(i)]++;
		}
		for (int cut = 0; cut < result.length; cut++) {
			if (result[cut] >= 0) {
				continue;
			}
			int before = cut > 0 ? result[cut - 1] : -1;
			int after = cut + 1 < result.length ? result[cut + 1] : -1;
			int pick = -1;
			int pickCost = Integer.MAX_VALUE;
			for (int i = 0; i < uses.length; i++) {
				int cost = uses[i] + (i == before || i == after ? 100 : 0);
				if (cost < pickCost) {
					pickCost = cost;
					pick = i;
				}
			}
			result[cut] = pick;
			uses[pick]++;
		}
		return result;
	}

	public Style style() {
		return style;
	}

	void start() {
		float volume = minecraft.options.getFinalSoundSourceVolume(SoundSource.MASTER) * config.volume;
		player.start(track, volume);
	}

	boolean finished() {
		return beat() >= time.last();
	}

	private double beat() {
		return Double.isNaN(fixedBeat) ? player.seconds() / track.secondsPerBeat() : fixedBeat;
	}

	/** Freezes the edit at one beat, for tests. */
	public void freezeAt(double beat) {
		fixedBeat = beat;
	}

	void stopMusic() {
		player.close();
	}

	/** Starts saving this edit as a video. The edit must stay open until the video is done. */
	VideoExport export(double aspect) {
		return new VideoExport((target, seconds) -> render(target, seconds / track.secondsPerBeat()), track,
			time.last() * track.secondsPerBeat(), aspect, config.videoFolder);
	}

	@Override
	public void close() {
		player.close();
		passes.close();
	}

	public void render(RenderTarget screen) {
		render(screen, beat());
	}

	/** One picture of the scene. items and text end up in the scene, tag only on top of the finished picture. */
	private interface Painter {
		void paint(MeshBuilder items, MeshBuilder text, MeshBuilder tag);
	}

	private void compose(RenderTarget screen, double beat, int background, Painter painter) {
		aspect = screen.width / (float) screen.height;
		fx = new Fx();
		fx.outAspect = aspect;
		fx.time = (float) (beat % 64);
		fx.vignette = 0.92f;
		fx.grain = style.grain;
		fx.bars = style.bars;
		fx.scanlines = style.scanlines;
		passes.begin(screen.width, screen.height, background);
		// Items are part of the scene. Text is drawn twice: into the scene so that it glows, and on top to stay crisp.
		try (MeshBuilder items = new MeshBuilder(aspect); MeshBuilder text = new MeshBuilder(aspect);
			 MeshBuilder tag = new MeshBuilder(aspect)) {
			painter.paint(items, text, tag);
			try (Passes.Mesh itemMesh = Passes.upload(items); Passes.Mesh textMesh = Passes.upload(text);
				 Passes.Mesh tagMesh = Passes.upload(tag)) {
				passes.drawInScene(itemMesh);
				passes.drawInScene(textMesh);
				passes.finish(fx);
				passes.drawOnTop(textMesh);
				passes.drawOnTop(tagMesh);
				passes.present(screen.getColorTextureView());
			}
		}
	}

	private void render(RenderTarget screen, double beat) {
		boolean whitePause = style.pause == Style.Pause.EVOLUTION && beat >= time.pause() && beat < time.secondDrop();
		boolean onWhite = whitePause || beat >= time.outro() && style.intro != Style.Intro.TITLE;
		compose(screen, beat, onWhite ? WHITE : BLACK, (items, text, tag) -> {
			int cut = time.cutAt(beat);
			if (beat < time.drop()) {
				switch (style.intro) {
					case ITEMS -> intro(items, text, beat);
					case WORDS -> bigWords(text, introWords, beat, 0, time.drop());
					case TITLE -> title(tag, beat);
				}
			} else if (cut >= 0) {
				double[] times = time.cuts()[cut];
				clip(items, text, beat, cut, clips.get(clipOfCut[cut]), wordsOfCut.get(cut), !firstUse[cut],
					beat - times[0], times[1]);
			} else if (beat >= time.outro()) {
				outro(tag, beat);
			} else if (whitePause) {
				evolution(items, beat);
			} else {
				still(clips.get(clipOfCut[time.secondDropCut()]), beat);
				bigWords(text, pauseWords, beat, time.pause(), time.secondDrop());
			}
			if (beat < time.outro() && (beat >= time.drop() || style.intro != Style.Intro.TITLE)) {
				int color = whitePause ? 0xFF8A8A8A : 0xD8FFFFFF;
				text(tag, name, 0, 0.86f, 0.07f, 1, 0.1f, 0, 0, (argb, row, front, light) -> color);
			}
		});
	}

	/** Length of one round of {@link #preview}, in seconds. */
	double previewSeconds() {
		return Math.max(2 * track.secondsPerBeat(), 1.4);
	}

	/** Shows only one clip, the way it will look in this edit. */
	void preview(RenderTarget target, int index, double seconds) {
		double length = previewSeconds() / track.secondsPerBeat();
		double since = seconds / track.secondsPerBeat() % length;
		Clip clip = clips.get(index);
		List<String> words = words(clip, 0, new Phrases(style, seed + index));
		int transition = 1 + index % 5;
		compose(target, since, BLACK, (items, text, tag) ->
			clip(items, text, since, transition, clip, words, false, since, length));
	}

	// ---- Intro: glowing silhouettes on black, the name flies together, the last item spins into the drop.

	private void intro(MeshBuilder mesh, MeshBuilder text, double beat) {
		int step = introStep(beat);
		boolean last = step == time.introSteps() - 1;
		double since = beat - time.introSwap(step);
		Solid item = last ? hero : introItems.get(step % introItems.size());

		float fly = smooth((beat - time.introFly()) / (time.drop() - time.introFly()));
		if (item != null) {
			float color = last ? smooth((beat - time.introFly() + 0.4) / 1.2) : 0;
			float size = 0.62f * (1 + 0.22f * decay(since, 7)) * (1 + 0.04f * decay(beat % 1, 5));
			drawHero(mesh, item, beat, fly, color, size);
		}
		fx.nearGlow = lerp(0.95f, 0.5f, fly);
		fx.wideGlow = lerp(1.5f, 0.35f, fly);
		fx.vignette = 0;
		name3d(text, beat);
	}

	private int introStep(double beat) {
		int step = 0;
		while (step + 1 < time.introSteps() && time.introSwap(step + 1) <= beat) {
			step++;
		}
		return step;
	}

	/** The item in the middle of the screen, or on its way to the right edge. */
	private void drawHero(MeshBuilder mesh, Solid item, double beat, float fly, float color, float size) {
		float swing = (float) Math.sin(beat * Math.PI / 2);
		Matrix4f model = new Matrix4f()
			.translate(fly * aspect * 0.80f, -0.10f * fly, 0.25f * fly)
			.rotateZ(0.05f * swing - 0.35f * fly + 0.10f * swing * fly)
			.rotateY(0.35f * swing * (1 - fly) - 0.45f * fly + (float) Math.PI * 2 * fly)
			.scale(size * (1 + 0.55f * fly) / Math.max(item.width(), item.height()));
		mesh.add(item, model, 1, (argb, row, front, light) ->
			mix(WHITE, scale(argb, 0.45f + 0.6f * light), color));
	}

	private void name3d(MeshBuilder mesh, double beat) {
		float alpha = 1 - smooth((beat - 3.2) / 0.9);
		if (alpha <= 0) {
			return;
		}
		float together = 1 - (float) Math.pow(1 - clamp(beat / 2.4), 3);
		float height = fit(name, 0.30f, 1.5f * aspect);
		float pixel = height / 8;
		float x = -width(name) * pixel / 2;
		Random random = new Random(name.hashCode());
		for (char c : name.toCharArray()) {
			Solid letter = font.get(c);
			float startX = (random.nextFloat() - 0.5f) * 0.9f;
			float startY = (random.nextFloat() - 0.5f) * 0.6f;
			float startZ = random.nextFloat() * 0.5f;
			float spinX = (random.nextFloat() - 0.5f) * 9;
			float spinY = (random.nextFloat() - 0.5f) * 9;
			float spinZ = (random.nextFloat() - 0.5f) * 5;
			if (letter == null) {
				x += advance(c) * pixel;
				continue;
			}
			float apart = 1 - together;
			float arc = (float) Math.sin(Math.PI * together) * 0.22f;
			float endX = x + letter.width() * pixel / 2;
			Matrix4f model = new Matrix4f()
				.translate(lerp(startX, endX, together), startY * apart + arc * Math.signum(startY), 0.35f + startZ * apart)
				.rotateXYZ(spinX * apart, spinY * apart + 0.12f * (float) Math.sin(beat * 2), spinZ * apart)
				.scale(pixel * lerp(0.45f, 1, together));
			mesh.add(letter, model, 2.2f, (argb, row, front, light) -> fade(
				front ? scale(mix(style.nameFront, scale(style.nameFront, 0.62f), row), light) : scale(style.nameSide, light * 0.9f), alpha));
			x += advance(c) * pixel;
		}
	}

	// ---- Intro and break of other styles.

	/** Big words that share the time between two beats and change on the beat. */
	private void bigWords(MeshBuilder mesh, List<String> words, double beat, double from, double to) {
		fx.vignette = 0.5f;
		fx.nearGlow = 0.55f;
		fx.wideGlow = 0.8f;
		if (words.isEmpty()) {
			return;
		}
		double slot = (to - from) / words.size();
		int index = 0;
		while (index + 1 < words.size() && beat >= from + Math.round((index + 1) * slot * 2) / 2.0) {
			index++;
		}
		double start = from + Math.round(index * slot * 2) / 2.0;
		double end = index + 1 < words.size() ? from + Math.round((index + 1) * slot * 2) / 2.0 : to;
		double since = beat - start;
		boolean last = index == words.size() - 1;
		// The last word rushes at the viewer.
		float rush = last ? (float) Math.pow(clamp((beat - end + 0.6) / 0.6), 3) : 0;
		float alpha = clamp(since / 0.05) * (1 - rush);
		String word = words.get(index);
		float height = fit(word, 0.52f, 1.6f * aspect) * (1 + 0.6f * decay(since, 9) + 0.05f * (float) since + 3 * rush);
		float turn = 0.22f * (index % 2 == 0 ? 1 : -1) * decay(since, 2) + 0.05f * (float) Math.sin(beat * 2);
		word(mesh, word, 0, 0, height, 1.35f, turn, last || index % 2 == 1, alpha);
		fx.flash = 0.35f * style.flash * decay(since, 9) * (config.reduceFlashes ? 0.25f : 1);
		fx.chroma = 0.01f * style.chroma * decay(since, 5);
	}

	private void word(MeshBuilder mesh, String word, float x, float y, float height, float stretch, float turn,
					  boolean strong, float alpha) {
		int top = strong ? style.hitTop : style.wordTop;
		int bottom = strong ? style.hitBottom : style.wordBottom;
		// A shadow keeps the word readable in front of something bright.
		float pixel = height / 8;
		text(mesh, word, x + 0.35f * pixel, y - 0.45f * pixel, -3 * pixel, height * 1.02f, stretch, 0.1f, turn, 0,
			(argb, row, front, light) -> fade(0xFF08080C, 0.38f * alpha));
		text(mesh, word, x, y, height, stretch, 2.5f, turn, 0, (argb, row, front, light) ->
			fade(front ? mix(top, bottom, row) : scale(bottom, light * 0.6f), alpha));
	}

	/** Slow, dark picture of the best clip with the name over it, like the start of a film. */
	private void title(MeshBuilder text, double beat) {
		Clip clip = clips.get(clipOfCut[0]);
		double progress = beat / time.drop();
		double shown = Math.min(clip.end() - clip.start(), 0.35 * time.drop() * track.secondsPerBeat());
		grade(clip);
		fx.zoom = 1.30f - 0.12f * (float) progress;
		fx.saturation *= 0.6f;
		fx.brightness = 0.62f;
		fx.radialBlur = 0.06f;
		fx.fade = 1 - smooth(beat / 2) * smooth((time.drop() - 0.25 - beat) / 0.8);
		picture(clip, clip.start() + progress * shown);

		float leave = smooth((time.drop() - 0.6 - beat) / 0.7);
		float alpha = smooth((beat - 0.8) / 1.5) * leave;
		float tracking = 1.2f + 0.35f * (float) beat;
		float height = fit(name, 0.24f, 1.25f * aspect);
		text(text, name, 0, 0.06f, height, 1.2f, 1, 0, tracking, (argb, row, front, light) ->
			fade(front ? mix(style.wordTop, style.wordBottom, row) : scale(style.wordBottom, light * 0.6f), alpha));
		float below = smooth((beat - 3) / 1.2) * leave;
		String line = introWords.isEmpty() ? "" : introWords.getFirst();
		if (config.words && below > 0 && !line.isEmpty()) {
			text(text, line, 0, -0.26f, fit(line, 0.085f, 1.4f * aspect), 1, 0.1f, 0, 1, (argb, row, front, light) ->
				fade(style.wordTop, below * 0.85f));
		}
	}

	/** The next clip, dark and nearly standing still. */
	private void still(Clip clip, double beat) {
		double progress = (beat - time.pause()) / (time.secondDrop() - time.pause());
		grade(clip);
		fx.zoom = 1.45f - 0.2f * (float) progress;
		fx.saturation *= 0.3f;
		fx.brightness = 0.30f;
		fx.radialBlur = 0.10f;
		picture(clip, clip.start() + progress * 0.25 * (clip.end() - clip.start()));
	}

	// ---- Clips: slow motion on the hit, fast before and after it.

	/**
	 * @param cut    decides how the clip arrives and leaves
	 * @param again  whether the clip was already shown
	 * @param since  beats since the start of the cut
	 * @param length of the cut in beats
	 */
	private void clip(MeshBuilder mesh, MeshBuilder text, double beat, int cut, Clip clip, List<String> words, boolean again,
					  double since, double length) {
		// x runs from -1 to 1 and is 0 when the highlight happens.
		double x = since / length * 2 - 1;
		double time = recordedTime(clip, x, length * track.secondsPerBeat());

		float cutIn = decay(since, 5);
		float cutOut = (float) Math.pow(clamp((since - length + 0.3) / 0.3), 2);
		float hit = x >= 0 ? decay(since - length / 2, 5) : 0;
		float pulse = decay(beat % 1, 6);
		float speed = (float) (0.3 + 1.4 * Math.abs(x));

		grade(clip);
		fx.mirror = clip.flip ^ (again && style.mirrors && cut % 2 == 1);
		fx.zoom = (again ? 1.32f : 1.14f) + style.punch * (0.07f * pulse + 0.22f * hit) + 0.05f * (float) (since / length);
		fx.nearGlow += 0.25f * hit;
		fx.wideGlow += 0.20f * hit;
		fx.chroma *= 0.004f + 0.020f * hit + 0.012f * cutIn;
		fx.radialBlur = 0.05f * (speed - 0.3f) + 0.22f * hit * style.punch;

		// Every cut arrives and leaves in its own direction.
		float whip = (cutIn - cutOut) * style.whip;
		float blur = (0.55f * cutIn * cutIn + 0.45f * cutOut) * style.whip;
		float rush = (cutIn + cutOut) * style.whip;
		switch (cut % 4) {
			case 0 -> {
				fx.zoom += 0.52f * rush;
				fx.radialBlur += 0.4f * rush;
			}
			case 1 -> {
				fx.shiftX = -0.35f * whip;
				fx.blurX = blur;
			}
			case 2 -> {
				fx.rotation = 0.35f * whip;
				fx.zoom += 0.3f * rush;
				fx.radialBlur += 0.3f * rush;
			}
			default -> {
				fx.shiftY = 0.3f * whip;
				fx.blurY = blur;
			}
		}

		float shake = (0.028f * hit + 0.010f * pulse) * style.shake;
		fx.shiftX += shake * (float) Math.sin(beat * 47);
		fx.shiftY += shake * (float) Math.cos(beat * 61);
		fx.rotation += 0.8f * shake * (float) Math.sin(beat * 39 + 1);

		// A look that the player picked keeps its own colours.
		int tint = clip.look == Clip.Look.AUTO ? style.tints[cut % style.tints.length] : 0;
		if (tint == 0) {
			fx.flash = 0.95f * decay(since, 6);
		} else {
			float amount = Math.min(1, 1.25f * decay(since, 2.6)) * 0.95f * style.tintStrength;
			if (amount > fx.tintAmount) {
				fx.tint = tint;
				fx.tintAmount = amount;
			}
			fx.flash = 0.45f * decay(since, 14);
		}
		fx.flash += 0.30f * hit * hit;
		if (cut == 0 || cut == this.time.secondDropCut()) {
			fx.flash = Math.max(fx.flash, 1.15f * decay(since, 7));
		}
		fx.flash = Math.min(fx.flash * style.flash, 1);
		if (hit > 0.75f && cut % 3 == 0 && style.inverts && !config.reduceFlashes) {
			fx.invert = 1; // A few inverted frames on the hit.
		}

		if (config.reduceFlashes) {
			fx.flash *= 0.25f;
			fx.tintAmount *= 0.4f;
			fx.shiftX *= 0.25f;
			fx.shiftY *= 0.25f;
			fx.rotation *= 0.25f;
		}
		fx.zoom *= clip.zoom;
		picture(clip, time);

		if (cut == 0 && hero != null) {
			float leave = smooth((since - length + 0.35) / 0.35);
			drawHero(mesh, hero, beat, 1 + leave * 0.7f, 1, 0.62f * (1 + 0.10f * pulse));
		}
		words(text, words, since, length, cut == 0 && hero != null);
	}

	/** Slow motion around the highlight, faster before and after it. */
	private double recordedTime(Clip clip, double x, double seconds) {
		double half = clip.speed == 0 ? Double.MAX_VALUE : (0.45 + 0.33 * seconds) * clip.speed;
		double from = Math.max(clip.start(), clip.event() - half);
		double to = Math.min(clip.end(), clip.event() + half);
		if (clip.event() - from < 0.12 || to - clip.event() < 0.12) {
			// The highlight is at the very start or end, so there is nothing to slow down around.
			if (clip.speed != 0) {
				if (clip.event() - from < 0.12) {
					to = Math.min(clip.end(), from + 2 * half);
				} else {
					from = Math.max(clip.start(), to - 2 * half);
				}
			}
			return from + (to - from) * (x + 1) / 2;
		}
		double eased = 0.3 * x + 0.7 * x * Math.abs(x);
		return clip.event() + (eased < 0 ? eased * (clip.event() - from) : eased * (to - clip.event()));
	}

	/** Draws the recording at a time on the recorder's clock with the current effects. */
	private void picture(Clip clip, double time) {
		double position = clip.frameAt(time);
		int index = (int) position;
		Frame a = clip.frames().get(index);
		Frame b = clip.frames().get(Math.min(index + 1, clip.frames().size() - 1));
		fx.frameBlend = (float) (position - index);
		fx.inAspect = a.aspect();
		passes.clip(a, b, fx);
	}

	/** Colours of the style, or those that the player picked for the clip. */
	private void grade(Clip clip) {
		fx.mirror = clip.flip;
		fx.fisheye = 0.16f;
		fx.saturation = style.saturation;
		fx.contrast = style.contrast;
		fx.brightness = style.brightness;
		fx.nearGlow = style.nearGlow;
		fx.wideGlow = style.wideGlow;
		fx.glowThreshold = 0.38f;
		fx.chroma = style.chroma;
		fx.split = style.split;
		fx.pixels = style.pixels;
		fx.tint = style.tints[0];
		fx.tintAmount = style.baseTint;
		if (clip.look != Clip.Look.AUTO) {
			fx.tintAmount = 0;
			fx.split = 0;
			fx.pixels = 0;
		}
		switch (clip.look) {
			case AUTO -> {
			}
			case CLEAN -> {
				fx.saturation = 1.08f;
				fx.contrast = 1.04f;
				fx.brightness = 1.02f;
				fx.nearGlow = 0.15f;
				fx.wideGlow = 0.10f;
				fx.chroma *= 0.3f;
			}
			case NOIR -> {
				fx.saturation = 0;
				fx.contrast = 1.45f;
			}
			case WARM -> tint(0xFF9A3C, 0.38f, 1.25f);
			case COLD -> tint(0x4FB4FF, 0.42f, 1.0f);
			case RED -> tint(0xFF2030, 0.80f, 1.0f);
			case NEON -> {
				tint(0xC04DFF, 0.28f, 2.0f);
				fx.wideGlow += 0.35f;
				fx.chroma *= 2;
			}
			case DREAM -> {
				fx.saturation = 0.85f;
				fx.contrast = 0.94f;
				fx.nearGlow += 0.35f;
				fx.wideGlow += 0.45f;
			}
			case PIXEL -> fx.pixels = 100;
		}
	}

	private void tint(int color, float amount, float saturation) {
		fx.tint = color;
		fx.tintAmount = amount;
		fx.saturation = saturation;
	}

	private void words(MeshBuilder mesh, List<String> words, double since, double length, boolean besideHero) {
		if (words.isEmpty()) {
			return;
		}
		double hit = length / 2;
		boolean afterHit = since >= hit;
		int index = afterHit ? words.size() - 1 : 0;
		double shown = afterHit ? since - hit : since - 0.1;
		double left = (afterHit ? length : hit) - since;
		if (length * track.secondsPerBeat() < 0.75) {
			// Too short for two words: the more important one gets the whole time.
			index = words.getLast().isBlank() ? 0 : words.size() - 1;
			afterHit = true;
			shown = since - 0.1;
			left = length - since;
		} else if (!afterHit && words.size() < 2) {
			return;
		}

		if (shown < 0) {
			return;
		}
		boolean strong = afterHit && words.size() > 1;
		float alpha = clamp(left / 0.12) * clamp(shown / 0.06);
		String word = words.get(index).toUpperCase(Locale.ROOT);
		float height = fit(word, 0.40f, (besideHero ? 1.15f : 1.55f) * aspect) * (1 + 0.7f * decay(shown, 14) + 0.06f * (float) shown);
		word(mesh, word, besideHero ? -0.25f * aspect : 0, 0, height, 1.45f, 0.10f * (float) Math.sin(shown * 2 + index), strong, alpha);
	}

	// ---- Break: black silhouettes on white line up, then get their colours.

	private void evolution(MeshBuilder mesh, double beat) {
		int step = 0;
		while (step + 1 < Timeline.EVOLUTION_STEPS && beat >= time.evolutionBeat(step + 1)) {
			step++;
		}
		boolean reveal = step == Timeline.EVOLUTION_STEPS - 1;
		double since = beat - time.evolutionBeat(step);
		float leave = smooth((beat - time.secondDrop() + 0.4) / 0.4);
		float color = reveal ? smooth(since / 0.15) : 0;

		float slot = Math.min(0.62f, aspect * 1.7f / Timeline.EVOLUTION_STEPS);
		for (int i = 0; i <= step; i++) {
			Solid item = evolution.get(i);
			if (item == null) {
				continue;
			}
			float pop = i == step ? 0.45f * decay(since, 9) : reveal ? 0.15f * decay(since, 9) : 0;
			float size = slot * (0.52f + 0.11f * i) * (1 + pop);
			Matrix4f model = new Matrix4f()
				.scale(1 + 2.2f * leave)
				.translate((i - (Timeline.EVOLUTION_STEPS - 1) / 2f) * slot, -0.02f, 0)
				.rotateY(0.25f * (float) Math.sin(beat * 2 + i))
				.scale(size / Math.max(item.width(), item.height()));
			mesh.add(item, model, 1, (argb, row, front, light) ->
				mix(BLACK, scale(argb, 0.5f + 0.6f * light), color));
		}
		String caption = reveal ? "HOW IT'S GOING" : "HOW IT STARTED";
		text(mesh, caption, 0, 0.58f, fit(caption, 0.13f, 1.4f * aspect), 1, 0.1f, 0, 0,
			(argb, row, front, light) -> 0xFF151515);
		fx.vignette = 0.45f;
		fx.flash = leave;
	}

	// ---- Outro: white that dies away to black, and a last word.

	private void outro(MeshBuilder text, double beat) {
		double since = beat - time.outro();
		double tail = time.last() - time.outro();
		fx.vignette = 0.7f;
		fx.flash = style.intro == Style.Intro.TITLE ? 0.75f * decay(since, 2.2) : 1;
		fx.fade = (float) Math.pow(clamp((since - 0.1) / 1.6), 0.6);
		float alpha = smooth((since - 0.9) / 0.5) * smooth((tail - 0.1 - since) / 0.5);
		if (alpha > 0 && !outroWord.isEmpty()) {
			text(text, outroWord, 0, 0, fit(outroWord, 0.20f, 1.3f * aspect) * (1 + 0.03f * (float) since), 1.2f, 0.5f, 0, 1,
				(argb, row, front, light) -> fade(mix(style.wordTop, style.wordBottom, row), alpha));
		}
	}

	// ---- Text

	private void text(MeshBuilder mesh, String text, float x, float y, float height, float stretch, float thickness,
					  float turn, float tracking, MeshBuilder.Shade shade) {
		text(mesh, text, x, y, 0, height, stretch, thickness, turn, tracking, shade);
	}

	private void text(MeshBuilder mesh, String text, float x, float y, float z, float height, float stretch, float thickness,
					  float turn, float tracking, MeshBuilder.Shade shade) {
		float pixel = height / 8;
		float cursor = -(width(text) + tracking * (text.length() - 1)) / 2f;
		Matrix4f line = new Matrix4f().translate(x, y, z).rotateY(turn).scale(pixel, pixel * stretch, pixel);
		for (char c : text.toCharArray()) {
			Solid letter = font.get(c);
			if (letter != null) {
				mesh.add(letter, new Matrix4f(line).translate(cursor + letter.width() / 2f, 0, 0), thickness, shade);
			}
			cursor += advance(c) + tracking;
		}
	}

	private int advance(char c) {
		Solid letter = font.get(c);
		return letter == null ? 4 : letter.width() + 1;
	}

	private int width(String text) {
		int width = -1;
		for (char c : text.toCharArray()) {
			width += advance(c);
		}
		return Math.max(1, width);
	}

	/** Height for the text so that it is not wider than allowed. */
	private float fit(String text, float height, float maxWidth) {
		return Math.min(height, maxWidth / width(text) * 8);
	}

	// ---- Small helpers

	private static float clamp(double v) {
		return (float) Math.clamp(v, 0.0, 1.0);
	}

	private static float smooth(double v) {
		float t = clamp(v);
		return t * t * (3 - 2 * t);
	}

	private static float decay(double since, double rate) {
		return since < 0 ? 0 : (float) Math.exp(-since * rate);
	}

	private static float lerp(float a, float b, float t) {
		return a + (b - a) * t;
	}

	private static int mix(int a, int b, float t) {
		int result = 0;
		for (int shift = 0; shift <= 24; shift += 8) {
			int channel = Math.round(lerp(a >>> shift & 255, b >>> shift & 255, t));
			result |= Math.clamp(channel, 0, 255) << shift;
		}
		return result | BLACK;
	}

	private static int scale(int argb, float factor) {
		int result = BLACK;
		for (int shift = 0; shift <= 16; shift += 8) {
			result |= Math.clamp(Math.round((argb >>> shift & 255) * factor), 0, 255) << shift;
		}
		return result;
	}

	private static int fade(int argb, float alpha) {
		return argb & 0xFFFFFF | Math.round(255 * clamp(alpha)) << 24;
	}
}
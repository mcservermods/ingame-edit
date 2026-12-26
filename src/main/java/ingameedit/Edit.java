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
	/** Everything is black after this beat. */
	private static final double LAST_BEAT = Timeline.OUTRO + 2.5;

	/** Colours that a cut starts with. 0 = burn in from white instead. */
	private static final int[] CUT_TINTS = {0xE040FF, 0, 0x9BFF3C, 0xFF2030, 0, 0xFF7A10};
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

	Edit(Minecraft minecraft, List<Clip> clips, Track track, Config config) {
		this.minecraft = minecraft;
		this.clips = clips;
		this.track = track;
		this.config = config;
		clipOfCut = assign(clips);
		firstUse = new boolean[clipOfCut.length];
		boolean[] seen = new boolean[clips.size()];
		for (int i = 0; i < clipOfCut.length; i++) {
			firstUse[i] = !seen[clipOfCut[i]];
			seen[clipOfCut[i]] = true;
		}

		name = minecraft.getUser().getName().toUpperCase(Locale.ROOT);
		font = Solid.font();
		Solid opening = solid(clips.get(clipOfCut[0]).weapon().getItem());
		hero = opening != null ? opening : solid(Items.END_CRYSTAL);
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

	/** The best clips go where the music hits hardest, the others fill up in order without repeating back to back. */
	static int[] assign(List<Clip> clips) {
		int[] result = new int[Timeline.CUTS.length];
		Arrays.fill(result, -1);
		int[] uses = new int[clips.size()];
		List<Integer> best = new ArrayList<>();
		for (int i = 0; i < clips.size(); i++) {
			best.add(i);
		}
		best.sort((a, b) -> Integer.compare(clips.get(b).score(), clips.get(a).score()));
		int[] strongCuts = {0, 6, result.length - 1};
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

	void start() {
		float volume = minecraft.options.getFinalSoundSourceVolume(SoundSource.MASTER) * config.volume;
		player.start(track, volume);
	}

	boolean finished() {
		return beat() >= LAST_BEAT;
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
			LAST_BEAT * track.secondsPerBeat(), aspect, config.videoFolder);
	}

	@Override
	public void close() {
		player.close();
		passes.close();
	}

	public void render(RenderTarget screen) {
		render(screen, beat());
	}

	private void render(RenderTarget screen, double beat) {
		aspect = screen.width / (float) screen.height;
		fx = new Fx();
		fx.outAspect = aspect;
		fx.time = (float) (beat % 64);
		fx.vignette = 0.92f;
		fx.grain = 0.035f;

		int cut = Timeline.cutAt(beat);
		boolean onWhite = beat >= Timeline.BREAK && beat < Timeline.SECOND_DROP || beat >= Timeline.OUTRO;
		passes.begin(screen.width, screen.height, onWhite ? WHITE : BLACK);
		// Items are part of the scene. Text is drawn twice: into the scene so that it glows, and on top to stay crisp.
		try (MeshBuilder items = new MeshBuilder(aspect); MeshBuilder text = new MeshBuilder(aspect);
			 MeshBuilder tag = new MeshBuilder(aspect)) {
			if (beat < Timeline.DROP) {
				intro(items, text, beat);
			} else if (cut >= 0) {
				clip(items, text, beat, cut);
			} else if (beat < Timeline.SECOND_DROP) {
				evolution(items, beat);
			} else {
				outro(beat);
			}
			if (beat < Timeline.OUTRO) {
				int color = onWhite ? 0xFF8A8A8A : 0xD8FFFFFF;
				text(tag, name, 0, 0.86f, 0.07f, 1, 0.1f, 0, (argb, row, front, light) -> color);
			}
			try (Passes.Mesh itemMesh = Passes.upload(items); Passes.Mesh textMesh = Passes.upload(text);
				 Passes.Mesh tagMesh = Passes.upload(tag)) {
				passes.drawInScene(itemMesh);
				passes.drawInScene(textMesh);
				passes.finish(screen.getColorTextureView(), fx);
				passes.drawOnTop(textMesh, screen.getColorTextureView());
				passes.drawOnTop(tagMesh, screen.getColorTextureView());
			}
		}
	}

	// ---- Intro: glowing silhouettes on black, the name flies together, the last item spins into the drop.

	private void intro(MeshBuilder mesh, MeshBuilder text, double beat) {
		int step = Timeline.stepAt(Timeline.INTRO_SWAPS, beat);
		boolean last = step == Timeline.INTRO_SWAPS.length - 1;
		double since = beat - Timeline.INTRO_SWAPS[step];
		Solid item = last ? hero : introItems.get(step % introItems.size());

		float fly = smooth((beat - Timeline.INTRO_FLY) / (Timeline.DROP - Timeline.INTRO_FLY));
		if (item != null) {
			float color = last ? smooth((beat - Timeline.INTRO_FLY + 0.4) / 1.2) : 0;
			float size = 0.62f * (1 + 0.22f * decay(since, 7)) * (1 + 0.04f * decay(beat % 1, 5));
			drawHero(mesh, item, beat, fly, color, size);
		}
		fx.nearGlow = lerp(0.95f, 0.5f, fly);
		fx.wideGlow = lerp(1.5f, 0.35f, fly);
		fx.vignette = 0;
		name3d(text, beat);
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
				front ? scale(mix(0xFF3A35FF, 0xFF2A1AB8, row), light) : scale(0xFFE23CFF, light * 0.9f), alpha));
			x += advance(c) * pixel;
		}
	}

	// ---- Clips: slow motion on the hit, fast before and after it.

	private void clip(MeshBuilder mesh, MeshBuilder text, double beat, int cut) {
		double[] times = Timeline.CUTS[cut];
		double since = beat - times[0];
		double length = times[1];
		Clip clip = clips.get(clipOfCut[cut]);
		boolean again = !firstUse[cut];

		// x runs from -1 to 1 and is 0 when the highlight happens.
		double x = since / length * 2 - 1;
		double eased = 0.3 * x + 0.7 * x * Math.abs(x);
		double margin = 0.75 * Math.min(1, 0.6 + 0.2 * length);
		double from = Math.max(clip.start(), clip.event() - margin);
		double to = Math.min(clip.end(), clip.event() + margin);
		double time = clip.event() + (eased < 0 ? eased * (clip.event() - from) : eased * (to - clip.event()));
		double position = clip.frameAt(time);
		int index = (int) position;
		Frame a = clip.frames().get(index);
		Frame b = clip.frames().get(Math.min(index + 1, clip.frames().size() - 1));

		float cutIn = decay(since, 5);
		float cutOut = (float) Math.pow(clamp((since - length + 0.3) / 0.3), 2);
		float hit = x >= 0 ? decay(since - length / 2, 5) : 0;
		float pulse = decay(beat % 1, 6);
		float speed = (float) (0.3 + 1.4 * Math.abs(x));

		fx.frameBlend = (float) (position - index);
		fx.inAspect = a.aspect();
		fx.mirror = again && cut % 2 == 1;
		fx.zoom = (again ? 1.32f : 1.14f) + 0.07f * pulse + 0.22f * hit + 0.05f * (float) (since / length);
		fx.fisheye = 0.16f;
		fx.saturation = 1.45f;
		fx.contrast = 1.16f;
		fx.brightness = 1.06f;
		fx.nearGlow = 0.42f + 0.25f * hit;
		fx.wideGlow = 0.30f + 0.20f * hit;
		fx.glowThreshold = 0.38f;
		fx.chroma = 0.004f + 0.020f * hit + 0.012f * cutIn;
		fx.radialBlur = 0.05f * (speed - 0.3f) + 0.22f * hit;

		// Every cut arrives and leaves in its own direction.
		float whip = cutIn - cutOut;
		float blur = 0.55f * cutIn * cutIn + 0.45f * cutOut;
		switch (cut % 4) {
			case 0 -> {
				fx.zoom += 0.55f * cutIn + 0.5f * cutOut;
				fx.radialBlur += 0.4f * (cutIn + cutOut);
			}
			case 1 -> {
				fx.shiftX = -0.35f * whip;
				fx.blurX = blur;
			}
			case 2 -> {
				fx.rotation = 0.35f * whip;
				fx.zoom += 0.3f * (cutIn + cutOut);
				fx.radialBlur += 0.3f * (cutIn + cutOut);
			}
			default -> {
				fx.shiftY = 0.3f * whip;
				fx.blurY = blur;
			}
		}

		float shake = 0.028f * hit + 0.010f * pulse;
		fx.shiftX += shake * (float) Math.sin(beat * 47);
		fx.shiftY += shake * (float) Math.cos(beat * 61);
		fx.rotation += 0.8f * shake * (float) Math.sin(beat * 39 + 1);

		int tint = CUT_TINTS[cut % CUT_TINTS.length];
		if (tint == 0) {
			fx.flash = 0.95f * decay(since, 6);
		} else {
			fx.tint = tint;
			fx.tintAmount = Math.min(1, 1.25f * decay(since, 2.6)) * 0.95f;
			fx.flash = 0.45f * decay(since, 14);
		}
		fx.flash += 0.30f * hit * hit;
		if (cut == 0 || cut == 6) {
			fx.flash = Math.max(fx.flash, 1.15f * decay(since, 7));
		}
		if (hit > 0.75f && cut % 3 == 0 && !config.reduceFlashes) {
			fx.invert = 1; // A few inverted frames on the hit.
		}
		fx.flash = Math.min(fx.flash, 1);

		if (config.reduceFlashes) {
			fx.flash *= 0.25f;
			fx.tintAmount *= 0.4f;
			fx.shiftX *= 0.25f;
			fx.shiftY *= 0.25f;
			fx.rotation *= 0.25f;
		}
		passes.clip(a, b, fx);

		if (cut == 0 && hero != null) {
			float leave = smooth((since - length + 0.35) / 0.35);
			drawHero(mesh, hero, beat, 1 + leave * 0.7f, 1, 0.62f * (1 + 0.10f * pulse));
		}
		if (config.words && !again) {
			words(text, clip.words(), since, length, cut == 0);
		}
	}

	private void words(MeshBuilder mesh, List<String> words, double since, double length, boolean besideHero) {
		if (words.isEmpty()) {
			return;
		}
		double hit = length / 2;
		boolean afterHit = since >= hit;
		int index = afterHit ? words.size() - 1 : 0;
		if (!afterHit && (words.size() < 2 || length < 2)) {
			return;
		}
		double shown = afterHit ? since - hit : since - 0.1;
		double left = (afterHit ? length : hit) - since;
		if (shown < 0) {
			return;
		}
		boolean red = afterHit && words.size() > 1;
		float alpha = clamp(left / 0.12) * clamp(shown / 0.06);
		String word = words.get(index).toUpperCase(Locale.ROOT);
		float height = fit(word, 0.40f, (besideHero ? 1.15f : 1.55f) * aspect) * (1 + 0.7f * decay(shown, 14) + 0.06f * (float) shown);
		text(mesh, word, besideHero ? -0.25f * aspect : 0, 0, height, 1.45f, 2.5f, 0.10f * (float) Math.sin(shown * 2 + index), (argb, row, front, light) -> {
			int top = red ? 0xFFFF3B3B : 0xFFFFFFFF;
			int bottom = red ? 0xFF8E0010 : 0xFF8C8C98;
			return fade(front ? mix(top, bottom, row) : scale(red ? 0xFF5A0008 : 0xFF4A4A55, light), alpha);
		});
	}

	// ---- Break: black silhouettes on white line up, then get their colours.

	private void evolution(MeshBuilder mesh, double beat) {
		int step = 0;
		while (step + 1 < Timeline.EVOLUTION_STEPS && beat >= Timeline.evolutionBeat(step + 1)) {
			step++;
		}
		boolean reveal = step == Timeline.EVOLUTION_STEPS - 1;
		double since = beat - Timeline.evolutionBeat(step);
		float leave = smooth((beat - Timeline.SECOND_DROP + 0.4) / 0.4);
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
		text(mesh, caption, 0, 0.58f, fit(caption, 0.13f, 1.4f * aspect), 1, 0.1f, 0,
			(argb, row, front, light) -> 0xFF151515);
		fx.vignette = 0.45f;
		fx.flash = leave;
	}

	// ---- Outro: white that dies away to black.

	private void outro(double beat) {
		fx.flash = 1;
		fx.vignette = 0.7f;
		fx.fade = (float) Math.pow(clamp((beat - Timeline.OUTRO - 0.1) / 1.9), 0.6);
	}

	// ---- Text

	private void text(MeshBuilder mesh, String text, float x, float y, float height, float stretch, float thickness,
					  float turn, MeshBuilder.Shade shade) {
		float pixel = height / 8;
		float cursor = -width(text) / 2f;
		Matrix4f line = new Matrix4f().translate(x, y, 0).rotateY(turn).scale(pixel, pixel * stretch, pixel);
		for (char c : text.toCharArray()) {
			Solid letter = font.get(c);
			if (letter != null) {
				mesh.add(letter, new Matrix4f(line).translate(cursor + letter.width() / 2f, 0, 0), thickness, shade);
			}
			cursor += advance(c);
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
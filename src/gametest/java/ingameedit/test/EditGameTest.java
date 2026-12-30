package ingameedit.test;

import com.mojang.blaze3d.platform.InputConstants;
import ingameedit.Clip;
import ingameedit.ClipEditScreen;
import ingameedit.ClipsScreen;
import ingameedit.Config;
import ingameedit.EditScreen;
import ingameedit.InGameEdit;
import ingameedit.Recorder;
import ingameedit.SettingsScreen;
import ingameedit.Style;
import ingameedit.StylesScreen;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

import javax.sound.sampled.AudioFileFormat;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/** Plays the game with real input, then watches the edit. */
public class EditGameTest implements FabricClientGameTest {
	private ClientGameTestContext context;
	private TestSingleplayerContext world;

	@Override
	public void runTest(ClientGameTestContext context) {
		this.context = context;
		context.getInput().resizeWindow(1280, 720);
		context.runOnClient(mc -> mc.options.pauseOnLostFocus = false);
		String song = System.getProperty("ingameedit.testSong");
		if (song != null) {
			try {
				Path source = Path.of(song);
				Files.copy(source, Config.folder().resolve(source.getFileName()), StandardCopyOption.REPLACE_EXISTING);
			} catch (IOException e) {
				throw new UncheckedIOException(e);
			}
		}
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			this.world = world;
			world.getConnection().waitForChunksRender();
			defaults();
			noHighlights();
			fight();
			beats();
			otherStyles();
			stylesMenu();
			editClip();
			playThrough();
			save();
			clipsMenu();
			recordingTime();
			escape();
		}
	}

	private void command(String command) {
		world.getServer().runCommand("execute as @p at @s run " + command);
	}

	/** Runs ticks at normal speed so that recordings have a realistic length. */
	private void play(int ticks) {
		for (int i = 0; i < ticks; i++) {
			context.waitTick();
			try {
				Thread.sleep(35);
			} catch (InterruptedException e) {
				throw new IllegalStateException(e);
			}
		}
	}

	private int clips() {
		return context.computeOnClient(mc -> InGameEdit.recorder().clipCount());
	}

	private void check(boolean ok, String what) {
		if (!ok) {
			throw new AssertionError(what);
		}
		System.out.println("[EDITTEST] ok: " + what);
	}

	private EditScreen open() {
		context.getInput().pressKey(InputConstants.KEY_J);
		context.waitForScreen(EditScreen.class);
		return context.computeOnClient(mc -> (EditScreen) mc.gui.screen());
	}

	private void shot(EditScreen screen, String name, double beat) {
		context.runOnClient(mc -> screen.edit().freezeAt(beat));
		context.waitTick();
		context.takeScreenshot(String.format(Locale.ROOT, "%s_%05.2f", name, beat));
	}

	/** A test before this one may have left other settings behind. */
	private void defaults() {
		context.runOnClient(mc -> {
			Config config = InGameEdit.config();
			config.style = "phonk";
			config.song = System.getProperty("ingameedit.testSong") == null ? "own" : "";
			config.secondsBefore = 1.25;
			config.secondsAfter = 0.75;
			config.myOrder = false;
			config.maxClips = 7;
			config.clipHeight = 360;
			config.clipFps = 30;
		});
	}

	private void escapeTo(Class<? extends Screen> screen) {
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitFor(mc -> screen == null ? mc.gui.screen() == null : screen.isInstance(mc.gui.screen()));
	}

	private void otherStyles() {
		for (Style style : Style.values()) {
			if (style == Style.PHONK) {
				continue;
			}
			context.runOnClient(mc -> InGameEdit.config().style = style.id());
			EditScreen screen = open();
			var time = style.timeline;
			for (double beat : new double[] {
				1.0, time.drop() * 0.6, time.drop() - 0.8, time.drop() + 0.3, time.drop() + 1.2, time.cuts()[1][0] + 0.4,
				time.cuts()[1][0] + 1.3, time.cuts()[2][0] + 0.3, time.pause() + 0.4, time.pause() + 2.4,
				time.secondDrop() + 1.2, time.cuts()[time.cuts().length - 1][0] + 1.3, time.outro() + 0.4, time.outro() + 1.7,
			}) {
				shot(screen, "style_" + style.id(), beat);
			}
			escapeTo(null);
		}
		context.runOnClient(mc -> InGameEdit.config().style = "phonk");
		check(true, "all styles play");
	}

	/** Runs something in a window with the smallest interface size that the game allows. */
	private void inSmallWindow(Runnable action) {
		context.getInput().resizeWindow(640, 480);
		context.waitTicks(3);
		action.run();
		context.getInput().resizeWindow(1280, 720);
		context.waitTicks(3);
	}

	private void clickCard(String style) {
		Component name = Component.translatable("ingameedit.style." + style);
		double[] at = context.computeOnClient(mc -> {
			var card = mc.gui.screen().children().stream().filter(AbstractWidget.class::isInstance).map(AbstractWidget.class::cast)
				.filter(widget -> widget.getMessage().equals(name)).findFirst().orElseThrow();
			double scale = mc.getWindow().getGuiScale();
			return new double[] {(card.getX() + card.getWidth() / 2.0) * scale, (card.getY() + card.getHeight() / 2.0) * scale};
		});
		context.getInput().setCursorPos(at[0], at[1]);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTick();
	}

	private void stylesMenu() {
		context.getInput().pressKey(InputConstants.KEY_U);
		context.waitForScreen(ClipsScreen.class);
		context.clickScreenButton("ingameedit.styles");
		context.waitForScreen(StylesScreen.class);
		context.waitTicks(20);
		context.takeScreenshot("styles");
		inSmallWindow(() -> context.takeScreenshot("styles_small"));
		clickCard("epic");
		check(context.computeOnClient(mc -> InGameEdit.config().style).equals("epic"), "a click picks the style");
		context.clickScreenButton("ingameedit.listen");
		context.waitFor(mc -> mc.gui.screen().children().stream().anyMatch(child -> child instanceof AbstractWidget widget
			&& widget.getMessage().equals(Component.translatable("ingameedit.stop"))), 400);
		check(true, "the song of a style can be heard");
		clickCard("surprise");
		context.waitTicks(40);
		context.takeScreenshot("styles_surprise");
		String before = context.computeOnClient(mc -> InGameEdit.config().song);
		Path own = FabricLoader.getInstance().getGameDir().resolve("dropped.wav").toAbsolutePath();
		writeSong(own);
		context.runOnClient(mc -> mc.gui.screen().onFilesDrop(List.of(own)));
		context.waitTicks(20);
		context.takeScreenshot("styles_song");
		check(context.computeOnClient(mc -> InGameEdit.config().song).equals("dropped.wav")
			&& Files.exists(Config.folder().resolve("dropped.wav")), "a dropped song is added and picked");
		context.clickScreenButton("ingameedit.watch");
		context.waitForScreen(EditScreen.class);
		check(context.computeOnClient(mc -> InGameEdit.soundtrack().failedFile()) == null, "an edit plays with the dropped song");
		escapeTo(null);
		context.runOnClient(mc -> {
			InGameEdit.config().style = "phonk";
			InGameEdit.config().song = before;
		});
		try {
			Files.delete(Config.folder().resolve("dropped.wav"));
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	/** 40 seconds of clicks at 120 BPM. */
	private static void writeSong(Path file) {
		int rate = 22050;
		byte[] pcm = new byte[rate * 40 * 2];
		for (int i = 0; i < pcm.length / 2; i++) {
			int since = i % (rate / 2);
			short v = (short) (12000 * Math.sin(since * 0.02) * Math.exp(-since / 1500.0) * (i > rate * 12 ? 2 : 0.6));
			pcm[i * 2] = (byte) v;
			pcm[i * 2 + 1] = (byte) (v >> 8);
		}
		try (AudioInputStream audio = new AudioInputStream(new ByteArrayInputStream(pcm),
			new AudioFormat(rate, 16, 1, true, false), pcm.length / 2)) {
			AudioSystem.write(audio, AudioFileFormat.Type.WAVE, file.toFile());
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private Clip clip(int index) {
		return context.computeOnClient(mc -> InGameEdit.recorder().clips().get(index));
	}

	private int[] widget(int index, Class<?> type) {
		return context.computeOnClient(mc -> {
			var found = mc.gui.screen().children().stream().filter(type::isInstance).map(AbstractWidget.class::cast).toList().get(index);
			double scale = mc.getWindow().getGuiScale();
			return new int[] {(int) (found.getX() * scale), (int) (found.getY() * scale),
				(int) (found.getWidth() * scale), (int) (found.getHeight() * scale)};
		});
	}

	private void drag(int fromX, int toX, int y, String shot) {
		context.getInput().setCursorPos(fromX, y);
		context.waitTick();
		context.getInput().holdMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTick();
		context.getInput().setCursorPos((fromX + toX) / 2.0, y);
		context.waitTick();
		context.getInput().setCursorPos(toX, y);
		context.waitTicks(2);
		if (shot != null) {
			context.takeScreenshot(shot);
		}
		context.getInput().releaseMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTick();
	}

	private void editClip() {
		context.getInput().pressKey(InputConstants.KEY_U);
		context.waitForScreen(ClipsScreen.class);
		Clip clip = clip(0);
		Clip second = clip(1);
		context.clickScreenButton("ingameedit.edit");
		context.waitForScreen(ClipEditScreen.class);
		context.waitTicks(16);
		context.takeScreenshot("editor");
		check(!clip.edited(), "opening the editor changes nothing");

		int[] box = widget(0, EditBox.class);
		context.getInput().setCursorPos(box[0] + box[2] / 2.0, box[1] + box[3] / 2.0);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.getInput().typeChars("watch this");
		box = widget(1, EditBox.class);
		context.getInput().setCursorPos(box[0] + box[2] / 2.0, box[1] + box[3] / 2.0);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.getInput().typeChars("wow!");
		context.waitTick();
		check(clip.firstWord.equals("watch this") && clip.hitWord.equals("wow!") && clip.words == Clip.Words.OWN, "own words");

		double length = clip.end() - clip.start();
		int[] bar = widget(0, trimBar());
		int y = bar[1] + bar[3] / 3;
		drag(bar[0] + 10, bar[0] + bar[2] / 5, y, "editor_trim");
		drag(bar[0] + bar[2] - 10, bar[0] + bar[2] * 9 / 10, y, null);
		System.out.printf(Locale.ROOT, "[EDITTEST] trimmed %.2f s to %.2f s%n", length, clip.end() - clip.start());
		check(Math.abs((clip.end() - clip.start()) / length - 0.7) < 0.05, "the ends can be dragged");
		double event = clip.event();
		int hitX = (int) (bar[0] + bar[2] * (event - clip.firstTime()) / (clip.lastTime() - clip.firstTime()));
		drag(hitX, hitX - bar[2] / 10, y, null);
		check(clip.event() < event - 0.1, "the hit can be moved");

		context.runOnClient(mc -> {
			clip.look = Clip.Look.NOIR;
			clip.zoom = 1.5f;
			clip.speed = 0.5f;
			clip.flip = true;
			clip.favorite = true;
			mc.gui.screen().resize(mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight());
		});
		for (int i = 0; i < 4; i++) {
			context.waitTicks(6);
			context.takeScreenshot("editor_noir_" + i);
		}
		for (Clip.Look look : Clip.Look.values()) {
			context.runOnClient(mc -> clip.look = look);
			context.waitTicks(2);
			context.takeScreenshot("look_" + look.id());
		}
		inSmallWindow(() -> context.takeScreenshot("editor_small"));
		context.runOnClient(mc -> clip.look = Clip.Look.NOIR);
		context.clickScreenButton("ingameedit.new_words");
		check(!clip.hitWord.equals("wow!") && !clip.hitWord.isEmpty(), "new words: " + clip.firstWord + " / " + clip.hitWord);
		context.clickScreenButton("gui.done");
		context.waitForScreen(ClipsScreen.class);
		context.waitTicks(2);
		context.takeScreenshot("clips_edited");
		inSmallWindow(() -> context.takeScreenshot("clips_edited_small"));

		// The second ">" belongs to the second clip, but the first one is the first that is active.
		context.runOnClient(mc -> mc.gui.screen().children().stream().filter(child -> child instanceof Button button && button.active
			&& button.getMessage().getString().equals(">")).map(Button.class::cast).findFirst().orElseThrow()
			.onPress(new KeyEvent(InputConstants.KEY_RETURN, 0, 0, false)));
		check(clip(0) == second && clip(1) == clip && context.computeOnClient(mc -> InGameEdit.config().myOrder), "clips can be moved");
		escapeTo(null);

		EditScreen screen = open();
		shot(screen, "my_order", 9.3);
		shot(screen, "my_order", 11.3);
		escapeTo(null);
		context.runOnClient(mc -> InGameEdit.config().myOrder = false);
		screen = open();
		shot(screen, "favorite", 9.3);
		escapeTo(null);
		context.runOnClient(mc -> clip.reset());
		check(!clip.edited() && Math.abs(clip.end() - clip.start() - length) < 1e-6, "reset brings everything back");
	}

	private static Class<?> trimBar() {
		try {
			return Class.forName("ingameedit.TrimBar");
		} catch (ClassNotFoundException e) {
			throw new AssertionError(e);
		}
	}

	private void recordingTime() {
		context.getInput().pressKey(InputConstants.KEY_U);
		context.waitForScreen(ClipsScreen.class);
		context.clickScreenButton("ingameedit.settings");
		context.waitForScreen(SettingsScreen.class);
		context.waitTicks(2);
		context.takeScreenshot("settings");
		int[] before = widget(0, AbstractSliderButton.class);
		context.getInput().setCursorPos(before[0] + before[2] * 0.4, before[1] + before[3] / 2.0);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTick();
		int[] after = widget(1, AbstractSliderButton.class);
		context.getInput().setCursorPos(after[0] + after[2] * 0.2, after[1] + after[3] / 2.0);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTick();
		context.takeScreenshot("settings_long");
		inSmallWindow(() -> context.takeScreenshot("settings_small"));
		context.clickScreenButton("gui.done");
		context.waitForScreen(ClipsScreen.class);
		escapeTo(null);
		double wanted = context.computeOnClient(mc -> InGameEdit.config().secondsBefore + InGameEdit.config().secondsAfter);
		check(wanted > 5, "the recording time can be changed, now " + wanted);
		int count = clips();
		play(200);
		context.getInput().pressKey(InputConstants.KEY_K);
		play(3);
		check(clips() == count + 1, "a long clip was saved");
		Clip clip = clip(count);
		double length = clip.lastTime() - clip.firstTime();
		System.out.printf(Locale.ROOT, "[EDITTEST] long clip: %.2f s of %.2f s, %d frames%n", length, wanted, clip.frames().size());
		check(Math.abs(length - wanted) < 0.2, "clips have the chosen length");
		check(Math.abs(clip.event() - clip.firstTime() - InGameEdit.config().secondsBefore) < 0.2, "the highlight is where it belongs");

		context.runOnClient(mc -> {
			InGameEdit.config().secondsBefore = 10;
			InGameEdit.config().secondsAfter = 10;
		});
		play(30);
		System.out.println("[EDITTEST] longest: " + context.computeOnClient(mc -> Recorder.capacity(InGameEdit.config(), 16 / 9.0)));
		defaults();
	}

	private void noHighlights() {
		command("time set 6000");
		command("tp @s ~ ~ ~ 0 5");
		command("gamemode survival");
		play(70);
		check(clips() == 0, "no clips without highlights");
		EditScreen screen = open();
		shot(screen, "plain", 9.2);
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitFor(mc -> mc.gui.screen() == null);
		check(true, "edit works without highlights and escape closes it");
	}

	private void fight() {
		command("gamerule minecraft:spawn_mobs false");
		command("fill ~-12 ~-1 ~-12 ~12 ~-1 ~12 minecraft:red_concrete");
		command("fill ~-6 ~ ~9 ~6 ~5 ~9 minecraft:quartz_bricks");
		command("effect give @s minecraft:strength 600 20 true");
		command("item replace entity @s weapon.mainhand with minecraft:netherite_sword");

		command("summon minecraft:zombie ~ ~ ~2.5 {NoAI:1b,Rotation:[180f,0f]}");
		play(25);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		play(35);
		check(clips() == 1, "sword kill was clipped, clips=" + clips());

		command("item replace entity @s weapon.offhand with minecraft:totem_of_undying");
		play(10);
		command("damage @s 1000 minecraft:generic");
		play(40);
		check(clips() == 2, "totem was clipped, clips=" + clips());

		command("effect give @s minecraft:resistance 600 4 true");
		command("item replace entity @s weapon.mainhand with minecraft:end_crystal");
		command("summon minecraft:creeper ~2 ~ ~7 {ExplosionRadius:2b,Fuse:1s,ignited:1b}");
		play(40);
		check(clips() == 3, "explosion was clipped, clips=" + clips());

		command("item replace entity @s weapon.mainhand with minecraft:mace");
		command("summon minecraft:iron_golem ~ ~ ~2.5 {NoAI:1b,Rotation:[180f,0f]}");
		command("tp @s ~ ~5 ~ 0 40");
		play(9);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		play(45);
		System.out.println("[EDITTEST] clips after mace: " + clips());

		context.getInput().pressKey(InputConstants.KEY_K);
		play(3);
		check(clips() >= 4, "manual clip, clips=" + clips());
	}

	private void beats() {
		EditScreen screen = open();
		double[] beats = {
			0.1, 0.6, 1.2, 2.0, 2.8, 4.1, 5.2, 6.5, 7.3, 7.7, 7.95,
			8.05, 8.4, 8.9, 9.05, 9.5, 10.05, 10.4, 11.1, 11.6, 12.1, 12.6, 13.1, 14.1, 14.6, 15.1, 16.2, 17.1, 18.2, 19.1,
			20.1, 21.0, 22.5, 23.1, 23.5, 23.85, 24.1, 25.1, 26.2, 26.6, 27.2, 28.2, 29.1, 30.2, 31.6, 32.3, 33.1, 34.05, 34.8, 35.6,
		};
		for (double beat : beats) {
			shot(screen, "beat", beat);
		}
		context.runOnClient(mc -> mc.gui.setScreen(null));
		context.waitTick();
	}

	private EditScreen.State state() {
		return context.computeOnClient(mc -> ((EditScreen) mc.gui.screen()).state());
	}

	private Path videos() {
		return FabricLoader.getInstance().getGameDir().resolve("edit-videos").toAbsolutePath();
	}

	private long videoCount() {
		if (!Files.isDirectory(videos())) {
			return 0;
		}
		try (Stream<Path> files = Files.list(videos())) {
			return files.count();
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	/** Waits for the video that is being saved right now. */
	private void waitForVideo(String name) {
		long start = System.nanoTime();
		boolean shot = false;
		while (state() == EditScreen.State.SAVING) {
			context.waitTick();
			if (!shot && System.nanoTime() - start > 3e9) {
				context.takeScreenshot(name + "_saving");
				shot = true;
			}
			if (System.nanoTime() - start > 120e9) {
				throw new AssertionError("the video was never saved");
			}
		}
		Path file = context.computeOnClient(mc -> ((EditScreen) mc.gui.screen()).saved());
		check(file != null && Files.exists(file) && file.startsWith(videos()), "saved " + file);
		System.out.printf(Locale.ROOT, "[EDITTEST] saving took %.1f s, %d KB%n", (System.nanoTime() - start) / 1e9,
			file.toFile().length() / 1024);
		context.takeScreenshot(name + "_saved");
	}

	/** Uses the menu at the end of the edit, which must be open. */
	private void save() {
		long before = videoCount();
		context.runOnClient(mc -> InGameEdit.config().videoFolder = videos().toString());
		context.takeScreenshot("menu");
		context.clickScreenButton("ingameedit.download");
		check(state() == EditScreen.State.SAVING, "saving started");
		context.waitTicks(20);
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitTick();
		check(state() == EditScreen.State.MENU && videoCount() == before, "saving can be cancelled");

		context.clickScreenButton("ingameedit.download");
		waitForVideo("wide");
		check(videoCount() == before + 1, "one video per save");
		context.clickScreenButton("ingameedit.again");
		context.waitTicks(10);
		check(state() == EditScreen.State.PLAYING, "the edit can be watched again");
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitFor(mc -> mc.gui.screen() == null);
	}

	/** Real speed, with sound, until the menu appears. */
	private void playThrough() {
		int before = clips();
		long start = System.nanoTime();
		open();
		int frames = 0;
		while (state() == EditScreen.State.PLAYING) {
			context.waitTick();
			frames++;
			if (frames % 100 == 0) {
				System.out.println("[EDITTEST] fps " + context.computeOnClient(mc -> mc.getFps()));
			}
			if (System.nanoTime() - start > 40e9) {
				throw new AssertionError("the edit never finished");
			}
		}
		double seconds = (System.nanoTime() - start) / 1e9;
		System.out.printf(Locale.ROOT, "[EDITTEST] full edit took %.2f s, %.0f ticks/s%n", seconds, frames / seconds);
		check(seconds > 14 && seconds < 20, "length of the edit");
		check(clips() == before, "nothing is recorded while the edit plays");
	}

	/** Deletes clips in the menu and brings one back. */
	private void clipsMenu() {
		int before = clips();
		context.getInput().pressKey(InputConstants.KEY_U);
		context.waitForScreen(ClipsScreen.class);
		context.waitTicks(3);
		context.takeScreenshot("clips");
		context.clickScreenButton("ingameedit.delete");
		context.clickScreenButton("ingameedit.delete");
		context.waitTick();
		context.takeScreenshot("clips_deleted");
		check(clips() == before, "nothing is deleted before the screen closes");
		context.clickScreenButton("ingameedit.undo");
		var expected = context.computeOnClient(mc -> {
			var list = new java.util.ArrayList<>(InGameEdit.recorder().clips());
			list.remove(1);
			return list;
		});
		context.clickScreenButton("gui.done");
		context.waitFor(mc -> mc.gui.screen() == null);
		check(context.computeOnClient(mc -> InGameEdit.recorder().clips()).equals(expected), "only the second clip was deleted");

		play(20);
		check(clips() == before - 1, "the deleted clip stays gone");
		EditScreen screen = open();
		shot(screen, "after_delete", 9.3);
		context.runOnClient(mc -> screen.edit().freezeAt(100));
		context.waitFor(mc -> ((EditScreen) mc.gui.screen()).state() == EditScreen.State.MENU);
		context.takeScreenshot("menu_clips");
		context.clickScreenButton("ingameedit.clips");
		context.waitForScreen(ClipsScreen.class);
		context.clickScreenButton("ingameedit.delete");
		context.clickScreenButton("ingameedit.watch");
		context.waitForScreen(EditScreen.class);
		check(clips() == before - 2, "watching from the clips screen applies the deletion");
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitFor(mc -> mc.gui.screen() == null);

		context.getInput().pressKey(InputConstants.KEY_U);
		context.waitForScreen(ClipsScreen.class);
		context.getInput().resizeWindow(700, 500);
		context.waitTicks(3);
		context.takeScreenshot("clips_small");
		for (int i = clips(); i > 0; i--) {
			context.clickScreenButton("ingameedit.delete");
		}
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitFor(mc -> mc.gui.screen() == null);
		check(clips() == 0, "all clips can be deleted");
		context.getInput().pressKey(InputConstants.KEY_U);
		context.waitForScreen(ClipsScreen.class);
		context.waitTicks(2);
		context.takeScreenshot("clips_none");
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitFor(mc -> mc.gui.screen() == null);
		context.getInput().resizeWindow(1280, 720);
		play(70);
		context.getInput().pressKey(InputConstants.KEY_K);
		play(3);
		check(clips() == 1, "new clips work after deleting all, clips=" + clips());
	}

	private void escape() {
		play(5);
		open();
		context.getInput().resizeWindow(900, 1200);
		context.waitTicks(3);
		shot(context.computeOnClient(mc -> (EditScreen) mc.gui.screen()), "tall", 9.3);
		shot(context.computeOnClient(mc -> (EditScreen) mc.gui.screen()), "tall", 2.8);
		context.getInput().pressKey(InputConstants.KEY_S);
		context.waitTick();
		waitForVideo("tall");
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitFor(mc -> mc.gui.screen() == null);
		play(10);
		check(true, "window resize while playing");
	}
}
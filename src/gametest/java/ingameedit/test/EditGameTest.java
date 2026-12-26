package ingameedit.test;

import ingameedit.ClipsScreen;
import ingameedit.Config;
import ingameedit.EditScreen;
import ingameedit.InGameEdit;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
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
			world.getClientWorld().waitForChunksRender();
			noHighlights();
			fight();
			beats();
			playThrough();
			save();
			clipsMenu();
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
		context.getInput().pressKey(GLFW.GLFW_KEY_J);
		context.waitForScreen(EditScreen.class);
		return context.computeOnClient(mc -> (EditScreen) mc.screen);
	}

	private void shot(EditScreen screen, String name, double beat) {
		context.runOnClient(mc -> screen.edit().freezeAt(beat));
		context.waitTick();
		context.takeScreenshot(String.format(Locale.ROOT, "%s_%05.2f", name, beat));
	}

	private void noHighlights() {
		command("time set 6000");
		command("tp @s ~ ~ ~ 0 5");
		command("gamemode survival");
		play(70);
		check(clips() == 0, "no clips without highlights");
		EditScreen screen = open();
		shot(screen, "plain", 9.2);
		context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
		context.waitFor(mc -> mc.screen == null);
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
		context.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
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
		context.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
		play(45);
		System.out.println("[EDITTEST] clips after mace: " + clips());

		context.getInput().pressKey(GLFW.GLFW_KEY_K);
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
		context.runOnClient(mc -> mc.setScreen(null));
		context.waitTick();
	}

	private EditScreen.State state() {
		return context.computeOnClient(mc -> ((EditScreen) mc.screen).state());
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
		Path file = context.computeOnClient(mc -> ((EditScreen) mc.screen).saved());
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
		context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
		context.waitTick();
		check(state() == EditScreen.State.MENU && videoCount() == before, "saving can be cancelled");

		context.clickScreenButton("ingameedit.download");
		waitForVideo("wide");
		check(videoCount() == before + 1, "one video per save");
		context.clickScreenButton("ingameedit.again");
		context.waitTicks(10);
		check(state() == EditScreen.State.PLAYING, "the edit can be watched again");
		context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
		context.waitFor(mc -> mc.screen == null);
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
		context.getInput().pressKey(GLFW.GLFW_KEY_U);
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
		context.waitFor(mc -> mc.screen == null);
		check(context.computeOnClient(mc -> InGameEdit.recorder().clips()).equals(expected), "only the second clip was deleted");

		play(20);
		check(clips() == before - 1, "the deleted clip stays gone");
		EditScreen screen = open();
		shot(screen, "after_delete", 9.3);
		context.runOnClient(mc -> screen.edit().freezeAt(100));
		context.waitFor(mc -> ((EditScreen) mc.screen).state() == EditScreen.State.MENU);
		context.takeScreenshot("menu_clips");
		context.clickScreenButton("ingameedit.clips");
		context.waitForScreen(ClipsScreen.class);
		context.clickScreenButton("ingameedit.delete");
		context.clickScreenButton("ingameedit.watch");
		context.waitForScreen(EditScreen.class);
		check(clips() == before - 2, "watching from the clips screen applies the deletion");
		context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
		context.waitFor(mc -> mc.screen == null);

		context.getInput().pressKey(GLFW.GLFW_KEY_U);
		context.waitForScreen(ClipsScreen.class);
		context.getInput().resizeWindow(700, 500);
		context.waitTicks(3);
		context.takeScreenshot("clips_small");
		for (int i = clips(); i > 0; i--) {
			context.clickScreenButton("ingameedit.delete");
		}
		context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
		context.waitFor(mc -> mc.screen == null);
		check(clips() == 0, "all clips can be deleted");
		context.getInput().pressKey(GLFW.GLFW_KEY_U);
		context.waitForScreen(ClipsScreen.class);
		context.waitTicks(2);
		context.takeScreenshot("clips_none");
		context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
		context.waitFor(mc -> mc.screen == null);
		context.getInput().resizeWindow(1280, 720);
		play(70);
		context.getInput().pressKey(GLFW.GLFW_KEY_K);
		play(3);
		check(clips() == 1, "new clips work after deleting all, clips=" + clips());
	}

	private void escape() {
		play(5);
		open();
		context.getInput().resizeWindow(900, 1200);
		context.waitTicks(3);
		shot(context.computeOnClient(mc -> (EditScreen) mc.screen), "tall", 9.3);
		shot(context.computeOnClient(mc -> (EditScreen) mc.screen), "tall", 2.8);
		context.getInput().pressKey(GLFW.GLFW_KEY_S);
		context.waitTick();
		waitForVideo("tall");
		context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
		context.waitFor(mc -> mc.screen == null);
		play(10);
		check(true, "window resize while playing");
	}
}
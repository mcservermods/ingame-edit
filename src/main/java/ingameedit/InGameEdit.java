package ingameedit;

import com.mojang.blaze3d.platform.InputConstants;
import ingameedit.audio.Soundtrack;
import ingameedit.audio.Track;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.concurrent.CompletableFuture;

public final class InGameEdit implements ClientModInitializer {
	public static final String ID = "ingameedit";
	public static final Logger LOGGER = LoggerFactory.getLogger("In-Game Edit");

	private static Config config;
	private static Recorder recorder;
	private static Highlights highlights;
	private static Soundtrack soundtrack;
	private static KeyMapping playKey;
	private static KeyMapping clipKey;
	private static KeyMapping clipsKey;
	private static boolean waitingForSong;

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(ID, path);
	}

	public static Config config() {
		return config;
	}

	public static Recorder recorder() {
		return recorder;
	}

	public static Highlights highlights() {
		return highlights;
	}

	@Override
	public void onInitializeClient() {
		config = Config.load();
		recorder = new Recorder(config);
		highlights = new Highlights(recorder, config);
		soundtrack = new Soundtrack(config);
		soundtrack.get(); // Start loading now so that the first edit opens at once.

		KeyMapping.Category category = KeyMapping.Category.register(id("main"));
		playKey = KeyBindingHelper.registerKeyBinding(
			new KeyMapping("key.ingameedit.play", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_J, category));
		clipKey = KeyBindingHelper.registerKeyBinding(
			new KeyMapping("key.ingameedit.clip", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_K, category));
		clipsKey = KeyBindingHelper.registerKeyBinding(
			new KeyMapping("key.ingameedit.clips", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_U, category));

		highlights.register();
		ClientTickEvents.END_CLIENT_TICK.register(InGameEdit::tick);
	}

	private static void tick(Minecraft minecraft) {
		while (clipKey.consumeClick()) {
			if (highlights.clipNow()) {
				message(minecraft, Component.translatable("ingameedit.clipped", recorder.clipCount()));
			}
		}
		while (playKey.consumeClick()) {
			play(minecraft);
		}
		while (clipsKey.consumeClick()) {
			if (minecraft.level != null && minecraft.screen == null) {
				minecraft.setScreen(new ClipsScreen(recorder));
			}
		}
	}

	static void play(Minecraft minecraft) {
		if (waitingForSong || minecraft.level == null || minecraft.screen != null) {
			return;
		}
		CompletableFuture<Track> song = soundtrack.get();
		waitingForSong = true;
		if (!song.isDone()) {
			message(minecraft, Component.translatable("ingameedit.loading"));
		}
		song.whenCompleteAsync((track, error) -> {
			waitingForSong = false;
			if (error != null) {
				LOGGER.error("Could not prepare the soundtrack", error);
				return;
			}
			if (minecraft.level != null && minecraft.screen == null) {
				open(minecraft, track);
			}
		}, minecraft);
	}

	private static void open(Minecraft minecraft, Track track) {
		if (soundtrack.failedFile() != null) {
			message(minecraft, Component.translatable("ingameedit.song_failed", soundtrack.failedFile()));
		}
		List<Clip> clips = recorder.clipsForEdit();
		if (clips.isEmpty()) {
			message(minecraft, Component.translatable("ingameedit.nothing", playKey.getTranslatedKeyMessage()));
			return;
		}
		minecraft.setScreen(new EditScreen(new Edit(minecraft, clips, track, config)));
	}

	private static void message(Minecraft minecraft, Component text) {
		if (minecraft.player != null) {
			minecraft.player.displayClientMessage(text, true);
		}
	}
}
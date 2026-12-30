package ingameedit;

import com.mojang.blaze3d.platform.InputConstants;
import ingameedit.audio.Soundtrack;
import ingameedit.audio.Track;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Stream;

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
	/** What "surprise me" plays next. Known in advance so that its song can be loaded. */
	private static Style surprise;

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

	public static Soundtrack soundtrack() {
		return soundtrack;
	}

	/** The style that plays next. Its song starts to load if it has not yet. */
	static Style prepare() {
		if (surprise == null) {
			surprise = otherThan(null);
		}
		Style style = Config.SURPRISE.equals(config.style) ? surprise : Style.byId(config.style);
		soundtrack.get(style);
		return style;
	}

	private static Style otherThan(Style last) {
		List<Style> others = Stream.of(Style.values()).filter(style -> style != last).toList();
		return others.get(ThreadLocalRandom.current().nextInt(others.size()));
	}

	@Override
	public void onInitializeClient() {
		config = Config.load();
		recorder = new Recorder(config);
		highlights = new Highlights(recorder, config);
		soundtrack = new Soundtrack(config);
		prepare(); // Start loading now so that the first edit opens at once.

		KeyMapping.Category category = KeyMapping.Category.register(id("main"));
		playKey = KeyMappingHelper.registerKeyMapping(
			new KeyMapping("key.ingameedit.play", InputConstants.Type.KEYBOARD, InputConstants.KEY_J, category));
		clipKey = KeyMappingHelper.registerKeyMapping(
			new KeyMapping("key.ingameedit.clip", InputConstants.Type.KEYBOARD, InputConstants.KEY_K, category));
		clipsKey = KeyMappingHelper.registerKeyMapping(
			new KeyMapping("key.ingameedit.clips", InputConstants.Type.KEYBOARD, InputConstants.KEY_U, category));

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
			play(minecraft, null);
		}
		while (clipsKey.consumeClick()) {
			if (minecraft.level != null && minecraft.gui.screen() == null) {
				minecraft.gui.setScreen(new ClipsScreen());
			}
		}
	}

	/**  wanted null for the style from the settings */
	private static void play(Minecraft minecraft, Style wanted) {
		if (waitingForSong || minecraft.level == null || minecraft.gui.screen() != null) {
			return;
		}
		Style style = wanted != null ? wanted : prepare();
		CompletableFuture<Track> song = soundtrack.get(style);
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
			if (minecraft.level != null && minecraft.gui.screen() == null) {
				open(minecraft, track, style);
			}
		}, minecraft);
	}

	/**
	 * Leaves the current menu and plays a new edit.
	 *
	 * @param style null for the one from the settings
	 */
	static void playFromMenu(Minecraft minecraft, Style style) {
		minecraft.gui.setScreen(null);
		play(minecraft, style);
	}

	private static void open(Minecraft minecraft, Track track, Style style) {
		if (soundtrack.failedFile() != null) {
			message(minecraft, Component.translatable("ingameedit.song_failed", soundtrack.failedFile()));
		}
		List<Clip> clips = recorder.clipsForEdit();
		if (clips.isEmpty()) {
			message(minecraft, Component.translatable("ingameedit.nothing", playKey.getTranslatedKeyMessage()));
			return;
		}
		minecraft.gui.setScreen(new EditScreen(new Edit(minecraft, clips, track, config, style,
			ThreadLocalRandom.current().nextLong())));
		if (style == surprise) {
			surprise = otherThan(style);
			prepare();
		}
	}

	private static void message(Minecraft minecraft, Component text) {
		if (minecraft.player != null) {
			minecraft.player.sendOverlayMessage(text);
		}
	}
}
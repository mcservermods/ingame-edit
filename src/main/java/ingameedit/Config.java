package ingameedit;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Settings, stored in config/ingame-edit/settings.json next to the user's song. */
public final class Config {
	/** Value of {@link #style} for another style every time. */
	public static final String SURPRISE = "surprise";
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	/** Clip kills, totems, explosions and so on without pressing a key. */
	public boolean autoClip = true;
	/** Big words over the clips. */
	public boolean words = true;
	/** Tones down flashes and shaking. */
	public boolean reduceFlashes = false;
	public float volume = 1f;
	/** Tempo of the user's song, 0 = detect. */
	public float songBpm = 0f;
	/** Second of the user's song where the edit starts, -1 = detect. */
	public float songStart = -1f;
	/** Height of the recorded frames. More looks sharper and needs more video memory. */
	public int clipHeight = 360;
	public int clipFps = 30;
	public int maxClips = 7;
	/** Seconds to keep before and after a highlight. */
	public double secondsBefore = 1.25;
	public double secondsAfter = 0.75;
	/** Name of a {@link Style}, or "surprise" for another one every time. */
	public String style = Style.PHONK.id();
	/** See {@link ingameedit.audio.Soundtrack}. */
	public String song = "";
	/** Play clips in the order of the clips screen instead of putting the best ones where the music hits hardest. */
	public boolean myOrder = false;
	/** Where saved videos go, empty = the Downloads folder. */
	public String videoFolder = "";

	public static Path folder() {
		return FabricLoader.getInstance().getConfigDir().resolve("ingame-edit");
	}

	public static Config load() {
		Path file = folder().resolve("settings.json");
		Config config = null;
		if (Files.exists(file)) {
			try {
				config = GSON.fromJson(Files.readString(file), Config.class);
			} catch (IOException | JsonParseException e) {
				InGameEdit.LOGGER.warn("Could not read {}, using the default settings", file, e);
				return new Config();
			}
		}
		if (config == null) {
			config = new Config();
		}
		if (config.videoFolder == null) {
			config.videoFolder = "";
		}
		if (config.song == null) {
			config.song = "";
		}
		if (!SURPRISE.equals(config.style) && Style.byId(config.style) == null) {
			config.style = Style.PHONK.id();
		}
		config.secondsBefore = Math.clamp(config.secondsBefore, 0.25, 10);
		config.secondsAfter = Math.clamp(config.secondsAfter, 0.25, 10);
		config.volume = Math.clamp(config.volume, 0f, 1f);
		config.songBpm = config.songBpm <= 0 ? 0 : Math.clamp(config.songBpm, 60f, 240f);
		config.clipHeight = Math.clamp(config.clipHeight, 180, 1080);
		config.clipFps = Math.clamp(config.clipFps, 15, 60);
		config.maxClips = Math.clamp(config.maxClips, 1, 13);
		config.save();
		return config;
	}

	public void save() {
		Path file = folder().resolve("settings.json");
		try {
			Files.createDirectories(folder());
			Files.writeString(file, GSON.toJson(this));
		} catch (IOException e) {
			InGameEdit.LOGGER.warn("Could not save {}", file, e);
		}
	}
}
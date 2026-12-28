package ingameedit.audio;

import ingameedit.Config;
import ingameedit.InGameEdit;
import ingameedit.Style;
import net.minecraft.util.Util;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;

/** Uses the song that the player picked from the config folder, or the one that belongs to the style. */
public final class Soundtrack {
	/** Value of {@link Config#song} for the song of the style. */
	public static final String OWN = "own";
	/** Value of {@link Config#song} for the first file in the folder, or the song of the style if there is none. */
	public static final String AUTO = "";

	private final Config config;
	private final Map<Style, CompletableFuture<Track>> builtIn = new HashMap<>();
	/** The player's song, cut to fit each style. Only for the file in fileKey. */
	private final Map<Style, CompletableFuture<Track>> cut = new HashMap<>();
	private String fileKey;
	private volatile String failedFile;

	public Soundtrack(Config config) {
		this.config = config;
	}

	/** Loads in the background. Notices when the song file was changed since the last call. */
	public CompletableFuture<Track> get(Style style) {
		Path song = song();
		if (song == null) {
			return builtIn.computeIfAbsent(style, s -> CompletableFuture.supplyAsync(() -> Songs.create(s), Util.backgroundExecutor()));
		}
		String key = key(song);
		if (!key.equals(fileKey)) {
			fileKey = key;
			failedFile = null;
			cut.clear();
		}
		return cut.computeIfAbsent(style, s -> CompletableFuture.supplyAsync(() -> load(song, s), Util.backgroundExecutor()));
	}

	/** Name of the player's song if it could not be used, otherwise null. */
	public String failedFile() {
		return song() == null ? null : failedFile;
	}

	private Track load(Path song, Style style) {
		try {
			SongReader.Pcm pcm = SongReader.read(song);
			Track track = BeatFinder.cut(pcm.stereo(), pcm.rate(), config.songBpm, config.songStart, style.timeline);
			InGameEdit.LOGGER.info("Using {} at {} BPM", song.getFileName(), track.bpm());
			return track;
		} catch (IOException | RuntimeException e) {
			InGameEdit.LOGGER.warn("Could not use {}", song, e);
			failedFile = song.getFileName().toString();
			return Songs.create(style);
		}
	}

	/** The file to use now, or null for the song of the style. */
	public Path song() {
		if (OWN.equals(config.song)) {
			return null;
		}
		List<Path> files = files();
		if (AUTO.equals(config.song)) {
			return files.isEmpty() ? null : files.getFirst();
		}
		return files.stream().filter(file -> file.getFileName().toString().equals(config.song)).findFirst().orElse(null);
	}

	/** All songs in the config folder. */
	public static List<Path> files() {
		if (!Files.isDirectory(Config.folder())) {
			return List.of();
		}
		try (Stream<Path> files = Files.list(Config.folder())) {
			return files.filter(Files::isRegularFile).filter(Soundtrack::isSong).sorted().toList();
		} catch (IOException e) {
			InGameEdit.LOGGER.warn("Could not look for songs", e);
			return List.of();
		}
	}

	public static boolean isSong(Path file) {
		return file.getFileName().toString().toLowerCase(Locale.ROOT).matches(".*\\.(mp3|ogg|wav)");
	}

	private static String key(Path song) {
		try {
			return song + "|" + Files.size(song) + "|" + Files.getLastModifiedTime(song);
		} catch (IOException e) {
			return song.toString();
		}
	}
}

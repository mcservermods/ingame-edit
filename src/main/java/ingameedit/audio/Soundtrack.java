package ingameedit.audio;

import ingameedit.Config;
import ingameedit.InGameEdit;
import net.minecraft.util.Util;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;

/** Uses the song from the config folder if there is one, and the built-in track otherwise. */
public final class Soundtrack {
	private final Config config;
	private String loadedKey;
	private CompletableFuture<Track> track;
	private volatile String failedFile;

	public Soundtrack(Config config) {
		this.config = config;
	}

	/** Loads in the background. Notices when the song file was changed since the last call. */
	public CompletableFuture<Track> get() {
		Path song = findSong();
		String key = key(song);
		if (track == null || !key.equals(loadedKey)) {
			loadedKey = key;
			failedFile = null;
			track = CompletableFuture.supplyAsync(() -> load(song), Util.backgroundExecutor());
		}
		return track;
	}

	/** Name of the user's song if it could not be used, otherwise null. */
	public String failedFile() {
		return failedFile;
	}

	private Track load(Path song) {
		if (song != null) {
			try {
				SongReader.Pcm pcm = SongReader.read(song);
				Track cut = BeatFinder.cut(pcm.stereo(), pcm.rate(), config.songBpm, config.songStart);
				InGameEdit.LOGGER.info("Using {} at {} BPM", song.getFileName(), cut.bpm());
				return cut;
			} catch (IOException | RuntimeException e) {
				InGameEdit.LOGGER.warn("Could not use {}", song, e);
				failedFile = song.getFileName().toString();
			}
		}
		return Synth.create();
	}

	private static Path findSong() {
		if (!Files.isDirectory(Config.folder())) {
			return null;
		}
		try (Stream<Path> files = Files.list(Config.folder())) {
			return files.filter(Files::isRegularFile)
				.filter(f -> f.getFileName().toString().toLowerCase(Locale.ROOT).matches(".*\\.(mp3|ogg|wav)"))
				.min(Comparator.comparing(f -> f.getFileName().toString()))
				.orElse(null);
		} catch (IOException e) {
			InGameEdit.LOGGER.warn("Could not look for a song", e);
			return null;
		}
	}

	private static String key(Path song) {
		if (song == null) {
			return "";
		}
		try {
			return song + "|" + Files.size(song) + "|" + Files.getLastModifiedTime(song);
		} catch (IOException e) {
			return song.toString();
		}
	}
}
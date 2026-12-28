package ingameedit.audio;

import ingameedit.InGameEdit;
import org.lwjgl.openal.AL;
import org.lwjgl.openal.AL10;
import org.lwjgl.openal.AL11;
import org.lwjgl.system.MemoryUtil;

import java.nio.ShortBuffer;

/**
 * Plays a track straight through the game's OpenAL device and tells the time by it, so that picture and music
 * stay together. Without a working sound device it just keeps the time.
 */
public final class Player implements AutoCloseable {
	private int source;
	private int buffer;
	private long startNanos;

	public void start(Track track, float volume) {
		start(track, volume, 0);
	}

	/** Starts in the middle of the track. */
	public void start(Track track, float volume, double from) {
		close();
		try {
			AL.getCapabilities(); // Throws if the game has no sound device.
			AL10.alGetError();
			ShortBuffer pcm = MemoryUtil.memAllocShort(track.pcm().length);
			try {
				pcm.put(track.pcm()).flip();
				buffer = AL10.alGenBuffers();
				AL10.alBufferData(buffer, AL10.AL_FORMAT_STEREO16, pcm, track.sampleRate());
			} finally {
				MemoryUtil.memFree(pcm);
			}
			source = AL10.alGenSources();
			AL10.alSourcei(source, AL10.AL_BUFFER, buffer);
			AL10.alSourcei(source, AL10.AL_SOURCE_RELATIVE, AL10.AL_TRUE);
			AL10.alSourcef(source, AL10.AL_GAIN, volume);
			AL10.alSourcef(source, AL11.AL_SEC_OFFSET, (float) from);
			AL10.alSourcePlay(source);
			int error = AL10.alGetError();
			if (error != AL10.AL_NO_ERROR) {
				InGameEdit.LOGGER.warn("Playing the edit without music, OpenAL error {}", error);
				close();
			}
		} catch (IllegalStateException e) {
			InGameEdit.LOGGER.warn("Playing the edit without music: {}", e.getMessage());
		}
		startNanos = System.nanoTime() - (long) (from * 1e9);
	}

	/** Seconds since the start of the track. */
	public double seconds() {
		double seconds = (System.nanoTime() - startNanos) / 1e9;
		if (source != 0 && AL10.alGetSourcei(source, AL10.AL_SOURCE_STATE) == AL10.AL_PLAYING) {
			double heard = AL10.alGetSourcef(source, AL11.AL_SEC_OFFSET);
			// OpenAL reports the position in small jumps, so only follow it when the two drift apart.
			if (Math.abs(heard - seconds) > 0.05) {
				startNanos += (long) ((seconds - heard) * 1e9);
				seconds = heard;
			}
		}
		return seconds;
	}

	@Override
	public void close() {
		if (source == 0 && buffer == 0) {
			return;
		}
		if (source != 0) {
			AL10.alSourceStop(source);
			AL10.alSourcei(source, AL10.AL_BUFFER, 0);
			AL10.alDeleteSources(source);
			source = 0;
		}
		if (buffer != 0) {
			AL10.alDeleteBuffers(buffer);
			buffer = 0;
		}
		AL10.alGetError();
	}
}
package ingameedit.audio;

import javazoom.jl.decoder.Bitstream;
import javazoom.jl.decoder.BitstreamException;
import javazoom.jl.decoder.Decoder;
import javazoom.jl.decoder.DecoderException;
import javazoom.jl.decoder.Header;
import javazoom.jl.decoder.SampleBuffer;
import org.lwjgl.stb.STBVorbis;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.system.libc.LibCStdlib;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.UnsupportedAudioFileException;
import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.ShortBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Locale;

/** Decodes .mp3, .ogg and .wav files to 16-bit stereo. */
public final class SongReader {
	/** Longer files would need too much memory, and nobody makes a 15 second edit out of an hour. */
	private static final int MAX_SECONDS = 12 * 60;

	private SongReader() {
	}

	public record Pcm(short[] stereo, int rate) {
	}

	public static Pcm read(Path file) throws IOException {
		String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
		Pcm pcm = name.endsWith(".mp3") ? mp3(file) : name.endsWith(".ogg") ? ogg(file) : wav(file);
		if (pcm.stereo.length == 0) {
			throw new IOException("the file contains no sound");
		}
		return pcm;
	}

	private static Pcm mp3(Path file) throws IOException {
		short[] out = new short[1 << 20];
		int length = 0;
		int rate = 0;
		try (InputStream in = new BufferedInputStream(Files.newInputStream(file))) {
			Bitstream stream = new Bitstream(in);
			Decoder decoder = new Decoder();
			Header header;
			while ((header = stream.readFrame()) != null) {
				SampleBuffer frame = (SampleBuffer) decoder.decodeFrame(header, stream);
				rate = frame.getSampleFrequency();
				int channels = frame.getChannelCount();
				int count = frame.getBufferLength() / channels;
				if (length + count * 2 > out.length) {
					out = Arrays.copyOf(out, out.length * 2);
				}
				short[] samples = frame.getBuffer();
				for (int i = 0; i < count; i++) {
					out[length++] = samples[i * channels];
					out[length++] = samples[i * channels + channels - 1];
				}
				stream.closeFrame();
				if (length / 2 > (long) MAX_SECONDS * rate) {
					break;
				}
			}
		} catch (BitstreamException | DecoderException e) {
			throw new IOException("not a valid mp3 file", e);
		}
		return new Pcm(Arrays.copyOf(out, length), rate);
	}

	private static Pcm ogg(Path file) throws IOException {
		byte[] bytes = Files.readAllBytes(file);
		ByteBuffer data = MemoryUtil.memAlloc(bytes.length);
		try (MemoryStack stack = MemoryStack.stackPush()) {
			data.put(bytes).flip();
			IntBuffer channels = stack.mallocInt(1);
			IntBuffer rate = stack.mallocInt(1);
			ShortBuffer decoded = STBVorbis.stb_vorbis_decode_memory(data, channels, rate);
			if (decoded == null) {
				throw new IOException("not a valid ogg vorbis file");
			}
			try {
				int c = channels.get(0);
				int frames = (int) Math.min(decoded.remaining() / c, (long) MAX_SECONDS * rate.get(0));
				short[] out = new short[frames * 2];
				for (int i = 0; i < frames; i++) {
					out[i * 2] = decoded.get(i * c);
					out[i * 2 + 1] = decoded.get(i * c + Math.min(1, c - 1));
				}
				return new Pcm(out, rate.get(0));
			} finally {
				LibCStdlib.free(decoded);
			}
		} finally {
			MemoryUtil.memFree(data);
		}
	}

	private static Pcm wav(Path file) throws IOException {
		try (AudioInputStream in = AudioSystem.getAudioInputStream(file.toFile())) {
			AudioFormat source = in.getFormat();
			int c = source.getChannels();
			int rate = (int) source.getSampleRate();
			AudioFormat wanted = new AudioFormat(rate, 16, c, true, false);
			try (AudioInputStream converted = AudioSystem.getAudioInputStream(wanted, in)) {
				byte[] bytes = converted.readNBytes(MAX_SECONDS * rate * 2 * c);
				int frames = bytes.length / (2 * c);
				short[] out = new short[frames * 2];
				for (int i = 0; i < frames; i++) {
					out[i * 2] = sample(bytes, i * c);
					out[i * 2 + 1] = sample(bytes, i * c + Math.min(1, c - 1));
				}
				return new Pcm(out, rate);
			}
		} catch (UnsupportedAudioFileException | IllegalArgumentException e) {
			throw new IOException("not a supported wav file", e);
		}
	}

	private static short sample(byte[] bytes, int index) {
		return (short) (bytes[index * 2] & 255 | bytes[index * 2 + 1] << 8);
	}
}
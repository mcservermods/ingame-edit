package ingameedit.video;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import ingameedit.InGameEdit;
import ingameedit.audio.Track;
import net.minecraft.util.Util;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

/**
 * Draws an edit picture by picture, as fast as the computer can, and saves it as a video with music.
 * Everything here runs on the render thread, except {@link #encode()}.
 */
public final class VideoExport implements AutoCloseable {
	public static final int FPS = 60;
	private static final int LONG_SIDE = 1920;
	private static final int SHORT_SIDE = 1080;
	/** Pictures on their way from the graphics card to the encoder. */
	private static final int IN_FLIGHT = 6;
	/** Time for drawing per game frame, so that the progress bar and the cancel button keep working. */
	private static final long STEP_NANOS = 12_000_000;

	/** Draws the edit at a time in seconds. */
	public interface Painter {
		void paint(RenderTarget target, double seconds);
	}

	private record Picture(byte[] rgba, long index) {
	}

	private final Painter painter;
	private final Track track;
	private final String folder;
	private final int width;
	private final int height;
	private final int frames;
	private final TextureTarget target;
	private final ArrayDeque<GpuBuffer> freeBuffers = new ArrayDeque<>();
	private final BlockingQueue<byte[]> freePictures = new ArrayBlockingQueue<>(IN_FLIGHT);
	private final BlockingQueue<Picture> pictures = new ArrayBlockingQueue<>(IN_FLIGHT);
	private int drawn;
	private boolean closed;

	private volatile boolean cancelled;
	private volatile int encoded;
	private volatile Path result;
	private volatile Throwable error;

	/** Windows is the only system that brings its own video encoder. */
	public static boolean supported() {
		return Util.getPlatform() == Util.OS.WINDOWS;
	}

	/** Without a folder, the video goes to the user's downloads. */
	public VideoExport(Painter painter, Track track, double seconds, double aspect, String folder) {
		this.painter = painter;
		this.track = track;
		this.folder = folder;
		frames = (int) Math.ceil(seconds * FPS);
		double maxWidth = aspect >= 1 ? LONG_SIDE : SHORT_SIDE;
		double maxHeight = aspect >= 1 ? SHORT_SIDE : LONG_SIDE;
		double scale = Math.min(maxWidth / aspect, maxHeight);
		width = even(scale * aspect);
		height = even(scale);
		target = new TextureTarget("In-game edit video", width, height, GpuFormat.RGBA8_UNORM, null);
		for (int i = 0; i < IN_FLIGHT; i++) {
			freeBuffers.add(RenderSystem.getDevice().createBuffer(() -> "In-game edit video",
				GpuBuffer.USAGE_MAP_READ | GpuBuffer.USAGE_COPY_DST, (long) width * height * 4));
			freePictures.add(new byte[width * height * 4]);
		}
		Thread thread = new Thread(this::encode, "In-game edit video");
		thread.setDaemon(true);
		thread.start();
	}

	private static int even(double size) {
		return Math.max(2, (int) Math.round(size / 2) * 2);
	}

	public float progress() {
		return encoded / (float) frames;
	}

	/** The finished video, or null while it is not done. */
	public Path result() {
		return result;
	}

	public Throwable error() {
		return error;
	}

	/** Draws a few more pictures. */
	public void step() {
		long end = System.nanoTime() + STEP_NANOS;
		while (!closed && error == null && drawn < frames && !freeBuffers.isEmpty() && System.nanoTime() < end) {
			byte[] rgba = freePictures.poll();
			if (rgba == null) {
				return; // The encoder is busy.
			}
			painter.paint(target, drawn / (double) FPS);
			read(new Picture(rgba, drawn++));
		}
	}

	private void read(Picture picture) {
		GpuBuffer buffer = freeBuffers.removeFirst();
		RenderSystem.getDevice().createCommandEncoder().copyTextureToBuffer(target.getColorTexture(), buffer, 0, 0);
		// The callback comes in a later frame, when the graphics card is done, and in the right order.
		RenderSystem.queueFencedTask(() -> {
			if (closed) {
				buffer.close();
				return;
			}
			try (GpuBufferSlice.MappedView view = buffer.map(true, false)) {
				view.data().get(0, picture.rgba);
			}
			freeBuffers.addLast(buffer);
			pictures.add(picture); // Never full: there are only as many pictures as places.
		});
	}

	/** Cancels the video if it is not finished yet. */
	@Override
	public void close() {
		if (closed) {
			return;
		}
		closed = true;
		cancelled = true;
		freeBuffers.forEach(GpuBuffer::close);
		freeBuffers.clear();
		target.destroyBuffers();
	}

	// ---- Encoder thread

	private void encode() {
		Path temp = null;
		try {
			temp = Files.createTempFile("ingame-edit", ".mp4");
			int rate = track.sampleRate() == 48000 ? 48000 : 44100;
			byte[] sound = sound(track, rate, (int) ((long) frames * rate / FPS));
			try (Mp4Writer writer = new Mp4Writer(temp, width, height, FPS, rate)) {
				byte[] nv12 = new byte[width * height * 3 / 2];
				int soundDone = 0;
				while (encoded < frames) {
					Picture picture = pictures.poll(100, TimeUnit.MILLISECONDS);
					if (cancelled) {
						return;
					}
					if (picture == null) {
						continue;
					}
					toNv12(picture.rgba, nv12, width, height);
					freePictures.add(picture.rgba);
					writer.video(nv12, picture.index);
					int soundEnd = (int) ((picture.index + 1) * rate / FPS) * 4;
					writer.audio(Arrays.copyOfRange(sound, soundDone, soundEnd), soundEnd - soundDone, soundDone / 4);
					soundDone = soundEnd;
					encoded++;
				}
				writer.finish();
			}
			result = moveToFolder(temp);
			InGameEdit.LOGGER.info("Saved {} ({}x{}, {} frames)", result, width, height, frames);
		} catch (IOException | InterruptedException | RuntimeException | LinkageError e) {
			InGameEdit.LOGGER.error("Could not save the video", e);
			error = e;
		} finally {
			if (temp != null) {
				try {
					Files.deleteIfExists(temp);
				} catch (IOException e) {
					InGameEdit.LOGGER.warn("Could not delete {}", temp, e);
				}
			}
		}
	}

	private Path moveToFolder(Path temp) throws IOException {
		Path to = folder.isBlank() ? Mp4Writer.downloads() : Path.of(folder);
		if (to == null) {
			to = Path.of(System.getProperty("user.home"), "Downloads");
		}
		Files.createDirectories(to);
		String name = "Minecraft edit " + DateTimeFormatter.ofPattern("yyyy-MM-dd HH.mm.ss").format(LocalDateTime.now());
		Path file = to.resolve(name + ".mp4");
		for (int i = 2; Files.exists(file); i++) {
			file = to.resolve(name + " (" + i + ").mp4");
		}
		return Files.move(temp, file);
	}

	/** The music as 16-bit little endian stereo at a rate that the encoder takes, exactly as long as the video. */
	static byte[] sound(Track track, int rate, int samples) {
		short[] pcm = track.pcm();
		int last = pcm.length / 2 - 1;
		double step = track.sampleRate() / (double) rate;
		byte[] out = new byte[samples * 4];
		for (int i = 0; i < samples; i++) {
			double position = i * step;
			int a = (int) position;
			if (a > last) {
				break;
			}
			int b = Math.min(a + 1, last);
			for (int c = 0; c < 2; c++) {
				int value = (int) Math.round(pcm[a * 2 + c] + (pcm[b * 2 + c] - pcm[a * 2 + c]) * (position - a));
				out[i * 4 + c * 2] = (byte) value;
				out[i * 4 + c * 2 + 1] = (byte) (value >> 8);
			}
		}
		return out;
	}

	/** Converts OpenGL's picture (bottom row first) to the colour format of video files (BT.709, limited range). */
	static void toNv12(byte[] rgba, byte[] nv12, int width, int height) {
		IntStream.range(0, height / 2).parallel().forEach(pair -> twoRows(rgba, nv12, width, height, pair * 2));
	}

	private static void twoRows(byte[] rgba, byte[] nv12, int width, int height, int y) {
		int top = (height - 1 - y) * width * 4;
		int bottom = top - width * 4;
		int out = y * width;
		int chroma = width * height + y / 2 * width;
		for (int x = 0; x < width; x += 2) {
			int red = 0;
			int green = 0;
			int blue = 0;
			for (int i = 0; i < 4; i++) {
				int in = (i < 2 ? top : bottom) + (x + (i & 1)) * 4;
				int r = rgba[in] & 255;
				int g = rgba[in + 1] & 255;
				int b = rgba[in + 2] & 255;
				nv12[out + x + (i & 1) + (i < 2 ? 0 : width)] = (byte) (16 + (47 * r + 157 * g + 16 * b + 128 >> 8));
				red += r;
				green += g;
				blue += b;
			}
			nv12[chroma++] = (byte) (128 + (-26 * red - 86 * green + 112 * blue + 512 >> 10));
			nv12[chroma++] = (byte) (128 + (112 * red - 102 * green - 10 * blue + 512 >> 10));
		}
	}
}
package ingameedit.video;

import com.sun.jna.Function;
import com.sun.jna.Memory;
import com.sun.jna.NativeLibrary;
import com.sun.jna.Pointer;
import com.sun.jna.WString;
import com.sun.jna.ptr.IntByReference;
import com.sun.jna.ptr.PointerByReference;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Path;
import java.util.UUID;

/**
 * Writes H.264 video and AAC sound into an .mp4 file with the encoders that are part of Windows (Media Foundation).
 * Must be created, used and closed on one thread.
 */
final class Mp4Writer implements AutoCloseable {
	private static final int VIDEO_BITS_PER_SECOND = 16_000_000;
	private static final int AUDIO_BYTES_PER_SECOND = 24_000;
	/** Media Foundation counts time in steps of 100 ns. */
	private static final long TICKS = 10_000_000;

	private static final int MF_VERSION = 0x00020070;
	private static final int COINIT_MULTITHREADED = 0;
	private static final int PROGRESSIVE = 2;
	private static final int H264_HIGH = 100;
	private static final int BT709 = 1;
	private static final int BT709_PRIMARIES = 2;
	private static final int BT709_TRANSFER = 5;
	private static final int LIMITED_RANGE = 2;

	private static final byte[] MAJOR_TYPE = guid("48eba18e-f8c9-4687-bf11-0a74c9f96a8f");
	private static final byte[] SUBTYPE = guid("f7e34c9a-42e8-4714-b74b-cb29d72c35e5");
	private static final byte[] VIDEO = guid("73646976-0000-0010-8000-00aa00389b71");
	private static final byte[] AUDIO = guid("73647561-0000-0010-8000-00aa00389b71");
	private static final byte[] H264 = guid("34363248-0000-0010-8000-00aa00389b71");
	private static final byte[] NV12 = guid("3231564e-0000-0010-8000-00aa00389b71");
	private static final byte[] AAC = guid("00001610-0000-0010-8000-00aa00389b71");
	private static final byte[] PCM = guid("00000001-0000-0010-8000-00aa00389b71");
	private static final byte[] AVG_BITRATE = guid("20332624-fb0d-4d9e-bd0d-cbf6786c102e");
	private static final byte[] INTERLACE_MODE = guid("e2724bb8-e676-4806-b4b2-a8d6efb44ccd");
	private static final byte[] FRAME_SIZE = guid("1652c33d-d6b2-4012-b834-72030849a37d");
	private static final byte[] FRAME_RATE = guid("c459a2e8-3d2c-4e44-b132-fee5156c7bb0");
	private static final byte[] PIXEL_ASPECT = guid("c6376a1e-8d0a-4027-be45-6d9a0ad39bb6");
	private static final byte[] PROFILE = guid("ad76a80b-2d5c-4e0b-b375-64e520137036");
	private static final byte[] STRIDE = guid("644b4e48-1e02-4516-b0eb-c01ca9d49ac6");
	private static final byte[] YUV_MATRIX = guid("3e23d450-2c75-4d25-a00e-b91670d12327");
	private static final byte[] NOMINAL_RANGE = guid("c21b8ee5-b956-4071-8daf-325edf5cab11");
	private static final byte[] PRIMARIES = guid("dbfbe4d7-0740-4ee0-8192-850ab0e21935");
	private static final byte[] TRANSFER = guid("5fb0fce9-be5c-4935-a811-ec838f8eed93");
	private static final byte[] CHANNELS = guid("37e48bf5-645e-4c5b-89de-ada9e29b696a");
	private static final byte[] SAMPLE_RATE = guid("5faeeae7-0290-4c31-9e8a-c534f68d9dba");
	private static final byte[] BITS_PER_SAMPLE = guid("f2deb57f-40fa-4764-aa33-ed4f2d1ff669");
	private static final byte[] AVG_BYTES = guid("1aab75c8-cfef-451c-ab95-ac034b8e1731");
	private static final byte[] BLOCK_ALIGN = guid("322de230-9eeb-43bd-ab7a-ff412251541d");

	// Positions of the methods in the COM interfaces.
	private static final int RELEASE = 2;
	private static final int SET_UINT32 = 21;
	private static final int SET_UINT64 = 22;
	private static final int SET_GUID = 24;
	private static final int SAMPLE_SET_TIME = 36;
	private static final int SAMPLE_SET_DURATION = 38;
	private static final int SAMPLE_ADD_BUFFER = 42;
	private static final int BUFFER_LOCK = 3;
	private static final int BUFFER_UNLOCK = 4;
	private static final int BUFFER_SET_LENGTH = 6;
	private static final int WRITER_ADD_STREAM = 3;
	private static final int WRITER_SET_INPUT = 4;
	private static final int WRITER_BEGIN = 5;
	private static final int WRITER_WRITE = 6;
	private static final int WRITER_FINALIZE = 11;

	private final int fps;
	private final int sampleRate;
	private final NativeLibrary ole;
	private final NativeLibrary platform;
	private boolean comStarted;
	private boolean started;
	private Pointer writer;
	private int videoStream;
	private int audioStream;

	/** Width and height must be even, the sample rate 44100 or 48000. */
	Mp4Writer(Path file, int width, int height, int fps, int sampleRate) throws IOException {
		this.fps = fps;
		this.sampleRate = sampleRate;
		ole = NativeLibrary.getInstance("ole32");
		platform = NativeLibrary.getInstance("mfplat");
		NativeLibrary readWrite = NativeLibrary.getInstance("mfreadwrite");
		try {
			check("CoInitializeEx", ole.getFunction("CoInitializeEx").invokeInt(new Object[] {null, COINIT_MULTITHREADED}));
			comStarted = true;
			check("MFStartup", platform.getFunction("MFStartup").invokeInt(new Object[] {MF_VERSION, 0}));
			started = true;

			PointerByReference out = new PointerByReference();
			check("MFCreateSinkWriterFromURL", readWrite.getFunction("MFCreateSinkWriterFromURL")
				.invokeInt(new Object[] {new WString(file.toAbsolutePath().toString()), null, null, out}));
			writer = out.getValue();
			videoStream = addVideo(width, height);
			audioStream = addAudio();
			call("BeginWriting", writer, WRITER_BEGIN);
		} catch (IOException | RuntimeException | Error e) {
			close();
			throw e;
		}
	}

	private int addVideo(int width, int height) throws IOException {
		Pointer output = mediaType(VIDEO, H264);
		Pointer input = null;
		try {
			describeVideo(output, width, height);
			set(output, AVG_BITRATE, VIDEO_BITS_PER_SECOND);
			set(output, PROFILE, H264_HIGH);
			input = mediaType(VIDEO, NV12);
			describeVideo(input, width, height);
			set(input, STRIDE, width);
			return addStream("video", output, input);
		} finally {
			release(output);
			release(input);
		}
	}

	private void describeVideo(Pointer type, int width, int height) throws IOException {
		set(type, FRAME_SIZE, pair(width, height));
		set(type, FRAME_RATE, pair(fps, 1));
		set(type, PIXEL_ASPECT, pair(1, 1));
		set(type, INTERLACE_MODE, PROGRESSIVE);
		set(type, YUV_MATRIX, BT709);
		set(type, PRIMARIES, BT709_PRIMARIES);
		set(type, TRANSFER, BT709_TRANSFER);
		set(type, NOMINAL_RANGE, LIMITED_RANGE);
	}

	private int addAudio() throws IOException {
		Pointer output = mediaType(AUDIO, AAC);
		Pointer input = null;
		try {
			describeAudio(output);
			set(output, AVG_BYTES, AUDIO_BYTES_PER_SECOND);
			input = mediaType(AUDIO, PCM);
			describeAudio(input);
			set(input, BLOCK_ALIGN, 4);
			set(input, AVG_BYTES, sampleRate * 4);
			return addStream("audio", output, input);
		} finally {
			release(output);
			release(input);
		}
	}

	private void describeAudio(Pointer type) throws IOException {
		set(type, CHANNELS, 2);
		set(type, SAMPLE_RATE, sampleRate);
		set(type, BITS_PER_SAMPLE, 16);
	}

	private int addStream(String name, Pointer output, Pointer input) throws IOException {
		IntByReference index = new IntByReference();
		call("AddStream " + name, writer, WRITER_ADD_STREAM, output, index);
		call("SetInputMediaType " + name, writer, WRITER_SET_INPUT, index.getValue(), input, null);
		return index.getValue();
	}

	/** One picture in NV12 format, top row first. */
	void video(byte[] nv12, long frame) throws IOException {
		long time = frame * TICKS / fps;
		write(videoStream, nv12, nv12.length, time, (frame + 1) * TICKS / fps - time);
	}

	/** Interleaved 16-bit stereo. */
	void audio(byte[] pcm, int length, long firstSample) throws IOException {
		long time = firstSample * TICKS / sampleRate;
		write(audioStream, pcm, length, time, (firstSample + length / 4) * TICKS / sampleRate - time);
	}

	private void write(int stream, byte[] data, int length, long time, long duration) throws IOException {
		Pointer buffer = null;
		Pointer sample = null;
		try {
			PointerByReference out = new PointerByReference();
			check("MFCreateMemoryBuffer", platform.getFunction("MFCreateMemoryBuffer").invokeInt(new Object[] {length, out}));
			buffer = out.getValue();
			call("Lock", buffer, BUFFER_LOCK, out, null, null);
			out.getValue().write(0, data, 0, length);
			call("Unlock", buffer, BUFFER_UNLOCK);
			call("SetCurrentLength", buffer, BUFFER_SET_LENGTH, length);

			check("MFCreateSample", platform.getFunction("MFCreateSample").invokeInt(new Object[] {out}));
			sample = out.getValue();
			call("AddBuffer", sample, SAMPLE_ADD_BUFFER, buffer);
			call("SetSampleTime", sample, SAMPLE_SET_TIME, time);
			call("SetSampleDuration", sample, SAMPLE_SET_DURATION, duration);
			call("WriteSample", writer, WRITER_WRITE, stream, sample);
		} finally {
			release(sample);
			release(buffer);
		}
	}

	/** Completes the file. Without this call it cannot be played. */
	void finish() throws IOException {
		call("Finalize", writer, WRITER_FINALIZE);
	}

	@Override
	public void close() {
		release(writer);
		writer = null;
		if (started) {
			platform.getFunction("MFShutdown").invokeInt(new Object[0]);
			started = false;
		}
		if (comStarted) {
			ole.getFunction("CoUninitialize").invokeVoid(new Object[0]);
			comStarted = false;
		}
	}

	// ---- COM

	private Pointer mediaType(byte[] major, byte[] sub) throws IOException {
		PointerByReference out = new PointerByReference();
		check("MFCreateMediaType", platform.getFunction("MFCreateMediaType").invokeInt(new Object[] {out}));
		Pointer type = out.getValue();
		call("SetGUID", type, SET_GUID, MAJOR_TYPE, major);
		call("SetGUID", type, SET_GUID, SUBTYPE, sub);
		return type;
	}

	private static void set(Pointer attributes, byte[] key, int value) throws IOException {
		call("SetUINT32", attributes, SET_UINT32, key, value);
	}

	private static void set(Pointer attributes, byte[] key, long value) throws IOException {
		call("SetUINT64", attributes, SET_UINT64, key, value);
	}

	private static long pair(int high, int low) {
		return (long) high << 32 | low;
	}

	private static void call(String what, Pointer object, int method, Object... args) throws IOException {
		check(what, invoke(object, method, args));
	}

	private static int invoke(Pointer object, int method, Object... args) {
		Object[] all = new Object[args.length + 1];
		all[0] = object;
		System.arraycopy(args, 0, all, 1, args.length);
		Pointer table = object.getPointer(0);
		return Function.getFunction(table.getPointer((long) method * com.sun.jna.Native.POINTER_SIZE),
			Function.ALT_CONVENTION).invokeInt(all);
	}

	private static void release(Pointer object) {
		if (object != null) {
			invoke(object, RELEASE);
		}
	}

	private static void check(String what, int result) throws IOException {
		if (result < 0) {
			throw new IOException(String.format("%s failed with 0x%08X", what, result));
		}
	}

	/** Bytes of a GUID as Windows stores them: the first three groups are little endian. */
	private static byte[] guid(String text) {
		UUID id = UUID.fromString(text);
		long high = id.getMostSignificantBits();
		return ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN)
			.putInt((int) (high >>> 32)).putShort((short) (high >>> 16)).putShort((short) high)
			.order(ByteOrder.BIG_ENDIAN).putLong(id.getLeastSignificantBits()).array();
	}

	/** The user's Downloads folder, which may have been moved, or null if Windows does not tell. */
	static Path downloads() {
		PointerByReference out = new PointerByReference();
		Memory id = new Memory(16);
		id.write(0, guid("374de290-123f-4565-9164-39c4925e467b"), 0, 16);
		int result = NativeLibrary.getInstance("shell32").getFunction("SHGetKnownFolderPath")
			.invokeInt(new Object[] {id, 0, null, out});
		Pointer path = out.getValue();
		try {
			return result < 0 || path == null ? null : Path.of(path.getWideString(0));
		} finally {
			NativeLibrary.getInstance("ole32").getFunction("CoTaskMemFree").invokeVoid(new Object[] {path});
		}
	}
}

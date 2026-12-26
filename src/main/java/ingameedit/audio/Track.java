package ingameedit.audio;

/**
 * Audio for exactly one edit: interleaved stereo PCM whose first sample is beat 0.
 */
public record Track(short[] pcm, int sampleRate, float bpm) {
	public float secondsPerBeat() {
		return 60f / bpm;
	}
}

/*
 * AppleCommander - An Apple ][ image utility.
 * Copyright (C) 2026 by Robert Greene and others
 * robgreene at users.sourceforge.net
 *
 * This program is free software; you can redistribute it and/or modify it
 * under the terms of the GNU General Public License as published by the
 * Free Software Foundation; either version 2 of the License, or (at your
 * option) any later version.
 *
 * This program is distributed in the hope that it will be useful, but
 * WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY
 * or FITNESS FOR A PARTICULAR PURPOSE. See the GNU General Public License
 * for more details.
 *
 * You should have received a copy of the GNU General Public License along
 * with this program; if not, write to the Free Software Foundation, Inc.,
 * 59 Temple Place, Suite 330, Boston, MA 02111-1307 USA
 */
package com.webcodepro.applecommander.storage.filters;

import com.webcodepro.applecommander.storage.FileEntry;
import com.webcodepro.applecommander.storage.FileFilter;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

/**
 * Converts an Apple IIgs sampled sound (ProDOS type $D8, auxiliary type $0000) to a WAV file
 * (RIFF, PCM, mono or stereo).
 * <p>
 * Two kinds of file carry that type and auxiliary type:
 * <ul>
 * <li>Audio IFF, as Apple File Type Note $D8/$0000 assigns it: a big-endian "FORM" chunk of form
 *     type "AIFF" holding a "COMM" chunk (channels, sample frames, sample size, and the sample
 *     rate as an 80-bit extended number) and an "SSND" chunk (offset, block size, then the signed
 *     sample frames). The rate in the file is kept; 8-bit and 16-bit samples are converted.</li>
 * <li>A raw sample with no header, as IIgs sound programs save it: 8-bit unsigned bytes as the
 *     Ensoniq DOC plays them. A $00 byte stops the DOC, so the sound ends at the first $00.
 *     A raw file has no rate; {@link #DEFAULT_SAMPLE_RATE} is used unless
 *     {@link #setSampleRate(int)} sets another.</li>
 * </ul>
 * {@link #readSoundSample(byte[])} reads the body of an rSoundSample resource (type $8024, Apple
 * IIgs Technical Note #76): five little-endian words (format 0, wave size in 256-byte pages,
 * relative pitch, stereo channel, sample rate in hertz), then the 8-bit unsigned samples.
 * Finding that resource inside a resource fork is left to resource-fork support.
 * <p>
 * A file that is empty, too large, or does not read as either kind is shown as its bytes.
 * Auxiliary type $0002 (Apple IIgs Sampled Instrument Format, ASIF) and $8001 (HyperStudio) are
 * not converted.
 */
public class IigsSoundFileFilter implements FileFilter {
	/**
	 * The rate used for a raw sample: 26,320 Hz, the Ensoniq DOC's rate with 32 oscillators
	 * enabled (the 7.159 MHz clock divided by 8, then by 34), the rate most IIgs software
	 * records and plays at.
	 */
	public static final int DEFAULT_SAMPLE_RATE = 26320;
	public static final int MINIMUM_SAMPLE_RATE = 1000;
	public static final int MAXIMUM_SAMPLE_RATE = 192000;
	/** Larger files are shown as bytes; a full 16 MB IIgs holds less. */
	public static final int MAXIMUM_SIZE = 16 * 1024 * 1024;

	private int sampleRate = DEFAULT_SAMPLE_RATE;

	/** Sample frames ready for a WAV file: unsigned 8-bit or little-endian signed 16-bit, interleaved. */
	public record Sound(int channels, int bitsPerSample, int sampleRate, byte[] data) {}

	public int getSampleRate() {
		return sampleRate;
	}

	/**
	 * Sets the rate used for a raw sample, which has none of its own.
	 * @throws IllegalArgumentException when the rate is outside {@value #MINIMUM_SAMPLE_RATE} to {@value #MAXIMUM_SAMPLE_RATE} Hz
	 */
	public void setSampleRate(int sampleRate) {
		if (sampleRate < MINIMUM_SAMPLE_RATE || sampleRate > MAXIMUM_SAMPLE_RATE) {
			throw new IllegalArgumentException(String.format("The sample rate must be from %d to %d Hz.",
					MINIMUM_SAMPLE_RATE, MAXIMUM_SAMPLE_RATE));
		}
		this.sampleRate = sampleRate;
	}

	@Override
	public byte[] filter(FileEntry fileEntry) {
		Sound sound = read(fileEntry.getFileData(), sampleRate);
		if (sound == null) {
			return new BinaryFileFilter().filter(fileEntry);
		}
		return toWav(sound);
	}

	@Override
	public String getSuggestedFileName(FileEntry fileEntry) {
		if (read(fileEntry.getFileData(), sampleRate) == null) {
			return new BinaryFileFilter().getSuggestedFileName(fileEntry);
		}
		return fileEntry.getFilename() + ".wav";
	}

	/** True when the bytes read as a sound this filter converts. */
	public static boolean isSound(byte[] data) {
		return read(data, DEFAULT_SAMPLE_RATE) != null;
	}

	/**
	 * Reads an Audio IFF file or a raw sample.
	 * @return the sound, or null when the file is empty, too large or damaged
	 */
	public static Sound read(byte[] data, int rawSampleRate) {
		if (data == null || data.length == 0 || data.length > MAXIMUM_SIZE) {
			return null;
		}
		if (data.length >= 12 && "FORM".equals(ascii(data, 0))) {
			return readAudioIff(data);
		}
		byte[] samples = untilStop(data, 0, data.length);
		return samples.length == 0 ? null : new Sound(1, 8, rawSampleRate, samples);
	}

	/**
	 * Reads the body of an rSoundSample resource.
	 * @return the sound, or null when the resource is too short or not format 0
	 */
	public static Sound readSoundSample(byte[] resource) {
		if (resource == null || resource.length <= 10 || resource.length > MAXIMUM_SIZE || word(resource, 0) != 0) {
			return null;
		}
		int pages = word(resource, 2);
		int rate = word(resource, 8);
		if (rate < MINIMUM_SAMPLE_RATE || rate > MAXIMUM_SAMPLE_RATE) {
			rate = DEFAULT_SAMPLE_RATE;
		}
		int end = pages == 0 ? resource.length : (int) Math.min(resource.length, 10L + pages * 256L);
		byte[] samples = untilStop(resource, 10, end);
		return samples.length == 0 ? null : new Sound(1, 8, rate, samples);
	}

	/** Writes a canonical 44-byte-header WAV file. */
	public static byte[] toWav(Sound sound) {
		int blockAlign = sound.channels() * (sound.bitsPerSample() / 8);
		int length = sound.data().length;
		int pad = length & 1;
		ByteArrayOutputStream out = new ByteArrayOutputStream(44 + length + pad);
		out.writeBytes("RIFF".getBytes(StandardCharsets.US_ASCII));
		writeInt(out, 36 + length + pad);
		out.writeBytes("WAVEfmt ".getBytes(StandardCharsets.US_ASCII));
		writeInt(out, 16);
		writeShort(out, 1);		// PCM
		writeShort(out, sound.channels());
		writeInt(out, sound.sampleRate());
		writeInt(out, sound.sampleRate() * blockAlign);
		writeShort(out, blockAlign);
		writeShort(out, sound.bitsPerSample());
		out.writeBytes("data".getBytes(StandardCharsets.US_ASCII));
		writeInt(out, length);
		out.writeBytes(sound.data());
		if (pad != 0) {
			out.write(0);
		}
		return out.toByteArray();
	}

	private static Sound readAudioIff(byte[] data) {
		if (!"AIFF".equals(ascii(data, 8))) {
			return null;
		}
		long formEnd = Math.min(data.length, 8L + bigInt(data, 4));
		int channels = 0, sampleSize = 0, rate = 0;
		long frames = -1;
		int soundStart = -1, soundEnd = -1;
		long p = 12;
		while (p + 8 <= formEnd) {
			String id = ascii(data, (int) p);
			long size = bigInt(data, (int) p + 4);
			long body = p + 8;
			long end = Math.min(formEnd, body + size);
			if ("COMM".equals(id) && size >= 18 && body + 18 <= formEnd) {
				int b = (int) body;
				channels = bigShort(data, b);
				frames = bigInt(data, b + 2);
				sampleSize = bigShort(data, b + 6);
				rate = (int) Math.round(extended(data, b + 8));
			} else if ("SSND".equals(id) && size >= 8 && body + 8 <= formEnd) {
				long start = body + 8 + bigInt(data, (int) body);
				if (start <= end) {
					soundStart = (int) start;
					soundEnd = (int) end;
				}
			}
			p = body + size + (size & 1);
		}
		if (channels < 1 || channels > 2 || sampleSize < 1 || sampleSize > 16 || frames < 0
				|| rate < MINIMUM_SAMPLE_RATE || rate > MAXIMUM_SAMPLE_RATE || soundStart < 0) {
			return null;
		}
		int bytes = sampleSize <= 8 ? 1 : 2;
		int frameSize = bytes * channels;
		// A file cut short keeps the whole frames it still has.
		long available = (soundEnd - soundStart) / frameSize;
		int count = (int) Math.min(frames, available);
		if (count == 0) {
			return null;
		}
		byte[] samples = new byte[count * frameSize];
		for (int i = 0; i < samples.length; i += bytes) {
			if (bytes == 1) {
				samples[i] = (byte) (data[soundStart + i] + 128);	// signed to unsigned
			} else {
				samples[i] = data[soundStart + i + 1];				// big-endian to little-endian
				samples[i + 1] = data[soundStart + i];
			}
		}
		return new Sound(channels, bytes * 8, rate, samples);
	}

	/** The bytes from start up to the first $00 (the DOC's stop byte) or end. */
	private static byte[] untilStop(byte[] data, int start, int end) {
		int stop = start;
		while (stop < end && data[stop] != 0) {
			stop++;
		}
		return java.util.Arrays.copyOfRange(data, start, stop);
	}

	/** An 80-bit IEEE 754 extended number, big-endian, as Audio IFF stores the sample rate. */
	static double extended(byte[] data, int offset) {
		int exponent = bigShort(data, offset) & 0x7fff;
		boolean negative = (data[offset] & 0x80) != 0;
		long mantissa = 0;
		for (int i = 0; i < 8; i++) {
			mantissa = (mantissa << 8) | (data[offset + 2 + i] & 0xff);
		}
		if (exponent == 0 && mantissa == 0) {
			return 0;
		}
		if (exponent == 0x7fff) {
			return Double.NaN;
		}
		// The mantissa has its binary point after the top bit; treat it as unsigned.
		double value = (mantissa >>> 1) * 2.0 + (mantissa & 1);
		value = value * Math.pow(2, exponent - 16383 - 63);
		return negative ? -value : value;
	}

	private static String ascii(byte[] data, int offset) {
		return new String(data, offset, 4, StandardCharsets.ISO_8859_1);
	}

	private static int word(byte[] data, int offset) {
		return (data[offset] & 0xff) | (data[offset + 1] & 0xff) << 8;
	}

	private static int bigShort(byte[] data, int offset) {
		return (data[offset] & 0xff) << 8 | (data[offset + 1] & 0xff);
	}

	private static long bigInt(byte[] data, int offset) {
		return ((long) bigShort(data, offset) << 16) | bigShort(data, offset + 2);
	}

	private static void writeShort(ByteArrayOutputStream out, int value) {
		out.write(value & 0xff);
		out.write((value >> 8) & 0xff);
	}

	private static void writeInt(ByteArrayOutputStream out, int value) {
		writeShort(out, value & 0xffff);
		writeShort(out, (value >>> 16) & 0xffff);
	}
}

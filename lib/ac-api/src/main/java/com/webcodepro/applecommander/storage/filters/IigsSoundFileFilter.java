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
import com.webcodepro.applecommander.storage.os.prodos.ProdosFileEntry;
import org.applecommander.resource.ResourceForkListing;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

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
 * A file whose data fork is not a sound (the System 6 sounds, $D8/$0003, have an empty data
 * fork) is converted from the first rSoundSample resource in its resource fork; the other
 * resources (its name, for example) are not needed.
 * <p>
 * A file that is empty, too large, or does not read as either kind is shown as its bytes.
 * An ASIF instrument (Apple IIgs Sampled Instrument Format, $D8/$0002; Apple II File Type Note
 * $D8/$0002 gives the layout) is a big-endian "FORM"
 * of form type "ASIF" whose "WAVE" chunk holds a name (a Pascal string), the wave size and
 * sample count (little-endian words), a 12-byte entry per sample (location and size in
 * 256-byte pages as words, then the original frequency and the sample rate as longs), and the
 * 8-bit unsigned wave data. The first sample is converted at its rate; the instrument
 * ("INST": envelope, key ranges) is not needed. Instruments saved by SoundSmith store whole
 * hertz (for example 8,363) in the sample rate long; a value whose high word is a rate
 * in hertz (a 16.16 fixed number) is read as that, and any other value as
 * {@link #DEFAULT_SAMPLE_RATE}.
 * <p>
 * A SynthLAB wave bank ($D8/$0004) is read as the SynthLAB disk's banks are laid out: "WAVE",
 * the wave count at offset $18, 32-byte entries from $100 (a Pascal-string name in 16 bytes,
 * then the start page in the sound chip's memory at +$11 and a size code n at +$13, the wave
 * being 256 &lt;&lt; n bytes), and that 64K memory at $900. Its waves are converted one after
 * another in entry order, each followed by a tenth of a second of silence, at
 * {@link #DEFAULT_SAMPLE_RATE} (a bank has no rate; its waves are played at many pitches).
 * <p>
 * Auxiliary type $8001 (HyperStudio) is not converted.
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
	/** The rSoundSample resource type. */
	public static final int R_SOUND_SAMPLE = 0x8024;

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
		Sound sound = read(fileEntry);
		if (sound == null) {
			return new BinaryFileFilter().filter(fileEntry);
		}
		return toWav(sound);
	}

	@Override
	public String getSuggestedFileName(FileEntry fileEntry) {
		if (read(fileEntry) == null) {
			return new BinaryFileFilter().getSuggestedFileName(fileEntry);
		}
		return fileEntry.getFilename() + ".wav";
	}

	/** The data fork's sound, or else the first rSoundSample in the resource fork. */
	private Sound read(FileEntry fileEntry) {
		byte[] data = fileEntry.getFileData();
		Sound sound = readWaveBank(data);
		if (sound == null) {
			sound = read(data, sampleRate);
		}
		if (sound == null && fileEntry instanceof ProdosFileEntry prodos && prodos.isExtendedFile()) {
			sound = readResourceFork(prodos.getResourceForkData());
		}
		return sound;
	}

	/**
	 * Reads the first rSoundSample ($8024) resource of a resource fork that converts.
	 * @return the sound, or null when the fork has none (or is damaged)
	 */
	public static Sound readResourceFork(byte[] fork) {
		if (fork == null || fork.length == 0 || fork.length > MAXIMUM_SIZE) {
			return null;
		}
		ResourceForkListing listing = ResourceForkListing.read(fork);
		for (ResourceForkListing.Entry entry : listing.entries()) {
			if (entry.type() == R_SOUND_SAMPLE && entry.inside()) {
				Sound sound = readSoundSample(listing.data(entry));
				if (sound != null) {
					return sound;
				}
			}
		}
		return null;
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
			return "ASIF".equals(ascii(data, 8)) ? readAsif(data) : readAudioIff(data);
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

	/** The size of a SynthLAB wave bank: header, 64 entries and the sound chip's 64K memory. */
	public static final int SYNTHLAB_BANK_SIZE = 0x900 + 0x10000;

	/**
	 * Reads a SynthLAB wave bank as one sound: every wave in turn, with silence between.
	 * @return the sound, or null when the bytes are not such a bank
	 */
	public static Sound readWaveBank(byte[] data) {
		if (data == null || data.length < SYNTHLAB_BANK_SIZE || !"WAVE".equals(ascii(data, 0))) {
			return null;
		}
		int count = data[0x18] & 0xff;
		if (count < 1 || count > 64) {
			return null;
		}
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		byte[] silence = new byte[DEFAULT_SAMPLE_RATE / 10];
		Arrays.fill(silence, (byte) 0x80);
		for (int i = 0; i < count; i++) {
			int entry = 0x100 + 32 * i;
			int page = data[entry + 0x11] & 0xff;
			int sizeCode = data[entry + 0x13] & 0xff;
			if (sizeCode > 7) {
				return null;
			}
			int start = 0x900 + page * 256;
			int end = Math.min(SYNTHLAB_BANK_SIZE, start + (256 << sizeCode));
			out.writeBytes(untilStop(data, start, end));
			out.writeBytes(silence);
		}
		return new Sound(1, 8, DEFAULT_SAMPLE_RATE, out.toByteArray());
	}

	/** True when the bytes are an ASIF instrument this filter converts. */
	public static boolean isAsif(byte[] data) {
		return data != null && data.length >= 12 && data.length <= MAXIMUM_SIZE
				&& "FORM".equals(ascii(data, 0)) && "ASIF".equals(ascii(data, 8)) && readAsif(data) != null;
	}

	private static Sound readAsif(byte[] data) {
		long formEnd = Math.min(data.length, 8L + bigInt(data, 4));
		long p = 12;
		while (p + 8 <= formEnd) {
			String id = ascii(data, (int) p);
			long size = bigInt(data, (int) p + 4);
			long body = p + 8;
			long end = Math.min(formEnd, body + size);
			if ("WAVE".equals(id) && body < end) {
				int b = (int) body;
				int header = b + 1 + (data[b] & 0xff);		// past the name
				if (header + 4 + 12 > end) {
					return null;
				}
				int waveSize = word(data, header);
				int count = word(data, header + 2);
				int wave = header + 4 + 12 * count;
				if (count < 1 || wave > end) {
					return null;
				}
				int entry = header + 4;
				int location = word(data, entry);
				int pages = word(data, entry + 2);
				long rateValue = (word(data, entry + 8) & 0xffffL) | ((long) word(data, entry + 10) << 16);
				int rate;
				if (rateValue >= MINIMUM_SAMPLE_RATE && rateValue <= MAXIMUM_SAMPLE_RATE) {
					rate = (int) rateValue;
				} else if ((rateValue >> 16) >= MINIMUM_SAMPLE_RATE && (rateValue >> 16) <= MAXIMUM_SAMPLE_RATE) {
					rate = (int) (rateValue >> 16);
				} else {
					rate = DEFAULT_SAMPLE_RATE;
				}
				long waveEnd = Math.min(end, (long) wave + waveSize);
				long start = (long) wave + location * 256L;		// the location is in pages too
				long stop = pages == 0 ? waveEnd : Math.min(waveEnd, start + pages * 256L);
				if (start >= stop) {
					return null;
				}
				byte[] samples = untilStop(data, (int) start, (int) stop);
				return samples.length == 0 ? null : new Sound(1, 8, rate, samples);
			}
			p = body + size + (size & 1);
		}
		return null;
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

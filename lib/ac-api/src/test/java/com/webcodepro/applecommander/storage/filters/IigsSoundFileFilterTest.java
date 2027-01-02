package com.webcodepro.applecommander.storage.filters;

import com.webcodepro.applecommander.storage.DiskConstants;
import com.webcodepro.applecommander.storage.FileEntry;
import com.webcodepro.applecommander.storage.os.prodos.ProdosFileEntry;
import com.webcodepro.applecommander.storage.os.prodos.ProdosFormatDisk;
import org.applecommander.device.BlockDevice;
import org.applecommander.device.ProdosOrderedBlockDevice;
import org.applecommander.source.DataBufferSource;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

/** IIgs sampled sounds ($D8/$0000) become WAV files; every sound here is a synthetic waveform. */
public class IigsSoundFileFilterTest {

    /** A triangle wave of 8-bit unsigned samples from 1 to 255, never the DOC's stop byte. */
    private static byte[] triangle(int length) {
        byte[] samples = new byte[length];
        for (int i = 0; i < length; i++) {
            int phase = i % 64;
            samples[i] = (byte) (phase < 32 ? 1 + phase * 8 : 255 - (phase - 32) * 8);
        }
        return samples;
    }

    @Test
    public void rawSampleBecomesWavAtTheDefaultRate() throws Exception {
        byte[] samples = triangle(1000);
        FileEntry entry = prodosFile(0xd8, 0x0000, samples);

        assertInstanceOf(IigsSoundFileFilter.class, entry.getSuggestedFilter());
        byte[] wav = entry.getSuggestedFilter().filter(entry);

        assertWavHeader(wav, 1, 26320, 8, samples.length);
        assertArrayEquals(samples, Arrays.copyOfRange(wav, 44, 44 + samples.length));
        assertEquals(44 + samples.length, wav.length);
        assertEquals("SOUND.wav", entry.getSuggestedFilter().getSuggestedFileName(entry));
    }

    @Test
    public void rawSampleStopsAtTheFirstZeroByteAndTakesTheChosenRate() throws Exception {
        byte[] samples = triangle(301);
        byte[] file = Arrays.copyOf(samples, 400);	// $00 from 301 on
        file[350] = 0x55;							// after the stop: not played
        IigsSoundFileFilter filter = new IigsSoundFileFilter();
        filter.setSampleRate(11025);

        byte[] wav = filter.filter(prodosFile(0xd8, 0x0000, file));

        assertWavHeader(wav, 1, 11025, 8, 301);
        assertEquals(0, wav[44 + 301], "odd data is padded to an even length");
        assertEquals(44 + 302, wav.length);
        assertArrayEquals(samples, Arrays.copyOfRange(wav, 44, 44 + 301));
    }

    @Test
    public void audioIffKeepsItsRateAndConvertsSignedSamples() {
        byte[] signed = { 0, 64, 127, -128, -1 };
        byte[] aiff = aiff(1, 8, 22050, signed, signed.length);

        IigsSoundFileFilter.Sound sound = IigsSoundFileFilter.read(aiff, 26320);

        assertNotNull(sound);
        assertEquals(22050, sound.sampleRate());
        assertArrayEquals(new byte[] { (byte) 128, (byte) 192, (byte) 255, 0, 127 }, sound.data());
    }

    @Test
    public void sixteenBitStereoAudioIffIsByteSwapped() {
        byte[] frames = { 0x12, 0x34, (byte) 0xAB, (byte) 0xCD, 0x00, 0x01, 0x7F, (byte) 0xFF };
        byte[] wav = IigsSoundFileFilter.toWav(IigsSoundFileFilter.read(aiff(2, 16, 44100, frames, 2), 26320));

        assertWavHeader(wav, 2, 44100, 16, 8);
        assertArrayEquals(new byte[] { 0x34, 0x12, (byte) 0xCD, (byte) 0xAB, 0x01, 0x00, (byte) 0xFF, 0x7F },
                Arrays.copyOfRange(wav, 44, 52));
    }

    @Test
    public void audioIffCutShortKeepsTheWholeFramesItHas() {
        byte[] frames = triangle(100);
        byte[] aiff = aiff(1, 8, 8000, frames, 100);
        byte[] cut = Arrays.copyOf(aiff, aiff.length - 40);

        IigsSoundFileFilter.Sound sound = IigsSoundFileFilter.read(cut, 26320);

        assertNotNull(sound);
        assertEquals(60, sound.data().length);
    }

    @Test
    public void soundSampleResourceUsesItsOwnRate() {
        byte[] samples = triangle(300);
        byte[] resource = new byte[10 + samples.length];
        putWord(resource, 2, 2);		// two pages
        putWord(resource, 8, 16000);	// hertz
        System.arraycopy(samples, 0, resource, 10, samples.length);

        IigsSoundFileFilter.Sound sound = IigsSoundFileFilter.readSoundSample(resource);

        assertNotNull(sound);
        assertEquals(16000, sound.sampleRate());
        assertArrayEquals(samples, sound.data());
        putWord(resource, 0, 1);
        assertNull(IigsSoundFileFilter.readSoundSample(resource), "only format 0 is known");
    }

    @Test
    public void emptyAndDamagedFilesFallBackToTheirBytes() throws Exception {
        FileEntry empty = prodosFile(0xd8, 0x0000, new byte[0]);
        assertInstanceOf(BinaryFileFilter.class, empty.getSuggestedFilter());

        byte[] silent = new byte[64];	// only stop bytes
        FileEntry stopped = prodosFile(0xd8, 0x0000, silent);
        assertInstanceOf(BinaryFileFilter.class, stopped.getSuggestedFilter());
        assertArrayEquals(silent, new IigsSoundFileFilter().filter(stopped));
        assertEquals(new BinaryFileFilter().getSuggestedFileName(stopped),
                new IigsSoundFileFilter().getSuggestedFileName(stopped));

        byte[] noCommon = aiff(1, 8, 8000, triangle(10), 10);
        noCommon[12] = 'X';				// the COMM chunk is no longer found
        assertNull(IigsSoundFileFilter.read(noCommon, 26320));
        byte[] badRate = aiff(1, 8, 8000, triangle(10), 10);
        Arrays.fill(badRate, 28, 38, (byte) 0xFF);	// the rate is not a number
        assertNull(IigsSoundFileFilter.read(badRate, 26320));
        byte[] hugeChunk = aiff(1, 8, 8000, triangle(10), 10);
        putBigInt(hugeChunk, 16, 0x7FFFFFF0);		// COMM size past the end
        assertNull(IigsSoundFileFilter.read(hugeChunk, 26320));
        for (int length = 0; length < 60; length++) {
            byte[] piece = Arrays.copyOf(aiff(1, 8, 8000, triangle(10), 10), length);
            assertDoesNotThrow(() -> IigsSoundFileFilter.read(piece, 26320));
        }
    }

    @Test
    public void otherAuxiliaryTypesAreNotConverted() throws Exception {
        assertInstanceOf(BinaryFileFilter.class, prodosFile(0xd8, 0x0002, triangle(10)).getSuggestedFilter());
    }

    @Test
    public void sampleRateMustBeSensible() {
        IigsSoundFileFilter filter = new IigsSoundFileFilter();
        assertThrows(IllegalArgumentException.class, () -> filter.setSampleRate(0));
        assertThrows(IllegalArgumentException.class, () -> filter.setSampleRate(1_000_000));
        assertEquals(IigsSoundFileFilter.DEFAULT_SAMPLE_RATE, filter.getSampleRate());
    }

    @Test
    public void extendedNumbersDecode() {
        assertEquals(22050.0, IigsSoundFileFilter.extended(extended(22050), 0));
        assertEquals(26320.0, IigsSoundFileFilter.extended(extended(26320), 0));
        assertEquals(1.0, IigsSoundFileFilter.extended(extended(1), 0));
    }

    private static void assertWavHeader(byte[] wav, int channels, int rate, int bits, int dataLength) {
        assertEquals("RIFF", new String(wav, 0, 4, StandardCharsets.US_ASCII));
        assertEquals(36 + dataLength + (dataLength & 1), intAt(wav, 4));
        assertEquals("WAVEfmt ", new String(wav, 8, 8, StandardCharsets.US_ASCII));
        assertEquals(16, intAt(wav, 16));
        assertEquals(1, shortAt(wav, 20), "PCM");
        assertEquals(channels, shortAt(wav, 22));
        assertEquals(rate, intAt(wav, 24));
        assertEquals(rate * channels * bits / 8, intAt(wav, 28), "byte rate");
        assertEquals(channels * bits / 8, shortAt(wav, 32), "block align");
        assertEquals(bits, shortAt(wav, 34));
        assertEquals("data", new String(wav, 36, 4, StandardCharsets.US_ASCII));
        assertEquals(dataLength, intAt(wav, 40));
    }

    /** Builds an Audio IFF file: FORM AIFF, COMM, SSND. */
    private static byte[] aiff(int channels, int bits, int rate, byte[] frames, int frameCount) {
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        body.writeBytes("AIFFCOMM".getBytes(StandardCharsets.US_ASCII));
        writeBigInt(body, 18);
        body.write(channels >> 8); body.write(channels);
        writeBigInt(body, frameCount);
        body.write(bits >> 8); body.write(bits);
        body.writeBytes(extended(rate));
        body.writeBytes("SSND".getBytes(StandardCharsets.US_ASCII));
        writeBigInt(body, 8 + frames.length);
        writeBigInt(body, 0);
        writeBigInt(body, 0);
        body.writeBytes(frames);
        if ((frames.length & 1) != 0) body.write(0);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.writeBytes("FORM".getBytes(StandardCharsets.US_ASCII));
        writeBigInt(out, body.size());
        out.writeBytes(body.toByteArray());
        return out.toByteArray();
    }

    /** An 80-bit extended number for a positive whole number. */
    private static byte[] extended(int value) {
        int top = 31 - Integer.numberOfLeadingZeros(value);
        long mantissa = ((long) value) << (63 - top);
        byte[] b = new byte[10];
        int exponent = 16383 + top;
        b[0] = (byte) (exponent >> 8);
        b[1] = (byte) exponent;
        for (int i = 0; i < 8; i++) b[2 + i] = (byte) (mantissa >>> (56 - 8 * i));
        return b;
    }

    private static void writeBigInt(ByteArrayOutputStream out, int value) {
        out.write(value >>> 24); out.write(value >>> 16); out.write(value >>> 8); out.write(value);
    }

    private static void putBigInt(byte[] data, int offset, int value) {
        data[offset] = (byte) (value >>> 24); data[offset + 1] = (byte) (value >>> 16);
        data[offset + 2] = (byte) (value >>> 8); data[offset + 3] = (byte) value;
    }

    private static void putWord(byte[] data, int offset, int value) {
        data[offset] = (byte) value;
        data[offset + 1] = (byte) (value >> 8);
    }

    private static int shortAt(byte[] data, int offset) {
        return (data[offset] & 0xff) | (data[offset + 1] & 0xff) << 8;
    }

    private static int intAt(byte[] data, int offset) {
        return shortAt(data, offset) | shortAt(data, offset + 2) << 16;
    }

    static FileEntry prodosFile(int filetype, int auxtype, byte[] data) throws Exception {
        var source = DataBufferSource.create(DiskConstants.APPLE_800KB_DISK, "new-disk").get();
        BlockDevice device = new ProdosOrderedBlockDevice(source, BlockDevice.STANDARD_BLOCK_SIZE);
        ProdosFormatDisk disk = ProdosFormatDisk.create("t.po", "TEST", device)[0];
        ProdosFileEntry entry = (ProdosFileEntry) disk.createFile();
        entry.setFilename(filetype == 0xc8 ? "FONT" : "SOUND");
        entry.setFiletype(ProdosFormatDisk.getFiletype(filetype));
        entry.setFileData(data);
        entry.setAuxiliaryType(auxtype);
        return entry;
    }
}

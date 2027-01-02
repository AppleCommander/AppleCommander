package io.github.applecommander.acx.command;

import io.github.applecommander.acx.Main;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import picocli.CommandLine;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/** {@code acx export} writes IIgs sounds as WAV files and honors {@code --sample-rate}. */
public class ExportIigsSoundTest {
    @TempDir
    Path work;

    @Test
    public void soundExportsAsWavAtTheChosenRate() throws Exception {
        Path image = work.resolve("sounds.po");
        assertEquals(0, run("create", "-d", image.toString(), "--prodos", "-s", "800K", "-n", "TEST"));
        byte[] samples = new byte[200];
        for (int i = 0; i < samples.length; i++) samples[i] = (byte) (0x80 + (i % 2 == 0 ? 40 : -40));
        Path raw = work.resolve("wave.bin");
        Files.write(raw, samples);
        assertEquals(0, run("import", "-d", image.toString(), "--raw", "-t", "SND", "--aux", "0", "-n", "WAVE", raw.toString()));

        Path suggested = work.resolve("suggested.wav");
        assertEquals(0, run("export", "-d", image.toString(), "-o", suggested.toString(), "WAVE"));
        Path chosen = work.resolve("chosen.wav");
        assertEquals(0, run("export", "-d", image.toString(), "--method", "snd-wav", "--sample-rate", "8000",
                "-o", chosen.toString(), "WAVE"));

        byte[] wav = Files.readAllBytes(suggested);
        assertEquals("RIFF", new String(wav, 0, 4));
        assertEquals(26320, intAt(wav, 24));
        assertEquals(200, intAt(wav, 40));
        assertEquals(8000, intAt(Files.readAllBytes(chosen), 24));
        assertNotEquals(0, run("export", "-d", image.toString(), "--sample-rate", "5", "-o", chosen.toString(), "WAVE"));
    }

    private static int intAt(byte[] data, int offset) {
        return (data[offset] & 0xff) | (data[offset + 1] & 0xff) << 8 | (data[offset + 2] & 0xff) << 16
                | (data[offset + 3] & 0xff) << 24;
    }

    private static int run(String... args) {
        return new CommandLine(new Main()).execute(args);
    }
}

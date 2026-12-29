package com.skyblockexp.ezrtp.mod;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ModConfigTest {

    @TempDir Path directory;

    @Test
    void writesDefaultsOnFirstLoad() throws IOException {
        Path file = directory.resolve("config/ezrtp.json");
        ModConfig config = ModConfig.load(file);
        assertTrue(Files.exists(file));
        assertEquals(1000, config.areaFor("minecraft:the_end").minRadius);
        assertEquals(500, config.areaFor("some:modded_dimension").minRadius);
        assertEquals(config.cooldownSeconds, ModConfig.load(file).cooldownSeconds);
    }

    @Test
    void repairsOutOfRangeValuesAndKeepsMissingOnes() throws IOException {
        Path file = directory.resolve("ezrtp.json");
        Files.writeString(
                file,
                "{\"cooldownSeconds\": -5, \"maxAttempts\": 0,"
                        + " \"dimensions\": {\"default\": {\"minRadius\": 100, \"maxRadius\": 10}}}");
        ModConfig config = ModConfig.load(file);
        assertEquals(0, config.cooldownSeconds);
        assertEquals(1, config.maxAttempts);
        assertEquals(3, config.countdownSeconds);
        assertEquals(101, config.areaFor("minecraft:overworld").maxRadius);
    }

    @Test
    void leavesABrokenFileUntouched() throws IOException {
        Path file = directory.resolve("ezrtp.json");
        Files.writeString(file, "{ not json");
        assertThrows(IOException.class, () -> ModConfig.load(file));
        assertEquals("{ not json", Files.readString(file));
    }

    @Test
    void completesAPartlyWrittenTrail() throws IOException {
        Path file = directory.resolve("ezrtp.json");
        Files.writeString(file, "{\"trails\": {\"landing\": {\"enabled\": false, \"radius\": 50}}}");
        ModConfig config = ModConfig.load(file);
        assertTrue(config.trails.loading.enabled);
        assertEquals(3, config.trails.loading.strands);
        assertEquals(40, config.trails.landing.delayTicks);
        assertEquals(8, config.trails.landing.radius);
        assertEquals(30, config.trails.landing.durationTicks);
    }
}

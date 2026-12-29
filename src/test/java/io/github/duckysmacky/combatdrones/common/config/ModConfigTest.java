package io.github.duckysmacky.combatdrones.common.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModConfigTest {
    @Test
    void parsesRecordedDefault() {
        assertEquals("0.7", ConfigHelper.recordedDefault("Top speed. Default: 0.7"));
        assertEquals("true", ConfigHelper.recordedDefault("Default: true"));
        assertNull(ConfigHelper.recordedDefault("Whether explosions break blocks."));
        assertNull(ConfigHelper.recordedDefault(null));
    }

    @Test
    void untouchedValuesFollowNewDefaults() {
        assertTrue(ConfigHelper.followsDefault(0.9, "0.9"));
        assertTrue(ConfigHelper.followsDefault(4, "4.0"));
    }

    @Test
    void editedValuesAreKept() {
        assertFalse(ConfigHelper.followsDefault(1.2, "0.9"));
        assertFalse(ConfigHelper.followsDefault(true, "false"));
    }

    @Test
    void entriesWithoutRecordedDefaultAreKept() {
        assertFalse(ConfigHelper.followsDefault(1, null));
    }

    @Test
    void describeChangesReportsUpdatedSetting() {
        List<String> changes = new ArrayList<>();
        ModConfig.describeChanges("StatesConfig.empedSpares", "owner", "team", changes);
        assertEquals(Collections.singletonList("StatesConfig.empedSpares: owner -> team"), changes);
    }

    @Test
    void loadWritesUnifiedSectionsAndReloadRollsBackOnError(@TempDir Path tempDir) throws IOException {
        boolean previousBlockDamage = GeneralConfig.blockDamageEnabled;
        try {
            ModConfig.load(tempDir.toFile());
            Path file = tempDir.resolve(ModConfig.FILE_NAME);
            String toml = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
            assertTrue(toml.contains("[general]"));
            assertTrue(toml.contains("[client]"));
            assertTrue(toml.contains("[states.shot_down]"));
            assertTrue(toml.contains("[states.emped]"));
            assertTrue(toml.contains("[ammunition."));
            assertTrue(toml.contains("[weapons."));
            assertTrue(toml.contains("[items."));
            assertTrue(toml.contains("[stations."));
            assertTrue(toml.contains("spares = \"team\""));

            // Edit valid TOML and reload
            Files.write(file, toml.replace("blockDamageEnabled = true", "blockDamageEnabled = false").getBytes(StandardCharsets.UTF_8));
            List<String> changes = ModConfig.reload();
            assertFalse(GeneralConfig.blockDamageEnabled);
            assertTrue(changes.stream().anyMatch(c -> c.startsWith("GeneralConfig.blockDamageEnabled:")));

            // Write broken TOML and verify reload throws and keeps previous valid state
            Files.write(file, "[[[broken toml".getBytes(StandardCharsets.UTF_8));
            assertThrows(RuntimeException.class, ModConfig::reload);
            assertFalse(GeneralConfig.blockDamageEnabled);
        } finally {
            GeneralConfig.blockDamageEnabled = previousBlockDamage;
        }
    }
}

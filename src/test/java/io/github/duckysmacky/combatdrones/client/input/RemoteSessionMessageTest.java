package io.github.duckysmacky.combatdrones.client.input;

import net.minecraft.util.text.TextComponentTranslation;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RemoteSessionMessageTest {
    @Test
    void parkedControlShowsLaunchHintWithoutOverwritingSlot() {
        TextComponentTranslation standardParked = RemoteController.parkedLaunchMessage(0, "N", "G");
        assertEquals("message.combat_drones.remote.parked_started", standardParked.getKey());
        assertArrayEquals(new Object[]{"N", "G"}, standardParked.getFormatArgs());

        TextComponentTranslation slotParked = RemoteController.parkedLaunchMessage(4, "N", "G");
        assertEquals("message.combat_drones.remote.slot_parked", slotParked.getKey());
        assertArrayEquals(new Object[]{4, "N"}, slotParked.getFormatArgs());
    }

    @Test
    void parkedStatusTranslationsExistAndOldEngineHudKeysAreRemoved() throws IOException {
        Properties english = new Properties();
        try (Reader reader = Files.newBufferedReader(Paths.get("src/main/resources/assets/combat_drones/lang/en_us.lang"))) {
            english.load(reader);
        }
        assertTrue(!english.getProperty("message.combat_drones.remote.parked_started", "").trim().isEmpty());
        assertTrue(!english.getProperty("message.combat_drones.remote.slot_parked", "").trim().isEmpty());
        for (String removed : new String[]{"hud.combat_drones.engine.on", "hud.combat_drones.engine.off",
                "hud.combat_drones.engine.parked", "hud.combat_drones.engine.toggle"}) {
            assertNull(english.getProperty(removed), removed);
        }
    }
}

package io.github.duckysmacky.combatdrones.client.render.overlay;

import net.minecraft.util.text.TextFormatting;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TooltipsTest {
    @Test
    void metadataAmountColorsUseUnroundedValues() {
        assertEquals(TextFormatting.RED, Tooltips.amountColor(0));
        assertEquals(TextFormatting.RED, Tooltips.amountColor(0.249));
        assertEquals(TextFormatting.GOLD, Tooltips.amountColor(0.25));
        assertEquals(TextFormatting.GOLD, Tooltips.amountColor(0.499));
        assertEquals(TextFormatting.DARK_GREEN, Tooltips.amountColor(0.5));
        assertEquals(TextFormatting.DARK_GREEN, Tooltips.amountColor(1));
    }
}

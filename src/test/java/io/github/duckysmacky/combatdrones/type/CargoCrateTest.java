package io.github.duckysmacky.combatdrones.type;

import io.github.duckysmacky.combatdrones.ModContent;
import io.github.duckysmacky.combatdrones.item.ItemCargoCrate;
import io.github.duckysmacky.combatdrones.item.ItemDrone;
import net.minecraft.init.Blocks;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CargoCrateTest {
    private static Item previous;

    @BeforeAll
    static void setUp() {
        Bootstrap.register();
        previous = ModContent.cargoCrate;
        ModContent.cargoCrate = new ItemCargoCrate();
    }

    @AfterAll
    static void tearDown() {
        ModContent.cargoCrate = previous;
    }

    @Test
    void anEmptyCrateHasNoTagSoItStacks() {
        assertFalse(new CargoCrate().toStack().hasTagCompound());

        CargoCrate emptied = new CargoCrate();
        emptied.getItems().set(3, new ItemStack(Items.APPLE));
        emptied = CargoCrate.fromStack(emptied.toStack());
        emptied.getItems().clear();
        assertFalse(emptied.toStack().hasTagCompound());
    }

    @Test
    void itemsHealthAndNameSurviveTheItem() {
        CargoCrate crate = new CargoCrate();
        crate.getItems().set(0, new ItemStack(Items.DIAMOND, 12));
        crate.getItems().set(26, new ItemStack(Items.APPLE, 3));
        ItemStack stack = ItemDrone.withHealth(crate.toStack(), 0.25F);
        stack.setStackDisplayName("Loot");

        ItemStack again = CargoCrate.fromStack(stack).toStack();
        assertTrue(ItemStack.areItemStackTagsEqual(stack, again));
        CargoCrate read = CargoCrate.fromStack(again);
        assertEquals(2, read.getUsedSlots());
        assertEquals(12, read.getItems().get(0).getCount());
        assertEquals(Items.APPLE, read.getItems().get(26).getItem());
        assertEquals(0.25F, ItemDrone.getHealth(again));
        assertEquals("Loot", again.getDisplayName());
    }

    @Test
    void listsKeepTheirOrderAndEmptyCrates() {
        CargoCrate first = new CargoCrate();
        first.getItems().set(5, new ItemStack(Items.DIAMOND));
        NBTTagCompound compound = new NBTTagCompound();
        CargoCrate.writeList(compound, "Crates", Arrays.asList(new CargoCrate(), first));

        List<CargoCrate> read = CargoCrate.readList(compound, "Crates");
        assertEquals(2, read.size());
        assertEquals(0, read.get(0).getUsedSlots());
        assertEquals(Items.DIAMOND, read.get(1).getItems().get(5).getItem());
        assertTrue(CargoCrate.readList(new NBTTagCompound(), "Crates").isEmpty());
    }

    @Test
    void containersDoNotNest() {
        assertFalse(CargoCrate.accepts(new CargoCrate().toStack()));
        assertFalse(CargoCrate.accepts(new ItemStack(Blocks.RED_SHULKER_BOX)));
        assertTrue(CargoCrate.accepts(new ItemStack(Blocks.CHEST)));
    }
}

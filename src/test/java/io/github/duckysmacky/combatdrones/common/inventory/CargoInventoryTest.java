package io.github.duckysmacky.combatdrones.common.inventory;

import io.github.duckysmacky.combatdrones.common.data.CargoCrate;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.text.ITextComponent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CargoInventoryTest {
    private static final class Hold implements CargoHolder {
        private final List<CargoCrate> crates = new ArrayList<>();

        @Override
        public List<CargoCrate> getCrates() {
            return crates;
        }

        @Override
        public int getCrateCapacity() {
            return 3;
        }

        @Override
        public Access getCargoAccess() {
            return Access.MANAGE;
        }

        @Override
        public CargoCrate takeCrate(int index) {
            return crates.remove(index);
        }

        @Override
        public void swapCrates(int first, int second) {
            Collections.swap(crates, first, second);
        }

        @Override
        public ITextComponent getCargoTitle() {
            return null;
        }
    }

    @BeforeAll
    static void setUp() {
        Bootstrap.register();
    }

    @Test
    void slotsFollowTheirCrate() {
        Hold hold = new Hold();
        hold.crates.add(new CargoCrate());
        hold.crates.add(new CargoCrate());
        CargoInventory inventory = new CargoInventory(hold, 3);
        assertEquals(81, inventory.getSizeInventory());

        inventory.setInventorySlotContents(4, new ItemStack(Items.DIAMOND, 10));
        hold.swapCrates(0, 1);
        assertTrue(inventory.getStackInSlot(4).isEmpty());
        assertEquals(10, inventory.getStackInSlot(27 + 4).getCount());
        assertEquals(4, inventory.decrStackSize(27 + 4, 4).getCount());

        CargoCrate taken = hold.takeCrate(1);
        assertEquals(6, taken.getItems().get(4).getCount());
        assertTrue(inventory.removeStackFromSlot(27 + 4).isEmpty());
    }

    @Test
    void slotsWithoutACrateTakeNothing() {
        Hold hold = new Hold();
        hold.crates.add(new CargoCrate());
        CargoInventory inventory = new CargoInventory(hold, 3);
        ItemStack apple = new ItemStack(Items.APPLE);
        assertTrue(inventory.isItemValidForSlot(26, apple));
        assertFalse(inventory.isItemValidForSlot(27, apple));
        assertTrue(inventory.getStackInSlot(80).isEmpty());
    }
}

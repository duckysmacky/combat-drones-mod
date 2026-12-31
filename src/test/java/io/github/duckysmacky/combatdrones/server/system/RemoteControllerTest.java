package io.github.duckysmacky.combatdrones.server.system;

import io.github.duckysmacky.combatdrones.common.item.ItemRemoteController;
import io.github.duckysmacky.combatdrones.common.registry.ModItems;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumHand;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import static io.github.duckysmacky.combatdrones.server.system.RemoteSessions.Source.ADVANCED;
import static io.github.duckysmacky.combatdrones.server.system.RemoteSessions.Source.CONTROLLER;
import static io.github.duckysmacky.combatdrones.server.system.RemoteSessions.Source.PLANNER;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RemoteControllerTest {
    @Test
    void advancedSlotsAreStableAndOnlyTheSelectedVehiclePassesEquipmentChecks() {
        Bootstrap.register();
        Item oldAdvanced = ModItems.advancedRemoteController;
        Item oldRemote = ModItems.remoteController;
        Item oldGoggles = ModItems.fpvGoggles;
        try {
            ModItems.advancedRemoteController = Items.BLAZE_ROD;
            ModItems.remoteController = Items.STICK;
            ModItems.fpvGoggles = Items.IRON_HELMET;
            ItemStack remote = new ItemStack(ModItems.advancedRemoteController);
            ItemStack goggles = new ItemStack(ModItems.fpvGoggles);
            ItemStack normal = new ItemStack(ModItems.remoteController);
            UUID[] ids = new UUID[11];
            for (int slot = 1; slot <= 10; slot++) {
                ids[slot] = UUID.randomUUID();
                assertEquals(slot, ItemRemoteController.link(remote, ids[slot], "unit" + slot, slot % 2 == 0));
                assertEquals(slot, ItemRemoteController.selected(remote));
            }

            assertEquals(0, ItemRemoteController.link(remote, UUID.randomUUID(), "overflow", true));
            assertEquals(10, ItemRemoteController.selected(remote));
            UUID replacement = UUID.randomUUID();
            assertEquals(10, ItemRemoteController.link(remote, replacement, "replacement", true, true));
            assertEquals(replacement, ItemRemoteController.getLink(remote));
            assertTrue(ItemRemoteController.selectNext(remote, 10));
            assertEquals(1, ItemRemoteController.selected(remote));
            assertEquals(2, ItemRemoteController.link(remote, ids[2], "unit2", true));
            assertTrue(ItemRemoteController.remove(remote, 1));
            assertFalse(ItemRemoteController.remove(remote, 1));
            remote = new ItemStack(remote.writeToNBT(new NBTTagCompound()));
            assertEquals(2, ItemRemoteController.selected(remote));
            assertNull(ItemRemoteController.slotTag(remote, 1));
            assertEquals("replacement", ItemRemoteController.slotTag(remote, 10).getString(ItemRemoteController.TAG_NAME));
            assertEquals(ids[2], ItemRemoteController.heldLink(remote, true));
            assertNull(ItemRemoteController.heldLink(remote, false));
            assertNull(ADVANCED.problem(ItemStack.EMPTY, remote, goggles, ids[2]));
            assertEquals("message.combat_drones.need_goggles", ADVANCED.problem(remote, normal, ItemStack.EMPTY, ids[2]));

            ItemRemoteController.link(normal, ids[4], "unit4", true);
            assertEquals("message.combat_drones.need_remote", ADVANCED.problem(remote, normal, goggles, ids[4]));
            assertFalse(ItemRemoteController.select(normal, 2));
            assertFalse(ItemRemoteController.remove(normal, 1));
            assertEquals(ids[4], ItemRemoteController.getLink(normal));
            assertFalse(ItemRemoteController.select(remote, 0));
            assertFalse(ItemRemoteController.select(remote, 11));
            assertFalse(ItemRemoteController.select(remote, 1));
            assertEquals(ids[2], ItemRemoteController.getLink(remote));

            assertTrue(ItemRemoteController.select(remote, 10));
            assertTrue(ItemRemoteController.remove(remote, 10));
            assertEquals(2, ItemRemoteController.selected(remote));
            assertTrue(ItemRemoteController.remove(remote, 2));
            assertEquals(ids[3], ItemRemoteController.heldLink(remote, false));
            assertEquals(1, ItemRemoteController.link(remote, ids[1], "unit1", false));
            assertTrue(ItemRemoteController.select(remote, 3));
            assertEquals(ids[3], ItemRemoteController.getLink(remote));
        } finally {
            ModItems.advancedRemoteController = oldAdvanced;
            ModItems.remoteController = oldRemote;
            ModItems.fpvGoggles = oldGoggles;
        }
    }

    @Test
    void onlyAirConnectFallsBackAndFailedSwitchesKeepTheCurrentLink() {
        Bootstrap.register();
        Item oldAdvanced = ModItems.advancedRemoteController;
        try {
            ModItems.advancedRemoteController = Items.BLAZE_ROD;
            ItemStack remote = new ItemStack(ModItems.advancedRemoteController);
            for (int i = 1; i <= 10; i++) {
                ItemRemoteController.link(remote, UUID.randomUUID(), "unit" + i, i % 2 == 0);
            }
            ItemRemoteController.remove(remote, 1);
            ItemRemoteController.select(remote, 9);
            List<Integer> attempts = new ArrayList<>();
            assertNull(ItemRemoteController.tryConnect(remote, 9, true, () -> {
                int slot = ItemRemoteController.selected(remote);
                attempts.add(slot);
                return slot == 2 ? null : "missing";
            }));
            assertEquals(Arrays.asList(9, 10, 2), attempts);
            assertEquals(2, ItemRemoteController.selected(remote));

            assertEquals("busy", ItemRemoteController.tryConnect(remote, 3, false,
                    () -> ItemRemoteController.selected(remote) == 3 ? "busy" : null));
            assertEquals("message.combat_drones.remote.empty", ItemRemoteController.tryConnect(remote, 1, false, () -> null));
            assertEquals(2, ItemRemoteController.selected(remote));
            assertEquals("disabled", ItemRemoteController.tryConnect(remote, 2, true,
                    () -> ItemRemoteController.selected(remote) == 2 ? "disabled" : "missing"));
            assertEquals(2, ItemRemoteController.selected(remote));
        } finally {
            ModItems.advancedRemoteController = oldAdvanced;
        }
    }

    @Test
    void oldDroneLinkCanBeReplacedAndOnlyTheStartingEquipmentGrantsControl() {
        Bootstrap.register();
        Item oldRemote = ModItems.remoteController;
        Item oldPlanner = ModItems.missionPlanner;
        Item oldGoggles = ModItems.fpvGoggles;
        try {
            ModItems.remoteController = Items.STICK;
            ModItems.missionPlanner = Items.MAP;
            ModItems.fpvGoggles = Items.IRON_HELMET;
            ItemStack remote = new ItemStack(ModItems.remoteController);
            ItemStack planner = new ItemStack(ModItems.missionPlanner);
            ItemStack goggles = new ItemStack(ModItems.fpvGoggles);
            ItemStack empty = ItemStack.EMPTY;

            UUID drone = UUID.randomUUID();
            NBTTagCompound old = new NBTTagCompound();
            old.setUniqueId("LinkedDrone", drone);
            old.setString("LinkedDroneName", "drone.name");
            remote.setTagCompound(old);
            assertEquals(drone, ItemRemoteController.heldLink(remote, false));
            assertNull(ItemRemoteController.heldLink(remote, true));

            UUID plane = UUID.randomUUID();
            ItemRemoteController.link(remote, plane, "plane.name", true);
            remote = new ItemStack(remote.writeToNBT(new NBTTagCompound()));
            assertEquals(plane, ItemRemoteController.heldLink(remote, true));
            assertEquals("plane.name", remote.getTagCompound().getString(ItemRemoteController.TAG_NAME));
            assertNull(ItemRemoteController.heldLink(remote, false));
            assertNull(CONTROLLER.problem(remote, empty, goggles, plane));
            assertNull(CONTROLLER.problem(planner, remote, goggles, plane));
            assertEquals("message.combat_drones.need_goggles", CONTROLLER.problem(remote, planner, empty, plane));
            assertEquals("message.combat_drones.need_remote", CONTROLLER.problem(planner, empty, goggles, plane));
            assertEquals("message.combat_drones.need_remote", CONTROLLER.problem(remote, empty, goggles, UUID.randomUUID()));
            assertEquals("message.combat_drones.remote.need_planner", PLANNER.problem(remote, empty, goggles, plane));
            assertNull(PLANNER.problem(empty, planner, empty, null));
            ItemRemoteController.link(remote, drone, "drone.name", false);
            assertEquals(drone, ItemRemoteController.heldLink(remote, false));
            assertNull(ItemRemoteController.heldLink(remote, true));
        } finally {
            ModItems.remoteController = oldRemote;
            ModItems.missionPlanner = oldPlanner;
            ModItems.fpvGoggles = oldGoggles;
        }
    }

    @Test
    void linkedHandFindsFirstLinkedControllerAcrossBothHands() {
        Bootstrap.register();
        Item oldAdvanced = ModItems.advancedRemoteController;
        Item oldRemote = ModItems.remoteController;
        Item oldPlanner = ModItems.missionPlanner;
        try {
            ModItems.advancedRemoteController = Items.BLAZE_ROD;
            ModItems.remoteController = Items.STICK;
            ModItems.missionPlanner = Items.MAP;

            ItemStack empty = ItemStack.EMPTY;
            ItemStack planner = new ItemStack(ModItems.missionPlanner);
            ItemStack unlinked = new ItemStack(ModItems.remoteController);
            ItemStack emptyAdvanced = new ItemStack(ModItems.advancedRemoteController);

            ItemStack droneRemote = new ItemStack(ModItems.remoteController);
            ItemRemoteController.link(droneRemote, UUID.randomUUID(), "drone.name", false);
            ItemStack planeRemote = new ItemStack(ModItems.remoteController);
            ItemRemoteController.link(planeRemote, UUID.randomUUID(), "plane.name", true);

            // Advanced controller with slot 1 empty (selected) and slot 2 occupied.
            ItemStack fallbackAdvanced = new ItemStack(ModItems.advancedRemoteController);
            ItemRemoteController.link(fallbackAdvanced, UUID.randomUUID(), "slot1", false);
            ItemRemoteController.link(fallbackAdvanced, UUID.randomUUID(), "slot2", true);
            ItemRemoteController.remove(fallbackAdvanced, 1);
            fallbackAdvanced.getTagCompound().setInteger("SelectedSlot", 1);

            assertFalse(ItemRemoteController.hasLink(empty));
            assertFalse(ItemRemoteController.hasLink(planner));
            assertFalse(ItemRemoteController.hasLink(unlinked));
            assertFalse(ItemRemoteController.hasLink(emptyAdvanced));
            assertTrue(ItemRemoteController.hasLink(droneRemote));
            assertTrue(ItemRemoteController.hasLink(planeRemote));
            assertTrue(ItemRemoteController.hasLink(fallbackAdvanced));

            assertNull(ItemRemoteController.linkedHand(empty, empty));
            assertNull(ItemRemoteController.linkedHand(planner, empty));
            assertNull(ItemRemoteController.linkedHand(unlinked, emptyAdvanced));
            assertEquals(EnumHand.OFF_HAND, ItemRemoteController.linkedHand(planner, planeRemote));
            assertEquals(EnumHand.OFF_HAND, ItemRemoteController.linkedHand(planner, droneRemote));
            assertEquals(EnumHand.OFF_HAND, ItemRemoteController.linkedHand(emptyAdvanced, planeRemote));
            assertEquals(EnumHand.OFF_HAND, ItemRemoteController.linkedHand(unlinked, fallbackAdvanced));
            assertEquals(EnumHand.MAIN_HAND, ItemRemoteController.linkedHand(planeRemote, droneRemote));
            assertEquals(EnumHand.MAIN_HAND, ItemRemoteController.linkedHand(fallbackAdvanced, planeRemote));
        } finally {
            ModItems.advancedRemoteController = oldAdvanced;
            ModItems.remoteController = oldRemote;
            ModItems.missionPlanner = oldPlanner;
        }
    }
}

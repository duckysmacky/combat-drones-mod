package io.github.duckysmacky.combatdrones.server.system;

import io.github.duckysmacky.combatdrones.common.item.ItemRemoteController;
import io.github.duckysmacky.combatdrones.common.registry.ModItems;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static io.github.duckysmacky.combatdrones.server.system.RemoteSessions.Source.CONTROLLER;
import static io.github.duckysmacky.combatdrones.server.system.RemoteSessions.Source.PLANNER;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class RemoteControllerTest {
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
}

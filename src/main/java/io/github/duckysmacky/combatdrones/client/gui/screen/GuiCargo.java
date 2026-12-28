package io.github.duckysmacky.combatdrones.client.gui.screen;

import io.github.duckysmacky.combatdrones.CombatDrones;
import io.github.duckysmacky.combatdrones.client.gui.hud.UiSounds;
import io.github.duckysmacky.combatdrones.common.inventory.CargoHolder;
import io.github.duckysmacky.combatdrones.common.inventory.ContainerCargo;
import io.github.duckysmacky.combatdrones.common.data.CargoCrate;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.resources.I18n;
import net.minecraft.inventory.Slot;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.ITextComponent;
import org.lwjgl.input.Mouse;

import java.io.IOException;

/**
 * Cargo crates as wooden sections on a vanilla container panel. A single crate looks like a chest; a hold lists its
 * crates one under another, each with a header row (move up, move down, offload) over its slots, and scrolls by whole rows.
 */
public final class GuiCargo extends GuiContainer {
    private static final ResourceLocation TEXTURE = new ResourceLocation(CombatDrones.MOD_ID, "textures/gui/cargo.png");
    /** The panel around the crates, put together from vanilla's chest and creative screens. */
    private static final ResourceLocation CHEST = new ResourceLocation("textures/gui/container/generic_54.png");
    private static final ResourceLocation CREATIVE = new ResourceLocation("textures/gui/container/creative_inventory/tab_items.png");
    private static final ResourceLocation CREATIVE_TABS = new ResourceLocation("textures/gui/container/creative_inventory/tabs.png");
    private static final int ROW = 18;
    private static final int TITLE_HEIGHT = 17;
    private static final int INVENTORY_HEIGHT = 97;
    /** Where the slots start, and the panel's right border. */
    private static final int MARGIN = 7;
    private static final int COLUMNS = 9;
    private static final int SLOT_ROWS = CargoCrate.SLOTS / COLUMNS;
    private static final int HOLD_ROWS = 6;
    private static final int HOLD_WIDTH = 194;
    private static final int CRATE_WIDTH = MARGIN * 2 + COLUMNS * ROW;
    /** Rows of a crate's section in {@link #TEXTURE}, and its buttons under them. */
    private static final int HEADER_V = 0;
    private static final int SLOTS_V = 18;
    private static final int BUTTONS_V = 36;
    /** Where the player's inventory starts in {@link #CHEST}. */
    private static final int INVENTORY_V = 125;
    private static final int BUTTON_SIZE = 13;
    private static final int BUTTON_PITCH = 14;
    /** The scroll bar in {@link #CREATIVE}, and its thumb in {@link #CREATIVE_TABS}. */
    private static final int TRACK_U = 174;
    private static final int TRACK_V = 17;
    private static final int TRACK_WIDTH = 14;
    private static final int TRACK_HEIGHT = 112;
    private static final int THUMB_U = 232;
    private static final int THUMB_WIDTH = 12;
    private static final int THUMB_HEIGHT = 15;
    private static final int TRACK_X = 173;
    private static final int LABEL = 0x404040;
    private static final int INK = 0x33200F;
    private static final String[] ACTION_KEYS = {"up", "down", "offload"};

    private final ContainerCargo cargo;
    private final String title;
    /** A hold's crates have header rows; a crate on its own doesn't. */
    private final boolean hold;
    private final int visibleRows;
    private int scroll;
    private boolean dragging;

    public GuiCargo(ContainerCargo cargo, ITextComponent title) {
        super(cargo);
        this.cargo = cargo;
        this.title = title.getFormattedText();
        hold = cargo.getAccess() != CargoHolder.Access.ITEMS;
        visibleRows = hold ? HOLD_ROWS : SLOT_ROWS;
        xSize = hold ? HOLD_WIDTH : CRATE_WIDTH;
        ySize = TITLE_HEIGHT + visibleRows * ROW + INVENTORY_HEIGHT;
        layOut();
    }

    private int rowsPerCrate() {
        return hold ? SLOT_ROWS + 1 : SLOT_ROWS;
    }

    private int maxScroll() {
        return Math.max(0, cargo.getCrates() * rowsPerCrate() - visibleRows);
    }

    /** The crate on a visible row, or -1 past the last one. */
    private int crateAt(int row) {
        int crate = (row + scroll) / rowsPerCrate();
        return crate < cargo.getCrates() ? crate : -1;
    }

    private boolean isHeader(int row) {
        return hold && (row + scroll) % rowsPerCrate() == 0;
    }

    private static int rowY(int row) {
        return TITLE_HEIGHT + row * ROW;
    }

    private void layOut() {
        scroll = Math.max(0, Math.min(maxScroll(), scroll));
        int headerRows = rowsPerCrate() - SLOT_ROWS;
        for (int index = 0; index < cargo.inventorySlots.size(); index++) {
            Slot slot = cargo.inventorySlots.get(index);
            int own = index - cargo.getCrateSlots();
            int column = (own < 0 ? index : own) % COLUMNS;
            slot.xPos = MARGIN + 1 + column * ROW;
            if (own < 0) {
                int crate = index / CargoCrate.SLOTS;
                int row = crate * rowsPerCrate() + headerRows + index % CargoCrate.SLOTS / COLUMNS - scroll;
                slot.yPos = rowY(row) + 1;
                ((ContainerCargo.CrateSlot) slot).shown = crate < cargo.getCrates() && row >= 0 && row < visibleRows;
            } else {
                int row = own / COLUMNS;
                slot.yPos = rowY(visibleRows) + 15 + row * ROW + (row == 3 ? 4 : 0);
            }
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        if (dragging) {
            scrollTo(mouseY);
        }
        layOut(); // crates come and go while it's open
        drawDefaultBackground();
        super.drawScreen(mouseX, mouseY, partialTicks);
        renderHoveredToolTip(mouseX, mouseY);

        int button = buttonAt(mouseX, mouseY);
        if (button >= 0 && mc.player.inventory.getItemStack().isEmpty()) {
            drawHoveringText(I18n.format("gui.combat_drones.cargo." + ACTION_KEYS[button % ContainerCargo.ACTIONS]), mouseX, mouseY);
        }
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        mc.getTextureManager().bindTexture(CHEST);
        drawStrip(0, 0, TITLE_HEIGHT, false);
        for (int row = 0; row < visibleRows; row++) {
            drawStrip(rowY(row), TITLE_HEIGHT, ROW, true);
        }
        drawStrip(rowY(visibleRows), INVENTORY_V, INVENTORY_HEIGHT, false);

        mc.getTextureManager().bindTexture(TEXTURE);
        for (int row = 0; row < visibleRows; row++) {
            if (crateAt(row) >= 0) {
                drawTexturedModalRect(guiLeft + MARGIN, guiTop + rowY(row), 0, isHeader(row) ? HEADER_V : SLOTS_V, COLUMNS * ROW, ROW);
            }
        }
        if (!hold) {
            return;
        }

        int hovered = buttonAt(mouseX, mouseY);
        for (int row = 0; row < visibleRows; row++) {
            int crate = crateAt(row);
            for (int action = 0; action < ContainerCargo.ACTIONS && crate >= 0 && isHeader(row); action++) {
                int id = crate * ContainerCargo.ACTIONS + action;
                int state = !isAllowed(id) ? 2 : id == hovered ? 1 : 0;
                drawTexturedModalRect(guiLeft + buttonX(action), guiTop + rowY(row) + 2, action * BUTTON_PITCH,
                        BUTTONS_V + state * BUTTON_PITCH, BUTTON_SIZE, BUTTON_SIZE);
            }
        }
        int track = visibleRows * ROW;
        mc.getTextureManager().bindTexture(CREATIVE);
        drawTexturedModalRect(guiLeft + TRACK_X, guiTop + TITLE_HEIGHT, TRACK_U, TRACK_V, TRACK_WIDTH, track - 1);
        drawTexturedModalRect(guiLeft + TRACK_X, guiTop + TITLE_HEIGHT + track - 1, TRACK_U, TRACK_V + TRACK_HEIGHT - 1, TRACK_WIDTH, 1);
        mc.getTextureManager().bindTexture(CREATIVE_TABS);
        int thumb = maxScroll() == 0 ? 0 : (track - 2 - THUMB_HEIGHT) * scroll / maxScroll();
        drawTexturedModalRect(guiLeft + TRACK_X + 1, guiTop + TITLE_HEIGHT + 1 + thumb, THUMB_U + (maxScroll() == 0 ? THUMB_WIDTH : 0), 0,
                THUMB_WIDTH, THUMB_HEIGHT);
    }

    /** One strip of the chest's panel, widened to this screen; {@code blank} leaves its slots out. */
    private void drawStrip(int y, int v, int height, boolean blank) {
        int content = blank ? MARGIN : CRATE_WIDTH - MARGIN;
        drawTexturedModalRect(guiLeft, guiTop + y, 0, v, content, height);
        if (xSize - MARGIN > content) { // the panel's plain column just inside its left border, stretched
            drawScaledCustomSizeModalRect(guiLeft + content, guiTop + y, MARGIN - 2, v, 1, height, xSize - MARGIN - content, height, 256, 256);
        }
        drawTexturedModalRect(guiLeft + xSize - MARGIN, guiTop + y, CRATE_WIDTH - MARGIN, v, MARGIN, height);
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
        fontRenderer.drawString(title, MARGIN + 1, 6, LABEL);
        fontRenderer.drawString(mc.player.inventory.getDisplayName().getFormattedText(), MARGIN + 1, rowY(visibleRows) + 4, LABEL);
        if (cargo.getCrates() == 0) {
            String empty = I18n.format("gui.combat_drones.cargo.empty");
            fontRenderer.drawString(empty, (TRACK_X - fontRenderer.getStringWidth(empty)) / 2, rowY(visibleRows / 2) - 4, LABEL);
        }
        for (int row = 0; row < visibleRows; row++) {
            if (isHeader(row) && crateAt(row) >= 0) {
                fontRenderer.drawString(I18n.format("gui.combat_drones.cargo.crate", crateAt(row) + 1), MARGIN + 6, rowY(row) + 5, INK);
            }
        }
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private static int buttonX(int action) {
        return MARGIN + COLUMNS * ROW - 5 - (ContainerCargo.ACTIONS - action) * BUTTON_PITCH;
    }

    /** The button under the pointer as its window button ID, or -1. */
    private int buttonAt(int mouseX, int mouseY) {
        int x = mouseX - guiLeft;
        int y = mouseY - guiTop - TITLE_HEIGHT;
        int row = Math.floorDiv(y, ROW);
        if (row < 0 || row >= visibleRows || !isHeader(row) || crateAt(row) < 0 || y % ROW < 2 || y % ROW >= 2 + BUTTON_SIZE) {
            return -1;
        }
        for (int action = 0; action < ContainerCargo.ACTIONS; action++) {
            if (x >= buttonX(action) && x < buttonX(action) + BUTTON_SIZE) {
                return crateAt(row) * ContainerCargo.ACTIONS + action;
            }
        }
        return -1;
    }

    private boolean isAllowed(int button) {
        int crate = button / ContainerCargo.ACTIONS;
        switch (button % ContainerCargo.ACTIONS) {
            case ContainerCargo.MOVE_UP:
                return cargo.getAccess() == CargoHolder.Access.MANAGE && crate > 0;
            case ContainerCargo.MOVE_DOWN:
                return cargo.getAccess() == CargoHolder.Access.MANAGE && crate < cargo.getCrates() - 1;
            default:
                return true;
        }
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        int button = buttonAt(mouseX, mouseY);
        if (button >= 0) {
            if (mouseButton == 0 && isAllowed(button)) {
                UiSounds.play(UiSounds.CLICK);
                mc.playerController.sendEnchantPacket(cargo.windowId, button);
            }
            return;
        }
        int x = mouseX - guiLeft - TRACK_X;
        int y = mouseY - guiTop - TITLE_HEIGHT;
        if (hold && mouseButton == 0 && x >= 0 && x < TRACK_WIDTH && y >= 0 && y < visibleRows * ROW) {
            dragging = true;
            return;
        }
        super.mouseClicked(mouseX, mouseY, mouseButton);
    }

    @Override
    protected void mouseReleased(int mouseX, int mouseY, int state) {
        if (dragging) {
            dragging = false;
            return;
        }
        super.mouseReleased(mouseX, mouseY, state);
    }

    private void scrollTo(int mouseY) {
        float share = (mouseY - guiTop - TITLE_HEIGHT - THUMB_HEIGHT / 2.0F) / (visibleRows * ROW - THUMB_HEIGHT);
        scroll = Math.round(share * maxScroll());
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0) {
            scroll -= Integer.signum(wheel);
            layOut();
        }
    }
}

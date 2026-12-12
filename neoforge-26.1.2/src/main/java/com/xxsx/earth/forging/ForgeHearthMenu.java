package com.xxsx.earth.forging;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

/**
 * Interactive Forge Hearth & Crucible Metallurgy container menu (176x222 Vanilla Mojang layout).
 *
 * <p>Exposes the Primary Grate slot (workpiece or crucible), Fuel slot, and 6-slot Crucible
 * Alloy Composer with live composition preview, manual smelt/pour trigger, and 560 K Temper Lock.</p>
 */
public final class ForgeHearthMenu extends AbstractContainerMenu {

    public static final int DATA_COUNT = 10;
    public static final int IDX_HEAT_LEVEL = 0;
    public static final int IDX_FUEL_SEC = 1;
    public static final int IDX_SMELT_PERCENT = 2;
    public static final int IDX_SMELT_ACTIVE = 3;
    public static final int IDX_WORKPIECE_TEMP = 4;
    public static final int IDX_TEMPER_MODE = 5;
    public static final int IDX_PREVIEW_ALLOY = 6;
    public static final int IDX_NEEDS_WHITE_HEAT = 7;
    public static final int IDX_CHARGE_COUNT = 8;
    public static final int IDX_BELLOWS_SEC = 9;

    public static final int BTN_START_SMELT = 0;
    public static final int BTN_TOGGLE_TEMPER = 1;

    private final Container container;
    private final ContainerData data;
    @Nullable
    private final ForgingBlockEntities.ForgeHearthBlockEntity blockEntity;

    public ForgeHearthMenu(int containerId, Inventory playerInv, FriendlyByteBuf buf) {
        this(containerId, playerInv, resolveBe(playerInv, buf.readBlockPos()));
    }

    private static ForgingBlockEntities.ForgeHearthBlockEntity resolveBe(Inventory inv, BlockPos pos) {
        if (inv.player.level().getBlockEntity(pos) instanceof ForgingBlockEntities.ForgeHearthBlockEntity hbe) {
            return hbe;
        }
        return null;
    }

    public ForgeHearthMenu(int containerId, Inventory playerInv,
                           @Nullable ForgingBlockEntities.ForgeHearthBlockEntity be) {
        super(EarthForging.FORGE_HEARTH_MENU.get(), containerId);
        this.blockEntity = be;
        this.container = be != null ? be : new SimpleContainer(ForgingBlockEntities.ForgeHearthBlockEntity.TOTAL_SLOTS);
        this.data = be != null ? be.containerData() : new SimpleContainerData(DATA_COUNT);
        this.addDataSlots(this.data);

        // Menu Slot 0 -> Container Slot 0: Primary Grate (Crucible Pot or Workpiece or Poured Billet)
        this.addSlot(new Slot(this.container, 0, 16, 22) {
            @Override
            public int getMaxStackSize() { return 1; }
            @Override
            public boolean mayPlace(ItemStack stack) {
                return stack.is(EarthForging.CRUCIBLE_POT.get()) || ForgingWorldRuntime.isHeatableItem(stack);
            }
        });

        // Menu Slot 1 -> Container Slot 2: Fuel Slot (Coal / Charcoal / Blaze Powder / Blaze Rod / Fire Charge)
        this.addSlot(new Slot(this.container, ForgingBlockEntities.ForgeHearthBlockEntity.SLOT_FUEL, 16, 54) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return isFuelItem(stack);
            }
        });

        // Menu Slots 2..7 -> Container Slots 3..8: 6-Slot Crucible Alloy Composer (3x2 grid at x=44..80, y=22..40)
        for (int i = 0; i < 6; i++) {
            int col = i % 3;
            int row = i / 3;
            int slotIdx = ForgingBlockEntities.ForgeHearthBlockEntity.SLOT_CRUCIBLE_FIRST + i;
            this.addSlot(new Slot(this.container, slotIdx, 44 + col * 18, 22 + row * 18) {
                @Override
                public int getMaxStackSize() { return 1; }
                @Override
                public boolean mayPlace(ItemStack stack) {
                    String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
                    return ForgingMetallurgy.isCrucibleIngredient(id);
                }
            });
        }

        // Player Inventory (3x9) at y=140
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(playerInv, col + row * 9 + 9, 8 + col * 18, 140 + row * 18));
            }
        }
        // Player Hotbar (1x9) at y=198
        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(playerInv, col, 8 + col * 18, 198));
        }
    }

    public static boolean isFuelItem(ItemStack stack) {
        return stack.is(Items.COAL) || stack.is(Items.CHARCOAL)
                || stack.is(Items.BLAZE_POWDER) || stack.is(Items.BLAZE_ROD)
                || stack.is(Items.FIRE_CHARGE);
    }

    public ItemStack getPrimary() { return container.getItem(0); }
    public ItemStack getFuel() { return container.getItem(ForgingBlockEntities.ForgeHearthBlockEntity.SLOT_FUEL); }
    public boolean hasCrucible() { return getPrimary().is(EarthForging.CRUCIBLE_POT.get()); }

    public int heatLevel() { return data.get(IDX_HEAT_LEVEL); }
    public int fuelSeconds() { return data.get(IDX_FUEL_SEC); }
    public int smeltPercent() { return data.get(IDX_SMELT_PERCENT); }
    public boolean isSmeltActive() { return data.get(IDX_SMELT_ACTIVE) > 0; }
    public int workpieceTempK() { return data.get(IDX_WORKPIECE_TEMP); }
    public boolean isTemperMode() { return data.get(IDX_TEMPER_MODE) > 0; }
    public boolean needsWhiteHeat() { return data.get(IDX_NEEDS_WHITE_HEAT) > 0; }
    public int chargeCount() { return data.get(IDX_CHARGE_COUNT); }
    public int bellowsSeconds() { return data.get(IDX_BELLOWS_SEC); }

    public ForgingMetallurgy.AlloyClass previewAlloyClass() {
        ForgingMetallurgy.AlloyClass[] vals = ForgingMetallurgy.AlloyClass.values();
        int idx = data.get(IDX_PREVIEW_ALLOY);
        return (idx >= 0 && idx < vals.length) ? vals[idx] : ForgingMetallurgy.AlloyClass.WROUGHT_IRON;
    }

    public Map<String, Integer> computeClientPreviewFormula() {
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            ItemStack s = container.getItem(ForgingBlockEntities.ForgeHearthBlockEntity.SLOT_CRUCIBLE_FIRST + i);
            if (!s.isEmpty()) {
                ids.add(BuiltInRegistries.ITEM.getKey(s.getItem()).toString());
            }
        }
        return ForgingMetallurgy.computeCrucibleAlloy(ids);
    }

    @Override
    public boolean clickMenuButton(Player player, int buttonId) {
        if (blockEntity == null || player.level().isClientSide()) {
            return false;
        }
        if (buttonId == BTN_START_SMELT) {
            return blockEntity.triggerManualSmelt(player);
        }
        if (buttonId == BTN_TOGGLE_TEMPER) {
            blockEntity.toggleTemperMode();
            return true;
        }
        return false;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack copy = ItemStack.EMPTY;
        Slot slot = this.slots.get(index);
        if (slot != null && slot.hasItem()) {
            ItemStack raw = slot.getItem();
            copy = raw.copy();
            if (index < 8) {
                if (!this.moveItemStackTo(raw, 8, this.slots.size(), true)) {
                    return ItemStack.EMPTY;
                }
            } else {
                boolean needFuelFirst = isFuelItem(raw) && (!hasCrucible() || heatLevel() < 2 || getFuel().isEmpty());
                if (raw.is(EarthForging.CRUCIBLE_POT.get()) && !this.slots.get(0).hasItem()) {
                    if (!this.moveItemStackTo(raw, 0, 1, false)) return ItemStack.EMPTY;
                } else if (needFuelFirst) {
                    if (!this.moveItemStackTo(raw, 1, 2, false)) return ItemStack.EMPTY;
                } else if (hasCrucible() && this.slots.get(2).mayPlace(raw) && !raw.is(Items.BLAZE_ROD)) {
                    // Insert 1 charge per Shift-click into the next open crucible slot for precise alloy mixing
                    if (!insertOneIntoCrucible(raw)) {
                        if (isFuelItem(raw) && !this.moveItemStackTo(raw, 1, 2, false)) return ItemStack.EMPTY;
                        else if (!isFuelItem(raw)) return ItemStack.EMPTY;
                    }
                } else if (isFuelItem(raw)) {
                    if (!this.moveItemStackTo(raw, 1, 2, false)) return ItemStack.EMPTY;
                } else if (ForgingWorldRuntime.isHeatableItem(raw) && !this.slots.get(0).hasItem()) {
                    if (!this.moveItemStackTo(raw, 0, 1, false)) return ItemStack.EMPTY;
                } else if (hasCrucible() && this.slots.get(2).mayPlace(raw)) {
                    if (!insertOneIntoCrucible(raw)) return ItemStack.EMPTY;
                } else if (index < 35) {
                    if (!this.moveItemStackTo(raw, 35, 44, false)) return ItemStack.EMPTY;
                } else if (!this.moveItemStackTo(raw, 8, 35, false)) {
                    return ItemStack.EMPTY;
                }
            }
            if (raw.isEmpty()) {
                slot.setByPlayer(ItemStack.EMPTY);
            } else {
                slot.setChanged();
            }
        }
        return copy;
    }

    private boolean insertOneIntoCrucible(ItemStack source) {
        if (source.isEmpty()) return false;
        for (int i = 2; i < 8; i++) {
            Slot target = this.slots.get(i);
            if (!target.hasItem() && target.mayPlace(source)) {
                target.setByPlayer(source.split(1));
                target.setChanged();
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean stillValid(Player player) {
        return this.container.stillValid(player);
    }
}

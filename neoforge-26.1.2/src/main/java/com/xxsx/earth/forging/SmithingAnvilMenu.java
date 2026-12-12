package com.xxsx.earth.forging;

import net.minecraft.core.BlockPos;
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
import org.jetbrains.annotations.Nullable;

/**
 * Server-authoritative container menu for the interactive Smithing Anvil Minigame (v0.9.0).
 *
 * <p>Uses vanilla {@link ContainerData} (12 synced ints including live status code) and standard
 * {@link #clickMenuButton(Player, int)} so zero custom network payload boilerplate is required.</p>
 */
public final class SmithingAnvilMenu extends AbstractContainerMenu {
    public static final int DATA_COUNT = 13;
    public static final int IDX_PLAN = 0;
    public static final int IDX_CURSOR = 1;
    public static final int IDX_LAST_MOVE_0 = 2;
    public static final int IDX_LAST_MOVE_1 = 3;
    public static final int IDX_LAST_MOVE_2 = 4;
    public static final int IDX_STRIKE_COUNT = 5;
    public static final int IDX_TEMP_K = 6;
    public static final int IDX_STRESS = 7;
    public static final int IDX_ALLOY_ORDINAL = 8;
    public static final int IDX_QUALITY_ORDINAL = 9;
    public static final int IDX_HAS_HAMMER = 10;
    public static final int IDX_STATUS_CODE = 11;
    public static final int IDX_TARGET_CENTER = 12;

    public static final int STATUS_NO_WORKPIECE = 0;
    public static final int STATUS_NO_HAMMER = 1;
    public static final int STATUS_TOO_COLD = 2;
    public static final int STATUS_NEED_BILLET = 3;
    public static final int STATUS_NEED_ADDITIVE = 4;
    public static final int STATUS_NEED_WEAPON = 5;
    public static final int STATUS_NEED_POMMEL = 6;
    public static final int STATUS_NEED_QUENCH = 7;
    public static final int STATUS_READY_PERFECT = 8;
    public static final int STATUS_READY_GOOD = 9;
    public static final int STATUS_WORKING = 10;
    public static final int STATUS_JUST_FINISHED = 11;

    public static final int BTN_ACTION_BASE = 0;   // 0..5 = HammerAction.values()
    public static final int BTN_PLAN_BASE = 10;    // 10..14 = ForgePlan.values()
    public static final int BTN_FINISH = 20;

    private final Container container;
    private final ContainerData data;
    @Nullable
    private final ForgingBlockEntities.SmithingAnvilStationBlockEntity blockEntity;

    public SmithingAnvilMenu(int containerId, Inventory playerInv, FriendlyByteBuf buf) {
        this(containerId, playerInv, resolveBe(playerInv, buf.readBlockPos()));
    }

    private static ForgingBlockEntities.SmithingAnvilStationBlockEntity resolveBe(Inventory inv, BlockPos pos) {
        if (inv.player.level().getBlockEntity(pos) instanceof ForgingBlockEntities.SmithingAnvilStationBlockEntity abe) {
            return abe;
        }
        return null;
    }

    public SmithingAnvilMenu(int containerId, Inventory playerInv,
                             @Nullable ForgingBlockEntities.SmithingAnvilStationBlockEntity be) {
        super(EarthForging.SMITHING_ANVIL_MENU.get(), containerId);
        this.blockEntity = be;
        this.container = be != null ? be : new SimpleContainer(3);
        this.data = be != null ? be.containerData() : new SimpleContainerData(DATA_COUNT);
        this.addDataSlots(this.data);

        // Slot 0: Primary Workpiece (Billet / Weapon / Blank)
        this.addSlot(new Slot(this.container, 0, 15, 33) {
            @Override
            public int getMaxStackSize() { return 1; }

            @Override
            public boolean mayPlace(ItemStack stack) {
                return ForgingWorldRuntime.isHeatableItem(stack);
            }
        });

        // Slot 1: Additive / Flux Powder / Alloy Ingredient / Masterwork Pommel
        this.addSlot(new Slot(this.container, 1, 15, 54) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                if (stack.is(EarthForging.FLUX_POWDER.get()) || stack.is(EarthForging.MASTERWORK_POMMEL.get())) {
                    return true;
                }
                var key = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem());
                return ForgingMetallurgy.isCrucibleIngredient(key.toString());
            }
        });

        // Slot 2: Optional Forging Hammer (also auto-detects hammer in player inventory)
        this.addSlot(new Slot(this.container, 2, 145, 33) {
            @Override
            public int getMaxStackSize() { return 1; }

            @Override
            public boolean mayPlace(ItemStack stack) {
                return stack.is(EarthForging.FORGING_HAMMER.get());
            }
        });

        // Player Inventory (3x9) at y=154
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(playerInv, col + row * 9 + 9, 8 + col * 18, 154 + row * 18));
            }
        }
        // Player Hotbar (1x9) at y=212
        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(playerInv, col, 8 + col * 18, 212));
        }
    }

    public ContainerData data() { return data; }
    public ItemStack getWorkpiece() { return container.getItem(0); }
    public ItemStack getAdditive() { return container.getItem(1); }
    public ItemStack getHammerSlot() { return container.getItem(2); }

    public AnvilMinigameEngine.ForgePlan activePlan() {
        return AnvilMinigameEngine.ForgePlan.byOrdinal(data.get(IDX_PLAN));
    }

    public int cursor() { return data.get(IDX_CURSOR); }
    public int lastMove0() { return data.get(IDX_LAST_MOVE_0); }
    public int lastMove1() { return data.get(IDX_LAST_MOVE_1); }
    public int lastMove2() { return data.get(IDX_LAST_MOVE_2); }
    public int strikeCount() { return data.get(IDX_STRIKE_COUNT); }
    public int tempK() { return data.get(IDX_TEMP_K); }
    public int stress() { return data.get(IDX_STRESS); }
    public int statusCode() { return data.get(IDX_STATUS_CODE); }
    public int targetCenter() {
        int v = data.get(IDX_TARGET_CENTER);
        return (v >= 20 && v <= 80) ? v : activePlan().targetCenter();
    }

    public ForgingMetallurgy.AlloyClass alloyClass() {
        ForgingMetallurgy.AlloyClass[] vals = ForgingMetallurgy.AlloyClass.values();
        int idx = data.get(IDX_ALLOY_ORDINAL);
        return (idx >= 0 && idx < vals.length) ? vals[idx] : ForgingMetallurgy.AlloyClass.WROUGHT_IRON;
    }

    public AnvilMinigameEngine.FinishQuality finishQuality() {
        AnvilMinigameEngine.FinishQuality[] vals = AnvilMinigameEngine.FinishQuality.values();
        int idx = data.get(IDX_QUALITY_ORDINAL);
        return (idx >= 0 && idx < vals.length) ? vals[idx] : AnvilMinigameEngine.FinishQuality.NOT_READY;
    }

    public boolean hasHammerAvailable(Player player) {
        if (!container.getItem(2).isEmpty() && container.getItem(2).is(EarthForging.FORGING_HAMMER.get())) {
            return true;
        }
        if (data.get(IDX_HAS_HAMMER) > 0) return true;
        if (player == null) return false;
        if (player.getOffhandItem().is(EarthForging.FORGING_HAMMER.get())) return true;
        for (int i = 0; i < 9; i++) {
            if (player.getInventory().getItem(i).is(EarthForging.FORGING_HAMMER.get())) return true;
        }
        return false;
    }

    @Override
    public boolean clickMenuButton(Player player, int buttonId) {
        if (blockEntity == null || player.level().isClientSide()) {
            return false;
        }
        if (buttonId >= BTN_ACTION_BASE && buttonId < BTN_ACTION_BASE + AnvilMinigameEngine.HammerAction.values().length) {
            AnvilMinigameEngine.HammerAction action = AnvilMinigameEngine.HammerAction.byOrdinal(buttonId - BTN_ACTION_BASE);
            return blockEntity.performMinigameStrike(player, action);
        }
        if (buttonId >= BTN_PLAN_BASE && buttonId < BTN_PLAN_BASE + AnvilMinigameEngine.ForgePlan.values().length) {
            AnvilMinigameEngine.ForgePlan plan = AnvilMinigameEngine.ForgePlan.byOrdinal(buttonId - BTN_PLAN_BASE);
            blockEntity.selectPlan(plan);
            return true;
        }
        if (buttonId == BTN_FINISH) {
            return blockEntity.performMinigameFinish(player);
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
            if (index < 3) {
                if (!this.moveItemStackTo(raw, 3, this.slots.size(), true)) {
                    return ItemStack.EMPTY;
                }
            } else {
                if (raw.is(EarthForging.FORGING_HAMMER.get())) {
                    if (!this.moveItemStackTo(raw, 2, 3, false)) return ItemStack.EMPTY;
                } else if (ForgingWorldRuntime.isHeatableItem(raw) && !this.slots.get(0).hasItem()) {
                    if (!this.moveItemStackTo(raw, 0, 1, false)) return ItemStack.EMPTY;
                } else if (this.slots.get(1).mayPlace(raw)) {
                    if (!this.moveItemStackTo(raw, 1, 2, false)) return ItemStack.EMPTY;
                } else if (index < 30) {
                    if (!this.moveItemStackTo(raw, 30, 39, false)) return ItemStack.EMPTY;
                } else if (!this.moveItemStackTo(raw, 3, 30, false)) {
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

    @Override
    public boolean stillValid(Player player) {
        return this.container.stillValid(player);
    }
}

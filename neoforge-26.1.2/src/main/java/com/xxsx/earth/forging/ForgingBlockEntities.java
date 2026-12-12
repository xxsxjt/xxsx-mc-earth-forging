package com.xxsx.earth.forging;

import com.xxsx.earth.core.api.v1.EarthCoreApi;
import com.xxsx.earth.core.component.EarthCoreComponents;
import com.xxsx.earth.core.component.SolutionComposition;
import com.xxsx.earth.core.forging.ForgingCraftEngine;
import com.xxsx.earth.core.forging.ForgingState;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.jetbrains.annotations.Nullable;

/**
 * Full client-synced physical workshop BlockEntities for Earth: Forging v0.8.0:
 * - {@link ForgeHearthBlockEntity}: physical coal-bed heating + tempering celebration + multi-ingredient crucible metallurgy
 * - {@link SmithingAnvilStationBlockEntity}: 3-slot interactive TFC-style anvil minigame + physical BER workpiece
 * - {@link QuenchTroughBlockEntity}: physical liquid immersion + 20-tick sizzling quench
 * - {@link GrindstoneWheelBlockEntity}: physical blade mounting + 3-pass stress honing
 */
public final class ForgingBlockEntities {

    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITY_TYPES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, EarthForging.MODID);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ForgeHearthBlockEntity>> FORGE_HEARTH_BE =
            BLOCK_ENTITY_TYPES.register("forge_hearth", () -> new BlockEntityType<>(
                    ForgeHearthBlockEntity::new, EarthForging.FORGE_HEARTH.get()));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SmithingAnvilStationBlockEntity>> SMITHING_ANVIL_BE =
            BLOCK_ENTITY_TYPES.register("smithing_anvil_station", () -> new BlockEntityType<>(
                    SmithingAnvilStationBlockEntity::new, EarthForging.SMITHING_ANVIL_STATION.get()));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<QuenchTroughBlockEntity>> QUENCH_TROUGH_BE =
            BLOCK_ENTITY_TYPES.register("quench_trough", () -> new BlockEntityType<>(
                    QuenchTroughBlockEntity::new, EarthForging.QUENCH_TROUGH.get()));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<GrindstoneWheelBlockEntity>> GRINDSTONE_WHEEL_BE =
            BLOCK_ENTITY_TYPES.register("grindstone_wheel", () -> new BlockEntityType<>(
                    GrindstoneWheelBlockEntity::new, EarthForging.GRINDSTONE_WHEEL.get()));

    private ForgingBlockEntities() {}

    public abstract static class AbstractWorkshopStationBlockEntity extends BlockEntity implements Container {
        protected NonNullList<ItemStack> items;

        protected AbstractWorkshopStationBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state, int slots) {
            super(type, pos, state);
            this.items = NonNullList.withSize(slots, ItemStack.EMPTY);
        }

        @Override
        public void preRemoveSideEffects(BlockPos pos, BlockState state) {
            if (level != null && !level.isClientSide()) {
                Containers.dropContents(level, pos, this);
                level.updateNeighbourForOutputSignal(pos, state.getBlock());
            }
            super.preRemoveSideEffects(pos, state);
        }

        public ItemStack getDisplayWorkpiece() {
            return items.isEmpty() ? ItemStack.EMPTY : items.get(0);
        }

        public ItemStack getSecondaryDisplayItem() {
            return items.size() > 1 ? items.get(1) : ItemStack.EMPTY;
        }

        public int getWorkpieceTempK() {
            ItemStack wp = getDisplayWorkpiece();
            if (wp.isEmpty()) return ForgingState.AMBIENT_TEMP_K;
            ForgingState fs = wp.get(EarthCoreComponents.FORGING_STATE.get());
            return fs != null ? fs.temperatureK() : ForgingState.AMBIENT_TEMP_K;
        }

        public abstract float getProgressRatio();

        public boolean hasFluxOverlay() { return false; }
        public boolean hasPommelOverlay() { return false; }
        public boolean isQuenchComplete() { return false; }

        public void syncToClient() {
            setChanged();
            if (level instanceof ServerLevel sl) {
                BlockState state = getBlockState();
                sl.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_ALL);
            }
        }

        @Override
        public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
            return saveWithoutMetadata(registries);
        }

        @Override
        @Nullable
        public Packet<ClientGamePacketListener> getUpdatePacket() {
            return ClientboundBlockEntityDataPacket.create(this);
        }

        @Override
        public int getContainerSize() { return items.size(); }

        @Override
        public boolean isEmpty() {
            for (ItemStack s : items) {
                if (!s.isEmpty()) return false;
            }
            return true;
        }

        @Override
        public ItemStack getItem(int slot) {
            return (slot >= 0 && slot < items.size()) ? items.get(slot) : ItemStack.EMPTY;
        }

        @Override
        public ItemStack removeItem(int slot, int amount) {
            ItemStack out = ContainerHelper.removeItem(items, slot, amount);
            if (!out.isEmpty()) syncToClient();
            return out;
        }

        @Override
        public ItemStack removeItemNoUpdate(int slot) {
            return ContainerHelper.takeItem(items, slot);
        }

        @Override
        public void setItem(int slot, ItemStack stack) {
            if (slot >= 0 && slot < items.size()) {
                items.set(slot, stack);
                syncToClient();
            }
        }

        @Override
        public boolean stillValid(Player player) {
            return Container.stillValidBlockEntity(this, player);
        }

        @Override
        public void clearContent() {
            items.clear();
            syncToClient();
        }
    }

    public static final class ForgeHearthBlockEntity extends AbstractWorkshopStationBlockEntity implements MenuProvider {
        public static final int TOTAL_SLOTS = 9;
        public static final int SLOT_FUEL = 2;
        public static final int SLOT_CRUCIBLE_FIRST = 3;
        public static final int TEMPER_CAP_K = 560;

        private int fuelTicks;
        private int smeltTicks;
        private int heatTickCounter;
        private int bellowsBoostTicks;
        private boolean smeltActive;
        private boolean temperMode;

        private final ContainerData containerData = new ContainerData() {
            @Override
            public int get(int index) {
                return switch (index) {
                    case ForgeHearthMenu.IDX_HEAT_LEVEL -> getBlockState().hasProperty(ForgeHearthBlock.HEAT_LEVEL)
                            ? getBlockState().getValue(ForgeHearthBlock.HEAT_LEVEL) : 0;
                    case ForgeHearthMenu.IDX_FUEL_SEC -> getFuelSeconds();
                    case ForgeHearthMenu.IDX_SMELT_PERCENT -> getSmeltPercent();
                    case ForgeHearthMenu.IDX_SMELT_ACTIVE -> smeltActive ? 1 : 0;
                    case ForgeHearthMenu.IDX_WORKPIECE_TEMP -> getWorkpieceTempK();
                    case ForgeHearthMenu.IDX_TEMPER_MODE -> temperMode ? 1 : 0;
                    case ForgeHearthMenu.IDX_PREVIEW_ALLOY -> previewAlloyClass().ordinal();
                    case ForgeHearthMenu.IDX_NEEDS_WHITE_HEAT -> needsWhiteHeatNow() ? 1 : 0;
                    case ForgeHearthMenu.IDX_CHARGE_COUNT -> crucibleCharges().size();
                    case ForgeHearthMenu.IDX_BELLOWS_SEC -> getBellowsSeconds();
                    default -> 0;
                };
            }

            @Override
            public void set(int index, int value) {
                switch (index) {
                    case ForgeHearthMenu.IDX_SMELT_ACTIVE -> smeltActive = value > 0;
                    case ForgeHearthMenu.IDX_TEMPER_MODE -> temperMode = value > 0;
                    default -> {}
                }
            }

            @Override
            public int getCount() {
                return ForgeHearthMenu.DATA_COUNT;
            }
        };

        public ForgeHearthBlockEntity(BlockPos pos, BlockState state) {
            super(FORGE_HEARTH_BE.get(), pos, state, TOTAL_SLOTS);
        }

        public ContainerData containerData() { return containerData; }
        public int fuelTicks() { return fuelTicks; }
        public int smeltTicks() { return smeltTicks; }
        public boolean isSmeltActive() { return smeltActive; }
        public boolean isTemperMode() { return temperMode; }

        @Override
        public ItemStack getSecondaryDisplayItem() {
            if (!items.get(1).isEmpty()) {
                return items.get(1);
            }
            if (hasCrucibleLoaded()) {
                for (int i = 0; i < ForgingMetallurgy.MAX_CRUCIBLE_CHARGES; i++) {
                    ItemStack s = items.get(SLOT_CRUCIBLE_FIRST + i);
                    if (!s.isEmpty()) return s;
                }
            }
            return ItemStack.EMPTY;
        }

        public ItemStack getStoredCrucibleBackup() {
            return items.get(1);
        }

        public List<String> crucibleCharges() {
            List<String> out = new ArrayList<>();
            for (int i = 0; i < ForgingMetallurgy.MAX_CRUCIBLE_CHARGES; i++) {
                ItemStack s = items.get(SLOT_CRUCIBLE_FIRST + i);
                if (!s.isEmpty()) {
                    out.add(BuiltInRegistries.ITEM.getKey(s.getItem()).toString());
                }
            }
            return Collections.unmodifiableList(out);
        }

        public boolean addCrucibleCharge(String itemId, ItemStack visualSample) {
            if (!hasCrucibleLoaded() || visualSample == null || visualSample.isEmpty()) {
                return false;
            }
            for (int i = 0; i < ForgingMetallurgy.MAX_CRUCIBLE_CHARGES; i++) {
                int slot = SLOT_CRUCIBLE_FIRST + i;
                if (items.get(slot).isEmpty()) {
                    items.set(slot, visualSample.copyWithCount(1));
                    this.smeltActive = false;
                    this.smeltTicks = 0;
                    syncToClient();
                    return true;
                }
            }
            return false;
        }

        public void clearCrucibleCharges() {
            for (int i = 0; i < ForgingMetallurgy.MAX_CRUCIBLE_CHARGES; i++) {
                items.set(SLOT_CRUCIBLE_FIRST + i, ItemStack.EMPTY);
            }
            this.smeltActive = false;
            this.smeltTicks = 0;
            syncToClient();
        }

        public void stopSmeltIfEmpty() {
            if (!hasCrucibleLoaded() || crucibleCharges().isEmpty()) {
                this.smeltActive = false;
                this.smeltTicks = 0;
            }
        }

        public Map<String, Integer> previewCrucibleAlloy() {
            List<String> charges = crucibleCharges();
            if (charges.isEmpty()) {
                return Map.of("fe", 1000);
            }
            return ForgingMetallurgy.computeCrucibleAlloy(charges);
        }

        public ForgingMetallurgy.AlloyClass previewAlloyClass() {
            if (hasCrucibleLoaded()) {
                List<String> charges = crucibleCharges();
                if (charges.isEmpty()) return ForgingMetallurgy.AlloyClass.WROUGHT_IRON;
                return ForgingMetallurgy.classify(ForgingMetallurgy.computeCrucibleAlloy(charges), 0);
            }
            ItemStack wp = items.get(0);
            if (!wp.isEmpty()) {
                ForgingState fs = wp.get(EarthCoreComponents.FORGING_STATE.get());
                if (fs != null) return ForgingMetallurgy.classify(fs);
            }
            return ForgingMetallurgy.AlloyClass.WROUGHT_IRON;
        }

        public boolean needsWhiteHeatNow() {
            List<String> charges = crucibleCharges();
            if (charges.isEmpty()) return false;
            int heat = getBlockState().hasProperty(ForgeHearthBlock.HEAT_LEVEL)
                    ? getBlockState().getValue(ForgeHearthBlock.HEAT_LEVEL) : 0;
            return ForgingMetallurgy.requiresWhiteHeatWithoutGold(charges) && heat < 3;
        }

        public void toggleTemperMode() {
            this.temperMode = !this.temperMode;
            syncToClient();
        }

        public boolean triggerManualSmelt(Player player) {
            if (!(level instanceof ServerLevel sl)) return false;
            int heat = getBlockState().hasProperty(ForgeHearthBlock.HEAT_LEVEL)
                    ? getBlockState().getValue(ForgeHearthBlock.HEAT_LEVEL) : 0;
            if (!hasCrucibleLoaded()) {
                sl.playSound(null, worldPosition, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.45F, 1.5F);
                return false;
            }
            List<String> charges = crucibleCharges();
            if (charges.isEmpty()) {
                sl.playSound(null, worldPosition, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.45F, 1.5F);
                return false;
            }
            if (heat < 2) {
                sl.playSound(null, worldPosition, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.45F, 1.5F);
                return false;
            }
            if (ForgingMetallurgy.requiresWhiteHeatWithoutGold(charges) && heat < 3) {
                sl.playSound(null, worldPosition, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.45F, 1.5F);
                return false;
            }
            this.smeltActive = true;
            this.smeltTicks = 0;
            sl.playSound(null, worldPosition, SoundEvents.FIRECHARGE_USE, SoundSource.BLOCKS, 0.75F, 1.15F);
            sl.sendParticles(ParticleTypes.LAVA, worldPosition.getX() + 0.5, worldPosition.getY() + 1.08, worldPosition.getZ() + 0.5, 6, 0.16, 0.08, 0.16, 0.02);
            syncToClient();
            return true;
        }

        public int getBellowsSeconds() {
            return (bellowsBoostTicks + 19) / 20;
        }

        public void triggerBellowsSurge(int ticks) {
            this.bellowsBoostTicks = Math.min(400, this.bellowsBoostTicks + Math.max(20, ticks));
            syncToClient();
        }

        public void boostWorkpieceTemp(int deltaK) {
            ItemStack wp = items.get(0);
            if (wp.isEmpty() || wp.is(EarthForging.CRUCIBLE_POT.get())) {
                return;
            }
            ForgingState fs = wp.get(EarthCoreComponents.FORGING_STATE.get());
            if (fs == null) {
                fs = initialStateFor(wp);
            }
            int cap = this.temperMode ? TEMPER_CAP_K : 1680;
            int boosted = Math.min(cap, fs.temperatureK() + Math.max(0, deltaK));
            wp.set(EarthCoreComponents.FORGING_STATE.get(), new ForgingState(
                    fs.alloyPermille(), boosted,
                    fs.spineStrikes(), fs.edgeStrikes(), fs.tipStrikes(),
                    fs.quenched(), fs.quenchMedium(), fs.quenchSpiritPpm(),
                    fs.tempered(), fs.temperCycles(), fs.structuralStress(), fs.foldingCount()));
            syncToClient();
        }

        public void consumeFuelTicks(int ticks) {
            this.fuelTicks = Math.max(0, this.fuelTicks - Math.max(0, ticks));
            setChanged();
        }

        public void addFuelTicks(int ticks) {
            this.fuelTicks = Math.min(24000, this.fuelTicks + Math.max(0, ticks));
            syncToClient();
        }

        public int getFuelSeconds() {
            return Math.max(0, this.fuelTicks / 20);
        }

        public int getSmeltPercent() {
            if (!smeltActive) return 0;
            return Math.min(100, Math.max(0, Math.round((smeltTicks / (float) ForgingDisciplineMath.CRUCIBLE_SMELT_TICKS) * 100.0F)));
        }

        public boolean hasCrucibleLoaded() {
            return getDisplayWorkpiece().is(EarthForging.CRUCIBLE_POT.get());
        }

        public boolean isSmelting() {
            return smeltActive && hasCrucibleLoaded() && !crucibleCharges().isEmpty();
        }

        public void resetSmeltProgress() {
            this.smeltActive = false;
            this.smeltTicks = 0;
        }

        private void promoteStoredCrucibleIfEmpty() {
            if (items.get(0).isEmpty() && items.get(1).is(EarthForging.CRUCIBLE_POT.get())) {
                items.set(0, items.get(1).copyWithCount(1));
                items.set(1, ItemStack.EMPTY);
                syncToClient();
            }
        }

        private void autoAdjustTemperModeForSlot0(ItemStack stack) {
            if (stack.isEmpty() || stack.is(EarthForging.CRUCIBLE_POT.get())) {
                return;
            }
            ForgingState fs = stack.get(EarthCoreComponents.FORGING_STATE.get());
            if (fs != null && fs.quenched()) {
                // Protect quenched blades automatically so players never accidentally anneal past 960 K!
                if (!this.temperMode) {
                    this.temperMode = true;
                }
            } else {
                // Raw unquenched billets/weapons need forging heat, not 560 K temper lock
                if (this.temperMode) {
                    this.temperMode = false;
                }
            }
        }

        @Override
        public ItemStack removeItem(int slot, int amount) {
            ItemStack out = super.removeItem(slot, amount);
            if (slot == 0 && !out.isEmpty()) {
                stopSmeltIfEmpty();
                promoteStoredCrucibleIfEmpty();
            } else if (slot >= SLOT_CRUCIBLE_FIRST && slot < TOTAL_SLOTS) {
                stopSmeltIfEmpty();
            }
            return out;
        }

        @Override
        public void setItem(int slot, ItemStack stack) {
            super.setItem(slot, stack);
            if (slot == 0) {
                if (stack.isEmpty()) {
                    stopSmeltIfEmpty();
                    promoteStoredCrucibleIfEmpty();
                } else {
                    autoAdjustTemperModeForSlot0(stack);
                    stopSmeltIfEmpty();
                }
            } else if (slot >= SLOT_CRUCIBLE_FIRST && slot < TOTAL_SLOTS) {
                stopSmeltIfEmpty();
            }
        }

        @Override
        public Component getDisplayName() {
            return Component.translatable("block.earth_forging.forge_hearth");
        }

        @Override
        public AbstractContainerMenu createMenu(int containerId, Inventory playerInv, Player player) {
            return new ForgeHearthMenu(containerId, playerInv, this);
        }

        @Override
        public float getProgressRatio() {
            if (isSmelting()) {
                return Math.min(1.0F, smeltTicks / (float) ForgingDisciplineMath.CRUCIBLE_SMELT_TICKS);
            }
            ItemStack wp = getDisplayWorkpiece();
            if (!wp.isEmpty() && !wp.is(EarthForging.CRUCIBLE_POT.get())) {
                int temp = getWorkpieceTempK();
                return Math.max(0.0F, Math.min(1.0F, (temp - 293.0F) / (1150.0F - 293.0F)));
            }
            return 0.0F;
        }

        private static int tryAutoConsumeFuelSlot(Level level, BlockPos pos, BlockState state, ForgeHearthBlockEntity be, int currentHeat) {
            ItemStack fuel = be.items.get(SLOT_FUEL);
            if (fuel.isEmpty() || !ForgeHearthMenu.isFuelItem(fuel)) {
                return currentHeat;
            }
            boolean isBlaze = fuel.is(Items.BLAZE_ROD) || fuel.is(Items.BLAZE_POWDER) || fuel.is(Items.FIRE_CHARGE);
            int addTicks = fuel.is(Items.BLAZE_ROD) ? 3600
                    : (fuel.is(Items.COAL) || fuel.is(Items.CHARCOAL) ? 1800 : 1200);
            int targetHeat = isBlaze ? 3 : Math.max(2, currentHeat);
            fuel.shrink(1);
            be.fuelTicks = Math.min(24000, be.fuelTicks + addTicks);
            if (targetHeat != currentHeat) {
                level.setBlock(pos, state.setValue(ForgeHearthBlock.HEAT_LEVEL, targetHeat), Block.UPDATE_ALL);
            }
            if (level instanceof ServerLevel sl) {
                sl.playSound(null, pos, SoundEvents.FIRECHARGE_USE, SoundSource.BLOCKS, 0.55F, 1.0F + targetHeat * 0.08F);
                sl.sendParticles(ParticleTypes.FLAME, pos.getX() + 0.5, pos.getY() + 1.05, pos.getZ() + 0.5, 6, 0.2, 0.08, 0.2, 0.02);
            }
            be.syncToClient();
            return targetHeat;
        }

        public static void serverTick(Level level, BlockPos pos, BlockState state, ForgeHearthBlockEntity be) {
            // Ensure reusable Crucible Pot parked in slot 1 always pops back onto an empty grate
            if (be.items.get(0).isEmpty() && be.items.get(1).is(EarthForging.CRUCIBLE_POT.get())) {
                be.promoteStoredCrucibleIfEmpty();
            }
            int heat = state.getValue(ForgeHearthBlock.HEAT_LEVEL);

            // 0. Auto-feed from Fuel Slot (Slot 2) when fuel runs out or hearth is unlit
            if (be.fuelTicks <= 0) {
                int refueledHeat = tryAutoConsumeFuelSlot(level, pos, state, be, heat);
                if (refueledHeat != heat) {
                    heat = refueledHeat;
                    state = level.getBlockState(pos);
                }
            }

            if (heat <= 0) {
                if (be.smeltTicks > 0 || be.smeltActive) {
                    be.smeltActive = false;
                    be.smeltTicks = Math.max(0, be.smeltTicks - 2);
                    if (be.smeltTicks == 0) be.syncToClient();
                }
                // Gradually air-cool hot workpieces resting on a cold forge grate
                ItemStack coldPrimary = be.items.get(0);
                if (!coldPrimary.isEmpty() && !coldPrimary.is(EarthForging.CRUCIBLE_POT.get())) {
                    be.heatTickCounter++;
                    if (be.heatTickCounter >= 10) {
                        be.heatTickCounter = 0;
                        ForgingState cur = coldPrimary.get(EarthCoreComponents.FORGING_STATE.get());
                        if (cur != null && cur.temperatureK() > ForgingState.AMBIENT_TEMP_K) {
                            int cooledTemp = ForgingDisciplineMath.coolTempBy(cur.temperatureK(), 25, ForgingState.AMBIENT_TEMP_K);
                            coldPrimary.set(EarthCoreComponents.FORGING_STATE.get(), cur.withTemperature(cooledTemp));
                            if (level instanceof ServerLevel sl && cooledTemp >= 420) {
                                sl.sendParticles(ParticleTypes.SMOKE, pos.getX() + 0.5, pos.getY() + 1.05, pos.getZ() + 0.5, 1, 0.12, 0.04, 0.12, 0.01);
                            }
                            be.syncToClient();
                        }
                    }
                }
                return;
            }

            // 0. Live Bellows Airflow Surge (sustains Lv3 White Heat 1640 K & 2x heating rate)
            if (be.bellowsBoostTicks > 0) {
                be.bellowsBoostTicks--;
                if (heat < 3 && be.fuelTicks > 0) {
                    heat = 3;
                    level.setBlock(pos, state.setValue(ForgeHearthBlock.HEAT_LEVEL, 3), Block.UPDATE_ALL);
                }
                if (level instanceof ServerLevel sl && be.bellowsBoostTicks % 15 == 0) {
                    sl.sendParticles(ParticleTypes.FLAME, pos.getX() + 0.5, pos.getY() + 1.08, pos.getZ() + 0.5, 3, 0.22, 0.12, 0.22, 0.03);
                }
                if (be.bellowsBoostTicks == 0) {
                    be.syncToClient();
                }
            }

            // 1. Fuel consumption
            if (be.fuelTicks > 0) {
                be.fuelTicks--;
                if (level instanceof ServerLevel sl && be.fuelTicks % 30 == 0) {
                    sl.sendParticles(ParticleTypes.FLAME, pos.getX() + 0.5, pos.getY() + 1.05, pos.getZ() + 0.5, 2, 0.2, 0.08, 0.2, 0.01);
                }
                if (be.fuelTicks == 0) {
                    int refueled = tryAutoConsumeFuelSlot(level, pos, state, be, heat);
                    if (be.fuelTicks <= 0) {
                        int nextHeat = Math.max(0, refueled - 1);
                        level.setBlock(pos, state.setValue(ForgeHearthBlock.HEAT_LEVEL, nextHeat), Block.UPDATE_ALL);
                        if (nextHeat > 0) {
                            be.fuelTicks = 300;
                        }
                        be.syncToClient();
                        return;
                    }
                }
            }

            // 2. Explicit Player-Triggered Crucible Smelting (zero blind auto-pour!)
            if (be.smeltActive) {
                List<String> effectiveCharges = be.crucibleCharges();
                if (!be.hasCrucibleLoaded() || effectiveCharges.isEmpty() || heat < 2) {
                    be.smeltActive = false;
                    be.smeltTicks = 0;
                    be.syncToClient();
                } else {
                    boolean needsWhite = ForgingMetallurgy.requiresWhiteHeatWithoutGold(effectiveCharges);
                    if (needsWhite && heat < 3) {
                        if (level instanceof ServerLevel sl && sl.getGameTime() % 25 == 0) {
                            sl.sendParticles(ParticleTypes.SMOKE, pos.getX() + 0.5, pos.getY() + 1.12, pos.getZ() + 0.5, 2, 0.12, 0.06, 0.12, 0.02);
                        }
                    } else {
                        int speed = heat >= 3 ? 2 : 1;
                        be.smeltTicks += speed;
                        if (level instanceof ServerLevel sl && be.smeltTicks % 8 == 0) {
                            sl.sendParticles(ParticleTypes.LAVA, pos.getX() + 0.5, pos.getY() + 1.12, pos.getZ() + 0.5, 2, 0.12, 0.06, 0.12, 0.02);
                            sl.sendParticles(ParticleTypes.FLAME, pos.getX() + 0.5, pos.getY() + 1.08, pos.getZ() + 0.5, 2, 0.15, 0.08, 0.15, 0.015);
                        }
                        if (be.smeltTicks >= ForgingDisciplineMath.CRUCIBLE_SMELT_TICKS) {
                            Map<String, Integer> permille = ForgingMetallurgy.computeCrucibleAlloy(effectiveCharges);
                            int pourTemp = heat >= 3 ? 1360 : 1180;
                            ItemStack billet = new ItemStack(EarthForging.ALLOY_BILLET.get(), 1);
                            billet.set(EarthCoreComponents.FORGING_STATE.get(), new ForgingState(
                                    permille, pourTemp, 0, 0, 0, false, "none", 0, false, 0, 10, 0));
                            // Consume crucible slots 3..8, pour Alloy Billet into slot 0, park reusable Crucible Pot in slot 1
                            for (int i = 0; i < ForgingMetallurgy.MAX_CRUCIBLE_CHARGES; i++) {
                                be.items.set(SLOT_CRUCIBLE_FIRST + i, ItemStack.EMPTY);
                            }
                            be.items.set(0, billet);
                            be.items.set(1, new ItemStack(EarthForging.CRUCIBLE_POT.get(), 1));
                            be.smeltActive = false;
                            be.smeltTicks = 0;
                            if (level instanceof ServerLevel sl) {
                                sl.playSound(null, pos, SoundEvents.LAVA_EXTINGUISH, SoundSource.BLOCKS, 0.8F, 1.25F);
                                sl.playSound(null, pos, SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.BLOCKS, 0.55F, 1.35F);
                                sl.sendParticles(ParticleTypes.LAVA, pos.getX() + 0.5, pos.getY() + 1.15, pos.getZ() + 0.5, 14, 0.22, 0.14, 0.22, 0.04);
                            }
                            be.syncToClient();
                        } else if (be.smeltTicks % 10 == 0) {
                            be.syncToClient();
                        }
                    }
                    return;
                }
            }

            // 3. Controlled Workpiece Heating & Safe Temper Mode (locks cap at 560 K to prevent >960 K quench wipe!)
            ItemStack primary = be.items.get(0);
            if (!primary.isEmpty() && !primary.is(EarthForging.CRUCIBLE_POT.get())) {
                be.heatTickCounter++;
                if (be.heatTickCounter >= 10) {
                    be.heatTickCounter = 0;
                    int hearthTemp = ForgingDisciplineMath.hearthTemperatureK(heat);
                    int targetTemp = be.temperMode ? Math.min(hearthTemp, TEMPER_CAP_K) : hearthTemp;
                    ForgingState cur = primary.get(EarthCoreComponents.FORGING_STATE.get());
                    if (cur == null) {
                        cur = initialStateFor(primary);
                    }
                    boolean alreadyFullyTempered = be.temperMode && cur.quenched() && cur.tempered()
                            && cur.temperCycles() >= 2 && cur.structuralStress() <= 15 && cur.temperatureK() >= 480;
                    if (!alreadyFullyTempered && cur.temperatureK() < targetTemp - 10) {
                        double rate = (!be.temperMode && be.bellowsBoostTicks > 0) ? 0.44D : 0.24D;
                        ForgingState next = EarthCoreApi.forgingCraft().heat(cur, targetTemp, rate);
                        primary.set(EarthCoreComponents.FORGING_STATE.get(), next);
                        ForgingWeaponAttributes.applyWeaponAttributes(primary);
                        if (level instanceof ServerLevel sl) {
                            sl.sendParticles(be.temperMode ? ParticleTypes.SMOKE : ParticleTypes.FLAME,
                                    pos.getX() + 0.5, pos.getY() + 1.08, pos.getZ() + 0.5, 2, 0.14, 0.06, 0.14, 0.01);
                            if (next.temperCycles() > cur.temperCycles() && next.temperCycles() <= 2) {
                                sl.playSound(null, pos, SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.BLOCKS, 0.75F, 1.5F);
                                sl.sendParticles(ParticleTypes.ENCHANT, pos.getX() + 0.5, pos.getY() + 1.18, pos.getZ() + 0.5, 18, 0.25, 0.20, 0.25, 0.08);
                                sl.players().stream()
                                        .filter(p -> p.blockPosition().distSqr(pos) <= 64.0D)
                                        .forEach(p -> p.sendSystemMessage(
                                                Component.translatable("message.earth_forging.hearth_tempered",
                                                        next.temperCycles(), next.structuralStress()).withStyle(ChatFormatting.AQUA), true));
                            }
                            ForgingMetallurgy.AlloyClass cls = ForgingMetallurgy.classify(next);
                            if (!be.temperMode && next.temperatureK() >= cls.sweetMinK() && cur.temperatureK() < cls.sweetMinK()) {
                                sl.playSound(null, pos, SoundEvents.FIRE_AMBIENT, SoundSource.BLOCKS, 0.7F, 1.3F);
                                sl.sendParticles(ParticleTypes.LAVA, pos.getX() + 0.5, pos.getY() + 1.12, pos.getZ() + 0.5, 6, 0.18, 0.1, 0.18, 0.03);
                            }
                        }
                        be.syncToClient();
                    } else if (be.temperMode && cur.temperatureK() > TEMPER_CAP_K + 20) {
                        int cooled = ForgingDisciplineMath.coolTempBy(cur.temperatureK(), 30, TEMPER_CAP_K);
                        primary.set(EarthCoreComponents.FORGING_STATE.get(), cur.withTemperature(cooled));
                        be.syncToClient();
                    } else if (!be.temperMode && cur.temperatureK() >= WorkshopBlocks.HOT_FORGE_MIN_TEMP_K
                            && level instanceof ServerLevel sl && sl.getGameTime() % 40 == 0) {
                        sl.sendParticles(ParticleTypes.LAVA, pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5, 1, 0.12, 0.06, 0.12, 0.01);
                    }
                }
            }
        }

        static ForgingState initialStateFor(ItemStack stack) {
            if (stack.is(EarthForging.ALLOY_BILLET.get())) {
                return ForgingState.ofAlloy(Map.of("fe", 988, "c", 12));
            }
            if (stack.is(EarthForging.DAMASCUS_BILLET.get())
                    || ForgingWeaponAttributes.isForgedWeapon(stack)) {
                return new ForgingState(Map.of("fe", 982, "c", 18), ForgingState.AMBIENT_TEMP_K,
                        0, 0, 0, false, "none", 0, false, 0, 0, 4);
            }
            Identifier id = BuiltInRegistries.ITEM.getKey(stack.getItem());
            return ForgingState.ofAlloy(EarthCoreApi.itemSubstances().defaultPermilleFor(id.toString()));
        }

        @Override
        protected void saveAdditional(ValueOutput output) {
            super.saveAdditional(output);
            ContainerHelper.saveAllItems(output, items);
            output.putInt("fuel_ticks", fuelTicks);
            output.putInt("smelt_ticks", smeltTicks);
            output.putBoolean("smelt_active", smeltActive);
            output.putBoolean("temper_mode", temperMode);
            output.putInt("bellows_boost_ticks", bellowsBoostTicks);
        }

        @Override
        protected void loadAdditional(ValueInput input) {
            super.loadAdditional(input);
            this.items = NonNullList.withSize(TOTAL_SLOTS, ItemStack.EMPTY);
            ContainerHelper.loadAllItems(input, items);
            this.fuelTicks = Math.max(0, input.getIntOr("fuel_ticks", 0));
            this.smeltTicks = Math.max(0, input.getIntOr("smelt_ticks", 0));
            this.smeltActive = input.getBooleanOr("smelt_active", false);
            this.temperMode = input.getBooleanOr("temper_mode", false);
            this.bellowsBoostTicks = Math.max(0, input.getIntOr("bellows_boost_ticks", 0));
        }
    }

    public static final class SmithingAnvilStationBlockEntity extends AbstractWorkshopStationBlockEntity implements MenuProvider {
        private int hammerHits;
        private int targetHits;
        private boolean warPickMode;

        // Interactive TFC-inspired minigame state
        private int planOrdinal = AnvilMinigameEngine.ForgePlan.FOLD_ALLOY.ordinal();
        private int cursor = AnvilMinigameEngine.INITIAL_CURSOR;
        private int lastMove0 = -1;
        private int lastMove1 = -1;
        private int lastMove2 = -1;
        private int strikeCount = 0;
        private boolean justFinished = false;

        private final ContainerData containerData = new ContainerData() {
            @Override
            public int get(int index) {
                return switch (index) {
                    case SmithingAnvilMenu.IDX_PLAN -> planOrdinal;
                    case SmithingAnvilMenu.IDX_CURSOR -> cursor;
                    case SmithingAnvilMenu.IDX_LAST_MOVE_0 -> lastMove0;
                    case SmithingAnvilMenu.IDX_LAST_MOVE_1 -> lastMove1;
                    case SmithingAnvilMenu.IDX_LAST_MOVE_2 -> lastMove2;
                    case SmithingAnvilMenu.IDX_STRIKE_COUNT -> strikeCount;
                    case SmithingAnvilMenu.IDX_TEMP_K -> getWorkpieceTempK();
                    case SmithingAnvilMenu.IDX_STRESS -> getWorkpieceStress();
                    case SmithingAnvilMenu.IDX_ALLOY_ORDINAL -> getWorkpieceAlloyClass().ordinal();
                    case SmithingAnvilMenu.IDX_QUALITY_ORDINAL -> currentQuality().ordinal();
                    case SmithingAnvilMenu.IDX_HAS_HAMMER -> items.get(2).is(EarthForging.FORGING_HAMMER.get()) ? 1 : 0;
                    case SmithingAnvilMenu.IDX_STATUS_CODE -> computeStatusCode();
                    case SmithingAnvilMenu.IDX_TARGET_CENTER -> currentTargetCenter();
                    default -> 0;
                };
            }

            @Override
            public void set(int index, int value) {
                switch (index) {
                    case SmithingAnvilMenu.IDX_PLAN -> planOrdinal = value;
                    case SmithingAnvilMenu.IDX_CURSOR -> cursor = value;
                    case SmithingAnvilMenu.IDX_LAST_MOVE_0 -> lastMove0 = value;
                    case SmithingAnvilMenu.IDX_LAST_MOVE_1 -> lastMove1 = value;
                    case SmithingAnvilMenu.IDX_LAST_MOVE_2 -> lastMove2 = value;
                    case SmithingAnvilMenu.IDX_STRIKE_COUNT -> strikeCount = value;
                    default -> {}
                }
            }

            @Override
            public int getCount() {
                return SmithingAnvilMenu.DATA_COUNT;
            }
        };

        public SmithingAnvilStationBlockEntity(BlockPos pos, BlockState state) {
            super(SMITHING_ANVIL_BE.get(), pos, state, 3);
        }

        public ContainerData containerData() { return containerData; }

        public int hammerHits() { return hammerHits; }
        public int targetHits() { return targetHits; }
        public boolean warPickMode() { return warPickMode; }

        public int getWorkpieceStress() {
            ItemStack wp = getDisplayWorkpiece();
            if (wp.isEmpty()) return 0;
            ForgingState fs = wp.get(EarthCoreComponents.FORGING_STATE.get());
            return fs != null ? fs.structuralStress() : 0;
        }

        public ForgingMetallurgy.AlloyClass getWorkpieceAlloyClass() {
            ItemStack wp = getDisplayWorkpiece();
            if (wp.isEmpty()) return ForgingMetallurgy.AlloyClass.WROUGHT_IRON;
            ForgingState fs = wp.get(EarthCoreComponents.FORGING_STATE.get());
            return ForgingMetallurgy.classify(fs);
        }

        public AnvilMinigameEngine.SessionState sessionState() {
            return new AnvilMinigameEngine.SessionState(
                    AnvilMinigameEngine.ForgePlan.byOrdinal(planOrdinal),
                    cursor, lastMove0, lastMove1, lastMove2, strikeCount
            );
        }

        public int currentTargetCenter() {
            AnvilMinigameEngine.ForgePlan plan = AnvilMinigameEngine.ForgePlan.byOrdinal(planOrdinal);
            ItemStack wp = items.get(0);
            if (wp.isEmpty()) return plan.targetCenter();
            ForgingState fs = wp.get(EarthCoreComponents.FORGING_STATE.get());
            if (fs == null) fs = ForgeHearthBlockEntity.initialStateFor(wp);
            return AnvilMinigameEngine.computeDynamicTargetCenter(plan, fs);
        }

        public AnvilMinigameEngine.FinishQuality currentQuality() {
            if (getDisplayWorkpiece().isEmpty()) return AnvilMinigameEngine.FinishQuality.NOT_READY;
            return AnvilMinigameEngine.evaluateFinish(sessionState(), currentTargetCenter());
        }

        public int computeStatusCode() {
            ItemStack wp = items.get(0);
            if (wp.isEmpty()) return SmithingAnvilMenu.STATUS_NO_WORKPIECE;
            if (justFinished) return SmithingAnvilMenu.STATUS_JUST_FINISHED;
            ForgingState fs = wp.get(EarthCoreComponents.FORGING_STATE.get());
            if (fs == null) fs = ForgeHearthBlockEntity.initialStateFor(wp);
            AnvilMinigameEngine.ForgePlan plan = AnvilMinigameEngine.ForgePlan.byOrdinal(planOrdinal);
            ItemStack add = items.get(1);
            switch (plan) {
                case FOLD_ALLOY -> {
                    if (!wp.is(EarthForging.ALLOY_BILLET.get()) && !wp.is(EarthForging.DAMASCUS_BILLET.get())) {
                        return SmithingAnvilMenu.STATUS_NEED_BILLET;
                    }
                    if (add.isEmpty()) return SmithingAnvilMenu.STATUS_NEED_ADDITIVE;
                    String addId = BuiltInRegistries.ITEM.getKey(add.getItem()).toString();
                    if (!add.is(EarthForging.FLUX_POWDER.get()) && !ForgingMetallurgy.isCrucibleIngredient(addId)) {
                        return SmithingAnvilMenu.STATUS_NEED_ADDITIVE;
                    }
                }
                case FORGE_LONGSWORD, FORGE_WAR_PICK, FORGE_BATTLEAXE, FORGE_DAGGER, FORGE_SPEAR -> {
                    if (!wp.is(EarthForging.ALLOY_BILLET.get()) && !wp.is(EarthForging.DAMASCUS_BILLET.get())) {
                        return SmithingAnvilMenu.STATUS_NEED_BILLET;
                    }
                }
                case REFORGE_WEAPON -> {
                    if (!wp.isDamageableItem()) return SmithingAnvilMenu.STATUS_NEED_WEAPON;
                }
                case RIVET_POMMEL -> {
                    if (!wp.isDamageableItem() || !add.is(EarthForging.MASTERWORK_POMMEL.get())) {
                        return SmithingAnvilMenu.STATUS_NEED_POMMEL;
                    }
                    if (!fs.quenched()) return SmithingAnvilMenu.STATUS_NEED_QUENCH;
                }
            }
            ForgingMetallurgy.AlloyClass cls = ForgingMetallurgy.classify(fs);
            if (plan.requiresHot() && fs.temperatureK() < cls.minForgeTempK()) {
                return SmithingAnvilMenu.STATUS_TOO_COLD;
            }
            AnvilMinigameEngine.FinishQuality q = currentQuality();
            if (q == AnvilMinigameEngine.FinishQuality.PERFECT) return SmithingAnvilMenu.STATUS_READY_PERFECT;
            if (q == AnvilMinigameEngine.FinishQuality.GOOD || q == AnvilMinigameEngine.FinishQuality.ROUGH) {
                return SmithingAnvilMenu.STATUS_READY_GOOD;
            }
            return SmithingAnvilMenu.STATUS_WORKING;
        }

        public void selectPlan(AnvilMinigameEngine.ForgePlan plan) {
            if (plan == null) return;
            this.planOrdinal = plan.ordinal();
            this.cursor = AnvilMinigameEngine.INITIAL_CURSOR;
            this.lastMove0 = -1;
            this.lastMove1 = -1;
            this.lastMove2 = -1;
            this.strikeCount = 0;
            this.justFinished = false;
            syncToClient();
        }

        @Override
        public void setItem(int slot, ItemStack stack) {
            ItemStack prev = (slot >= 0 && slot < items.size()) ? items.get(slot) : ItemStack.EMPTY;
            if (slot == 0 && !stack.isEmpty() && stack.get(EarthCoreComponents.FORGING_STATE.get()) == null
                    && ForgingWorldRuntime.isHeatableItem(stack)) {
                stack.set(EarthCoreComponents.FORGING_STATE.get(), ForgeHearthBlockEntity.initialStateFor(stack));
            }
            super.setItem(slot, stack);
            if (slot == 0) {
                if (stack.isEmpty()) {
                    clearProgress();
                    this.justFinished = false;
                } else if (prev.isEmpty() || !ItemStack.isSameItem(prev, stack)) {
                    this.justFinished = false;
                    autoSelectBestPlan();
                }
            } else if (slot == 1 && !stack.isEmpty() && !items.get(0).isEmpty()) {
                this.justFinished = false;
                ItemStack wp = items.get(0);
                if (stack.is(EarthForging.MASTERWORK_POMMEL.get()) && wp.isDamageableItem()) {
                    selectPlan(AnvilMinigameEngine.ForgePlan.RIVET_POMMEL);
                } else if (wp.is(EarthForging.ALLOY_BILLET.get()) || wp.is(EarthForging.DAMASCUS_BILLET.get())) {
                    selectPlan(AnvilMinigameEngine.ForgePlan.FOLD_ALLOY);
                }
            }
        }

        @Override
        public ItemStack removeItem(int slot, int amount) {
            ItemStack out = super.removeItem(slot, amount);
            if (slot == 0 && items.get(0).isEmpty()) {
                this.justFinished = false;
                clearProgress();
            }
            return out;
        }

        public void autoSelectBestPlan() {
            ItemStack wp = getDisplayWorkpiece();
            ItemStack add = getSecondaryDisplayItem();
            if (wp.isEmpty()) return;
            if (add.is(EarthForging.MASTERWORK_POMMEL.get()) && wp.isDamageableItem()) {
                selectPlan(AnvilMinigameEngine.ForgePlan.RIVET_POMMEL);
            } else if (!add.isEmpty() && (wp.is(EarthForging.ALLOY_BILLET.get()) || wp.is(EarthForging.DAMASCUS_BILLET.get()))) {
                selectPlan(AnvilMinigameEngine.ForgePlan.FOLD_ALLOY);
            } else if (wp.is(EarthForging.DAMASCUS_BILLET.get())) {
                selectPlan(AnvilMinigameEngine.ForgePlan.FORGE_LONGSWORD);
            } else if (wp.is(EarthForging.ALLOY_BILLET.get())) {
                selectPlan(AnvilMinigameEngine.ForgePlan.FORGE_LONGSWORD);
            } else if (wp.isDamageableItem()) {
                selectPlan(AnvilMinigameEngine.ForgePlan.REFORGE_WEAPON);
            }
        }

        public void setProgress(int hits, int target, boolean warPick) {
            this.hammerHits = Math.max(0, hits);
            this.targetHits = Math.max(0, target);
            this.warPickMode = warPick;
            syncToClient();
        }

        public void clearProgress() {
            this.hammerHits = 0;
            this.targetHits = 0;
            this.warPickMode = false;
            this.cursor = AnvilMinigameEngine.INITIAL_CURSOR;
            this.lastMove0 = -1;
            this.lastMove1 = -1;
            this.lastMove2 = -1;
            this.strikeCount = 0;
            syncToClient();
        }

        public boolean performMinigameStrike(Player player, AnvilMinigameEngine.HammerAction action) {
            if (!(level instanceof ServerLevel sl)) return false;
            ItemStack wp = items.get(0);
            if (wp.isEmpty()) return false;
            this.justFinished = false;
            ItemStack hammer = findHammer(player);
            if (hammer.isEmpty()) {
                if (player instanceof ServerPlayer sp) {
                    sp.sendSystemMessage(Component.translatable("message.earth_forging.anvil_need_hammer").withStyle(ChatFormatting.RED), true);
                }
                return false;
            }
            ForgingState fs = wp.get(EarthCoreComponents.FORGING_STATE.get());
            if (fs == null) {
                fs = ForgeHearthBlockEntity.initialStateFor(wp);
            }
            AnvilMinigameEngine.ForgePlan plan = AnvilMinigameEngine.ForgePlan.byOrdinal(planOrdinal);
            ForgingMetallurgy.AlloyClass cls = ForgingMetallurgy.classify(fs);
            if (plan.requiresHot() && fs.temperatureK() < cls.minForgeTempK()) {
                sl.playSound(null, worldPosition, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.55F, 1.55F);
                if (player instanceof ServerPlayer sp) {
                    sp.sendSystemMessage(Component.translatable("message.earth_forging.anvil_too_cold_alloy",
                            Component.translatable(cls.translationKey()), cls.minForgeTempK()).withStyle(ChatFormatting.RED), true);
                }
                return false;
            }
            AnvilMinigameEngine.StrikeResult res = AnvilMinigameEngine.applyStrike(sessionState(), fs, action);
            wp.set(EarthCoreComponents.FORGING_STATE.get(), res.nextForgingState());
            this.cursor = res.nextSession().cursor();
            this.lastMove0 = res.nextSession().lastMove0();
            this.lastMove1 = res.nextSession().lastMove1();
            this.lastMove2 = res.nextSession().lastMove2();
            this.strikeCount = res.nextSession().strikeCount();

            damageHammer(player, hammer);
            float pitch = res.inSweetSpot() ? 1.25F : (res.coldWorked() ? 1.55F : 0.95F);
            sl.playSound(null, worldPosition, SoundEvents.ANVIL_USE, SoundSource.BLOCKS, 0.78F, pitch);
            if (res.inSweetSpot()) {
                sl.sendParticles(ParticleTypes.LAVA, worldPosition.getX() + 0.5, worldPosition.getY() + 1.04, worldPosition.getZ() + 0.5, 8, 0.18, 0.10, 0.18, 0.04);
            } else {
                sl.sendParticles(res.coldWorked() ? ParticleTypes.SMOKE : ParticleTypes.FLAME,
                        worldPosition.getX() + 0.5, worldPosition.getY() + 1.04, worldPosition.getZ() + 0.5, 5, 0.15, 0.08, 0.15, 0.03);
            }
            syncToClient();
            return true;
        }

        public boolean performMinigameFinish(Player player) {
            if (!(level instanceof ServerLevel sl)) return false;
            ItemStack wp = items.get(0);
            if (wp.isEmpty()) return false;
            AnvilMinigameEngine.ForgePlan plan = AnvilMinigameEngine.ForgePlan.byOrdinal(planOrdinal);
            AnvilMinigameEngine.FinishQuality quality = AnvilMinigameEngine.evaluateFinish(sessionState());
            if (quality == AnvilMinigameEngine.FinishQuality.NOT_READY) {
                sl.playSound(null, worldPosition, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.5F, 1.6F);
                if (player instanceof ServerPlayer sp) {
                    sp.sendSystemMessage(Component.translatable("message.earth_forging.anvil_not_aligned").withStyle(ChatFormatting.YELLOW), true);
                }
                return false;
            }
            ForgingState fs = wp.get(EarthCoreComponents.FORGING_STATE.get());
            if (fs == null) fs = ForgeHearthBlockEntity.initialStateFor(wp);
            ItemStack add = items.get(1);

            switch (plan) {
                case FOLD_ALLOY -> {
                    if (!wp.is(EarthForging.ALLOY_BILLET.get()) && !wp.is(EarthForging.DAMASCUS_BILLET.get())) {
                        sendFail(player, "message.earth_forging.anvil_need_billet");
                        return false;
                    }
                    if (add.isEmpty()) {
                        sendFail(player, "message.earth_forging.anvil_need_additive");
                        return false;
                    }
                    String addId = BuiltInRegistries.ITEM.getKey(add.getItem()).toString();
                    if (!add.is(EarthForging.FLUX_POWDER.get()) && !ForgingMetallurgy.isCrucibleIngredient(addId)) {
                        sendFail(player, "message.earth_forging.anvil_need_additive");
                        return false;
                    }
                    Map<String, Integer> nextAlloy = ForgingMetallurgy.foldIngredientIntoAlloy(fs.alloyPermille(), addId);
                    int nextFolds = Math.min(32, fs.foldingCount() + quality.bonusFolds());
                    int nextStress = Math.max(0, Math.min(100, fs.structuralStress() + Math.max(0, 12 + quality.stressAdjustment())));
                    ForgingMetallurgy.AlloyClass nextCls = ForgingMetallurgy.classify(nextAlloy, nextFolds);
                    ItemStack out = new ItemStack(
                            nextCls == ForgingMetallurgy.AlloyClass.DAMASCUS_STEEL
                                    ? EarthForging.DAMASCUS_BILLET.get()
                                    : EarthForging.ALLOY_BILLET.get(), 1);
                    out.set(EarthCoreComponents.FORGING_STATE.get(), new ForgingState(
                            nextAlloy, fs.temperatureK(),
                            fs.spineStrikes() + 1, fs.edgeStrikes() + 1, fs.tipStrikes() + 1,
                            false, "none", 0, false, fs.temperCycles(), nextStress, nextFolds));
                    add.shrink(1);
                    items.set(0, out);
                    finishCelebration(sl, player, quality, out);
                }
                case FORGE_LONGSWORD, FORGE_WAR_PICK, FORGE_BATTLEAXE, FORGE_DAGGER, FORGE_SPEAR -> {
                    if (!wp.is(EarthForging.ALLOY_BILLET.get()) && !wp.is(EarthForging.DAMASCUS_BILLET.get())) {
                        sendFail(player, "message.earth_forging.anvil_need_billet");
                        return false;
                    }
                    var outItem = switch (plan) {
                        case FORGE_WAR_PICK -> EarthForging.DAMASCUS_WAR_PICK.get();
                        case FORGE_BATTLEAXE -> EarthForging.FORGED_BATTLEAXE.get();
                        case FORGE_DAGGER -> EarthForging.FORGED_DAGGER.get();
                        case FORGE_SPEAR -> EarthForging.FORGED_SPEAR.get();
                        default -> EarthForging.DAMASCUS_LONGSWORD.get();
                    };
                    ItemStack weapon = new ItemStack(outItem, 1);
                    int bonus = quality == AnvilMinigameEngine.FinishQuality.PERFECT ? 2 : (quality == AnvilMinigameEngine.FinishQuality.GOOD ? 1 : 0);
                    int nextStress = Math.max(0, Math.min(100, fs.structuralStress() + Math.max(4, 24 + quality.stressAdjustment())));
                    int dSpine = (plan == AnvilMinigameEngine.ForgePlan.FORGE_WAR_PICK || plan == AnvilMinigameEngine.ForgePlan.FORGE_BATTLEAXE) ? 3 : 2;
                    int dEdge = (plan == AnvilMinigameEngine.ForgePlan.FORGE_LONGSWORD || plan == AnvilMinigameEngine.ForgePlan.FORGE_BATTLEAXE) ? 4 : 3;
                    int dTip = (plan == AnvilMinigameEngine.ForgePlan.FORGE_SPEAR || plan == AnvilMinigameEngine.ForgePlan.FORGE_DAGGER || plan == AnvilMinigameEngine.ForgePlan.FORGE_WAR_PICK) ? 4 : 2;
                    weapon.set(EarthCoreComponents.FORGING_STATE.get(), new ForgingState(
                            fs.alloyPermille(), fs.temperatureK(),
                            fs.spineStrikes() + dSpine + bonus,
                            fs.edgeStrikes() + dEdge + bonus,
                            fs.tipStrikes() + dTip + bonus,
                            false, "none", 0, false, fs.temperCycles(), nextStress,
                            fs.foldingCount() + (quality == AnvilMinigameEngine.FinishQuality.PERFECT ? 1 : 0)));
                    ForgingWeaponAttributes.applyWeaponAttributes(weapon);
                    items.set(0, weapon);
                    finishCelebration(sl, player, quality, weapon);
                }
                case REFORGE_WEAPON -> {
                    if (!wp.isDamageableItem()) {
                        sendFail(player, "message.earth_forging.anvil_need_weapon");
                        return false;
                    }
                    int bonus = quality == AnvilMinigameEngine.FinishQuality.PERFECT ? 2 : 1;
                    int nextStress = Math.max(0, Math.min(100, fs.structuralStress() + quality.stressAdjustment()));
                    wp.set(EarthCoreComponents.FORGING_STATE.get(), new ForgingState(
                            fs.alloyPermille(), fs.temperatureK(),
                            Math.min(12, fs.spineStrikes() + bonus),
                            Math.min(12, fs.edgeStrikes() + bonus),
                            Math.min(12, fs.tipStrikes() + bonus),
                            fs.quenched(), fs.quenchMedium(), fs.quenchSpiritPpm(),
                            fs.tempered(), fs.temperCycles(), nextStress, fs.foldingCount()));
                    if (wp.getDamageValue() > 0) {
                        wp.setDamageValue(Math.max(0, wp.getDamageValue() - (quality == AnvilMinigameEngine.FinishQuality.PERFECT ? 120 : 60)));
                    }
                    ForgingWeaponAttributes.applyWeaponAttributes(wp);
                    finishCelebration(sl, player, quality, wp);
                }
                case RIVET_POMMEL -> {
                    if (!wp.isDamageableItem() || !add.is(EarthForging.MASTERWORK_POMMEL.get())) {
                        sendFail(player, "message.earth_forging.anvil_need_pommel");
                        return false;
                    }
                    if (!fs.quenched()) {
                        sendFail(player, "message.earth_forging.anvil_pommel_need_quench");
                        return false;
                    }
                    int relief = quality == AnvilMinigameEngine.FinishQuality.PERFECT ? 35 : 22;
                    wp.set(EarthCoreComponents.FORGING_STATE.get(), new ForgingState(
                            fs.alloyPermille(), fs.temperatureK(),
                            Math.min(12, fs.spineStrikes() + 3),
                            Math.min(12, fs.edgeStrikes() + 1),
                            Math.min(12, fs.tipStrikes() + 2),
                            fs.quenched(), fs.quenchMedium(), fs.quenchSpiritPpm(),
                            fs.tempered(), fs.temperCycles(),
                            Math.max(0, fs.structuralStress() - relief), fs.foldingCount()));
                    ForgingWeaponAttributes.applyWeaponAttributes(wp);
                    add.shrink(1);
                    finishCelebration(sl, player, quality, wp);
                }
            }
            clearProgress();
            if (plan == AnvilMinigameEngine.ForgePlan.FORGE_LONGSWORD
                    || plan == AnvilMinigameEngine.ForgePlan.FORGE_WAR_PICK
                    || plan == AnvilMinigameEngine.ForgePlan.FORGE_BATTLEAXE
                    || plan == AnvilMinigameEngine.ForgePlan.FORGE_DAGGER
                    || plan == AnvilMinigameEngine.ForgePlan.FORGE_SPEAR) {
                this.planOrdinal = AnvilMinigameEngine.ForgePlan.REFORGE_WEAPON.ordinal();
            }
            this.justFinished = true;
            syncToClient();
            return true;
        }

        private void finishCelebration(ServerLevel sl, Player player, AnvilMinigameEngine.FinishQuality quality, ItemStack result) {
            sl.playSound(null, worldPosition, SoundEvents.ANVIL_USE, SoundSource.BLOCKS, 0.9F, quality == AnvilMinigameEngine.FinishQuality.PERFECT ? 1.4F : 1.1F);
            sl.playSound(null, worldPosition, SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.BLOCKS, 0.7F, quality == AnvilMinigameEngine.FinishQuality.PERFECT ? 1.55F : 1.2F);
            sl.sendParticles(quality == AnvilMinigameEngine.FinishQuality.PERFECT ? ParticleTypes.ENCHANT : ParticleTypes.LAVA,
                    worldPosition.getX() + 0.5, worldPosition.getY() + 1.12, worldPosition.getZ() + 0.5, 16, 0.25, 0.16, 0.25, 0.06);
            if (player instanceof ServerPlayer sp) {
                sp.sendSystemMessage(Component.translatable("message.earth_forging.anvil_finish_success",
                        Component.translatable(quality.translationKey()), result.getHoverName())
                        .withStyle(quality == AnvilMinigameEngine.FinishQuality.PERFECT ? ChatFormatting.GOLD : ChatFormatting.GREEN), true);
            }
        }

        private void sendFail(Player player, String key) {
            if (player instanceof ServerPlayer sp) {
                sp.sendSystemMessage(Component.translatable(key).withStyle(ChatFormatting.RED), true);
            }
        }

        private ItemStack findHammer(Player player) {
            if (items.get(2).is(EarthForging.FORGING_HAMMER.get())) return items.get(2);
            if (player.getMainHandItem().is(EarthForging.FORGING_HAMMER.get())) return player.getMainHandItem();
            if (player.getOffhandItem().is(EarthForging.FORGING_HAMMER.get())) return player.getOffhandItem();
            for (int i = 0; i < 9; i++) {
                ItemStack s = player.getInventory().getItem(i);
                if (s.is(EarthForging.FORGING_HAMMER.get())) return s;
            }
            return ItemStack.EMPTY;
        }

        private void damageHammer(Player player, ItemStack hammer) {
            if (player.getAbilities().instabuild || !hammer.isDamageableItem()) return;
            if (hammer == items.get(2)) {
                hammer.setDamageValue(hammer.getDamageValue() + 1);
                if (hammer.getDamageValue() >= hammer.getMaxDamage()) {
                    items.set(2, ItemStack.EMPTY);
                }
            } else {
                EquipmentSlot slot = hammer == player.getOffhandItem() ? EquipmentSlot.OFFHAND : EquipmentSlot.MAINHAND;
                hammer.hurtAndBreak(1, player, slot);
            }
        }

        @Override
        public Component getDisplayName() {
            return Component.translatable("block.earth_forging.smithing_anvil_station");
        }

        @Override
        public AbstractContainerMenu createMenu(int containerId, Inventory playerInv, Player player) {
            return new SmithingAnvilMenu(containerId, playerInv, this);
        }

        @Override
        public boolean hasFluxOverlay() {
            return getSecondaryDisplayItem().is(EarthForging.FLUX_POWDER.get());
        }

        @Override
        public boolean hasPommelOverlay() {
            return getSecondaryDisplayItem().is(EarthForging.MASTERWORK_POMMEL.get());
        }

        @Override
        public float getProgressRatio() {
            if (targetHits > 0) {
                return Math.min(1.0F, hammerHits / (float) targetHits);
            }
            if (strikeCount > 0) {
                int dist = Math.abs(cursor - currentTargetCenter());
                return Math.max(0.1F, Math.min(1.0F, 1.0F - (dist / 50.0F)));
            }
            return 0.0F;
        }

        @Override
        protected void saveAdditional(ValueOutput output) {
            super.saveAdditional(output);
            ContainerHelper.saveAllItems(output, items);
            output.putInt("hammer_hits", hammerHits);
            output.putInt("target_hits", targetHits);
            output.putBoolean("war_pick_mode", warPickMode);
            output.putInt("plan_ordinal", planOrdinal);
            output.putInt("cursor", cursor);
            output.putInt("last_move_0", lastMove0);
            output.putInt("last_move_1", lastMove1);
            output.putInt("last_move_2", lastMove2);
            output.putInt("strike_count", strikeCount);
        }

        @Override
        protected void loadAdditional(ValueInput input) {
            super.loadAdditional(input);
            this.items = NonNullList.withSize(3, ItemStack.EMPTY);
            ContainerHelper.loadAllItems(input, items);
            this.hammerHits = Math.max(0, input.getIntOr("hammer_hits", 0));
            this.targetHits = Math.max(0, input.getIntOr("target_hits", 0));
            this.warPickMode = input.getBooleanOr("war_pick_mode", false);
            this.planOrdinal = input.getIntOr("plan_ordinal", 0);
            this.cursor = input.getIntOr("cursor", AnvilMinigameEngine.INITIAL_CURSOR);
            this.lastMove0 = input.getIntOr("last_move_0", -1);
            this.lastMove1 = input.getIntOr("last_move_1", -1);
            this.lastMove2 = input.getIntOr("last_move_2", -1);
            this.strikeCount = Math.max(0, input.getIntOr("strike_count", 0));
        }
    }

    public static final class QuenchTroughBlockEntity extends AbstractWorkshopStationBlockEntity {
        private int quenchTicks;
        private boolean quenchComplete;

        public QuenchTroughBlockEntity(BlockPos pos, BlockState state) {
            super(QUENCH_TROUGH_BE.get(), pos, state, 1);
        }

        public int quenchTicks() { return quenchTicks; }

        @Override
        public boolean isQuenchComplete() { return quenchComplete; }

        public void startImmersion(ItemStack workpiece) {
            this.items.set(0, workpiece);
            this.quenchTicks = 0;
            this.quenchComplete = false;
            syncToClient();
        }

        public ItemStack takeImmersedItem() {
            ItemStack out = this.items.get(0).copy();
            this.items.set(0, ItemStack.EMPTY);
            this.quenchTicks = 0;
            this.quenchComplete = false;
            syncToClient();
            return out;
        }

        @Override
        public float getProgressRatio() {
            if (getDisplayWorkpiece().isEmpty()) return 0.0F;
            if (quenchComplete) return 1.0F;
            return Math.min(1.0F, quenchTicks / (float) ForgingDisciplineMath.QUENCH_IMMERSION_TICKS);
        }

        public static void serverTick(Level level, BlockPos pos, BlockState state, QuenchTroughBlockEntity be) {
            ItemStack item = be.items.get(0);
            if (item.isEmpty() || be.quenchComplete) return;
            QuenchTroughBlock.Medium medium = state.getValue(QuenchTroughBlock.MEDIUM);
            if (medium == QuenchTroughBlock.Medium.EMPTY) return;
            be.quenchTicks++;
            if (level instanceof ServerLevel sl && be.quenchTicks % 4 == 0) {
                sl.sendParticles(ParticleTypes.CLOUD, pos.getX() + 0.5, pos.getY() + 0.92, pos.getZ() + 0.5, 4, 0.18, 0.1, 0.18, 0.02);
                sl.sendParticles(ParticleTypes.SPLASH, pos.getX() + 0.5, pos.getY() + 0.85, pos.getZ() + 0.5, 3, 0.15, 0.05, 0.15, 0.03);
            }
            if (be.quenchTicks >= ForgingDisciplineMath.QUENCH_IMMERSION_TICKS) {
                ForgingState existing = item.get(EarthCoreComponents.FORGING_STATE.get());
                if (existing != null) {
                    boolean isLava = medium == QuenchTroughBlock.Medium.LAVA;
                    SolutionComposition sol = ForgingDisciplineMath.solutionForTroughMedium(medium.getSerializedName());
                    ForgingCraftEngine.QuenchOutcome outcome = EarthCoreApi.forgingCraft().quench(existing, sol, isLava);
                    item.set(EarthCoreComponents.FORGING_STATE.get(), outcome.nextState());
                    ForgingWeaponAttributes.applyWeaponAttributes(item);
                    if (level instanceof ServerLevel sl) {
                        sl.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.9F, 0.95F);
                        sl.playSound(null, pos, SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.BLOCKS, 0.45F, 1.35F);
                        sl.sendParticles(ParticleTypes.CLOUD, pos.getX() + 0.5, pos.getY() + 1.02, pos.getZ() + 0.5, 16, 0.25, 0.18, 0.25, 0.04);
                        if (outcome.nextState().quenchSpiritPpm() > 0) {
                            sl.sendParticles(ParticleTypes.ENCHANT, pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5, 16, 0.3, 0.25, 0.3, 0.06);
                        }
                        ForgingMetallurgy.CombatProfile prof = ForgingMetallurgy.evaluateCombatProfile(outcome.nextState());
                        Component mediumComp = Component.translatable("tooltip.earth_forging.medium." + medium.getSerializedName());
                        Component doneMsg;
                        if (prof.hasResonance()) {
                            doneMsg = Component.translatable("msg.earth_forging.trough.done_resonance",
                                    mediumComp, Component.translatable("tooltip.earth_forging.resonance." + prof.resonanceKey()))
                                    .withStyle(ChatFormatting.LIGHT_PURPLE);
                        } else if (isLava) {
                            doneMsg = Component.translatable("msg.earth_forging.trough.done_lava",
                                    outcome.nextState().temperatureK()).withStyle(ChatFormatting.GOLD);
                        } else {
                            doneMsg = Component.translatable("msg.earth_forging.trough.done", mediumComp)
                                    .withStyle(ChatFormatting.AQUA);
                        }
                        sl.players().stream()
                                .filter(p -> p.blockPosition().distSqr(pos) <= 64.0D)
                                .forEach(p -> p.sendSystemMessage(doneMsg, true));
                    }
                }
                be.quenchComplete = true;
                be.syncToClient();
            } else {
                be.setChanged();
            }
        }

        @Override
        protected void saveAdditional(ValueOutput output) {
            super.saveAdditional(output);
            ContainerHelper.saveAllItems(output, items);
            output.putInt("quench_ticks", quenchTicks);
            output.putBoolean("quench_complete", quenchComplete);
        }

        @Override
        protected void loadAdditional(ValueInput input) {
            super.loadAdditional(input);
            this.items = NonNullList.withSize(1, ItemStack.EMPTY);
            ContainerHelper.loadAllItems(input, items);
            this.quenchTicks = Math.max(0, input.getIntOr("quench_ticks", 0));
            this.quenchComplete = input.getBooleanOr("quench_complete", false);
        }
    }

    public static final class GrindstoneWheelBlockEntity extends AbstractWorkshopStationBlockEntity {
        private int grindPasses;

        public GrindstoneWheelBlockEntity(BlockPos pos, BlockState state) {
            super(GRINDSTONE_WHEEL_BE.get(), pos, state, 1);
        }

        public int grindPasses() { return grindPasses; }

        public void mountBlade(ItemStack blade) {
            this.items.set(0, blade);
            this.grindPasses = 0;
            syncToClient();
        }

        public void incrementPass() {
            this.grindPasses = Math.min(ForgingDisciplineMath.GRINDSTONE_PASSES_REQUIRED, this.grindPasses + 1);
            syncToClient();
        }

        public ItemStack takeBlade() {
            ItemStack out = this.items.get(0).copy();
            this.items.set(0, ItemStack.EMPTY);
            this.grindPasses = 0;
            syncToClient();
            return out;
        }

        @Override
        public float getProgressRatio() {
            if (getDisplayWorkpiece().isEmpty()) return 0.0F;
            return Math.min(1.0F, grindPasses / (float) ForgingDisciplineMath.GRINDSTONE_PASSES_REQUIRED);
        }

        @Override
        protected void saveAdditional(ValueOutput output) {
            super.saveAdditional(output);
            ContainerHelper.saveAllItems(output, items);
            output.putInt("grind_passes", grindPasses);
        }

        @Override
        protected void loadAdditional(ValueInput input) {
            super.loadAdditional(input);
            this.items = NonNullList.withSize(1, ItemStack.EMPTY);
            ContainerHelper.loadAllItems(input, items);
            this.grindPasses = Math.max(0, input.getIntOr("grind_passes", 0));
        }
    }
}

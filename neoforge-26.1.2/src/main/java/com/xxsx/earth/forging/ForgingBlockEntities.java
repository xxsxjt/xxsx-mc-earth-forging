package com.xxsx.earth.forging;

import com.xxsx.earth.core.api.v1.EarthCoreApi;
import com.xxsx.earth.core.component.EarthCoreComponents;
import com.xxsx.earth.core.component.SolutionComposition;
import com.xxsx.earth.core.forging.ForgingCraftEngine;
import com.xxsx.earth.core.forging.ForgingState;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.Containers;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Player;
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
 * Full client-synced physical workshop BlockEntities for Earth: Forging v0.5.0:
 * - {@link ForgeHearthBlockEntity}: physical coal-bed heating + 80-tick crucible smelting
 * - {@link SmithingAnvilStationBlockEntity}: physical workpiece + flux/pommel + multi-strike hammering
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

    public static final class ForgeHearthBlockEntity extends AbstractWorkshopStationBlockEntity {
        private int fuelTicks;
        private int smeltTicks;
        private int heatTickCounter;

        public ForgeHearthBlockEntity(BlockPos pos, BlockState state) {
            super(FORGE_HEARTH_BE.get(), pos, state, 2);
        }

        public int fuelTicks() { return fuelTicks; }
        public int smeltTicks() { return smeltTicks; }

        public void boostWorkpieceTemp(int deltaK) {
            ItemStack wp = items.get(0);
            if (wp.isEmpty() || wp.is(EarthForging.CRUCIBLE_POT.get())) {
                return;
            }
            ForgingState fs = wp.get(EarthCoreComponents.FORGING_STATE.get());
            if (fs == null) {
                fs = initialStateFor(wp);
            }
            int boosted = Math.min(1650, fs.temperatureK() + Math.max(0, deltaK));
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
            return Math.min(100, Math.max(0, (int) Math.round(getProgressRatio() * 100.0F)));
        }

        public boolean hasCrucibleLoaded() {
            return getDisplayWorkpiece().is(EarthForging.CRUCIBLE_POT.get());
        }

        public boolean isSmelting() {
            return hasCrucibleLoaded() && !getSecondaryDisplayItem().isEmpty();
        }

        public void resetSmeltProgress() {
            this.smeltTicks = 0;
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

        public static void serverTick(Level level, BlockPos pos, BlockState state, ForgeHearthBlockEntity be) {
            int heat = state.getValue(ForgeHearthBlock.HEAT_LEVEL);
            if (heat <= 0) {
                if (be.smeltTicks > 0) {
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

            // 1. Fuel consumption
            if (be.fuelTicks > 0) {
                be.fuelTicks--;
                if (level instanceof ServerLevel sl && be.fuelTicks % 30 == 0) {
                    sl.sendParticles(ParticleTypes.FLAME, pos.getX() + 0.5, pos.getY() + 1.05, pos.getZ() + 0.5, 2, 0.2, 0.08, 0.2, 0.01);
                }
                if (be.fuelTicks == 0) {
                    int nextHeat = Math.max(0, heat - 1);
                    level.setBlock(pos, state.setValue(ForgeHearthBlock.HEAT_LEVEL, nextHeat), Block.UPDATE_ALL);
                    if (nextHeat > 0) {
                        be.fuelTicks = 400;
                    }
                    be.syncToClient();
                } else {
                    be.setChanged();
                }
            }

            ItemStack primary = be.items.get(0);
            ItemStack secondary = be.items.get(1);

            // 2. Physical Crucible Smelting (80 ticks at HEAT_LEVEL >= 2)
            if (primary.is(EarthForging.CRUCIBLE_POT.get())
                    && (secondary.is(Items.IRON_INGOT) || secondary.is(Items.RAW_IRON))) {
                if (heat >= 2) {
                    be.smeltTicks++;
                    if (level instanceof ServerLevel sl && be.smeltTicks % 10 == 0) {
                        sl.sendParticles(ParticleTypes.LAVA, pos.getX() + 0.5, pos.getY() + 1.12, pos.getZ() + 0.5, 2, 0.14, 0.08, 0.14, 0.02);
                        sl.sendParticles(ParticleTypes.SMOKE, pos.getX() + 0.5, pos.getY() + 1.18, pos.getZ() + 0.5, 2, 0.12, 0.08, 0.12, 0.01);
                        be.syncToClient();
                    }
                    if (be.smeltTicks >= ForgingDisciplineMath.CRUCIBLE_SMELT_TICKS) {
                        be.smeltTicks = 0;
                        be.consumeFuelTicks(160);
                        ItemStack billet = new ItemStack(EarthForging.ALLOY_BILLET.get(), 1);
                        billet.set(EarthCoreComponents.FORGING_STATE.get(), new ForgingState(
                                Map.of("fe", 988, "c", 12),
                                ForgingDisciplineMath.hearthTemperatureK(heat),
                                0, 0, 0, false, "none", 0, false, 0, 0, 0));
                        // Move crucible to slot 1 so player retrieves glowing billet first, then reusable crucible
                        be.items.set(1, primary.copyWithCount(1));
                        be.items.set(0, billet);
                        if (level instanceof ServerLevel sl) {
                            sl.playSound(null, pos, SoundEvents.LAVA_POP, SoundSource.BLOCKS, 0.9F, 0.92F);
                            sl.sendParticles(ParticleTypes.LAVA, pos.getX() + 0.5, pos.getY() + 1.08, pos.getZ() + 0.5, 12, 0.2, 0.14, 0.2, 0.04);
                        }
                        be.syncToClient();
                    }
                }
                return;
            }

            // 3. Physical Workpiece Heating (supports cold alloy_billet, damascus_billet, weapons, tools)
            if (!primary.isEmpty() && !primary.is(EarthForging.CRUCIBLE_POT.get())) {
                be.heatTickCounter++;
                if (be.heatTickCounter >= 10) {
                    be.heatTickCounter = 0;
                    int hearthTemp = ForgingDisciplineMath.hearthTemperatureK(heat);
                    ForgingState cur = primary.get(EarthCoreComponents.FORGING_STATE.get());
                    if (cur == null) {
                        cur = initialStateFor(primary);
                    }
                    if (cur.temperatureK() < hearthTemp - 10) {
                        ForgingState next = EarthCoreApi.forgingCraft().heat(cur, hearthTemp, 0.24D);
                        primary.set(EarthCoreComponents.FORGING_STATE.get(), next);
                        if (level instanceof ServerLevel sl) {
                            sl.sendParticles(ParticleTypes.FLAME, pos.getX() + 0.5, pos.getY() + 1.08, pos.getZ() + 0.5, 2, 0.14, 0.06, 0.14, 0.01);
                            if (next.temperatureK() >= WorkshopBlocks.HOT_FORGE_MIN_TEMP_K && cur.temperatureK() < WorkshopBlocks.HOT_FORGE_MIN_TEMP_K) {
                                sl.playSound(null, pos, SoundEvents.FIRE_AMBIENT, SoundSource.BLOCKS, 0.7F, 1.3F);
                                sl.sendParticles(ParticleTypes.LAVA, pos.getX() + 0.5, pos.getY() + 1.12, pos.getZ() + 0.5, 6, 0.18, 0.1, 0.18, 0.03);
                            }
                        }
                        be.syncToClient();
                    } else if (cur.temperatureK() >= WorkshopBlocks.HOT_FORGE_MIN_TEMP_K && level instanceof ServerLevel sl && sl.getGameTime() % 40 == 0) {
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
                    || stack.is(EarthForging.DAMASCUS_LONGSWORD.get())
                    || stack.is(EarthForging.DAMASCUS_WAR_PICK.get())) {
                return ForgingState.ofAlloy(Map.of("fe", 982, "c", 18));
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
        }

        @Override
        protected void loadAdditional(ValueInput input) {
            super.loadAdditional(input);
            this.items = NonNullList.withSize(2, ItemStack.EMPTY);
            ContainerHelper.loadAllItems(input, items);
            this.fuelTicks = Math.max(0, input.getIntOr("fuel_ticks", 0));
            this.smeltTicks = Math.max(0, input.getIntOr("smelt_ticks", 0));
        }
    }

    public static final class SmithingAnvilStationBlockEntity extends AbstractWorkshopStationBlockEntity {
        private int hammerHits;
        private int targetHits;
        private boolean warPickMode;

        public SmithingAnvilStationBlockEntity(BlockPos pos, BlockState state) {
            super(SMITHING_ANVIL_BE.get(), pos, state, 2);
        }

        public int hammerHits() { return hammerHits; }
        public int targetHits() { return targetHits; }
        public boolean warPickMode() { return warPickMode; }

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
            syncToClient();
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
            if (targetHits <= 0) return 0.0F;
            return Math.min(1.0F, hammerHits / (float) targetHits);
        }

        @Override
        protected void saveAdditional(ValueOutput output) {
            super.saveAdditional(output);
            ContainerHelper.saveAllItems(output, items);
            output.putInt("hammer_hits", hammerHits);
            output.putInt("target_hits", targetHits);
            output.putBoolean("war_pick_mode", warPickMode);
        }

        @Override
        protected void loadAdditional(ValueInput input) {
            super.loadAdditional(input);
            this.items = NonNullList.withSize(2, ItemStack.EMPTY);
            ContainerHelper.loadAllItems(input, items);
            this.hammerHits = Math.max(0, input.getIntOr("hammer_hits", 0));
            this.targetHits = Math.max(0, input.getIntOr("target_hits", 0));
            this.warPickMode = input.getBooleanOr("war_pick_mode", false);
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
                    if (level instanceof ServerLevel sl) {
                        sl.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.9F, 0.95F);
                        sl.playSound(null, pos, SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.BLOCKS, 0.45F, 1.35F);
                        sl.sendParticles(ParticleTypes.CLOUD, pos.getX() + 0.5, pos.getY() + 1.02, pos.getZ() + 0.5, 16, 0.25, 0.18, 0.25, 0.04);
                        if (outcome.nextState().quenchSpiritPpm() > 0) {
                            sl.sendParticles(ParticleTypes.ENCHANT, pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5, 16, 0.3, 0.25, 0.3, 0.06);
                        }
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

package com.xxsx.earth.forging;

import net.minecraft.world.inventory.AbstractContainerMenu;
import com.xxsx.earth.core.api.v1.EarthCoreApi;
import com.xxsx.earth.core.component.EarthCoreComponents;
import com.xxsx.earth.core.forging.ForgingCraftEngine;
import com.xxsx.earth.core.forging.ForgingState;
import com.xxsx.earth.core.forging.StrikeZone;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.redstone.Orientation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Physical in-world workshop stations for Earth: Forging v0.5.0:
 * - {@link BellowsBlock}: stokes adjacent lit Forge Hearth while draining fuel
 * - {@link SmithingAnvilStationBlock}: physical workpiece placement + flux/pommel + multi-strike hammer forging
 * - {@link GrindstoneWheelBlock}: physical blade mounting + 3-pass stress honing (zero free repair)
 */
public final class WorkshopBlocks {
    public static final int HOT_FORGE_MIN_TEMP_K = 1050;
    public static final int GRINDSTONE_MAX_TEMP_K = 420;
    public static final int BELLOWS_FUEL_DRAIN_TICKS = 120;

    private WorkshopBlocks() {}

    public static boolean canHotForge(ForgingState state) {
        return state != null && state.temperatureK() >= HOT_FORGE_MIN_TEMP_K;
    }

    public static boolean canGrindStress(ForgingState state) {
        return state != null && state.quenched() && state.temperatureK() <= GRINDSTONE_MAX_TEMP_K;
    }

    public static final class BellowsBlock extends Block {
        public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
        public static final BooleanProperty COMPRESSED = BooleanProperty.create("compressed");
        private static final VoxelShape SHAPE_NS = Block.box(1.5D, 0.0D, 0.0D, 14.5D, 13.0D, 16.0D);
        private static final VoxelShape SHAPE_EW = Block.box(0.0D, 0.0D, 1.5D, 16.0D, 13.0D, 14.5D);
        private static final VoxelShape SHAPE_NS_COMPRESSED = Block.box(1.5D, 0.0D, 0.0D, 14.5D, 9.5D, 16.0D);
        private static final VoxelShape SHAPE_EW_COMPRESSED = Block.box(0.0D, 0.0D, 1.5D, 16.0D, 9.5D, 14.5D);

        public BellowsBlock(Properties props) {
            super(props);
            this.registerDefaultState(this.stateDefinition.any()
                    .setValue(FACING, Direction.NORTH)
                    .setValue(COMPRESSED, false));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(FACING, COMPRESSED);
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            return this.defaultBlockState()
                    .setValue(FACING, context.getHorizontalDirection())
                    .setValue(COMPRESSED, false);
        }

        @Override
        protected BlockState rotate(BlockState state, Rotation rotation) {
            return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
        }

        @Override
        protected BlockState mirror(BlockState state, Mirror mirror) {
            return state.rotate(mirror.getRotation(state.getValue(FACING)));
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            boolean ew = state.getValue(FACING).getAxis() == Direction.Axis.X;
            boolean compressed = state.getValue(COMPRESSED);
            if (compressed) {
                return ew ? SHAPE_EW_COMPRESSED : SHAPE_NS_COMPRESSED;
            }
            return ew ? SHAPE_EW : SHAPE_NS;
        }

        private void triggerPumpAnimation(Level level, BlockPos pos, BlockState state) {
            if (!state.getValue(COMPRESSED)) {
                level.setBlock(pos, state.setValue(COMPRESSED, true), Block.UPDATE_ALL);
            }
            level.scheduleTick(pos, this, 6);
        }

        @Override
        protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            if (state.getValue(COMPRESSED)) {
                level.setBlock(pos, state.setValue(COMPRESSED, false), Block.UPDATE_ALL);
            }
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (level.isClientSide()) return InteractionResult.SUCCESS;
            triggerPumpAnimation(level, pos, state);
            Direction preferred = state.getValue(FACING);
            Direction[] order = new Direction[]{preferred, preferred.getClockWise(), preferred.getCounterClockWise(), preferred.getOpposite()};
            for (Direction dir : order) {
                BlockPos adj = pos.relative(dir);
                BlockState adjState = level.getBlockState(adj);
                if (adjState.is(EarthForging.FORGE_HEARTH.get())) {
                    int heat = adjState.getValue(ForgeHearthBlock.HEAT_LEVEL);
                    if (heat < 1) {
                        player.sendOverlayMessage(Component.translatable("message.earth_forging.bellows_need_lit_hearth"));
                        return InteractionResult.CONSUME;
                    }
                    int next = Math.min(3, heat + 1);
                    level.setBlock(adj, adjState.setValue(ForgeHearthBlock.HEAT_LEVEL, next), Block.UPDATE_ALL);
                    if (level.getBlockEntity(adj) instanceof ForgingBlockEntities.ForgeHearthBlockEntity hbe) {
                        hbe.consumeFuelTicks(BELLOWS_FUEL_DRAIN_TICKS);
                        hbe.boostWorkpieceTemp(150);
                    }
                    playFx(level, adj, SoundEvents.BREEZE_IDLE_AIR, ParticleTypes.FLAME, 0.92F + next * 0.08F);
                    if (level instanceof ServerLevel sl) {
                        sl.sendParticles(ParticleTypes.LAVA, adj.getX() + 0.5, adj.getY() + 0.95, adj.getZ() + 0.5, 6, 0.25, 0.15, 0.25, 0.05);
                        sl.sendParticles(ParticleTypes.CLOUD, pos.getX() + 0.5 + dir.getStepX() * 0.45, pos.getY() + 0.4, pos.getZ() + 0.5 + dir.getStepZ() * 0.45, 5, 0.08, 0.06, 0.08, 0.03);
                    }
                    player.sendOverlayMessage(Component.translatable("message.earth_forging.bellows_stoked",
                            next, ForgingDisciplineMath.hearthTemperatureK(next)));
                    return InteractionResult.SUCCESS;
                }
            }
            player.sendOverlayMessage(Component.translatable("message.earth_forging.bellows_no_hearth"));
            return InteractionResult.CONSUME;
        }

        private static final java.util.Map<Long, Long> LAST_REDSTONE_STOKED = new java.util.concurrent.ConcurrentHashMap<>();

        @Override
        protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighborBlock,
                                       Orientation orientation, boolean movedByPiston) {
            super.neighborChanged(state, level, pos, neighborBlock, orientation, movedByPiston);
            if (!level.isClientSide() && level instanceof ServerLevel sl && level.hasNeighborSignal(pos)) {
                long now = sl.getGameTime();
                long key = pos.asLong();
                if (now - LAST_REDSTONE_STOKED.getOrDefault(key, -100L) < 10L) {
                    return;
                }
                Direction dir = state.getValue(FACING);
                BlockPos target = pos.relative(dir);
                BlockState targetState = sl.getBlockState(target);
                if (targetState.getBlock() instanceof ForgeHearthBlock && targetState.getValue(ForgeHearthBlock.HEAT_LEVEL) > 0) {
                    LAST_REDSTONE_STOKED.put(key, now);
                    if (LAST_REDSTONE_STOKED.size() > 512) {
                        LAST_REDSTONE_STOKED.clear();
                    }
                    triggerPumpAnimation(sl, pos, state);
                    if (sl.getBlockEntity(target) instanceof ForgingBlockEntities.ForgeHearthBlockEntity hbe) {
                        hbe.consumeFuelTicks(BELLOWS_FUEL_DRAIN_TICKS / 2);
                        hbe.boostWorkpieceTemp(120);
                    }
                    sl.playSound(null, pos, SoundEvents.BREEZE_IDLE_AIR, SoundSource.BLOCKS, 0.55F, 1.25F);
                    sl.sendParticles(ParticleTypes.FLAME, target.getX() + 0.5D, target.getY() + 0.92D, target.getZ() + 0.5D, 10, 0.2D, 0.12D, 0.2D, 0.04D);
                }
            }
        }
    }

    public static final class SmithingAnvilStationBlock extends Block implements EntityBlock {
        public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
        private static final VoxelShape SHAPE_NORTH = Block.box(0.0D, 0.0D, 1.6D, 15.5D, 15.5D, 14.4D);
        private static final VoxelShape SHAPE_SOUTH = Block.box(0.5D, 0.0D, 1.6D, 16.0D, 15.5D, 14.4D);
        private static final VoxelShape SHAPE_EAST  = Block.box(1.6D, 0.0D, 0.0D, 14.4D, 15.5D, 15.5D);
        private static final VoxelShape SHAPE_WEST  = Block.box(1.6D, 0.0D, 0.5D, 14.4D, 15.5D, 16.0D);

        public SmithingAnvilStationBlock(Properties props) {
            super(props);
            this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(FACING);
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            return this.defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
        }

        @Override
        protected BlockState rotate(BlockState state, Rotation rotation) {
            return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
        }

        @Override
        protected BlockState mirror(BlockState state, Mirror mirror) {
            return state.rotate(mirror.getRotation(state.getValue(FACING)));
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return switch (state.getValue(FACING)) {
                case SOUTH -> SHAPE_SOUTH;
                case EAST -> SHAPE_EAST;
                case WEST -> SHAPE_WEST;
                default -> SHAPE_NORTH;
            };
        }

        @Override
        public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return new ForgingBlockEntities.SmithingAnvilStationBlockEntity(pos, state);
        }

        @Override
        protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston) {
            level.updateNeighbourForOutputSignal(pos, this);
            super.affectNeighborsAfterRemoval(state, level, pos, movedByPiston);
        }
        @Override
        protected boolean hasAnalogOutputSignal(BlockState state) {
            return true;
        }

        @Override
        protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos, Direction direction) {
            if (level.getBlockEntity(pos) instanceof ForgingBlockEntities.SmithingAnvilStationBlockEntity anvil) {
                if (anvil.isEmpty()) return 0;
                int tempK = anvil.getWorkpieceTempK();
                if (tempK >= 1120 && tempK <= 1420) return 15;
                return Math.max(4, AbstractContainerMenu.getRedstoneSignalFromBlockEntity(anvil));
            }
            return 0;
        }


        @Override
        protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
            if (!(level.getBlockEntity(pos) instanceof ForgingBlockEntities.SmithingAnvilStationBlockEntity abe)) {
                return InteractionResult.PASS;
            }
            if (level.isClientSide()) return InteractionResult.SUCCESS;
            ServerLevel sl = (ServerLevel) level;
            ItemStack workpiece = abe.getDisplayWorkpiece();

            // 1. Safe retrieval with Smithing Tongs
            if (stack.is(EarthForging.SMITHING_TONGS.get())) {
                if (!workpiece.isEmpty()) {
                    retrieveAnvilContents(sl, pos, abe, player, true, hand, stack);
                    return InteractionResult.SUCCESS;
                }
                return InteractionResult.CONSUME;
            }

            // 2. Place a workpiece visibly onto the empty anvil face (Hammer opens interactive GUI even when empty)
            if (workpiece.isEmpty()) {
                if (stack.is(EarthForging.FORGING_HAMMER.get())) {
                    if (player instanceof ServerPlayer sp) {
                        sp.openMenu(abe, pos);
                    }
                    return InteractionResult.SUCCESS;
                }
                if (ForgingWorldRuntime.isHeatableItem(stack)) {
                    ItemStack placed = stack.copyWithCount(1);
                    if (placed.get(EarthCoreComponents.FORGING_STATE.get()) == null) {
                        placed.set(EarthCoreComponents.FORGING_STATE.get(),
                                ForgingBlockEntities.ForgeHearthBlockEntity.initialStateFor(placed));
                    }
                    abe.setItem(0, placed);
                    abe.clearProgress();
                    abe.autoSelectBestPlan();
                    if (!player.getAbilities().instabuild) {
                        stack.shrink(1);
                    }
                    sl.playSound(null, pos, SoundEvents.ANVIL_PLACE, SoundSource.BLOCKS, 0.75F, 1.15F);
                    return InteractionResult.SUCCESS;
                }
                return InteractionResult.TRY_WITH_EMPTY_HAND;
            }

            // 3. Dust Flux Powder OR mount any Alloy Ingredient onto a Billet for folding
            String heldId = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
            boolean isFoldableBillet = workpiece.is(EarthForging.ALLOY_BILLET.get()) || workpiece.is(EarthForging.DAMASCUS_BILLET.get());
            if (isFoldableBillet && abe.getSecondaryDisplayItem().isEmpty()
                    && (stack.is(EarthForging.FLUX_POWDER.get()) || ForgingMetallurgy.isCrucibleIngredient(heldId))) {
                abe.setItem(1, stack.copyWithCount(1));
                abe.selectPlan(AnvilMinigameEngine.ForgePlan.FOLD_ALLOY);
                if (stack.is(EarthForging.FLUX_POWDER.get())) {
                    abe.setProgress(0, ForgingDisciplineMath.ANVIL_FOLD_HITS_REQUIRED, false);
                }
                if (!player.getAbilities().instabuild) {
                    stack.shrink(1);
                }
                playFx(sl, pos, SoundEvents.SAND_PLACE, ParticleTypes.WHITE_ASH, 1.1F);
                player.sendOverlayMessage(Component.translatable("message.earth_forging.anvil_flux_applied"));
                return InteractionResult.SUCCESS;
            }

            // 4. Mount Counterweight Pommel onto a quenched weapon on the anvil
            if (stack.is(EarthForging.MASTERWORK_POMMEL.get())
                    && workpiece.isDamageableItem()
                    && !abe.hasPommelOverlay()) {
                ForgingState fs = workpiece.get(EarthCoreComponents.FORGING_STATE.get());
                if (fs == null || !fs.quenched()) {
                    player.sendOverlayMessage(Component.translatable("message.earth_forging.anvil_pommel_need_quench"));
                    return InteractionResult.CONSUME;
                }
                abe.setItem(1, stack.copyWithCount(1));
                abe.selectPlan(AnvilMinigameEngine.ForgePlan.RIVET_POMMEL);
                abe.setProgress(0, ForgingDisciplineMath.ANVIL_POMMEL_HITS_REQUIRED, false);
                if (!player.getAbilities().instabuild) {
                    stack.shrink(1);
                }
                playFx(sl, pos, SoundEvents.ANVIL_STEP, ParticleTypes.CRIT, 1.2F);
                player.sendOverlayMessage(Component.translatable("message.earth_forging.anvil_pommel_mounted"));
                return InteractionResult.SUCCESS;
            }

            // 5. Forging Hammer: Normal click opens interactive TFC-style Smithing Anvil GUI; Sneak+Hammer performs quick in-world strike
            if (stack.is(EarthForging.FORGING_HAMMER.get())) {
                if (!player.isShiftKeyDown()) {
                    if (player instanceof ServerPlayer sp) {
                        sp.openMenu(abe, pos);
                    }
                    return InteractionResult.SUCCESS;
                }
                return handleHammerStrike(sl, pos, abe, workpiece, player, hand, stack, hit);
            }

            return InteractionResult.TRY_WITH_EMPTY_HAND;
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (!(level.getBlockEntity(pos) instanceof ForgingBlockEntities.SmithingAnvilStationBlockEntity abe)) {
                return InteractionResult.PASS;
            }
            if (level.isClientSide()) return InteractionResult.SUCCESS;
            // Sneak + Empty-Hand quick-extracts items; Normal Empty-Hand opens the interactive Smithing Anvil GUI
            if (player.isShiftKeyDown() && (!abe.getDisplayWorkpiece().isEmpty() || !abe.getSecondaryDisplayItem().isEmpty())) {
                boolean offhandTongs = player.getOffhandItem().is(EarthForging.SMITHING_TONGS.get());
                retrieveAnvilContents((ServerLevel) level, pos, abe, player, offhandTongs, InteractionHand.OFF_HAND, player.getOffhandItem());
                return InteractionResult.SUCCESS;
            }
            if (player instanceof ServerPlayer sp) {
                sp.openMenu(abe, pos);
            }
            return InteractionResult.SUCCESS;
        }

        private static InteractionResult handleHammerStrike(
                ServerLevel sl,
                BlockPos pos,
                ForgingBlockEntities.SmithingAnvilStationBlockEntity abe,
                ItemStack workpiece,
                Player player,
                InteractionHand hand,
                ItemStack hammer,
                BlockHitResult hit
        ) {
            ForgingState fs = workpiece.get(EarthCoreComponents.FORGING_STATE.get());
            if (fs == null) {
                fs = ForgingBlockEntities.ForgeHearthBlockEntity.initialStateFor(workpiece);
            }

            // Case A: Riveting mounted Counterweight Pommel (2 strikes, quenched blade)
            if (abe.hasPommelOverlay()
                    && workpiece.isDamageableItem()) {
                if (!fs.quenched()) {
                    player.sendOverlayMessage(Component.translatable("message.earth_forging.anvil_pommel_need_quench"));
                    return InteractionResult.CONSUME;
                }
                damageTool(player, hand, hammer);
                int nextHit = abe.hammerHits() + 1;
                int target = ForgingDisciplineMath.ANVIL_POMMEL_HITS_REQUIRED;
                playFx(sl, pos, SoundEvents.ANVIL_USE, ParticleTypes.CRIT, 0.95F + nextHit * 0.12F);
                if (nextHit >= target) {
                    ForgingState balanced = new ForgingState(
                            fs.alloyPermille(),
                            fs.temperatureK(),
                            fs.spineStrikes() + 2,
                            fs.edgeStrikes(),
                            fs.tipStrikes(),
                            fs.quenched(),
                            fs.quenchMedium(),
                            fs.quenchSpiritPpm(),
                            fs.tempered(),
                            fs.temperCycles(),
                            Math.max(0, fs.structuralStress() - 120),
                            fs.foldingCount()
                    );
                    workpiece.set(EarthCoreComponents.FORGING_STATE.get(), balanced);
                    abe.setItem(1, ItemStack.EMPTY);
                    abe.setItem(0, workpiece);
                    abe.clearProgress();
                    player.sendOverlayMessage(Component.translatable("message.earth_forging.anvil_pommel_balanced"));
                } else {
                    abe.setProgress(nextHit, target, false);
                    player.sendOverlayMessage(Component.translatable("message.earth_forging.anvil_pommel_progress", nextHit, target));
                }
                return InteractionResult.SUCCESS;
            }

            // Case B: Folding Fluxed Alloy Billet -> Damascus Billet (4 hot strikes >= 1050 K)
            if (workpiece.is(EarthForging.ALLOY_BILLET.get()) && abe.hasFluxOverlay()) {
                if (!canHotForge(fs)) {
                    sl.playSound(null, pos, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.5F, 1.5F);
                    player.sendOverlayMessage(Component.translatable("message.earth_forging.anvil_too_cold", HOT_FORGE_MIN_TEMP_K));
                    return InteractionResult.CONSUME;
                }
                damageTool(player, hand, hammer);
                boolean sweetSpot = fs.temperatureK() >= 1120 && fs.temperatureK() <= 1420;
                int nextHit = abe.hammerHits() + (sweetSpot ? 2 : 1);
                int target = ForgingDisciplineMath.ANVIL_FOLD_HITS_REQUIRED;
                if (sweetSpot) {
                    sl.playSound(null, pos, SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.BLOCKS, 0.45F, 1.45F);
                    sl.sendParticles(ParticleTypes.FLAME, pos.getX() + 0.5D, pos.getY() + 1.05D, pos.getZ() + 0.5D, 12, 0.22D, 0.12D, 0.22D, 0.06D);
                    player.sendOverlayMessage(Component.translatable("message.earth_forging.anvil_sweet_spot", fs.temperatureK()));
                }
                int cooledTemp = Math.max(293, fs.temperatureK() - ForgingDisciplineMath.ANVIL_TEMP_LOSS_PER_HIT_K);
                playFx(sl, pos, SoundEvents.ANVIL_USE, ParticleTypes.LAVA, 0.9F + nextHit * 0.08F);
                if (nextHit >= target) {
                    ItemStack damascus = new ItemStack(EarthForging.DAMASCUS_BILLET.get(), 1);
                    Map<String, Integer> alloy = !fs.alloyPermille().isEmpty() ? fs.alloyPermille() : Map.of("fe", 982, "c", 18);
                    damascus.set(EarthCoreComponents.FORGING_STATE.get(), new ForgingState(
                            alloy,
                            cooledTemp,
                            fs.spineStrikes() + 2,
                            fs.edgeStrikes() + 2,
                            fs.tipStrikes() + 1,
                            false, "none", 0, false,
                            fs.temperCycles(),
                            Math.min(1000, fs.structuralStress() + 80),
                            fs.foldingCount() + 4
                    ));
                    abe.setItem(1, ItemStack.EMPTY);
                    abe.setItem(0, damascus);
                    abe.clearProgress();
                    player.sendOverlayMessage(Component.translatable("message.earth_forging.anvil_damascus_folded"));
                } else {
                    workpiece.set(EarthCoreComponents.FORGING_STATE.get(), withTemp(fs, cooledTemp));
                    abe.setProgress(nextHit, target, false);
                    player.sendOverlayMessage(Component.translatable(
                            sweetSpot ? "message.earth_forging.anvil_fold_progress_sweet" : "message.earth_forging.anvil_fold_progress",
                            nextHit, target, cooledTemp));
                }
                return InteractionResult.SUCCESS;
            }

            // Helpful cue: striking an Alloy Billet before dusting Borax Flux Powder
            if (workpiece.is(EarthForging.ALLOY_BILLET.get()) && !abe.hasFluxOverlay()) {
                sl.playSound(null, pos, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.45F, 1.4F);
                player.sendOverlayMessage(Component.translatable("message.earth_forging.anvil_need_flux"));
                return InteractionResult.CONSUME;
            }

            // Case C: Forging Hot Damascus Billet -> Damascus Longsword or (Sneak) War Pick (6 hot strikes >= 1050 K)
            if (workpiece.is(EarthForging.DAMASCUS_BILLET.get())) {
                if (!canHotForge(fs)) {
                    sl.playSound(null, pos, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.5F, 1.5F);
                    player.sendOverlayMessage(Component.translatable("message.earth_forging.anvil_too_cold", HOT_FORGE_MIN_TEMP_K));
                    return InteractionResult.CONSUME;
                }
                damageTool(player, hand, hammer);
                boolean warPick = abe.hammerHits() > 0 ? abe.warPickMode() : player.isShiftKeyDown();
                boolean sweetSpot = fs.temperatureK() >= 1120 && fs.temperatureK() <= 1420;
                int target = ForgingDisciplineMath.ANVIL_BLADE_HITS_REQUIRED;
                int nextHit = Math.min(target, abe.hammerHits() + (sweetSpot ? 2 : 1));
                if (sweetSpot) {
                    sl.playSound(null, pos, SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.BLOCKS, 0.45F, 1.45F);
                    sl.sendParticles(ParticleTypes.FLAME, pos.getX() + 0.5D, pos.getY() + 1.05D, pos.getZ() + 0.5D, 12, 0.22D, 0.12D, 0.22D, 0.06D);
                }
                int cooledTemp = Math.max(293, fs.temperatureK() - ForgingDisciplineMath.ANVIL_TEMP_LOSS_PER_HIT_K);
                playFx(sl, pos, SoundEvents.ANVIL_USE, ParticleTypes.LAVA, 0.88F + nextHit * 0.07F);
                if (nextHit >= target) {
                    ItemStack weapon = new ItemStack(
                            warPick ? EarthForging.DAMASCUS_WAR_PICK.get() : EarthForging.DAMASCUS_LONGSWORD.get(), 1);
                    Map<String, Integer> alloy = !fs.alloyPermille().isEmpty() ? fs.alloyPermille() : Map.of("fe", 982, "c", 18);
                    weapon.set(EarthCoreComponents.FORGING_STATE.get(), new ForgingState(
                            alloy,
                            cooledTemp,
                            fs.spineStrikes() + 4,
                            fs.edgeStrikes() + 6,
                            fs.tipStrikes() + 3,
                            false, "none", 0, false,
                            fs.temperCycles(),
                            Math.min(1000, fs.structuralStress() + 140),
                            Math.max(4, fs.foldingCount() + 2)
                    ));
                    abe.setItem(0, weapon);
                    abe.clearProgress();
                    player.sendOverlayMessage(Component.translatable(
                            warPick ? "message.earth_forging.anvil_forged_war_pick" : "message.earth_forging.anvil_forged_longsword"));
                } else {
                    workpiece.set(EarthCoreComponents.FORGING_STATE.get(), withTemp(fs, cooledTemp));
                    abe.setProgress(nextHit, target, warPick);
                    Component shapeName = Component.translatable(warPick
                            ? "item.earth_forging.damascus_war_pick" : "item.earth_forging.damascus_longsword");
                    player.sendOverlayMessage(Component.translatable(
                            sweetSpot ? "message.earth_forging.anvil_blade_progress_sweet" : "message.earth_forging.anvil_blade_progress",
                            shapeName, nextHit, target, cooledTemp));
                }
                return InteractionResult.SUCCESS;
            }

            // Case D: General zone hammering of any heated blank/blade resting on the anvil
            boolean holdingTongs = player.getOffhandItem().is(EarthForging.SMITHING_TONGS.get());
            StrikeZone zone = player.isShiftKeyDown()
                    ? StrikeZone.EDGE
                    : (player.isSprinting() ? StrikeZone.TIP : StrikeZone.SPINE);
            ForgingCraftEngine.StrikeOutcome raw = EarthCoreApi.forgingCraft().strike(fs, zone);
            ForgingState refined = ForgingDisciplineMath.refineStrikeWithTools(fs, raw, true, holdingTongs);
            workpiece.set(EarthCoreComponents.FORGING_STATE.get(), refined);
            damageTool(player, hand, hammer);
            abe.syncToClient();
            playFx(sl, pos, SoundEvents.ANVIL_USE, raw.coldWorked() ? ParticleTypes.SMOKE : ParticleTypes.LAVA, raw.coldWorked() ? 1.4F : 1.0F);
            return InteractionResult.SUCCESS;
        }

        private static void retrieveAnvilContents(
                ServerLevel sl,
                BlockPos pos,
                ForgingBlockEntities.SmithingAnvilStationBlockEntity abe,
                Player player,
                boolean usingTongs,
                InteractionHand tongsHand,
                ItemStack tongsStack
        ) {
            ItemStack wp = abe.getDisplayWorkpiece().copy();
            ItemStack att = abe.getSecondaryDisplayItem().copy();
            abe.setItem(0, ItemStack.EMPTY);
            abe.setItem(1, ItemStack.EMPTY);
            abe.clearProgress();

            ForgingState fs = wp.get(EarthCoreComponents.FORGING_STATE.get());
            int tempK = fs != null ? fs.temperatureK() : ForgingState.AMBIENT_TEMP_K;
            if (ForgingDisciplineMath.shouldBurnBareHand(tempK)) {
                if (usingTongs) {
                    damageTool(player, tongsHand, tongsStack);
                    sl.playSound(null, pos, SoundEvents.ANVIL_STEP, SoundSource.BLOCKS, 0.7F, 1.3F);
                } else {
                    player.hurtServer(sl, sl.damageSources().inFire(), 1.0F);
                    if (player instanceof ServerPlayer sp) {
                        sp.sendSystemMessage(Component.translatable("msg.earth_forging.hot_burn_warning", tempK)
                                .withStyle(ChatFormatting.RED), true);
                    }
                }
            } else {
                sl.playSound(null, pos, SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 0.65F, 1.0F);
            }
            if (!wp.isEmpty() && !player.getInventory().add(wp)) {
                player.drop(wp, false);
            }
            if (!att.isEmpty() && !player.getInventory().add(att)) {
                player.drop(att, false);
            }
        }

        private static ForgingState withTemp(ForgingState fs, int tempK) {
            return new ForgingState(
                    fs.alloyPermille(), tempK,
                    fs.spineStrikes(), fs.edgeStrikes(), fs.tipStrikes(),
                    fs.quenched(), fs.quenchMedium(), fs.quenchSpiritPpm(),
                    fs.tempered(), fs.temperCycles(), fs.structuralStress(), fs.foldingCount());
        }
    }

    public static final class GrindstoneWheelBlock extends Block implements EntityBlock {
        public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
        private static final VoxelShape SHAPE_NORTH = Block.box(0.8D, 0.0D, 1.5D, 16.0D, 15.8D, 14.5D);
        private static final VoxelShape SHAPE_SOUTH = Block.box(0.0D, 0.0D, 1.5D, 15.2D, 15.8D, 14.5D);
        private static final VoxelShape SHAPE_EAST  = Block.box(1.5D, 0.0D, 0.8D, 14.5D, 15.8D, 16.0D);
        private static final VoxelShape SHAPE_WEST  = Block.box(1.5D, 0.0D, 0.0D, 14.5D, 15.8D, 15.2D);

        public GrindstoneWheelBlock(Properties props) {
            super(props);
            this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(FACING);
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            return this.defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
        }

        @Override
        protected BlockState rotate(BlockState state, Rotation rotation) {
            return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
        }

        @Override
        protected BlockState mirror(BlockState state, Mirror mirror) {
            return state.rotate(mirror.getRotation(state.getValue(FACING)));
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return switch (state.getValue(FACING)) {
                case SOUTH -> SHAPE_SOUTH;
                case EAST -> SHAPE_EAST;
                case WEST -> SHAPE_WEST;
                default -> SHAPE_NORTH;
            };
        }

        @Override
        public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return new ForgingBlockEntities.GrindstoneWheelBlockEntity(pos, state);
        }

        @Override
        protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston) {
            level.updateNeighbourForOutputSignal(pos, this);
            super.affectNeighborsAfterRemoval(state, level, pos, movedByPiston);
        }
        @Override
        protected boolean hasAnalogOutputSignal(BlockState state) {
            return true;
        }

        @Override
        protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos, Direction direction) {
            if (level.getBlockEntity(pos) instanceof ForgingBlockEntities.GrindstoneWheelBlockEntity grind) {
                return grind.isEmpty() ? 0 : 15;
            }
            return 0;
        }


        @Override
        protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
            if (!(level.getBlockEntity(pos) instanceof ForgingBlockEntities.GrindstoneWheelBlockEntity gbe)) {
                return InteractionResult.PASS;
            }
            if (level.isClientSide()) return InteractionResult.SUCCESS;

            // Mount quenched & cooled blade onto the wheel
            if (gbe.getDisplayWorkpiece().isEmpty()) {
                ForgingState fs = stack.get(EarthCoreComponents.FORGING_STATE.get());
                if (stack.isEmpty() || !canGrindStress(fs)) {
                    player.sendOverlayMessage(Component.translatable("message.earth_forging.grindstone_need_quenched", GRINDSTONE_MAX_TEMP_K));
                    return InteractionResult.CONSUME;
                }
                gbe.mountBlade(stack.copyWithCount(1));
                if (!player.getAbilities().instabuild) {
                    stack.shrink(1);
                }
                playFx(level, pos, SoundEvents.GRINDSTONE_USE, ParticleTypes.CRIT, 0.9F);
                player.sendOverlayMessage(Component.translatable("message.earth_forging.grindstone_mounted",
                        ForgingDisciplineMath.GRINDSTONE_PASSES_REQUIRED));
                return InteractionResult.SUCCESS;
            }

            // Use whetstone or empty hand to perform grinding pass
            if (stack.is(EarthForging.WHETSTONE.get())) {
                damageTool(player, hand, stack);
                return performGrindPass((ServerLevel) level, pos, gbe, player, true);
            }
            return InteractionResult.TRY_WITH_EMPTY_HAND;
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (!(level.getBlockEntity(pos) instanceof ForgingBlockEntities.GrindstoneWheelBlockEntity gbe)) {
                return InteractionResult.PASS;
            }
            if (level.isClientSide()) return InteractionResult.SUCCESS;
            if (gbe.getDisplayWorkpiece().isEmpty()) {
                player.sendOverlayMessage(Component.translatable("message.earth_forging.grindstone_hint"));
                return InteractionResult.CONSUME;
            }
            if (player.isShiftKeyDown() || gbe.grindPasses() >= ForgingDisciplineMath.GRINDSTONE_PASSES_REQUIRED) {
                ItemStack blade = gbe.takeBlade();
                if (!blade.isEmpty() && !player.getInventory().add(blade)) {
                    player.drop(blade, false);
                }
                level.playSound(null, pos, SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 0.7F, 1.05F);
                return InteractionResult.SUCCESS;
            }
            return performGrindPass((ServerLevel) level, pos, gbe, player, false);
        }

        private static InteractionResult performGrindPass(
                ServerLevel sl,
                BlockPos pos,
                ForgingBlockEntities.GrindstoneWheelBlockEntity gbe,
                Player player,
                boolean withWhetstone
        ) {
            ItemStack blade = gbe.getDisplayWorkpiece();
            ForgingState fs = blade.get(EarthCoreComponents.FORGING_STATE.get());
            if (fs == null || !canGrindStress(fs)) {
                return InteractionResult.CONSUME;
            }
            gbe.incrementPass();
            int pass = gbe.grindPasses();
            int stressStep = withWhetstone ? 70 : 50;
            boolean finished = pass >= ForgingDisciplineMath.GRINDSTONE_PASSES_REQUIRED;
            ForgingState honed = new ForgingState(
                    fs.alloyPermille(),
                    Math.max(293, fs.temperatureK() - 15),
                    fs.spineStrikes(),
                    fs.edgeStrikes() + (finished ? 2 : 0),
                    fs.tipStrikes() + (finished ? 1 : 0),
                    fs.quenched(),
                    fs.quenchMedium(),
                    fs.quenchSpiritPpm(),
                    finished || fs.tempered(),
                    fs.temperCycles(),
                    Math.max(0, fs.structuralStress() - stressStep),
                    fs.foldingCount()
            );
            blade.set(EarthCoreComponents.FORGING_STATE.get(), honed);
            gbe.syncToClient();
            playFx(sl, pos, SoundEvents.GRINDSTONE_USE, ParticleTypes.CRIT, 0.95F + pass * 0.1F);
            if (finished) {
                sl.playSound(null, pos, SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.BLOCKS, 0.5F, 1.4F);
                sl.sendParticles(ParticleTypes.SPLASH, pos.getX() + 0.5, pos.getY() + 1.05, pos.getZ() + 0.5, 10, 0.2, 0.15, 0.2, 0.04);
                player.sendOverlayMessage(Component.translatable("message.earth_forging.grindstone_honed_ready", honed.structuralStress()));
            } else {
                player.sendOverlayMessage(Component.translatable("message.earth_forging.grindstone_progress",
                        pass, ForgingDisciplineMath.GRINDSTONE_PASSES_REQUIRED, honed.structuralStress()));
            }
            return InteractionResult.SUCCESS;
        }
    }

    static void damageTool(Player player, InteractionHand hand, ItemStack tool) {
        if (!player.getAbilities().instabuild && !tool.isEmpty() && tool.isDamageableItem()) {
            tool.hurtAndBreak(1, player, hand == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
        }
    }

    static void playFx(Level level, BlockPos pos, net.minecraft.sounds.SoundEvent sound,
                       net.minecraft.core.particles.SimpleParticleType particle, float pitch) {
        level.playSound(null, pos, sound, SoundSource.BLOCKS, 0.85F, pitch);
        if (level instanceof ServerLevel sl) {
            sl.sendParticles(particle, pos.getX() + 0.5, pos.getY() + 1.05, pos.getZ() + 0.5, 10, 0.22, 0.14, 0.22, 0.04);
        }
    }
}

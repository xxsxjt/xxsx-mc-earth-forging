package com.xxsx.earth.forging;

import net.minecraft.util.Mth;
import com.mojang.serialization.MapCodec;
import com.xxsx.earth.core.component.EarthCoreComponents;
import com.xxsx.earth.core.forging.ForgingState;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import java.util.Map;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Physical Forge Hearth workstation (Earth: Forging v0.5.0):
 * - Fuel with Coal/Charcoal/Flint & Steel (Tier 1-2) or Blaze/Fire Charge (Tier 3)
 * - Place cold/warm alloy billets, Damascus billets, blades, or tools visibly onto the coal bed to heat continuously
 * - Place Refractory Crucible + Iron Ingot/Raw Iron on Heat >= 2 for 80-tick smelting into a glowing hot Alloy Billet
 * - Retrieve hot items safely with Smithing Tongs; bare hands suffer burn damage at >= 700 K
 */
public final class ForgeHearthBlock extends HorizontalDirectionalBlock implements EntityBlock {
    public static final MapCodec<ForgeHearthBlock> CODEC = simpleCodec(ForgeHearthBlock::new);
    public static final IntegerProperty HEAT_LEVEL = IntegerProperty.create("heat_level", 0, 3);

    public ForgeHearthBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any()
                .setValue(FACING, Direction.NORTH)
                .setValue(HEAT_LEVEL, 0));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    private static final VoxelShape SHAPE = Block.box(0.0D, 0.0D, 0.0D, 16.0D, 15.0D, 16.0D);

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, HEAT_LEVEL);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ForgingBlockEntities.ForgeHearthBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide()) return null;
        return type == ForgingBlockEntities.FORGE_HEARTH_BE.get()
                ? (lvl, p, st, be) -> ForgingBlockEntities.ForgeHearthBlockEntity.serverTick(
                        lvl, p, st, (ForgingBlockEntities.ForgeHearthBlockEntity) be)
                : null;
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
        if (level.getBlockEntity(pos) instanceof ForgingBlockEntities.ForgeHearthBlockEntity hearth) {
            int tempK = hearth.getWorkpieceTempK();
            if (tempK > 300) {
                return Mth.clamp((int) Math.round(((tempK - 300.0D) / 1420.0D) * 14.0D) + 1, 1, 15);
            }
            return hearth.isEmpty() ? 0 : 1;
        }
        return 0;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return this.defaultBlockState()
                .setValue(FACING, context.getHorizontalDirection().getOpposite())
                .setValue(HEAT_LEVEL, 0);
    }

    @Override
    protected InteractionResult useItemOn(
            ItemStack stack,
            BlockState state,
            Level level,
            BlockPos pos,
            Player player,
            InteractionHand hand,
            BlockHitResult hit
    ) {
        int current = state.getValue(HEAT_LEVEL);

        // 1. Extinguish hearth with water bucket
        if (stack.is(Items.WATER_BUCKET) && current > 0) {
            if (level instanceof ServerLevel serverLevel) {
                serverLevel.setBlock(pos, state.setValue(HEAT_LEVEL, 0), Block.UPDATE_ALL);
                serverLevel.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.85F, 1.0F);
                serverLevel.sendParticles(ParticleTypes.LARGE_SMOKE,
                        pos.getX() + 0.5D, pos.getY() + 1.05D, pos.getZ() + 0.5D,
                        10, 0.25D, 0.15D, 0.25D, 0.03D);
            }
            return InteractionResult.SUCCESS;
        }

        // 1b. If a Crucible is seated on a lit hearth (HEAT >= 2) and player holds a crucible ingredient:
        // - Non-fuel metals/gems/flux always charge the crucible
        // - Coal/Charcoal/Blaze Powder charges carbon/blaze into the crucible when crucible already has a metal charge (or player sneaks)
        if (current >= 2 && level.getBlockEntity(pos) instanceof ForgingBlockEntities.ForgeHearthBlockEntity hbePre
                && hbePre.hasCrucibleLoaded()) {
            String itemId = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
            boolean isDualFuel = stack.is(Items.COAL) || stack.is(Items.CHARCOAL) || stack.is(Items.BLAZE_POWDER);
            if (ForgingMetallurgy.isCrucibleIngredient(itemId)
                    && (!isDualFuel || !hbePre.crucibleCharges().isEmpty() || player.isShiftKeyDown())) {
                if (hbePre.crucibleCharges().size() >= ForgingMetallurgy.MAX_CRUCIBLE_CHARGES) {
                    if (player instanceof ServerPlayer sp) {
                        sp.sendSystemMessage(Component.translatable("msg.earth_forging.hearth.crucible_full",
                                ForgingMetallurgy.MAX_CRUCIBLE_CHARGES).withStyle(ChatFormatting.YELLOW), true);
                    }
                    return InteractionResult.CONSUME;
                }
                if (level instanceof ServerLevel serverLevel) {
                    hbePre.addCrucibleCharge(itemId, stack);
                    if (!player.getAbilities().instabuild) {
                        stack.shrink(1);
                    }
                    serverLevel.playSound(null, pos, SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 0.75F, 1.15F);
                    serverLevel.sendParticles(ParticleTypes.LAVA, pos.getX() + 0.5, pos.getY() + 1.08, pos.getZ() + 0.5, 4, 0.15, 0.08, 0.15, 0.02);
                    if (player instanceof ServerPlayer sp) {
                        Map<String, Integer> preview = hbePre.previewCrucibleAlloy();
                        ForgingMetallurgy.AlloyClass cls = ForgingMetallurgy.classify(preview, 0);
                        boolean needsWhite = ForgingMetallurgy.requiresWhiteHeatWithoutGold(hbePre.crucibleCharges()) && current < 3;
                        if (needsWhite) {
                            sp.sendSystemMessage(Component.translatable("msg.earth_forging.hearth.crucible_need_white_heat",
                                    hbePre.crucibleCharges().size(), ForgingMetallurgy.MAX_CRUCIBLE_CHARGES,
                                    Component.translatable(cls.translationKey()),
                                    ForgingMetallurgy.formatTopFormula(preview)).withStyle(ChatFormatting.RED), true);
                        } else {
                            sp.sendSystemMessage(Component.translatable("msg.earth_forging.hearth.crucible_charged",
                                    hbePre.crucibleCharges().size(), ForgingMetallurgy.MAX_CRUCIBLE_CHARGES,
                                    Component.translatable(cls.translationKey()),
                                    ForgingMetallurgy.formatTopFormula(preview)).withStyle(ChatFormatting.GOLD), true);
                        }
                    }
                }
                return InteractionResult.SUCCESS;
            }
        }

        // 2. Fueling / igniting hearth
        int target = -1;
        boolean consumeOne = false;
        if (stack.is(Items.COAL) || stack.is(Items.CHARCOAL) || stack.is(Items.FLINT_AND_STEEL)) {
            target = Math.max(1, current);
            consumeOne = !stack.is(Items.FLINT_AND_STEEL);
        } else if (stack.is(Items.BLAZE_POWDER) || stack.is(Items.BLAZE_ROD) || stack.is(Items.FIRE_CHARGE)) {
            target = 3;
            consumeOne = true;
        }
        if (target >= 0) {
            if (level instanceof ServerLevel serverLevel) {
                int nextLevel = (target == current && current == 1 && (stack.is(Items.COAL) || stack.is(Items.CHARCOAL)))
                        ? 2 : target;
                serverLevel.setBlock(pos, state.setValue(HEAT_LEVEL, nextLevel), Block.UPDATE_ALL);
                if (level.getBlockEntity(pos) instanceof ForgingBlockEntities.ForgeHearthBlockEntity hbe) {
                    int addTicks = stack.is(Items.BLAZE_ROD) ? 3600 : (stack.is(Items.COAL) || stack.is(Items.CHARCOAL) ? 1800 : (stack.is(Items.FLINT_AND_STEEL) ? 400 : 1200));
                    hbe.addFuelTicks(addTicks);
                }
                if (consumeOne && !player.getAbilities().instabuild) {
                    stack.shrink(1);
                }
                serverLevel.playSound(null, pos, SoundEvents.FIRECHARGE_USE, SoundSource.BLOCKS, 0.75F, 0.95F + nextLevel * 0.1F);
                serverLevel.sendParticles(ParticleTypes.FLAME,
                        pos.getX() + 0.5D, pos.getY() + 1.02D, pos.getZ() + 0.5D,
                        8 + nextLevel * 4, 0.22D, 0.14D, 0.22D, 0.025D);
                if (player instanceof ServerPlayer sp) {
                    int tempK = ForgingDisciplineMath.hearthTemperatureK(nextLevel);
                    sp.sendSystemMessage(Component.translatable("msg.earth_forging.hearth.fueled", nextLevel, tempK)
                            .withStyle(nextLevel >= 3 ? ChatFormatting.RED : ChatFormatting.GOLD), true);
                }
            }
            return InteractionResult.SUCCESS;
        }

        if (!(level.getBlockEntity(pos) instanceof ForgingBlockEntities.ForgeHearthBlockEntity hbe)) {
            return InteractionResult.TRY_WITH_EMPTY_HAND;
        }

        // 3. Safe extraction using Smithing Tongs
        if (stack.is(EarthForging.SMITHING_TONGS.get())) {
            if (!hbe.getDisplayWorkpiece().isEmpty() || !hbe.getSecondaryDisplayItem().isEmpty()) {
                if (level instanceof ServerLevel serverLevel) {
                    extractFromHearth(serverLevel, pos, hbe, player, true, hand, stack);
                }
                return InteractionResult.SUCCESS;
            }
            return InteractionResult.TRY_WITH_EMPTY_HAND;
        }

        // 4. Attempting to charge crucible while hearth heat < 2
        if (hbe.hasCrucibleLoaded() && ForgingMetallurgy.isCrucibleIngredient(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString())) {
            if (current < 2) {
                if (player instanceof ServerPlayer sp) {
                    sp.sendSystemMessage(Component.translatable("msg.earth_forging.hearth.crucible_need_heat")
                            .withStyle(ChatFormatting.GOLD), true);
                }
                return InteractionResult.CONSUME;
            }
        }

        // 5. Place Refractory Crucible onto empty hearth coal bed
        if (stack.is(EarthForging.CRUCIBLE_POT.get()) && hbe.getDisplayWorkpiece().isEmpty()) {
            if (level instanceof ServerLevel serverLevel) {
                hbe.setItem(0, stack.copyWithCount(1));
                hbe.resetSmeltProgress();
                if (!player.getAbilities().instabuild) {
                    stack.shrink(1);
                }
                serverLevel.playSound(null, pos, SoundEvents.STONE_PLACE, SoundSource.BLOCKS, 0.8F, 0.9F);
                if (player instanceof ServerPlayer sp) {
                    sp.sendSystemMessage(Component.translatable("msg.earth_forging.hearth.crucible_placed")
                            .withStyle(ChatFormatting.YELLOW), true);
                }
            }
            return InteractionResult.SUCCESS;
        }

        // 6. Place ANY heatable billet / blade / forgeable blank onto the hearth coal bed (fixes P0 cold billet softlock!)
        if (hbe.getDisplayWorkpiece().isEmpty() && ForgingWorldRuntime.isHeatableItem(stack)) {
            if (level instanceof ServerLevel serverLevel) {
                ItemStack placed = stack.copyWithCount(1);
                if (placed.get(EarthCoreComponents.FORGING_STATE.get()) == null) {
                    placed.set(EarthCoreComponents.FORGING_STATE.get(),
                            ForgingBlockEntities.ForgeHearthBlockEntity.initialStateFor(placed));
                }
                hbe.setItem(0, placed);
                if (!player.getAbilities().instabuild) {
                    stack.shrink(1);
                }
                serverLevel.playSound(null, pos, SoundEvents.LANTERN_PLACE, SoundSource.BLOCKS, 0.85F, 0.85F);
                if (current > 0) {
                    serverLevel.sendParticles(ParticleTypes.FLAME, pos.getX() + 0.5, pos.getY() + 1.05, pos.getZ() + 0.5, 6, 0.18, 0.08, 0.18, 0.02);
                }
            }
            return InteractionResult.SUCCESS;
        }

        return InteractionResult.TRY_WITH_EMPTY_HAND;
    }

    @Override
    protected InteractionResult useWithoutItem(
            BlockState state,
            Level level,
            BlockPos pos,
            Player player,
            BlockHitResult hit
    ) {
        if (level.getBlockEntity(pos) instanceof ForgingBlockEntities.ForgeHearthBlockEntity hbe) {
            boolean hasItem = !hbe.getDisplayWorkpiece().isEmpty() || !hbe.getSecondaryDisplayItem().isEmpty();
            if (hasItem && !player.isShiftKeyDown()) {
                if (level instanceof ServerLevel serverLevel) {
                    boolean offhandTongs = player.getOffhandItem().is(EarthForging.SMITHING_TONGS.get());
                    extractFromHearth(serverLevel, pos, hbe, player, offhandTongs, InteractionHand.OFF_HAND, player.getOffhandItem());
                }
                return InteractionResult.SUCCESS;
            }
        }

        int current = state.getValue(HEAT_LEVEL);
        if (current <= 0) {
            if (player instanceof ServerPlayer sp) {
                sp.sendSystemMessage(Component.translatable("msg.earth_forging.hearth.unlit")
                        .withStyle(ChatFormatting.GRAY), true);
            }
            return InteractionResult.SUCCESS;
        }
        if (level instanceof ServerLevel && player instanceof ServerPlayer sp) {
            int hearthK = ForgingDisciplineMath.hearthTemperatureK(current);
            if (level.getBlockEntity(pos) instanceof ForgingBlockEntities.ForgeHearthBlockEntity hbe) {
                int fuelSec = hbe.getFuelSeconds();
                if (hbe.hasCrucibleLoaded() && !hbe.getSecondaryDisplayItem().isEmpty()) {
                    sp.sendSystemMessage(Component.translatable("msg.earth_forging.hearth.status_smelting",
                            current, hearthK, fuelSec, hbe.getSmeltPercent()).withStyle(ChatFormatting.GOLD), true);
                } else if (!hbe.getDisplayWorkpiece().isEmpty() && !hbe.hasCrucibleLoaded()) {
                    int wpK = hbe.getWorkpieceTempK();
                    boolean sweet = wpK >= 1120 && wpK <= 1420;
                    sp.sendSystemMessage(Component.translatable(
                            sweet ? "msg.earth_forging.hearth.status_workpiece_sweet" : "msg.earth_forging.hearth.status_workpiece",
                            current, hearthK, fuelSec, wpK).withStyle(sweet ? ChatFormatting.GOLD : ChatFormatting.YELLOW), true);
                } else {
                    sp.sendSystemMessage(Component.translatable("msg.earth_forging.hearth.status_idle",
                            current, hearthK, fuelSec).withStyle(ChatFormatting.GOLD), true);
                }
            }
        }
        return InteractionResult.SUCCESS;
    }

    private static void extractFromHearth(
            ServerLevel serverLevel,
            BlockPos pos,
            ForgingBlockEntities.ForgeHearthBlockEntity hbe,
            Player player,
            boolean usingTongs,
            InteractionHand tongsHand,
            ItemStack tongsStack
    ) {
        ItemStack extracted;
        if (!hbe.getDisplayWorkpiece().isEmpty()) {
            extracted = hbe.getDisplayWorkpiece().copy();
            hbe.setItem(0, ItemStack.EMPTY);
            hbe.clearCrucibleCharges();
            // Auto-promote reusable Crucible Pot from slot 1 back to slot 0 so it stays seated & ready for the next ingot
            ItemStack secondary = hbe.getSecondaryDisplayItem();
            if (secondary.is(EarthForging.CRUCIBLE_POT.get())) {
                hbe.setItem(0, secondary.copyWithCount(1));
                hbe.setItem(1, ItemStack.EMPTY);
            }
        } else {
            extracted = hbe.getSecondaryDisplayItem().copy();
            hbe.setItem(1, ItemStack.EMPTY);
        }
        if (extracted.isEmpty()) return;

        ForgingState fs = extracted.get(EarthCoreComponents.FORGING_STATE.get());
        int tempK = fs != null ? fs.temperatureK() : ForgingState.AMBIENT_TEMP_K;
        if (ForgingDisciplineMath.shouldBurnBareHand(tempK)) {
            if (usingTongs) {
                if (!player.getAbilities().instabuild && tongsStack.is(EarthForging.SMITHING_TONGS.get()) && tongsStack.isDamageableItem()) {
                    tongsStack.hurtAndBreak(1, player, tongsHand == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
                }
                serverLevel.playSound(null, pos, SoundEvents.ANVIL_STEP, SoundSource.BLOCKS, 0.7F, 1.35F);
            } else {
                player.hurtServer(serverLevel, serverLevel.damageSources().inFire(), 1.0F);
                serverLevel.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.8F, 1.4F);
                if (player instanceof ServerPlayer sp) {
                    sp.sendSystemMessage(Component.translatable("msg.earth_forging.hot_burn_warning", tempK)
                            .withStyle(ChatFormatting.RED), true);
                }
            }
        } else {
            serverLevel.playSound(null, pos, SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 0.65F, 1.0F);
        }
        if (!player.getInventory().add(extracted)) {
            player.drop(extracted, false);
        }
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        int heat = state.getValue(HEAT_LEVEL);
        if (heat <= 0) {
            return;
        }
        if (random.nextDouble() < 0.10D) {
            level.playLocalSound(
                    pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D,
                    SoundEvents.BLASTFURNACE_FIRE_CRACKLE, SoundSource.BLOCKS,
                    0.45F + 0.15F * heat, 0.90F + random.nextFloat() * 0.20F, false);
        }
        if (random.nextInt(Math.max(1, 5 - heat)) == 0) {
            double x = pos.getX() + 0.25D + random.nextDouble() * 0.5D;
            double y = pos.getY() + 1.02D;
            double z = pos.getZ() + 0.25D + random.nextDouble() * 0.5D;
            level.addParticle(ParticleTypes.FLAME, x, y, z, 0.0D, 0.025D, 0.0D);
            if (heat >= 2 && random.nextBoolean()) {
                level.addParticle(ParticleTypes.SMOKE, x, y + 0.08D, z, 0.0D, 0.04D, 0.0D);
            }
        }
    }
}

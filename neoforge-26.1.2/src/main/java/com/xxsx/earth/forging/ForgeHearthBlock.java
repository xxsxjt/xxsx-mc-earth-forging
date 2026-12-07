package com.xxsx.earth.forging;

import com.mojang.serialization.MapCodec;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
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
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Blacksmith's Forge Hearth with 4 controllable thermal tiers:
 * 0 = unlit (293 K), 1 = coal/charcoal (1260 K), 2 = bellows forced-air (1480 K), 3 = blaze/lava (1720 K).
 */
public final class ForgeHearthBlock extends HorizontalDirectionalBlock implements EntityBlock {
    public static final MapCodec<ForgeHearthBlock> CODEC = simpleCodec(ForgeHearthBlock::new);
    public static final EnumProperty<Direction> FACING = HorizontalDirectionalBlock.FACING;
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
        int target = -1;
        boolean consumeOne = false;
        // Hardcore Stage 9: Crucible smelting on lit hearth (HEAT_LEVEL >= 2)
        if (stack.is(EarthForging.CRUCIBLE_POT.get())) {
            ItemStack offhand = player.getOffhandItem();
            if (current < 2) {
                if (player instanceof ServerPlayer sp) {
                    sp.sendSystemMessage(Component.translatable("msg.earth_forging.hearth.crucible_need_heat")
                            .withStyle(ChatFormatting.GOLD), true);
                }
                return InteractionResult.SUCCESS;
            }
            if (offhand.is(Items.IRON_INGOT) || offhand.is(Items.RAW_IRON)) {
                if (level instanceof ServerLevel serverLevel) {
                    if (!player.getAbilities().instabuild) {
                        offhand.shrink(1);
                    }
                    ItemStack billet = new ItemStack(EarthForging.ALLOY_BILLET.get(), 1);
                    billet.set(com.xxsx.earth.core.component.EarthCoreComponents.FORGING_STATE.get(),
                            new com.xxsx.earth.core.forging.ForgingState(
                                    java.util.Map.of("fe", 988, "c", 12),
                                    ForgingDisciplineMath.hearthTemperatureK(current),
                                    0, 0, 0, false, "none", 0, false, 0, 0, 0));
                    if (!player.getInventory().add(billet)) {
                        player.drop(billet, false);
                    }
                    if (level.getBlockEntity(pos) instanceof ForgingBlockEntities.ForgeHearthBlockEntity hbe) {
                        hbe.consumeFuelTicks(200);
                    }
                    serverLevel.playSound(null, pos, SoundEvents.LAVA_POP, SoundSource.BLOCKS, 0.85F, 0.9F);
                    serverLevel.sendParticles(ParticleTypes.LAVA, pos.getX() + 0.5D, pos.getY() + 1.05D, pos.getZ() + 0.5D,
                            10, 0.2D, 0.15D, 0.2D, 0.03D);
                    if (player instanceof ServerPlayer sp) {
                        sp.sendSystemMessage(Component.translatable("msg.earth_forging.hearth.crucible_cast")
                                .withStyle(ChatFormatting.GOLD), true);
                    }
                }
                return InteractionResult.SUCCESS;
            }
        }
        if (stack.is(Items.COAL) || stack.is(Items.CHARCOAL) || stack.is(Items.FLINT_AND_STEEL)) {
            target = Math.max(1, current);
            consumeOne = !stack.is(Items.FLINT_AND_STEEL);
        } else if (stack.is(Items.BLAZE_POWDER) || stack.is(Items.BLAZE_ROD) || stack.is(Items.FIRE_CHARGE)) {
            target = 3;
            consumeOne = true;
        } else if (stack.is(Items.WATER_BUCKET) && current > 0) {
            if (level instanceof ServerLevel serverLevel) {
                serverLevel.setBlock(pos, state.setValue(HEAT_LEVEL, 0), Block.UPDATE_ALL);
                serverLevel.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.85F, 1.0F);
                serverLevel.sendParticles(ParticleTypes.LARGE_SMOKE,
                        pos.getX() + 0.5D, pos.getY() + 1.05D, pos.getZ() + 0.5D,
                        10, 0.25D, 0.15D, 0.25D, 0.03D);
            }
            return InteractionResult.SUCCESS;
        }
        if (target >= 0) {
            if (level instanceof ServerLevel serverLevel) {
                int nextLevel = (target == current && current == 1 && (stack.is(Items.COAL) || stack.is(Items.CHARCOAL)))
                        ? 2 : target;
                serverLevel.setBlock(pos, state.setValue(HEAT_LEVEL, nextLevel), Block.UPDATE_ALL);
                if (level.getBlockEntity(pos) instanceof ForgingBlockEntities.ForgeHearthBlockEntity hbe) {
                    int addTicks = stack.is(Items.BLAZE_ROD) ? 3600 : (stack.is(Items.COAL) || stack.is(Items.CHARCOAL) ? 1800 : 1200);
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
        int current = state.getValue(HEAT_LEVEL);
        if (current <= 0) {
            if (player instanceof ServerPlayer sp) {
                sp.sendSystemMessage(Component.translatable("msg.earth_forging.hearth.unlit")
                        .withStyle(ChatFormatting.GRAY), true);
            }
            return InteractionResult.SUCCESS;
        }
        if (level instanceof ServerLevel serverLevel) {
            int nextLevel = player.isShiftKeyDown() ? Math.min(3, Math.max(2, current + 1)) : current;
            if (nextLevel != current) {
                serverLevel.setBlock(pos, state.setValue(HEAT_LEVEL, nextLevel), Block.UPDATE_ALL);
            }
            serverLevel.playSound(null, pos, SoundEvents.BREEZE_IDLE_AIR, SoundSource.BLOCKS, 0.7F, 0.85F);
            serverLevel.sendParticles(ParticleTypes.LAVA,
                    pos.getX() + 0.5D, pos.getY() + 1.05D, pos.getZ() + 0.5D,
                    6, 0.20D, 0.12D, 0.20D, 0.03D);
            if (player instanceof ServerPlayer sp) {
                int tempK = ForgingDisciplineMath.hearthTemperatureK(nextLevel);
                sp.sendSystemMessage(Component.translatable("msg.earth_forging.hearth.bellows", nextLevel, tempK)
                        .withStyle(ChatFormatting.GOLD), true);
            }
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        int heat = state.getValue(HEAT_LEVEL);
        if (heat <= 0) {
            return;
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

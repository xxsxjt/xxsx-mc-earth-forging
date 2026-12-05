package com.xxsx.earth.forging;

import com.mojang.serialization.MapCodec;
import com.xxsx.earth.core.api.v1.EarthCoreApi;
import com.xxsx.earth.core.component.SolutionComposition;
import java.util.Locale;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Workshop Quench Trough supporting vanilla water/brine/oil/lava plus cross-discipline
 * Spirit Spring, Liquid Aether, Holy Water, and Resonant Flux media.
 */
public final class QuenchTroughBlock extends HorizontalDirectionalBlock {
    public static final MapCodec<QuenchTroughBlock> CODEC = simpleCodec(QuenchTroughBlock::new);
    public static final EnumProperty<Direction> FACING = HorizontalDirectionalBlock.FACING;
    public static final EnumProperty<Medium> MEDIUM = EnumProperty.create("medium", Medium.class);

    public enum Medium implements StringRepresentable {
        EMPTY("empty"),
        WATER("water"),
        BRINE("brine"),
        OIL("oil"),
        LAVA("lava"),
        SPIRIT_SPRING("spirit_spring"),
        LIQUID_AETHER("liquid_aether"),
        HOLY_WATER("holy_water"),
        RESONANT_FLUX("resonant_flux");

        private final String serialized;

        Medium(String serialized) {
            this.serialized = serialized;
        }

        @Override
        public String getSerializedName() {
            return serialized;
        }

        public static Medium fromId(String id) {
            if (id == null) return WATER;
            String norm = id.trim().toLowerCase(Locale.ROOT);
            for (Medium m : values()) {
                if (m.serialized.equals(norm)) {
                    return m;
                }
            }
            return WATER;
        }
    }

    public QuenchTroughBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any()
                .setValue(FACING, Direction.NORTH)
                .setValue(MEDIUM, Medium.EMPTY));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, MEDIUM);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return this.defaultBlockState()
                .setValue(FACING, context.getHorizontalDirection().getOpposite())
                .setValue(MEDIUM, Medium.EMPTY);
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
        Medium current = state.getValue(MEDIUM);

        // Empty trough with an empty bucket
        if (stack.is(Items.BUCKET) && current != Medium.EMPTY) {
            if (level instanceof ServerLevel serverLevel) {
                serverLevel.setBlock(pos, state.setValue(MEDIUM, Medium.EMPTY), Block.UPDATE_ALL);
                serverLevel.playSound(null, pos,
                        current == Medium.LAVA ? SoundEvents.BUCKET_FILL_LAVA : SoundEvents.BUCKET_FILL,
                        SoundSource.BLOCKS, 0.85F, 1.0F);
                if (!player.getAbilities().instabuild) {
                    ItemStack filled = current == Medium.LAVA ? new ItemStack(Items.LAVA_BUCKET) : new ItemStack(Items.WATER_BUCKET);
                    if (current != Medium.LAVA && current != Medium.WATER) {
                        EarthCoreApi.fluids().writeComposition(filled, ForgingDisciplineMath.solutionForTroughMedium(current.getSerializedName()));
                    }
                    stack.shrink(1);
                    if (!player.getInventory().add(filled)) {
                        player.drop(filled, false);
                    }
                }
            }
            return InteractionResult.SUCCESS;
        }

        // Fill directly from Water/Lava bucket or any container carrying EarthCore SolutionComposition
        Optional<SolutionComposition> compOpt = EarthCoreApi.fluids().readComposition(stack);
        if (stack.is(Items.WATER_BUCKET) || stack.is(Items.LAVA_BUCKET) || compOpt.isPresent()) {
            Medium target = stack.is(Items.LAVA_BUCKET)
                    ? Medium.LAVA
                    : compOpt.map(c -> Medium.fromId(ForgingDisciplineMath.inferTroughMedium(c))).orElse(Medium.WATER);
            if (level instanceof ServerLevel serverLevel) {
                serverLevel.setBlock(pos, state.setValue(MEDIUM, target), Block.UPDATE_ALL);
                serverLevel.playSound(null, pos,
                        target == Medium.LAVA ? SoundEvents.BUCKET_EMPTY_LAVA : SoundEvents.BUCKET_EMPTY,
                        SoundSource.BLOCKS, 0.85F, 1.0F);
                if (!player.getAbilities().instabuild) {
                    if (stack.is(Items.WATER_BUCKET) || stack.is(Items.LAVA_BUCKET)) {
                        player.setItemInHand(hand, new ItemStack(Items.BUCKET));
                    } else {
                        stack.shrink(1);
                    }
                }
                if (player instanceof ServerPlayer sp) {
                    sp.sendSystemMessage(Component.translatable(
                            "msg.earth_forging.trough.filled",
                            Component.translatable("msg.earth_core.forge.medium." + target.getSerializedName())
                    ).withStyle(ChatFormatting.AQUA), true);
                }
            }
            return InteractionResult.SUCCESS;
        }

        // Catalyze a water-filled trough with domain catalysts (vanilla + cross-mod IDs, zero hard deps)
        if (current == Medium.WATER) {
            Medium catalyzed = resolveCatalystMedium(stack);
            if (catalyzed != null) {
                if (level instanceof ServerLevel serverLevel) {
                    serverLevel.setBlock(pos, state.setValue(MEDIUM, catalyzed), Block.UPDATE_ALL);
                    if (!player.getAbilities().instabuild) {
                        stack.shrink(1);
                    }
                    serverLevel.playSound(null, pos, SoundEvents.BREWING_STAND_BREW, SoundSource.BLOCKS, 0.85F, 1.15F);
                    serverLevel.sendParticles(ParticleTypes.ENCHANT,
                            pos.getX() + 0.5D, pos.getY() + 0.95D, pos.getZ() + 0.5D,
                            12, 0.25D, 0.15D, 0.25D, 0.04D);
                    if (player instanceof ServerPlayer sp) {
                        sp.sendSystemMessage(Component.translatable(
                                "msg.earth_forging.trough.infused",
                                Component.translatable("msg.earth_core.forge.medium." + catalyzed.getSerializedName())
                        ).withStyle(ChatFormatting.GOLD), true);
                    }
                }
                return InteractionResult.SUCCESS;
            }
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
        Medium current = state.getValue(MEDIUM);
        if (player instanceof ServerPlayer sp) {
            if (current == Medium.EMPTY) {
                sp.sendSystemMessage(Component.translatable("msg.earth_forging.trough.empty")
                        .withStyle(ChatFormatting.GRAY), true);
            } else {
                sp.sendSystemMessage(Component.translatable(
                        "msg.earth_forging.trough.status",
                        Component.translatable("msg.earth_core.forge.medium." + current.getSerializedName())
                ).withStyle(ChatFormatting.AQUA), true);
            }
        }
        return InteractionResult.SUCCESS;
    }

    public static Medium resolveCatalystMedium(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        Identifier id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        String key = id.toString().toLowerCase(Locale.ROOT);
        if (stack.is(Items.KELP) || stack.is(Items.DRIED_KELP) || key.contains("salt")) {
            return Medium.BRINE;
        }
        if (stack.is(Items.HONEY_BOTTLE) || stack.is(Items.SLIME_BALL) || key.contains("oil")) {
            return Medium.OIL;
        }
        if (key.contains("holy_water") || key.equals("earth_theology:incense") || key.equals("earth_theology:relic")) {
            return Medium.HOLY_WATER;
        }
        if (key.contains("aether") || stack.is(Items.AMETHYST_SHARD)) {
            return Medium.LIQUID_AETHER;
        }
        if (key.contains("spirit") || key.contains("jade") || stack.is(Items.QUARTZ)) {
            return Medium.SPIRIT_SPRING;
        }
        if (key.contains("resonant") || stack.is(Items.ECHO_SHARD) || stack.is(Items.PRISMARINE_CRYSTALS)) {
            return Medium.RESONANT_FLUX;
        }
        return null;
    }
}

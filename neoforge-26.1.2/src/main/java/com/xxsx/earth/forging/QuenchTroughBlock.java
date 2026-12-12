package com.xxsx.earth.forging;

import com.mojang.serialization.MapCodec;
import com.xxsx.earth.core.api.v1.EarthCoreApi;
import com.xxsx.earth.core.component.EarthCoreComponents;
import com.xxsx.earth.core.component.SolutionComposition;
import com.xxsx.earth.core.forging.ForgingState;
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
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Physical Quench Trough workstation (Earth: Forging v0.5.0):
 * - Holds selectable quenching media (Water, Brine, Oil, Lava, Spirit Spring, Liquid Aether, Holy Water, Resonant Flux)
 * - Physically immerses hot forged blades/billets visibly inside the trough for 20 ticks of sizzling martensite quench
 */
public final class QuenchTroughBlock extends HorizontalDirectionalBlock implements EntityBlock {
    public static final MapCodec<QuenchTroughBlock> CODEC = simpleCodec(QuenchTroughBlock::new);
    public static final EnumProperty<Medium> MEDIUM = EnumProperty.create("medium", Medium.class);


    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos, Direction direction) {
        if (level.getBlockEntity(pos) instanceof ForgingBlockEntities.QuenchTroughBlockEntity trough) {
            if (trough.isQuenchComplete()) return 15;
            if (!trough.isEmpty()) return 10;
        }
        return state.getValue(MEDIUM) == Medium.EMPTY ? 0 : 5;
    }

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

    private static final VoxelShape SHAPE = Block.box(1.0D, 0.0D, 1.0D, 15.0D, 14.0D, 15.0D);

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        Medium m = state.getValue(MEDIUM);
        if (m == Medium.EMPTY) {
            return;
        }
        double x = pos.getX() + 0.25D + random.nextDouble() * 0.5D;
        double y = pos.getY() + 0.74D;
        double z = pos.getZ() + 0.25D + random.nextDouble() * 0.5D;
        if (m == Medium.LAVA) {
            if (random.nextFloat() < 0.25F) {
                level.addParticle(ParticleTypes.LAVA, x, y, z, 0.0D, 0.02D, 0.0D);
                level.addParticle(ParticleTypes.SMOKE, x, y + 0.05D, z, 0.0D, 0.02D, 0.0D);
            }
        } else if (m == Medium.SPIRIT_SPRING || m == Medium.LIQUID_AETHER || m == Medium.HOLY_WATER || m == Medium.RESONANT_FLUX) {
            if (random.nextFloat() < 0.35F) {
                level.addParticle(ParticleTypes.ENCHANT, x, y + 0.35D, z, 0.0D, 0.03D, 0.0D);
            }
        }
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, MEDIUM);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ForgingBlockEntities.QuenchTroughBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide()) return null;
        return type == ForgingBlockEntities.QUENCH_TROUGH_BE.get()
                ? (lvl, p, st, be) -> ForgingBlockEntities.QuenchTroughBlockEntity.serverTick(
                        lvl, p, st, (ForgingBlockEntities.QuenchTroughBlockEntity) be)
                : null;
    }

    @Override
    protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston) {
        level.updateNeighbourForOutputSignal(pos, this);
        super.affectNeighborsAfterRemoval(state, level, pos, movedByPiston);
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
        ForgingBlockEntities.QuenchTroughBlockEntity qbe =
                level.getBlockEntity(pos) instanceof ForgingBlockEntities.QuenchTroughBlockEntity be ? be : null;

        // 1. Safe tongs extraction of immersed item
        if (qbe != null && !qbe.getDisplayWorkpiece().isEmpty() && stack.is(EarthForging.SMITHING_TONGS.get())) {
            if (level instanceof ServerLevel serverLevel) {
                retrieveImmersed(serverLevel, pos, qbe, player, true, hand, stack);
            }
            return InteractionResult.SUCCESS;
        }

        // 2. Dip a hot workpiece into the filled trough for timed physical immersion quench
        ForgingState existing = stack.get(EarthCoreComponents.FORGING_STATE.get());
        if (qbe != null && qbe.getDisplayWorkpiece().isEmpty() && existing != null) {
            if (current == Medium.EMPTY) {
                if (player instanceof ServerPlayer sp) {
                    sp.sendSystemMessage(Component.translatable("msg.earth_forging.trough.need_liquid")
                            .withStyle(ChatFormatting.YELLOW), true);
                }
                return InteractionResult.CONSUME;
            }
            // Rinse-cool an already-quenched hot blade (e.g. 820 K Lava-quenched weapon) without losing its quench trait
            if (ForgingDisciplineMath.canRinseCool(existing, current.getSerializedName())) {
                if (level instanceof ServerLevel serverLevel) {
                    ForgingState cooled = existing.withTemperature(ForgingDisciplineMath.RINSED_TEMP_K);
                    if (stack.getCount() <= 1) {
                        stack.set(EarthCoreComponents.FORGING_STATE.get(), cooled);
                    } else {
                        ItemStack single = stack.copyWithCount(1);
                        single.set(EarthCoreComponents.FORGING_STATE.get(), cooled);
                        stack.shrink(1);
                        if (!player.getInventory().add(single)) {
                            player.drop(single, false);
                        }
                    }
                    serverLevel.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.85F, 1.15F);
                    serverLevel.sendParticles(ParticleTypes.CLOUD,
                            pos.getX() + 0.5D, pos.getY() + 0.95D, pos.getZ() + 0.5D,
                            12, 0.22D, 0.16D, 0.22D, 0.03D);
                    if (player instanceof ServerPlayer sp) {
                        sp.sendSystemMessage(Component.translatable(
                                "msg.earth_forging.trough.rinsed_cool",
                                Component.translatable("msg.earth_core.forge.medium." + current.getSerializedName())
                        ).withStyle(ChatFormatting.AQUA), true);
                    }
                }
                return InteractionResult.SUCCESS;
            }
            if (!existing.isHotForQuench()) {
                if (player instanceof ServerPlayer sp) {
                    sp.sendSystemMessage(Component.translatable("msg.earth_forging.trough.too_cool", existing.temperatureK())
                            .withStyle(ChatFormatting.YELLOW), true);
                }
                return InteractionResult.CONSUME;
            }
            if (level instanceof ServerLevel serverLevel) {
                qbe.startImmersion(stack.copyWithCount(1));
                if (!player.getAbilities().instabuild) {
                    stack.shrink(1);
                }
                serverLevel.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.95F, 0.85F);
                serverLevel.sendParticles(ParticleTypes.CLOUD, pos.getX() + 0.5, pos.getY() + 0.95, pos.getZ() + 0.5, 10, 0.22, 0.14, 0.22, 0.03);
                if (player instanceof ServerPlayer sp) {
                    sp.sendSystemMessage(Component.translatable("msg.earth_forging.trough.quenching",
                            Component.translatable("msg.earth_core.forge.medium." + current.getSerializedName()))
                            .withStyle(ChatFormatting.AQUA), true);
                }
            }
            return InteractionResult.SUCCESS;
        }

        // 3. Empty trough with an empty bucket (only when no item is immersed)
        if (stack.is(Items.BUCKET) && current != Medium.EMPTY && (qbe == null || qbe.getDisplayWorkpiece().isEmpty())) {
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

        // 4. Fill directly from Water/Lava bucket or any EarthCore SolutionComposition container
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

        // 5. Catalyze a water-filled trough with domain catalysts
        if (current == Medium.WATER) {
            Medium catalyzed = resolveCatalystMedium(stack);
            if (catalyzed != null) {
                if (level instanceof ServerLevel serverLevel) {
                    serverLevel.setBlock(pos, state.setValue(MEDIUM, catalyzed), Block.UPDATE_ALL);
                    if (!player.getAbilities().instabuild) {
                        boolean returnBottle = stack.is(Items.HONEY_BOTTLE);
                        stack.shrink(1);
                        if (returnBottle) {
                            ItemStack bottle = new ItemStack(Items.GLASS_BOTTLE);
                            if (!player.getInventory().add(bottle)) {
                                player.drop(bottle, false);
                            }
                        }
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
        if (level.getBlockEntity(pos) instanceof ForgingBlockEntities.QuenchTroughBlockEntity qbe
                && !qbe.getDisplayWorkpiece().isEmpty()) {
            if (level instanceof ServerLevel serverLevel) {
                boolean offhandTongs = player.getOffhandItem().is(EarthForging.SMITHING_TONGS.get());
                retrieveImmersed(serverLevel, pos, qbe, player, offhandTongs, InteractionHand.OFF_HAND, player.getOffhandItem());
            }
            return InteractionResult.SUCCESS;
        }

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

    private static void retrieveImmersed(
            ServerLevel serverLevel,
            BlockPos pos,
            ForgingBlockEntities.QuenchTroughBlockEntity qbe,
            Player player,
            boolean usingTongs,
            InteractionHand tongsHand,
            ItemStack tongsStack
    ) {
        ItemStack extracted = qbe.takeImmersedItem();
        if (extracted.isEmpty()) return;
        ForgingState fs = extracted.get(EarthCoreComponents.FORGING_STATE.get());
        int tempK = fs != null ? fs.temperatureK() : ForgingState.AMBIENT_TEMP_K;
        if (ForgingDisciplineMath.shouldBurnBareHand(tempK)) {
            if (usingTongs) {
                if (!player.getAbilities().instabuild && tongsStack.is(EarthForging.SMITHING_TONGS.get()) && tongsStack.isDamageableItem()) {
                    tongsStack.hurtAndBreak(1, player, tongsHand == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
                }
            } else {
                player.hurtServer(serverLevel, serverLevel.damageSources().inFire(), 1.0F);
                if (player instanceof ServerPlayer sp) {
                    sp.sendSystemMessage(Component.translatable("msg.earth_forging.hot_burn_warning", tempK)
                            .withStyle(ChatFormatting.RED), true);
                }
            }
        }
        serverLevel.playSound(null, pos, SoundEvents.PLAYER_SPLASH, SoundSource.BLOCKS, 0.65F, 1.15F);
        if (!player.getInventory().add(extracted)) {
            player.drop(extracted, false);
        }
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
        if (stack.is(Items.GLOWSTONE_DUST) || key.contains("holy_water")
                || key.equals("earth_theology:incense") || key.equals("earth_theology:relic")) {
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

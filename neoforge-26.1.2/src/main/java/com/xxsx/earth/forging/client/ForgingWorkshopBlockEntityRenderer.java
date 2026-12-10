package com.xxsx.earth.forging.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.xxsx.earth.forging.EarthForging;
import com.xxsx.earth.forging.ForgeHearthBlock;
import com.xxsx.earth.forging.ForgingBlockEntities;
import com.xxsx.earth.forging.ForgingBlockEntities.AbstractWorkshopStationBlockEntity;
import com.xxsx.earth.forging.QuenchTroughBlock;
import com.xxsx.earth.forging.WorkshopBlocks;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * 3D in-world BlockEntityRenderer for all 4 physical Earth: Forging workstations:
 * - Forge Hearth: billets/blades resting cleanly on the iron grate, or crucible upright with smelting ore inside
 * - Smithing Anvil Station: workpiece flush on the forged anvil face (y = 15.5/16) + flux/pommel neatly beside it
 * - Quench Trough: angled dipped workpiece submerged in fluid, lifting cleanly once quenching completes
 * - Grindstone Wheel: mounted blade held tangent against the upper sandstone wheel rim
 *
 * Uses a soft radial alpha-feathered thermal glow texture so hot steel radiates warm light with zero square border artifacts.
 */
public final class ForgingWorkshopBlockEntityRenderer<T extends AbstractWorkshopStationBlockEntity>
        implements BlockEntityRenderer<T, ForgingWorkshopBlockEntityRenderer.WorkshopRenderState> {

    private static final Identifier GLOW_TEX = EarthForging.id("textures/misc/thermal_glow.png");
    private static final int FULLBRIGHT = 0x00F000F0;

    private final ItemModelResolver itemModelResolver;

    public ForgingWorkshopBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
        this.itemModelResolver = context.itemModelResolver();
    }

    @Override
    public WorkshopRenderState createRenderState() {
        return new WorkshopRenderState();
    }

    @Override
    public AABB getRenderBoundingBox(T blockEntity) {
        return new AABB(blockEntity.getBlockPos()).inflate(0.5D);
    }

    @Override
    public void extractRenderState(
            T be,
            WorkshopRenderState state,
            float partialTick,
            Vec3 cameraPos,
            @Nullable ModelFeatureRenderer.CrumblingOverlay crumblingOverlay
    ) {
        BlockEntityRenderer.super.extractRenderState(be, state, partialTick, cameraPos, crumblingOverlay);
        ItemStack primary = be.getDisplayWorkpiece();
        ItemStack secondary = be.getSecondaryDisplayItem();
        int seed = (int) be.getBlockPos().asLong();

        if (!primary.isEmpty()) {
            itemModelResolver.updateForTopItem(state.primaryItem, primary, ItemDisplayContext.FIXED, be.getLevel(), null, seed);
            state.primaryIsCrucible = primary.is(EarthForging.CRUCIBLE_POT.get());
        } else {
            state.primaryItem.clear();
            state.primaryIsCrucible = false;
        }

        if (!secondary.isEmpty()) {
            itemModelResolver.updateForTopItem(state.secondaryItem, secondary, ItemDisplayContext.FIXED, be.getLevel(), null, seed + 17);
            state.secondaryIsCrucible = secondary.is(EarthForging.CRUCIBLE_POT.get());
        } else {
            state.secondaryItem.clear();
            state.secondaryIsCrucible = false;
        }

        state.workpieceTempK = be.getWorkpieceTempK();
        state.progressRatio = be.getProgressRatio();
        state.hasFlux = be.hasFluxOverlay();
        state.hasPommel = be.hasPommelOverlay();
        state.quenchComplete = be.isQuenchComplete();

        BlockState bs = be.getBlockState();
        if (be instanceof ForgingBlockEntities.ForgeHearthBlockEntity) {
            state.kind = StationKind.HEARTH;
            state.facing = bs.hasProperty(ForgeHearthBlock.FACING) ? bs.getValue(ForgeHearthBlock.FACING) : Direction.NORTH;
        } else if (be instanceof ForgingBlockEntities.SmithingAnvilStationBlockEntity) {
            state.kind = StationKind.ANVIL;
            state.facing = bs.hasProperty(WorkshopBlocks.SmithingAnvilStationBlock.FACING) ? bs.getValue(WorkshopBlocks.SmithingAnvilStationBlock.FACING) : Direction.NORTH;
        } else if (be instanceof ForgingBlockEntities.QuenchTroughBlockEntity) {
            state.kind = StationKind.TROUGH;
            state.facing = bs.hasProperty(QuenchTroughBlock.FACING) ? bs.getValue(QuenchTroughBlock.FACING) : Direction.NORTH;
        } else {
            state.kind = StationKind.GRINDSTONE;
            state.facing = bs.hasProperty(WorkshopBlocks.GrindstoneWheelBlock.FACING) ? bs.getValue(WorkshopBlocks.GrindstoneWheelBlock.FACING) : Direction.NORTH;
        }

        long gameTime = be.getLevel() != null ? be.getLevel().getGameTime() : 0L;
        state.animTime = (gameTime % 24000L) + partialTick;
    }

    @Override
    public void submit(
            WorkshopRenderState state,
            PoseStack poseStack,
            SubmitNodeCollector collector,
            CameraRenderState cameraRenderState
    ) {
        if (state.primaryItem.isEmpty() && state.secondaryItem.isEmpty()) {
            return;
        }
        int itemLight = state.workpieceTempK >= 850 ? FULLBRIGHT : state.lightCoords;

        poseStack.pushPose();
        poseStack.translate(0.5F, 0.0F, 0.5F);
        poseStack.mulPose(Axis.YP.rotationDegrees(-state.facing.toYRot()));

        switch (state.kind) {
            case HEARTH -> submitHearth(state, poseStack, collector, itemLight);
            case ANVIL -> submitAnvil(state, poseStack, collector, itemLight);
            case TROUGH -> submitTrough(state, poseStack, collector, itemLight);
            case GRINDSTONE -> submitGrindstone(state, poseStack, collector, itemLight);
        }

        poseStack.popPose();
    }

    private void submitHearth(WorkshopRenderState state, PoseStack poseStack, SubmitNodeCollector collector, int light) {
        if (!state.primaryItem.isEmpty()) {
            poseStack.pushPose();
            if (state.primaryIsCrucible) {
                // Rest crucible bottom cleanly atop the grate bars (y = 13.4/16 = 0.8375)
                float pulse = 0.54F + Mth.sin(state.animTime * 0.14F) * 0.012F * (state.progressRatio > 0 ? 1.0F : 0.0F);
                poseStack.translate(0.0F, 1.06F, 0.0F);
                poseStack.scale(pulse, pulse, pulse);
            } else {
                // Lay billet/blade flat on the grate bars (y = 0.8375 -> 0.858 avoids z-fighting)
                poseStack.translate(0.0F, 0.858F, 0.0F);
                poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
                poseStack.mulPose(Axis.ZP.rotationDegrees(22.0F));
                poseStack.scale(0.58F, 0.58F, 0.58F);
            }
            state.primaryItem.submit(poseStack, collector, light, OverlayTexture.NO_OVERLAY, 0);
            poseStack.popPose();

            if (state.workpieceTempK >= 850 || (state.primaryIsCrucible && state.progressRatio > 0.02F)) {
                float glowRadius = state.primaryIsCrucible ? (0.25F + 0.10F * state.progressRatio) : 0.30F;
                submitThermalGlow(poseStack, collector, 0.844F, glowRadius, Math.max(state.workpieceTempK, 1200), state.animTime);
            }
        }
        if (!state.secondaryItem.isEmpty()) {
            poseStack.pushPose();
            if (state.secondaryIsCrucible) {
                // Finished smelting: set the reusable Crucible Pot cleanly onto the grate beside the glowing billet
                poseStack.translate(-0.24F, 1.00F, -0.06F);
                poseStack.scale(0.42F, 0.42F, 0.42F);
            } else {
                // Smelting iron ingot/raw iron tucked centered at the mouth of the crucible, gently sinking as it melts
                float sink = Mth.clamp(state.progressRatio, 0.0F, 1.0F) * 0.10F;
                poseStack.translate(0.0F, 1.24F - sink, 0.03F);
                poseStack.mulPose(Axis.ZP.rotationDegrees(16.0F));
                poseStack.scale(0.32F, 0.32F, 0.32F);
            }
            state.secondaryItem.submit(poseStack, collector, light, OverlayTexture.NO_OVERLAY, 0);
            poseStack.popPose();
        }
    }

    private void submitAnvil(WorkshopRenderState state, PoseStack poseStack, SubmitNodeCollector collector, int light) {
        if (!state.primaryItem.isEmpty()) {
            // Anvil top face is y = 15.5/16 = 0.96875 -> lay item cleanly flush at 0.988
            poseStack.pushPose();
            poseStack.translate(0.0F, 0.988F, 0.0F);
            poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
            poseStack.mulPose(Axis.ZP.rotationDegrees(state.progressRatio * 14.0F));
            poseStack.scale(0.62F, 0.62F, 0.62F);
            state.primaryItem.submit(poseStack, collector, light, OverlayTexture.NO_OVERLAY, 0);
            poseStack.popPose();

            if (state.workpieceTempK >= 850) {
                submitThermalGlow(poseStack, collector, 0.974F, 0.27F, state.workpieceTempK, state.animTime);
            }
        }
        if (!state.secondaryItem.isEmpty()) {
            // Rest flux bowl or pommel neatly flush on the anvil face next to the workpiece (no mid-air floating!)
            poseStack.pushPose();
            poseStack.translate(0.22F, 0.996F, 0.14F);
            poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
            poseStack.scale(0.34F, 0.34F, 0.34F);
            state.secondaryItem.submit(poseStack, collector, state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
            poseStack.popPose();
        }
    }

    private void submitTrough(WorkshopRenderState state, PoseStack poseStack, SubmitNodeCollector collector, int light) {
        if (!state.primaryItem.isEmpty()) {
            // Submerged while sizzling (y = 0.66), rises visibly above liquid rim (y = 0.85) when quench completes
            float y = state.quenchComplete ? 0.85F : (0.66F + Mth.sin(state.animTime * 0.40F) * 0.012F);
            poseStack.pushPose();
            poseStack.translate(0.0F, y, 0.0F);
            poseStack.mulPose(Axis.ZP.rotationDegrees(135.0F));
            poseStack.mulPose(Axis.YP.rotationDegrees(22.0F));
            poseStack.scale(0.60F, 0.60F, 0.60F);
            state.primaryItem.submit(poseStack, collector, light, OverlayTexture.NO_OVERLAY, 0);
            poseStack.popPose();
        }
    }

    private void submitGrindstone(WorkshopRenderState state, PoseStack poseStack, SubmitNodeCollector collector, int light) {
        if (!state.primaryItem.isEmpty()) {
            // Rest mounted blade cleanly tangent to the upper sandstone wheel rim (y = 15.8/16 = 0.9875)
            poseStack.pushPose();
            poseStack.translate(0.0F, 1.04F, 0.0F);
            poseStack.mulPose(Axis.XP.rotationDegrees(22.0F));
            poseStack.mulPose(Axis.ZP.rotationDegrees(30.0F - state.progressRatio * 14.0F));
            poseStack.scale(0.58F, 0.58F, 0.58F);
            state.primaryItem.submit(poseStack, collector, light, OverlayTexture.NO_OVERLAY, 0);
            poseStack.popPose();
        }
    }

    private static void submitThermalGlow(
            PoseStack poseStack,
            SubmitNodeCollector collector,
            float y,
            float radius,
            int tempK,
            float animTime
    ) {
        boolean whiteHot = tempK >= 1420;
        boolean sweetSpot = tempK >= 1120 && tempK <= 1420;
        int r = 255;
        int g = whiteHot ? 225 : (sweetSpot ? 175 : 95);
        int b = whiteHot ? 140 : (sweetSpot ? 55 : 22);
        int alpha = (int) ((whiteHot ? 175 : (sweetSpot ? 145 : 100)) + Mth.sin(animTime * 0.16F) * 18.0F);
        poseStack.pushPose();
        poseStack.translate(0.0F, y, 0.0F);
        collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(GLOW_TEX), (pose, vc) -> {
            addQuad(pose, vc,
                    -radius, 0.0F, -radius, 0.0F, 0.0F,
                     radius, 0.0F, -radius, 1.0F, 0.0F,
                     radius, 0.0F,  radius, 1.0F, 1.0F,
                    -radius, 0.0F,  radius, 0.0F, 1.0F,
                    r, g, b, Math.max(25, Math.min(210, alpha)));
        });
        poseStack.popPose();
    }

    private static void addQuad(
            PoseStack.Pose pose, VertexConsumer vc,
            float x0, float y0, float z0, float u0, float v0,
            float x1, float y1, float z1, float u1, float v1,
            float x2, float y2, float z2, float u2, float v2,
            float x3, float y3, float z3, float u3, float v3,
            int r, int g, int b, int a
    ) {
        vc.addVertex(pose, x0, y0, z0).setColor(r, g, b, a).setUv(u0, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULLBRIGHT).setNormal(pose, 0, 1, 0);
        vc.addVertex(pose, x1, y1, z1).setColor(r, g, b, a).setUv(u1, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULLBRIGHT).setNormal(pose, 0, 1, 0);
        vc.addVertex(pose, x2, y2, z2).setColor(r, g, b, a).setUv(u2, v2).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULLBRIGHT).setNormal(pose, 0, 1, 0);
        vc.addVertex(pose, x3, y3, z3).setColor(r, g, b, a).setUv(u3, v3).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULLBRIGHT).setNormal(pose, 0, 1, 0);
    }

    public enum StationKind {
        HEARTH,
        ANVIL,
        TROUGH,
        GRINDSTONE
    }

    public static final class WorkshopRenderState extends BlockEntityRenderState {
        public final ItemStackRenderState primaryItem = new ItemStackRenderState();
        public final ItemStackRenderState secondaryItem = new ItemStackRenderState();
        public StationKind kind = StationKind.HEARTH;
        public Direction facing = Direction.NORTH;
        public boolean primaryIsCrucible = false;
        public boolean secondaryIsCrucible = false;
        public int workpieceTempK = 293;
        public float progressRatio = 0.0F;
        public boolean hasFlux = false;
        public boolean hasPommel = false;
        public boolean quenchComplete = false;
        public float animTime = 0.0F;
    }
}

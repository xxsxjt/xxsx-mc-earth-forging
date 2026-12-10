package com.xxsx.earth.forging;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import com.xxsx.earth.core.forging.ForgingState;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ForgingCraftQualityTest {

    @Test
    void allItemTexturesAre16x16AndThermalGlowHasTransparentEdges() throws Exception {
        Path itemDir = Path.of("src/main/resources/assets/earth_forging/textures/item");
        assertTrue(Files.isDirectory(itemDir));
        try (var stream = Files.list(itemDir)) {
            var pngs = stream.filter(p -> p.toString().endsWith(".png")).toList();
            assertEquals(10, pngs.size(), "Must have all 10 hand-crafted item textures");
            for (Path p : pngs) {
                BufferedImage img = ImageIO.read(p.toFile());
                assertNotNull(img);
                assertEquals(16, img.getWidth(), p.getFileName().toString());
                assertEquals(16, img.getHeight(), p.getFileName().toString());
            }
        }
        Path glow = Path.of("src/main/resources/assets/earth_forging/textures/misc/thermal_glow.png");
        assertTrue(Files.exists(glow), "Soft radial thermal_glow.png must exist");
        BufferedImage glowImg = ImageIO.read(glow.toFile());
        assertNotNull(glowImg);
        int cornerAlpha = (glowImg.getRGB(0, 0) >>> 24) & 0xFF;
        int centerAlpha = (glowImg.getRGB(glowImg.getWidth() / 2, glowImg.getHeight() / 2) >>> 24) & 0xFF;
        assertEquals(0, cornerAlpha, "Thermal glow corner must be fully transparent (no square edge)");
        assertTrue(centerAlpha > 150, "Thermal glow center must be luminous");
    }

    @Test
    void rendererUsesRadialGlowAndWeaponsGuardActiveSkills() throws Exception {
        String ber = Files.readString(Path.of("src/main/java/com/xxsx/earth/forging/client/ForgingWorkshopBlockEntityRenderer.java"));
        assertTrue(ber.contains("textures/misc/thermal_glow.png"));
        assertFalse(ber.contains("textures/block/forge_hearth_top_lit.png"));

        String items = Files.readString(Path.of("src/main/java/com/xxsx/earth/forging/ForgingItems.java"));
        assertFalse(items.contains("damageSources().magic()"), "Damascus War Pick must deal physical playerAttack damage");
        assertTrue(items.contains("isHostileTarget("), "Weapon skills must not harm friendly villagers or pets");

        String hearth = Files.readString(Path.of("src/main/java/com/xxsx/earth/forging/ForgeHearthBlock.java"));
        assertFalse(hearth.contains("msg.earth_forging.hearth.bellows"), "Shift+Empty-Hand free heat exploit must stay removed");

        String anvil = Files.readString(Path.of("src/main/java/com/xxsx/earth/forging/WorkshopBlocks.java"));
        assertTrue(anvil.contains("anvil_blade_progress_sweet"), "Blade forging Case C must honor 1120-1420 K sweet-spot 2x bonus");
        assertTrue(ber.contains("secondaryIsCrucible"), "Renderer must ground secondary crucible cleanly on the hearth grate");
        assertTrue(hearth.contains("hbe.setItem(0, secondary.copyWithCount(1))"), "Extracting alloy billet must auto-promote reusable crucible to slot 0");
    }

    @Test
    void vanillaEnchantableTagsHandheldToolsAnimatedBellowsAndDirectionalShapesExist() throws Exception {
        Path res = Path.of("src/main/resources");
        String[] requiredTags = {
            "data/minecraft/tags/item/swords.json",
            "data/minecraft/tags/item/pickaxes.json",
            "data/minecraft/tags/item/enchantable/sword.json",
            "data/minecraft/tags/item/enchantable/sharp_weapon.json",
            "data/minecraft/tags/item/enchantable/fire_aspect.json",
            "data/minecraft/tags/item/enchantable/weapon.json",
            "data/minecraft/tags/item/enchantable/mining.json",
            "data/minecraft/tags/item/enchantable/mining_loot.json",
            "data/minecraft/tags/item/enchantable/durability.json",
            "data/minecraft/tags/item/enchantable/vanishing.json",
            "data/minecraft/tags/block/mineable/axe.json",
        };
        for (String tag : requiredTags) {
            assertTrue(Files.exists(res.resolve(tag)), "Missing vanilla tag: " + tag);
        }
        assertTrue(Files.readString(res.resolve("assets/earth_forging/models/item/forging_hammer.json")).contains("minecraft:item/handheld"));
        assertTrue(Files.readString(res.resolve("assets/earth_forging/models/item/smithing_tongs.json")).contains("minecraft:item/handheld"));
        assertTrue(Files.exists(res.resolve("assets/earth_forging/models/block/bellows_block_compressed.json")));
        String bellowsBs = Files.readString(res.resolve("assets/earth_forging/blockstates/bellows_block.json"));
        assertTrue(bellowsBs.contains("compressed=true") && bellowsBs.contains("compressed=false"));
        String adv = Files.readString(res.resolve("data/earth_forging/advancement/forging/damascus_blade.json"));
        assertTrue(adv.contains("damascus_longsword") && adv.contains("damascus_war_pick"));
        String workshop = Files.readString(Path.of("src/main/java/com/xxsx/earth/forging/WorkshopBlocks.java"));
        assertTrue(workshop.contains("SHAPE_EW_COMPRESSED") && workshop.contains("SHAPE_EAST"));
    }

    @Test
    void lavaQuenchedBladeCanBeRinseCooledForGrindstoneWithoutLosingQuenchTrait() {
        ForgingState lavaQuenched = new ForgingState(
                Map.of("fe", 982, "c", 18), 820, 4, 6, 3,
                true, "lava", 0, false, 0, 95, 6);
        assertFalse(WorkshopBlocks.canGrindStress(lavaQuenched), "820 K Lava-quenched blade cannot go straight to grindstone");
        assertTrue(ForgingDisciplineMath.canRinseCool(lavaQuenched, "water"), "Water trough must allow rinse-cooling a hot Lava-quenched blade");
        assertTrue(ForgingDisciplineMath.canRinseCool(lavaQuenched, "brine"));
        assertFalse(ForgingDisciplineMath.canRinseCool(lavaQuenched, "lava"), "Lava trough must not rinse-cool");
        assertFalse(ForgingDisciplineMath.canRinseCool(lavaQuenched, "empty"));
        ForgingState rinsed = lavaQuenched.withTemperature(ForgingDisciplineMath.RINSED_TEMP_K);
        assertEquals("lava", rinsed.quenchMedium(), "Rinse-cooling must preserve Lava quench trait");
        assertTrue(rinsed.quenched());
        assertTrue(WorkshopBlocks.canGrindStress(rinsed), "Rinsed 310 K blade must now be ready for Grindstone");
        assertEquals(795, ForgingDisciplineMath.coolTempBy(820, 25, 293));
        assertEquals(293, ForgingDisciplineMath.coolTempBy(300, 25, 293));
    }
}

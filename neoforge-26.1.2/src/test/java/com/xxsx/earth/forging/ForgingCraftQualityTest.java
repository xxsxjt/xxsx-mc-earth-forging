package com.xxsx.earth.forging;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import com.xxsx.earth.core.forging.ForgingState;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ForgingCraftQualityTest {

    @Test
    void allItemTexturesAre16x16AndThermalGlowHasTransparentEdges() throws Exception {
        Path itemDir = Path.of("src/main/resources/assets/earth_forging/textures/item");
        assertTrue(Files.isDirectory(itemDir));
        try (var stream = Files.list(itemDir)) {
            var pngs = stream.filter(p -> p.toString().endsWith(".png")).toList();
            assertEquals(14, pngs.size(), "Must have all 14 hand-crafted item & split-layer textures");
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
        assertFalse(anvil.contains("handleHammerStrike"), "Legacy stand=sword/sneak=pickaxe anvil bypass must stay removed");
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

    @Test
    void freeformCrucibleMetallurgyCoversAllNineAlloyPhasesAndCombatProfiles() {
        // 1. Stoichiometry: Iron + Coal ratios -> Mild Steel / High-Carbon Steel / Brittle Cast Iron
        var wrought = ForgingMetallurgy.computeCrucibleAlloy(List.of("minecraft:iron_ingot"));
        assertEquals(ForgingMetallurgy.AlloyClass.WROUGHT_IRON, ForgingMetallurgy.classify(wrought, 0));

        var mild = ForgingMetallurgy.computeCrucibleAlloy(List.of("minecraft:iron_ingot", "minecraft:iron_ingot", "minecraft:iron_ingot", "minecraft:coal"));
        assertEquals(ForgingMetallurgy.AlloyClass.MILD_STEEL, ForgingMetallurgy.classify(mild, 0));

        var highC = ForgingMetallurgy.computeCrucibleAlloy(List.of("minecraft:iron_ingot", "minecraft:coal"));
        assertEquals(ForgingMetallurgy.AlloyClass.HIGH_CARBON_STEEL, ForgingMetallurgy.classify(highC, 0));
        // Damascus is earned ONLY by pattern-welding >= 4 folds on steel!
        assertEquals(ForgingMetallurgy.AlloyClass.DAMASCUS_STEEL, ForgingMetallurgy.classify(highC, 4));

        var castIron = ForgingMetallurgy.computeCrucibleAlloy(List.of("minecraft:iron_ingot", "minecraft:coal", "minecraft:coal"));
        assertEquals(ForgingMetallurgy.AlloyClass.CAST_IRON, ForgingMetallurgy.classify(castIron, 0));

        // 2. Non-ferrous & supernatural alloys
        var bronze = ForgingMetallurgy.computeCrucibleAlloy(List.of("minecraft:copper_ingot", "minecraft:iron_ingot"));
        assertEquals(ForgingMetallurgy.AlloyClass.BRONZE, ForgingMetallurgy.classify(bronze, 0));
        assertTrue(ForgingMetallurgy.AlloyClass.BRONZE.sweetMinK() < ForgingMetallurgy.AlloyClass.HIGH_CARBON_STEEL.sweetMinK());

        var gilded = ForgingMetallurgy.computeCrucibleAlloy(List.of("minecraft:iron_ingot", "minecraft:gold_ingot"));
        assertEquals(ForgingMetallurgy.AlloyClass.GILDED_ALLOY, ForgingMetallurgy.classify(gilded, 0));

        var netherite = ForgingMetallurgy.computeCrucibleAlloy(List.of("minecraft:iron_ingot", "minecraft:netherite_scrap"));
        assertEquals(ForgingMetallurgy.AlloyClass.NETHERITE_METEOR, ForgingMetallurgy.classify(netherite, 0));
        assertTrue(ForgingMetallurgy.requiresWhiteHeatWithoutGold(List.of("minecraft:iron_ingot", "minecraft:netherite_scrap")));
        assertFalse(ForgingMetallurgy.requiresWhiteHeatWithoutGold(List.of("minecraft:iron_ingot", "minecraft:netherite_scrap", "minecraft:gold_ingot")));

        var spirit = ForgingMetallurgy.computeCrucibleAlloy(List.of("minecraft:iron_ingot", "minecraft:amethyst_shard"));
        assertEquals(ForgingMetallurgy.AlloyClass.SPIRIT_ALLOY, ForgingMetallurgy.classify(spirit, 0));

        // 3. Alloy x Quench resonance & Tempering reduces brittleness
        ForgingState untemperedCast = new ForgingState(castIron, 310, 1, 2, 1, true, "water", 0, false, 0, 70, 0);
        ForgingState temperedNetherite = new ForgingState(netherite, 310, 6, 6, 5, true, "lava", 0, true, 2, 15, 6);
        var castProfile = ForgingMetallurgy.evaluateCombatProfile(untemperedCast);
        var netherProfile = ForgingMetallurgy.evaluateCombatProfile(temperedNetherite);
        assertTrue(castProfile.brittleChipChance() >= 0.30F, "Untempered stressed Cast Iron must carry high brittle risk");
        assertEquals("infernal_resonance", netherProfile.resonanceKey());
        assertTrue(netherProfile.damageMultiplier() > 1.35F);
        assertTrue(netherProfile.armorPierceBonus() > 0.12F);
        assertTrue(netherProfile.durabilitySaveChance() > 0.25F);
        assertEquals(0.0F, netherProfile.brittleChipChance(), 0.001F);

        // 4. Dynamic tint shifts visibly when forging-hot
        int coldTint = ForgingMetallurgy.computeAlloyTintArgb(new ForgingState(bronze, 300, 0, 0, 0, false, "none", 0, false, 0, 0, 0));
        int hotTint = ForgingMetallurgy.computeAlloyTintArgb(new ForgingState(bronze, 1320, 0, 0, 0, false, "none", 0, false, 0, 0, 0));
        assertNotEquals(coldTint, hotTint, "Incandescent heat must shift dynamic alloy tint");
    }

    @Test
    void anvilMinigameAllFivePlansAreSolvableToPerfectAndRespectAlloySweetSpot() {
        for (AnvilMinigameEngine.ForgePlan plan : AnvilMinigameEngine.ForgePlan.values()) {
            List<AnvilMinigameEngine.HammerAction> seq = AnvilMinigameEngine.findPerfectSequence(plan, AnvilMinigameEngine.INITIAL_CURSOR);
            assertFalse(seq.isEmpty(), "ForgePlan must be solvable to PERFECT: " + plan);
            var session = AnvilMinigameEngine.SessionState.fresh(plan);
            ForgingState fs = new ForgingState(Map.of("fe", 988, "c", 12), 1300, 0, 0, 0, false, "none", 0, false, 0, 0, 0);
            for (AnvilMinigameEngine.HammerAction action : seq) {
                var res = AnvilMinigameEngine.applyStrike(session, fs, action);
                session = res.nextSession();
                fs = res.nextForgingState();
            }
            assertEquals(AnvilMinigameEngine.FinishQuality.PERFECT, AnvilMinigameEngine.evaluateFinish(session),
                    "Optimal sequence must evaluate to PERFECT for " + plan);
        }

        // Sweet-spot vs cold-work stress check
        var hotState = new ForgingState(Map.of("fe", 988, "c", 12), 1240, 0, 0, 0, false, "none", 0, false, 0, 0, 0);
        var coldState = new ForgingState(Map.of("fe", 988, "c", 12), 450, 0, 0, 0, false, "none", 0, false, 0, 0, 0);
        var hotHit = AnvilMinigameEngine.applyStrike(AnvilMinigameEngine.SessionState.fresh(AnvilMinigameEngine.ForgePlan.FORGE_LONGSWORD), hotState, AnvilMinigameEngine.HammerAction.DRAW);
        var coldHit = AnvilMinigameEngine.applyStrike(AnvilMinigameEngine.SessionState.fresh(AnvilMinigameEngine.ForgePlan.FORGE_LONGSWORD), coldState, AnvilMinigameEngine.HammerAction.DRAW);
        assertTrue(hotHit.inSweetSpot());
        assertEquals(0, hotHit.stressAdded());
        assertTrue(coldHit.coldWorked());
        assertEquals(16, coldHit.stressAdded());
    }

    @Test
    void zeroStaleLegacyStandSwordSneakPickTextsRemainInLangOrCode() throws Exception {
        Path res = Path.of("src/main/resources");
        String zh = Files.readString(res.resolve("assets/earth_forging/lang/zh_cn.json"));
        String en = Files.readString(res.resolve("assets/earth_forging/lang/en_us.json"));
        assertFalse(zh.contains("站立="), "Stale legacy stand=sword tooltip must not remain in zh_cn.json");
        assertFalse(zh.contains("潜行=大马士革战镐"), "Stale legacy sneak=pick tooltip must not remain in zh_cn.json");
        assertFalse(zh.contains("潜行=战镐"), "Stale legacy sneak=pick tooltip must not remain in zh_cn.json");
        assertFalse(zh.contains("站立锤击6次"), "Stale legacy JEI step must not remain in zh_cn.json");
        assertFalse(zh.contains("潜行锤击6次"), "Stale legacy JEI step must not remain in zh_cn.json");
        assertFalse(en.toLowerCase().contains("sneak=war pick"), "Stale legacy sneak=war pick tooltip must not remain in en_us.json");
        assertFalse(en.toLowerCase().contains("stand=longsword"), "Stale legacy stand=longsword tooltip must not remain in en_us.json");
        Path guiPng = res.resolve("assets/earth_forging/textures/gui/smithing_anvil.png");
        assertTrue(Files.exists(guiPng));
        BufferedImage guiImg = ImageIO.read(guiPng.toFile());
        assertEquals(256, guiImg.getWidth());
        assertEquals(256, guiImg.getHeight());
    }

    @Test
    void v090NextStepGuidanceRecommendedQuenchAndHearthGuiAssetsAreComplete() throws Exception {
        // 1. Recommended quench medium matches Alloy x Quench resonance table
        assertEquals("lava", ForgingMetallurgy.recommendedQuenchMedium(ForgingMetallurgy.AlloyClass.NETHERITE_METEOR));
        assertEquals("holy_water", ForgingMetallurgy.recommendedQuenchMedium(ForgingMetallurgy.AlloyClass.GILDED_ALLOY));
        assertEquals("spirit_spring", ForgingMetallurgy.recommendedQuenchMedium(ForgingMetallurgy.AlloyClass.SPIRIT_ALLOY));
        assertEquals("brine", ForgingMetallurgy.recommendedQuenchMedium(ForgingMetallurgy.AlloyClass.BRONZE));
        assertEquals("oil", ForgingMetallurgy.recommendedQuenchMedium(ForgingMetallurgy.AlloyClass.HIGH_CARBON_STEEL));

        // 2. Full workpiece Next-Step progression from cold billet -> masterwork weapon
        Map<String, Integer> steel = Map.of("fe", 988, "c", 12);
        assertEquals(ForgingMetallurgy.NextStep.HEAT_BILLET,
                ForgingMetallurgy.evaluateNextStep(new ForgingState(steel, 300, 0, 0, 0, false, "none", 0, false, 0, 10, 0), false));
        assertEquals(ForgingMetallurgy.NextStep.FORGE_ON_ANVIL,
                ForgingMetallurgy.evaluateNextStep(new ForgingState(steel, 1250, 0, 0, 0, false, "none", 0, false, 0, 10, 0), false));
        assertEquals(ForgingMetallurgy.NextStep.REHEAT_FOR_QUENCH,
                ForgingMetallurgy.evaluateNextStep(new ForgingState(steel, 400, 3, 4, 2, false, "none", 0, false, 0, 30, 2), true));
        assertEquals(ForgingMetallurgy.NextStep.QUENCH_NOW,
                ForgingMetallurgy.evaluateNextStep(new ForgingState(steel, 1180, 3, 4, 2, false, "none", 0, false, 0, 30, 2), true));
        assertEquals(ForgingMetallurgy.NextStep.TEMPER_ON_HEARTH,
                ForgingMetallurgy.evaluateNextStep(new ForgingState(steel, 320, 3, 4, 2, true, "oil", 0, false, 0, 50, 2), true));
        assertEquals(ForgingMetallurgy.NextStep.GRIND_OR_POMMEL,
                ForgingMetallurgy.evaluateNextStep(new ForgingState(steel, 310, 3, 4, 2, true, "oil", 0, true, 1, 45, 2), true));
        assertEquals(ForgingMetallurgy.NextStep.MASTERWORK_DONE,
                ForgingMetallurgy.evaluateNextStep(new ForgingState(steel, 310, 6, 6, 4, true, "oil", 0, true, 1, 12, 6), true));

        // 3. Both Forge Hearth & Smithing Anvil GUI textures exist as 256x256 PNGs
        Path res = Path.of("src/main/resources");
        for (String name : List.of("forge_hearth.png", "smithing_anvil.png")) {
            Path p = res.resolve("assets/earth_forging/textures/gui/" + name);
            assertTrue(Files.exists(p), "Missing GUI texture: " + name);
            BufferedImage img = ImageIO.read(p.toFile());
            assertEquals(256, img.getWidth(), name + " width must be 256");
            assertEquals(256, img.getHeight(), name + " height must be 256");
        }
    }
}

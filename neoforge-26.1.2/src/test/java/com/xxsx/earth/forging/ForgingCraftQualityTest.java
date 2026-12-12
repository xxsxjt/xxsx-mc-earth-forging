package com.xxsx.earth.forging;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import com.xxsx.earth.core.forging.ForgingState;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.HashSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

class ForgingCraftQualityTest {

    @Test
    void allItemTexturesAre16x16AndThermalGlowHasTransparentEdges() throws Exception {
        Path itemDir = Path.of("src/main/resources/assets/earth_forging/textures/item");
        assertTrue(Files.isDirectory(itemDir));
        try (var stream = Files.list(itemDir)) {
            var pngs = stream.filter(p -> p.toString().endsWith(".png")).toList();
            assertEquals(20, pngs.size(), "Must have all 20 hand-crafted item & split-layer textures");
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

    private static int estimateMcFontWidth(String s) {
        int w = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= 0x2E80) {
                w += 9;
            } else if (c == ' ' || c == '!' || c == '.' || c == ':' || c == 'i' || c == 'l') {
                w += 3;
            } else if (c == '<' || c == '>' || c == '(' || c == ')') {
                w += 5;
            } else {
                w += 6;
            }
        }
        return w;
    }

    @Test
    void v091ProactiveSelfAuditRegressionGuards() throws Exception {
        Path res = Path.of("src/main/resources");
        Path javaRoot = Path.of("src/main/java/com/xxsx/earth/forging");

        JsonObject en = JsonParser.parseString(Files.readString(res.resolve("assets/earth_forging/lang/en_us.json"))).getAsJsonObject();
        JsonObject zh = JsonParser.parseString(Files.readString(res.resolve("assets/earth_forging/lang/zh_cn.json"))).getAsJsonObject();

        // 1. 100% EN/ZH lang key parity
        assertEquals(en.keySet(), zh.keySet(), "en_us.json and zh_cn.json must have identical key sets");

        // 2. Zero missing earth_forging or vanilla-anvil fallback lang keys referenced in Java code
        Pattern keyPattern = Pattern.compile("Component\\.translatable\\(\"([^\"%]+)\"");
        Set<String> missingEn = new HashSet<>();
        Set<String> missingZh = new HashSet<>();
        try (var walk = Files.walk(javaRoot)) {
            for (Path jf : walk.filter(f -> f.toString().endsWith(".java")).toList()) {
                String code = Files.readString(jf);
                Matcher m = keyPattern.matcher(code);
                while (m.find()) {
                    String k = m.group(1);
                    if (!k.endsWith(".") && (k.contains(".earth_forging.") || k.startsWith("msg.earth_core.forge.struck_"))) {
                        if (!en.has(k)) missingEn.add(k);
                        if (!zh.has(k)) missingZh.add(k);
                    }
                }
            }
        }
        assertTrue(missingEn.isEmpty(), "Missing EN lang keys: " + missingEn);
        assertTrue(missingZh.isEmpty(), "Missing ZH lang keys: " + missingZh);

        // 3. Zero button text overflow in SmithingAnvilScreen (EN & ZH, using actual .short labels + direction marker)
        for (String action : List.of("light_hit", "medium_hit", "heavy_hit", "upset", "draw", "bend")) {
            String key = "gui.earth_forging.action." + action + ".short";
            String enRendered = "<" + en.get(key).getAsString().replace("%s", "16");
            String zhRendered = "<" + zh.get(key).getAsString().replace("%s", "16");
            assertTrue(estimateMcFontWidth(enRendered) <= 36, "EN action button overflow: " + key + " -> " + enRendered);
            assertTrue(estimateMcFontWidth(zhRendered) <= 36, "ZH action button overflow: " + key + " -> " + zhRendered);
        }
        for (String plan : List.of("fold_alloy", "forge_longsword", "forge_war_pick", "forge_battleaxe", "forge_dagger", "forge_spear", "reforge_weapon", "rivet_pommel")) {
            String key = "gui.earth_forging.plan." + plan + ".short";
            assertTrue(estimateMcFontWidth(en.get(key).getAsString()) <= 24, "EN plan tab overflow: " + key + " -> " + en.get(key).getAsString());
            assertTrue(estimateMcFontWidth(zh.get(key).getAsString()) <= 24, "ZH plan tab overflow: " + key + " -> " + zh.get(key).getAsString());
        }
        for (String fin : List.of("gui.earth_forging.finish", "gui.earth_forging.finish_good", "gui.earth_forging.finish_perfect")) {
            assertTrue(estimateMcFontWidth(en.get(fin).getAsString()) <= 40, "EN finish button overflow: " + fin + " -> " + en.get(fin).getAsString());
            assertTrue(estimateMcFontWidth(zh.get(fin).getAsString()) <= 40, "ZH finish button overflow: " + fin + " -> " + zh.get(fin).getAsString());
        }

        // 4. Core v0.9.1 behavioral guards verified in source
        String beCode = Files.readString(javaRoot.resolve("ForgingBlockEntities.java"));
        assertTrue(beCode.contains("promoteStoredCrucibleIfEmpty"), "ForgeHearth must auto-promote stored crucible from slot 1");
        assertTrue(beCode.contains("autoAdjustTemperModeForSlot0"), "ForgeHearth must auto-toggle 560K temper lock by workpiece state");
        assertTrue(beCode.contains("STATUS_JUST_FINISHED"), "SmithingAnvil must display celebratory post-forge state");
        assertTrue(beCode.contains("msg.earth_forging.trough.done"), "QuenchTrough must notify player on quench completion");

        String wsCode = Files.readString(javaRoot.resolve("WorkshopBlocks.java"));
        assertFalse(wsCode.contains("finished || fs.tempered()"), "Grindstone must not secretly bypass martensite tempering");

        String troughCode = Files.readString(javaRoot.resolve("QuenchTroughBlock.java"));
        assertTrue(troughCode.contains("Items.GLOWSTONE_DUST"), "QuenchTrough must support standalone vanilla HOLY_WATER catalyst");
        assertTrue(troughCode.contains("Items.GLASS_BOTTLE"), "QuenchTrough must return empty glass bottle when catalyzing with honey bottle");

        String itemCode = Files.readString(javaRoot.resolve("ForgingItems.java"));
        assertTrue(itemCode.contains("fs.temperatureK() > 420") && itemCode.contains("!fs.quenched()"), "Whetstone field-honing must enforce temp <= 420K and quenched");

        String clientCode = Files.readString(javaRoot.resolve("client/EarthForgingClient.java"));
        assertTrue(clientCode.contains("NextStep.HEAT_BILLET"), "Fresh starter billets must still show next-step guidance");
    }

    @Test
    void v092CombatNoDoubleDipNextStepOrderAndExploitCaps() throws Exception {
        Map<String, Integer> steel = Map.of("fe", 988, "c", 12);
        // 1. Freshly tempered 545K blade with low stress is MASTERWORK_DONE (not false Lava rinse-cool!)
        assertEquals(ForgingMetallurgy.NextStep.MASTERWORK_DONE,
                ForgingMetallurgy.evaluateNextStep(new ForgingState(steel, 545, 5, 6, 4, true, "oil", 0, true, 2, 10, 4), true));
        // 2. Freshly tempered 545K blade with high stress (>25) needs rinse-cool before Grindstone
        assertEquals(ForgingMetallurgy.NextStep.RINSE_COOL_LAVA,
                ForgingMetallurgy.evaluateNextStep(new ForgingState(steel, 545, 5, 6, 4, true, "oil", 0, true, 1, 45, 4), true));
        // 3. Lava-quenched 820K untempered blade needs rinse-cool before 560K tempering
        assertEquals(ForgingMetallurgy.NextStep.RINSE_COOL_LAVA,
                ForgingMetallurgy.evaluateNextStep(new ForgingState(steel, 820, 5, 6, 4, true, "lava", 0, false, 0, 50, 4), true));
        // 4. Untempered 540K blade is already in temper band -> TEMPER_ON_HEARTH
        assertEquals(ForgingMetallurgy.NextStep.TEMPER_ON_HEARTH,
                ForgingMetallurgy.evaluateNextStep(new ForgingState(steel, 540, 5, 6, 4, true, "oil", 0, false, 0, 50, 4), true));

        // 5. Structural source guards for v0.9.2 fixes
        Path javaRoot = Path.of("src/main/java/com/xxsx/earth/forging");
        String rt = Files.readString(javaRoot.resolve("ForgingWorldRuntime.java"));
        assertTrue(rt.contains("IN_WEAPON_SKILL"), "Weapon skills must not double-dip LivingIncomingDamageEvent");
        assertTrue(rt.contains("getDirectEntity() != attacker"), "Projectiles must not trigger melee metallurgy scaling");

        String be = Files.readString(javaRoot.resolve("ForgingBlockEntities.java"));
        assertFalse(be.contains("true, Math.max(1, fs.temperCycles() + 1)"), "RIVET_POMMEL must not bypass Hearth tempering");

        String ws = Files.readString(javaRoot.resolve("WorkshopBlocks.java"));
        assertTrue(ws.contains("Math.min(10, fs.edgeStrikes() + 2)"), "Grindstone must cap edgeStrikes");

        String hm = Files.readString(javaRoot.resolve("ForgeHearthMenu.java"));
        assertTrue(hm.contains("insertOneIntoCrucible") && hm.contains("needFuelFirst"),
                "ForgeHearthMenu shift-click must fuel first and load 1 crucible charge per click");
    }

    @Test
    void v095ThreeNewWeaponsDynamicTargetsAttributesAndBellowsGuards() throws Exception {
        // 1. All 8 ForgePlans x all dynamic target offsets [-10..+10] (clamped [20..80]) must be BFS-solvable to PERFECT
        assertEquals(8, AnvilMinigameEngine.ForgePlan.values().length, "Must expose 8 forge plans");
        for (AnvilMinigameEngine.ForgePlan plan : AnvilMinigameEngine.ForgePlan.values()) {
            for (int off = -10; off <= 10; off++) {
                int target = Math.max(20, Math.min(80, plan.targetCenter() + off));
                var seq = AnvilMinigameEngine.findPerfectSequence(plan, AnvilMinigameEngine.INITIAL_CURSOR, target);
                assertFalse(seq.isEmpty(), "Unsolvable plan " + plan.id() + " at dynamic target " + target);
                AnvilMinigameEngine.SessionState st = AnvilMinigameEngine.SessionState.fresh(plan);
                for (var act : seq) {
                    st = st.pushMove(st.cursor() + act.delta(), act);
                }
                assertEquals(AnvilMinigameEngine.FinishQuality.PERFECT,
                        AnvilMinigameEngine.evaluateFinish(st, target),
                        "Sequence must reach PERFECT for " + plan.id() + " @ " + target);
            }
        }

        // 2. Dynamic target center varies across workpieces and stays within [20..80]
        Set<Integer> distinctCenters = new HashSet<>();
        for (int folds = 0; folds < 12; folds++) {
            ForgingState fs = new ForgingState(Map.of("fe", 980 - folds * 5, "c", 20 + folds * 5),
                    1200, 0, 0, 0, false, "none", 0, false, 0, 10, folds);
            int c = AnvilMinigameEngine.computeDynamicTargetCenter(AnvilMinigameEngine.ForgePlan.FORGE_LONGSWORD, fs);
            assertTrue(c >= 20 && c <= 80, "Dynamic target out of bounds: " + c);
            distinctCenters.add(c);
        }
        assertTrue(distinctCenters.size() >= 4, "Dynamic target center should vary across alloys/folds");

        // 3. ForgingWeaponAttributes damage/speed scaling & Spear +1.25 reach
        ForgingState unquenched = new ForgingState(Map.of("fe", 988, "c", 12), 1100, 2, 3, 2, false, "none", 0, false, 0, 45, 2);
        ForgingState masterwork = new ForgingState(Map.of("fe", 982, "c", 18), 320, 6, 8, 5, true, "oil", 0, true, 2, 5, 6);
        for (ForgingWeaponAttributes.WeaponArchetype arch : ForgingWeaponAttributes.WeaponArchetype.values()) {
            double dUnq = ForgingWeaponAttributes.computeScaledDamage(arch, unquenched);
            double dMst = ForgingWeaponAttributes.computeScaledDamage(arch, masterwork);
            assertTrue(dMst > dUnq + 1.5D, "Masterwork must deal significantly higher attribute damage than unquenched for " + arch);
            double sUnq = ForgingWeaponAttributes.computeScaledSpeed(arch, unquenched);
            double sMst = ForgingWeaponAttributes.computeScaledSpeed(arch, masterwork);
            assertTrue(sMst > sUnq, "Masterwork tempered blade must swing faster for " + arch);
        }
        assertEquals(1.25D, ForgingWeaponAttributes.WeaponArchetype.SPEAR.bonusReach(), 0.001D);
        assertEquals(0.0D, ForgingWeaponAttributes.WeaponArchetype.LONGSWORD.bonusReach(), 0.001D);

        // 4. All 3 new forged weapons are hearth-heatable and have complete item/model JSONs
        Path res = Path.of("src/main/resources");
        for (String wid : List.of("forged_battleaxe", "forged_dagger", "forged_spear")) {
            assertTrue(ForgingDisciplineMath.isHearthHeatable("earth_forging:" + wid, false, false, true));
            assertTrue(Files.exists(res.resolve("assets/earth_forging/items/" + wid + ".json")));
            assertTrue(Files.exists(res.resolve("assets/earth_forging/models/item/" + wid + ".json")));
        }

        // 5. Source guards for Bellows surge, ForgeHearth [?] cheat sheet, and non-double-dip attribute sync
        Path javaRoot = Path.of("src/main/java/com/xxsx/earth/forging");
        assertTrue(Files.readString(javaRoot.resolve("ForgingBlockEntities.java")).contains("triggerBellowsSurge"));
        assertTrue(Files.readString(javaRoot.resolve("client/ForgeHearthScreen.java")).contains("renderMetallurgyCheatSheet"));
        assertTrue(Files.readString(javaRoot.resolve("ForgingWorldRuntime.java")).contains("hasSyncedForgedAttributes"));
    }
}

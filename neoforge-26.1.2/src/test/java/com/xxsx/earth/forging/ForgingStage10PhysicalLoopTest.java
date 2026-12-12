package com.xxsx.earth.forging;

import static org.junit.jupiter.api.Assertions.*;

import com.xxsx.earth.core.forging.ForgingState;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ForgingStage10PhysicalLoopTest {

    @Test
    void coldNonDamageableBilletsAreAlwaysHearthHeatable_NoSoftlock() {
        assertTrue(ForgingDisciplineMath.isHearthHeatable("earth_forging:alloy_billet", false, false, false),
                "Cold alloy_billet must be heatable on ForgeHearth even with no ForgingState and no durability");
        assertTrue(ForgingDisciplineMath.isHearthHeatable("earth_forging:damascus_billet", false, false, false),
                "Cold damascus_billet must be heatable on ForgeHearth even with no ForgingState and no durability");
        assertTrue(ForgingDisciplineMath.isHearthHeatable("earth_forging:damascus_longsword", false, false, true));
        assertTrue(ForgingDisciplineMath.isHearthHeatable("earth_forging:damascus_war_pick", false, false, true));
        assertFalse(ForgingDisciplineMath.isHearthHeatable("minecraft:dirt", false, false, false));
    }

    @Test
    void bareHandBurnThresholdAndAnvilHitTargetsAreDeterministic() {
        assertFalse(ForgingDisciplineMath.shouldBurnBareHand(293));
        assertFalse(ForgingDisciplineMath.shouldBurnBareHand(699));
        assertTrue(ForgingDisciplineMath.shouldBurnBareHand(700));
        assertTrue(ForgingDisciplineMath.shouldBurnBareHand(1260));

        assertEquals(4, ForgingDisciplineMath.computeAnvilRequiredHits(true, false, false));
        assertEquals(6, ForgingDisciplineMath.computeAnvilRequiredHits(false, true, false));
        assertEquals(2, ForgingDisciplineMath.computeAnvilRequiredHits(false, false, true));
        assertEquals("forging_hot", ForgingDisciplineMath.thermalTierKey(1120));
        assertEquals("white_hot", ForgingDisciplineMath.thermalTierKey(1480));
        assertEquals("cold", ForgingDisciplineMath.thermalTierKey(310));
    }

    @Test
    void damascusCombatMultiplierScalesWithQuenchFoldsAndResidualStress() {
        assertEquals(0.85F, ForgingDisciplineMath.computeDamascusDamageMultiplier(null), 0.001F);

        ForgingState unquenched = new ForgingState(Map.of("fe", 982, "c", 18), 1080, 4, 6, 3, false, "none", 0, false, 0, 140, 6);
        assertEquals(0.75F, ForgingDisciplineMath.computeDamascusDamageMultiplier(unquenched), 0.001F);

        ForgingState quenchedHighStress = new ForgingState(Map.of("fe", 982, "c", 18), 320, 4, 2, 1, true, "water", 0, false, 0, 120, 2);
        assertTrue(ForgingDisciplineMath.computeDamascusDamageMultiplier(quenchedHighStress) < 0.90F,
                "High residual stress must penalize combat multiplier");

        ForgingState masterwork = new ForgingState(Map.of("fe", 982, "c", 18), 300, 6, 8, 4, true, "oil", 0, true, 1, 10, 8);
        assertEquals(1.35F, ForgingDisciplineMath.computeDamascusDamageMultiplier(masterwork), 0.001F);
    }

    @Test
    void woodenTableBilletBypassesRemovedAndAllFourBlockEntitiesBerJeiRegistered() throws Exception {
        Path res = Path.of("src/main/resources");
        assertFalse(Files.exists(res.resolve("data/earth_forging/recipe/billet_iron_sword.json")));
        assertFalse(Files.exists(res.resolve("data/earth_forging/recipe/billet_iron_axe.json")));
        assertFalse(Files.exists(res.resolve("data/earth_forging/recipe/billet_iron_pickaxe.json")));
        assertFalse(Files.exists(res.resolve("data/earth_forging/recipe/damascus_sword.json")));
        assertFalse(Files.exists(res.resolve("data/earth_forging/recipe/damascus_war_pick.json")));

        assertEquals("0.8.1", EarthForging.VERSION);
        String modsToml = Files.readString(res.resolve("META-INF/neoforge.mods.toml"));
        assertTrue(modsToml.contains("version = \"0.8.1\""));

        String mainSrc = Files.readString(Path.of("src/main/java/com/xxsx/earth/forging/EarthForging.java"));
        assertTrue(mainSrc.contains("ForgingBlockEntities.BLOCK_ENTITY_TYPES.register(modEventBus)"),
                "BlockEntityTypes DeferredRegister MUST be registered on modEventBus");
        assertTrue(mainSrc.contains("ForgingWorldRuntime::onLivingIncomingDamage"),
                "Combat damage scaling listener must be registered");

        assertTrue(Files.exists(Path.of("src/main/java/com/xxsx/earth/forging/client/ForgingWorkshopBlockEntityRenderer.java")));
        assertTrue(Files.exists(Path.of("src/main/java/com/xxsx/earth/forging/integration/jei/ForgingJeiPlugin.java")));
        assertTrue(Files.exists(Path.of("src/main/java/com/xxsx/earth/forging/integration/jei/ForgingProcessJeiCategory.java")));
    }

    @Test
    void allBlockModelsAreSculpted3D() throws Exception {
        Path modelDir = Path.of("src/main/resources/assets/earth_forging/models/block");
        try (var stream = Files.list(modelDir)) {
            var files = stream.filter(p -> p.toString().endsWith(".json")).toList();
            assertFalse(files.isEmpty());
            for (Path f : files) {
                String json = Files.readString(f);
                assertFalse(json.contains("minecraft:block/cube_all"), "Flat cube_all forbidden: " + f.getFileName());
                assertTrue(json.contains("\"elements\""), "Block model must define 3D elements: " + f.getFileName());
            }
        }
    }
}

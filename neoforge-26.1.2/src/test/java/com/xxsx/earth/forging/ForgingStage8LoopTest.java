package com.xxsx.earth.forging;

import com.xxsx.earth.core.forging.ForgingState;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ForgingStage8LoopTest {

    @Test
    void damascusWeaponsMustNotBeCraftedOnWoodenTableAndTexturesExist() throws Exception {
        Path res = Path.of("src/main/resources");
        assertFalse(Files.exists(res.resolve("data/earth_forging/recipe/damascus_sword.json")));
        assertFalse(Files.exists(res.resolve("data/earth_forging/recipe/damascus_war_pick.json")));
        String pommel = Files.readString(res.resolve("data/earth_forging/recipe/masterwork_pommel.json"));
        assertFalse(pommel.contains("redstone"));
        assertFalse(pommel.contains("gold_ingot"));
        assertTrue(Files.exists(res.resolve("assets/earth_forging/textures/item/damascus_longsword.png")));
        assertTrue(Files.exists(res.resolve("assets/earth_forging/textures/item/damascus_war_pick.png")));
    }

    @Test
    void hotForgingAndGrindstoneTemperatureGatesAreEnforced() {
        ForgingState cold = new ForgingState(Map.of("fe", 985, "c", 15), 350, 0, 0, 0, false, "none", 0, false, 0, 100, 0);
        ForgingState hot = new ForgingState(Map.of("fe", 985, "c", 15), 1180, 2, 2, 1, false, "none", 0, false, 0, 120, 2);
        ForgingState quenchedCool = new ForgingState(Map.of("fe", 985, "c", 15), 340, 4, 6, 3, true, "oil", 0, false, 0, 260, 6);
        assertFalse(WorkshopBlocks.canHotForge(cold));
        assertTrue(WorkshopBlocks.canHotForge(hot));
        assertFalse(WorkshopBlocks.canGrindStress(hot));
        assertTrue(WorkshopBlocks.canGrindStress(quenchedCool));
    }
}

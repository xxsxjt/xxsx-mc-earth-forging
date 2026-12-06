package com.xxsx.earth.forging;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ForgingStage8LoopTest {
    @Test
    void damascusRecipesProduceRealCustomMasterworkWeapons() throws Exception {
        Path res = Path.of("src/main/resources");
        String sword = Files.readString(res.resolve("data/earth_forging/recipe/damascus_sword.json"));
        assertTrue(sword.contains("earth_forging:damascus_longsword"));
        assertFalse(sword.contains("minecraft:diamond_sword"));
        String pick = Files.readString(res.resolve("data/earth_forging/recipe/damascus_war_pick.json"));
        assertTrue(pick.contains("earth_forging:damascus_war_pick"));
        assertTrue(Files.exists(res.resolve("assets/earth_forging/textures/item/damascus_longsword.png")));
        assertTrue(Files.exists(res.resolve("assets/earth_forging/textures/item/damascus_war_pick.png")));
    }
}

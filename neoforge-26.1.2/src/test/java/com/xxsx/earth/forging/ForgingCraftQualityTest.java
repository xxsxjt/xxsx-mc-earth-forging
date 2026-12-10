package com.xxsx.earth.forging;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;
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
    }
}

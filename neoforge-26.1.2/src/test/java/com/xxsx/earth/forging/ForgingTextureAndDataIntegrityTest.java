package com.xxsx.earth.forging;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

class ForgingTextureAndDataIntegrityTest {

    @Test
    void allBlockTexturesAreStrictly16x16() throws IOException {
        Path blockTexDir = Path.of("src/main/resources/assets/earth_forging/textures/block");
        assertTrue(Files.isDirectory(blockTexDir));
        List<Path> pngs;
        try (var stream = Files.list(blockTexDir)) {
            pngs = stream.filter(p -> p.toString().endsWith(".png")).toList();
        }
        assertFalse(pngs.isEmpty(), "Must ship block textures");
        for (Path png : pngs) {
            BufferedImage img = ImageIO.read(png.toFile());
            assertNotNull(img, "Unreadable PNG: " + png);
            assertEquals(16, img.getWidth(), "Block texture width must be 16: " + png.getFileName());
            assertEquals(16, img.getHeight(), "Block texture height must be 16: " + png.getFileName());
        }
    }

    @Test
    void allItemDefinitionsAndRecipesAndLoreNodesExist() throws IOException {
        Path res = Path.of("src/main/resources");
        for (String id : List.of("forge_hearth", "quench_trough", "forging_hammer", "smithing_tongs", "whetstone", "alloy_billet")) {
            assertTrue(Files.exists(res.resolve("assets/earth_forging/items/" + id + ".json")), "Missing MC 26.1.2 item def: " + id);
            assertTrue(Files.exists(res.resolve("data/earth_forging/recipe/" + id + ".json")), "Missing recipe: " + id);
        }
        assertTrue(Files.exists(res.resolve("data/earth_forging/earth_lore/discipline/frg.json")));
        try (var nodes = Files.list(res.resolve("data/earth_forging/earth_lore/knowledge_node/frg"))) {
            assertEquals(6, nodes.filter(p -> p.toString().endsWith(".json")).count());
        }
        assertFalse(Files.exists(Path.of("src/main/java/org/anti_ad")), "Zero IPN packaging law");
    }
}

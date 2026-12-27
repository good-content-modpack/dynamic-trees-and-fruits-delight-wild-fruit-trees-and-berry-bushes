package com.goodcontent.wildfruittrees;

import org.junit.jupiter.api.Test;
import javax.imageio.ImageIO;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class LandmarkTest {
    @Test void exactBarkAndSizeBoundary() throws Exception {
        var images = new HashSet<String>();
        for (String key : List.of("apple", "pear", "orange", "peach", "lychee", "hawberry", "persimmon",
                "mangosteen", "bayberry", "fig", "kiwi", "durian", "mango")) {
            String id = key.equals("apple") ? "dynamictrees:apple_oak" : "dtfruitsdelight:" + key;
            assertEquals(key, WildFruitPolicy.landmarkBark(id));
            for (int radius = 2; radius <= 8; radius++)
                assertEquals(Math.max(5, radius), WildFruitPolicy.generationRadius(id, radius));
            try (var stream = getClass().getResourceAsStream("/assets/wild_fruit_trees/textures/block/bark/" + key + ".png")) {
                assertNotNull(stream, key);
                var image = ImageIO.read(stream);
                assertEquals(16, image.getWidth());
                assertEquals(16, image.getHeight());
                int[] pixels = image.getRGB(0, 0, 16, 16, null, 0, 16);
                assertTrue(Arrays.stream(pixels).allMatch(pixel -> pixel >>> 24 == 255));
                assertTrue(images.add(Arrays.toString(pixels)), key);
            }
        }
        for (String id : List.of("dynamictrees:oak", "dynamictrees:spruce", "dynamictrees:birch", "dynamictrees:jungle",
                "other:pear", WildFruitPolicy.ANCIENT, WildFruitPolicy.COCONUT, WildFruitPolicy.SAGUARO,
                WildFruitPolicy.CRYSTAL, WildFruitPolicy.GOLDEN_OAK)) {
            assertNull(WildFruitPolicy.landmarkBark(id));
            assertEquals(2, WildFruitPolicy.generationRadius(id, 2));
        }
    }
}

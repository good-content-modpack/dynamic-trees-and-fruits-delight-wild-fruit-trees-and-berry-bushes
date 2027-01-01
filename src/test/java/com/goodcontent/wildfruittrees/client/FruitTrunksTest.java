package com.goodcontent.wildfruittrees.client;

import com.goodcontent.wildfruittrees.WildFruitPolicy;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FruitTrunksTest {
    private JsonObject json(String path) throws IOException {
        try (var stream = getClass().getResourceAsStream(path)) {
            assertNotNull(stream, path);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @Test void teleportsCannotLeaveStaleBarkBecauseEachBranchOwnsItsModel() throws IOException {
        assertNull(getClass().getResource("FruitTrunks.class"));
        assertNull(getClass().getResource("FruitBarkModel.class"));
        for (String name : WildFruitPolicy.ENERGY.keySet()) {
            String branch = name + "_branch";
            String base = "/assets/wild_fruit_trees/";
            var state = json(base + "blockstates/" + branch + ".json");
            assertEquals("wild_fruit_trees:block/" + branch,
                    state.getAsJsonObject("variants").getAsJsonObject("").get("model").getAsString());
            var model = json(base + "models/block/" + branch + ".json");
            assertEquals("dynamictrees:branch", model.get("loader").getAsString());
            assertEquals("wild_fruit_trees:block/bark/" + name, model.getAsJsonObject("textures").get("bark").getAsString());
            assertEquals("forge:none", json("/data/fruitsdelight/forge/biome_modifier/" + name + ".json").get("type").getAsString());
        }
    }
}

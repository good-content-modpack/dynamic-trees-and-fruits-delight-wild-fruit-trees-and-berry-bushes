package com.goodcontent.wildfruittrees;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import org.junit.jupiter.api.Test;

class WildBushFieldCodecTest {
    @Test void rejectsInvalidSyntaxWithoutRequiringAnInstalledRegistryEntry() {
        var json = new JsonObject();
        json.addProperty("block", "example:Bad Name");
        assertTrue(WildBushField.Config.CODEC.parse(JsonOps.INSTANCE, json).error().isPresent());
        json.addProperty("block", "missing_mod:absent_bush");
        var decoded = WildBushField.Config.CODEC.parse(JsonOps.INSTANCE, json).result().orElseThrow();
        assertEquals("missing_mod:absent_bush", decoded.block().toString());
        assertEquals(json, WildBushField.Config.CODEC.encodeStart(JsonOps.INSTANCE, decoded).result().orElseThrow());
    }
}

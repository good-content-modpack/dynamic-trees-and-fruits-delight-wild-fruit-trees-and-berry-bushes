package com.goodcontent.wildfruittrees.gametest;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;

/** Pure diagnostic totals; no native lighting or Minecraft execution. */
public final class LightPublicationSessionSelfTest {
    public static void main(String[] args) {
        var output = new ByteArrayOutputStream();
        var previous = System.out;
        System.setProperty("wild_fruit_trees.growthDiagnostics", "true");
        try {
            System.setOut(new PrintStream(output, true, StandardCharsets.UTF_8));
            OriginalLightTrace.begin("orange", 0);
            Object stale = OriginalLightTrace.publicationToken();
            if (stale == null) throw new AssertionError("missing first session");
            OriginalLightTrace.finish();
            output.reset();
            OriginalLightTrace.begin("orange", 1);
            Object current = OriginalLightTrace.publicationToken();
            if (current == null || current == stale) throw new AssertionError("missing replacement session");
            OriginalLightTrace.published(stale, 1111);
            OriginalLightTrace.published(current, 2222);
            OriginalLightTrace.finish();
            String report = output.toString(StandardCharsets.UTF_8);
            if (!report.contains("observedPublications=1") || report.contains("identity=1111"))
                throw new AssertionError("stale worker attached to replacement: " + report);
        } finally { System.setOut(previous); }
        System.out.println("Stale publication session rejected; current session recorded once");
    }
}

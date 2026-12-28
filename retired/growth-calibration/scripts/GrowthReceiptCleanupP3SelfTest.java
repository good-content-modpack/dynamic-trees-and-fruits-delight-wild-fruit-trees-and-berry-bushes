package com.goodcontent.wildfruittrees.gametest;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;

/** Pure retired terminal/resource controls. No callback enters a world. */
public final class GrowthReceiptCleanupP3SelfTest {
    public static void main(String[] args) throws Throwable {
        final var write = new IllegalStateException("synthetic terminal write/force failure");
        Path directory = Path.of(args[0]).toAbsolutePath().normalize();
        Files.createDirectories(directory);
        Path receipt = directory.resolve("partial.jsonl");
        var handle = FileChannel.open(receipt,StandardOpenOption.CREATE_NEW,StandardOpenOption.WRITE);
        try {
            GrowthOwnedResources.finishAndClose(handle, () -> { throw write; });
            throw new AssertionError("terminal error swallowed");
        } catch (IllegalStateException caught) { check(caught==write && !handle.isOpen() && Files.isRegularFile(receipt)); }
        var closed = new IOException("close failed");
        try {
            GrowthOwnedResources.finishAndClose(() -> { throw closed; }, () -> { throw write; });
            throw new AssertionError("missing resource error");
        } catch (IllegalStateException caught) { check(caught==write && List.of(caught.getSuppressed()).contains(closed)); }
        try {
            GrowthOwnedResources.finishAndClose(() -> { throw write; }, () -> { throw write; });
            throw new AssertionError("missing identical error");
        } catch (IllegalStateException caught) { check(caught==write); }

        var steps = new ArrayList<String>();
        var daylight = new IllegalStateException("daylight setter failed");
        var thunder = new IllegalStateException("thunder setter failed");
        Throwable failure = GrowthOwnedResources.attemptAll(
            () -> { steps.add("daylight"); throw daylight; }, () -> steps.add("weather"), () -> steps.add("time"),
            () -> { steps.add("thunder"); throw thunder; }, () -> steps.add("sky"));
        check(steps.equals(List.of("daylight","weather","time","thunder","sky")));
        check(failure==daylight && List.of(failure.getSuppressed()).equals(List.of(thunder)));

        var root = new GrowthPulseMetrics.RootTicks();
        root.control(root::blocked);
        check(root.natural()==0);
        try { root.control(() -> { root.blocked(); throw write; }); }
        catch (IllegalStateException caught) { check(caught==write); }
        root.blocked();
        check(root.natural()==1 && new GrowthPulseMetrics.RootTicks().natural()==0);
        System.out.println("Terminal closure, independent restoration, and separate control/natural metrics passed");
    }
    private static void check(boolean yes) { if (!yes) throw new AssertionError(); }
}

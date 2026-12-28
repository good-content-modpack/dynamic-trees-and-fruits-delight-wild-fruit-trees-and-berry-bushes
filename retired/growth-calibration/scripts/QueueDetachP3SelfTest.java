package com.goodcontent.wildfruittrees.gametest.queueproof;

import java.io.DataInputStream;
import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;

/** Authored detached snapshots only; no native callbacks, worlds, or fence claims. */
public final class QueueDetachP3SelfTest {
    public static void main(String[] args) throws Exception {
        if (args[0].equals("races")) {
            concurrentDuplicateInvalidation();
            return;
        }
        Path attempt = Path.of(args[1]).toAbsolutePath().resolve(UUID.randomUUID().toString());
        Files.createDirectories(attempt);
        System.setProperty("user.dir", attempt.toString());
        var binding = new Properties();
        binding.setProperty("nonce", attempt.getFileName().toString());
        binding.setProperty("attemptDirectory", attempt.toString());
        for (String key : new String[]{"sourceCommit", "classHashSetSha256", "sdkSha256", "profile"}) binding.setProperty(key,"authored control");
        QueueProofLedgerEngine.boot(binding);
        var s = QueueProofLedgerEngine.active;
        for (int i = 0; i < 6; i++) QueueProofLedgerEngine.completed();
        boolean queued = args[0].equals("queued"), gap = args[0].equals("gap");
        if (queued) {
            QueueProofLedgerEngine.callbackSent(37,0,0);
            QueueProofLedgerEngine.callbackSent(38,0,0);
            QueueProofLedgerEngine.callback(38,false);
        }
        if (gap) {
            int slot = s.reserve(s.sequence,QueueProofLedgerEngine.LIMIT);
            s.records[slot * 8] = 9876; // partial writer that cannot be counted as committed
        }
        QueueProofLedgerEngine.flush(false);
        var metadata = new Properties();
        try (var in = new DataInputStream(Files.newInputStream(attempt.resolve("light-queue-proof/pipeline-v1.wftq")))) {
            require(in.readLong() == 0x5746545150523031L,"magic");
            metadata.load(new ByteArrayInputStream(in.readNBytes(in.readInt())));
            require("true".equals(metadata.getProperty("incomplete")) && "false".equals(metadata.getProperty("globalDrainProven")),"non-global boundary");
            require(Boolean.toString(queued || gap).equals(metadata.getProperty("conditionalTraceIncomplete")),"conditional detach preflight");
            require(Boolean.toString(queued).equals(metadata.getProperty("pendingAtDetach")),"pending state");
            require((queued ? "1" : "0").equals(metadata.getProperty("callbacksQueuedAtDetach")),"queued callbacks");
            require((queued ? "1" : "0").equals(metadata.getProperty("callbacksInFlightAtDetach")),"in-flight callbacks");
            require((gap ? "1" : "0").equals(metadata.getProperty("uncommittedAtDetach")),"snapshot gaps");
            if (gap) {
                require(in.readInt()==1 && in.readInt()==0,"gap commit byte");
                for (int i = 0; i < 8; i++) require(in.readLong()==0,"read from an uncommitted row");
            }
        }
        System.out.println("Detached " + args[0] + " passed; no global ordering proof");
    }

    private static void concurrentDuplicateInvalidation() throws Exception {
        var s = new QueueProofLedgerEngine.Session(new Properties());
        var crossover = new CyclicBarrier(2);
        var pool = Executors.newFixedThreadPool(2);
        try {
            var first = pool.submit(() -> { race(s,crossover,11); return null; });
            var second = pool.submit(() -> { race(s,crossover,12); return null; });
            first.get(); second.get();
        } finally { pool.shutdownNow(); }
        var written = new java.util.HashSet<Long>();
        for (int i = 0; i < QueueProofLedgerEngine.MAP; i++) {
            long key = s.keys.get(i);
            if (key != 0) require(written.add(key) && s.values.get(i)==-1,"a racing duplicate retained valid/shadow provenance");
        }
        require(s.bad.get() && written.size()==512,"duplicated key count");
        for (int i = 1; i <= 512; i++) require(s.lookup(1,i)==0,"duplicate resolves to an id");
        s.register(2,1,25);
        require(s.lookup(2,1)==25,"separate role invalidated");
        System.out.println("512 synchronized duplicate submissions failed closed");
    }

    private static void race(QueueProofLedgerEngine.Session s,CyclicBarrier barrier,int id) throws Exception {
        for(int i=1;i<=512;i++){barrier.await(5,java.util.concurrent.TimeUnit.SECONDS);s.register(1,i,id);}
    }

    private static void require(boolean value,String why){if(!value)throw new AssertionError(why);}
}

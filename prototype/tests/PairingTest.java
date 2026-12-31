package id.couplemood.pairing;

import java.util.concurrent.*;

public class PairingTest {
    static void check(boolean ok, String msg) { if (!ok) throw new AssertionError(msg); }
    public static void main(String... args) throws Exception {
        Pairing.Memory aStore = new Pairing.Memory(), bStore = new Pairing.Memory();
        Pairing a = new Pairing(aStore), b = new Pairing(bStore), c = new Pairing(new Pairing.Memory());
        String invite = a.create();
        String bClaim = b.join(invite), cClaim = c.join(invite);
        check(b.status().equals("Menunggu perangkat pembuat key"), "B waits without A");
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(1);
        Future<String> replyB = pool.submit(() -> { ready.await(); return a.receive(bClaim); });
        Future<String> replyC = pool.submit(() -> { ready.await(); return a.receive(cClaim); });
        ready.countDown();
        String rb = replyB.get(10, TimeUnit.SECONDS), rc = replyC.get(10, TimeUnit.SECONDS);
        pool.shutdown();
        check((rb.startsWith("accept.") ^ rc.startsWith("accept.")), "exactly one concurrent claimant wins");
        boolean bWins = rb.startsWith("accept.");
        Pairing winner = bWins ? b : c, loser = bWins ? c : b;
        String claim = bWins ? bClaim : cClaim;
        loser.receive(bWins ? rc : rb);
        check(loser.status().equals("Key sudah digunakan"), "loser rejected");
        Pairing restarted = new Pairing(aStore);
        check(winner.status().equals("Menunggu perangkat pembuat key"), "lost confirmation leaves winner waiting");
        String confirmation = restarted.receive(claim);
        boolean protectedReply = false;
        try { loser.receive(confirmation); } catch (Exception expected) { protectedReply = true; }
        check(protectedReply && loser.status().equals("Key sudah digunakan"), "winner confirmation bound to winner");
        winner.receive(confirmation);
        check(winner.connected() && restarted.connected(), "retry completes after restart");
        String message = restarted.probe("mood uji");
        winner.receive(message);
        check("mood uji".equals(winner.lastProbe()), "winner reads probe");
        restarted.receive(winner.probe("reaction uji"));
        check("reaction uji".equals(restarted.lastProbe()), "bidirectional session");
        try { loser.receive(message); } catch (Exception expected) { }
        check(loser.lastProbe().isEmpty() && !loser.connected(), "third device cannot read");
        try { restarted.receive(message); } catch (Exception expected) { }
        check("reaction uji".equals(restarted.lastProbe()), "reflection rejected");
        String peerMessage = winner.probe("pesan diubah");
        String[] tampered = peerMessage.split("\\.");
        byte[] ciphertext = Pairing.decode(tampered[3]); ciphertext[0] ^= 1;
        tampered[3] = Pairing.encode(ciphertext);
        try { restarted.receive(String.join(".", tampered)); } catch (Exception expected) { }
        check("reaction uji".equals(restarted.lastProbe()), "tampering rejected");
        winner.clear(); restarted.clear();
        String newInvite = restarted.create();
        boolean retired = false;
        try { restarted.receive(claim); } catch (Exception expected) { retired = true; }
        check(retired && !newInvite.equals(invite) && !restarted.connected(), "old invitation retired");
        System.out.println("PASS MVP-01: concurrent claims, offline, restart, retry, isolation, and reset");
    }
}

package id.couplemood.pairing;

import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.spec.*;
import java.util.*;
import javax.crypto.*;
import javax.crypto.spec.*;

final class Pairing {
    interface Store {
        Map<String,String> read();
        void write(Map<String,String> values);
    }
    static final class Memory implements Store {
        private Map<String,String> values = Collections.emptyMap();
        public synchronized Map<String,String> read() { return new HashMap<>(values); }
        public synchronized void write(Map<String,String> next) { values = new HashMap<>(next); }
    }
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final OAEPParameterSpec OAEP = new OAEPParameterSpec(
        "SHA-256", "MGF1", MGF1ParameterSpec.SHA256, PSource.PSpecified.DEFAULT);
    private final Store store;
    private Map<String,String> state;
    private String lastProbe = "";
    Pairing(Store store) { this.store = store; this.state = store.read(); }

    static String encode(byte[] value) { return Base64.getUrlEncoder().withoutPadding().encodeToString(value); }
    static byte[] decode(String value) { return Base64.getUrlDecoder().decode(value); }
    private static byte[] bytes(String value) { return value.getBytes(StandardCharsets.UTF_8); }
    private static String text(byte[] value) { return new String(value, StandardCharsets.UTF_8); }
    private static byte[] random(int n) { byte[] out = new byte[n]; RANDOM.nextBytes(out); return out; }
    private static KeyPair identity(int size) throws GeneralSecurityException {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(size);
        return generator.generateKeyPair();
    }
    private static PublicKey publicKey(String value) throws GeneralSecurityException {
        return KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(decode(value)));
    }
    private static PrivateKey privateKey(String value) throws GeneralSecurityException {
        return KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(decode(value)));
    }
    private static byte[] rsa(int mode, Key key, byte[] value) throws GeneralSecurityException {
        Cipher cipher = Cipher.getInstance("RSA/ECB/OAEPPadding");
        cipher.init(mode, key, OAEP);
        return cipher.doFinal(value);
    }
    private static byte[] aes(int mode, byte[] key, byte[] nonce, String context, byte[] value)
            throws GeneralSecurityException {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(mode, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, nonce));
        cipher.updateAAD(bytes(context));
        return cipher.doFinal(value);
    }
    private static byte[] hash(byte[] value) throws GeneralSecurityException {
        return MessageDigest.getInstance("SHA-256").digest(value);
    }
    private static byte[] sign(PrivateKey key, String message) throws GeneralSecurityException {
        Signature signature = Signature.getInstance("SHA256withRSA");
        signature.initSign(key); signature.update(bytes(message)); return signature.sign();
    }
    private static void verify(PublicKey key, String message, String signed) throws GeneralSecurityException {
        Signature signature = Signature.getInstance("SHA256withRSA");
        signature.initVerify(key); signature.update(bytes(message));
        if (!signature.verify(decode(signed))) throw invalid();
    }
    private static GeneralSecurityException invalid() { return new GeneralSecurityException("Pesan pairing tidak valid"); }
    private static String[] parts(String value, int count) throws GeneralSecurityException {
        if (value.length() > 8192) throw invalid();
        String[] result = value.split("\\.", -1);
        if (result.length != count) throw invalid();
        for (String item : result) if (item.isEmpty()) throw invalid();
        return result;
    }
    private void save(Map<String,String> next) {
        store.write(next);
        state = next;
    }
    synchronized String create() throws GeneralSecurityException {
        if (!state.isEmpty()) throw invalid();
        KeyPair keys = identity(3072);
        Map<String,String> next = new HashMap<>();
        next.put("role", "A");
        next.put("route", encode(random(16)));
        next.put("secret", encode(random(24)));
        next.put("public", encode(keys.getPublic().getEncoded()));
        next.put("private", encode(keys.getPrivate().getEncoded()));
        save(next);
        return invitation();
    }
    synchronized String invitation() {
        return "A".equals(state.get("role"))
            ? String.join(".", "cmp1", route(), state.get("secret"), state.get("public")) : "";
    }
    synchronized String join(String invite) throws GeneralSecurityException {
        if (!state.isEmpty()) throw invalid();
        String[] p = parts(invite.trim(), 4);
        if (!p[0].equals("cmp1") || !p[1].matches("[A-Za-z0-9_-]{22}") || decode(p[2]).length != 24) throw invalid();
        PublicKey host = publicKey(p[3]);
        if (!(host instanceof java.security.interfaces.RSAPublicKey)
                || ((java.security.interfaces.RSAPublicKey) host).getModulus().bitLength() != 3072) throw invalid();
        KeyPair keys = identity(2048);
        String pub = encode(keys.getPublic().getEncoded());
        // The invitation secret and a digest bind the encrypted proof to this exact public key.
        byte[] proof = bytes(p[1] + "." + p[2] + "." + encode(hash(decode(pub))));
        String claim = String.join(".", "claim", pub, encode(rsa(Cipher.ENCRYPT_MODE, host, proof)));
        Map<String,String> next = new HashMap<>();
        next.put("role", "B");
        next.put("route", p[1]);
        next.put("host", p[3]);
        next.put("public", pub);
        next.put("private", encode(keys.getPrivate().getEncoded()));
        next.put("claim", claim);
        save(next);
        return claim;
    }
    synchronized String route() { return state.getOrDefault("route", ""); }
    synchronized String claim() { return state.getOrDefault("claim", ""); }
    synchronized boolean connected() { return state.containsKey("session"); }
    synchronized String status() {
        if (connected()) return "Terhubung";
        if (state.containsKey("rejected")) return "Key sudah digunakan";
        if ("A".equals(state.get("role"))) return "Menunggu pasangan";
        if ("B".equals(state.get("role"))) return "Menunggu perangkat pembuat key";
        return "Belum terhubung";
    }
    synchronized void clear() { save(new HashMap<>()); lastProbe = ""; }
    synchronized String lastProbe() { return lastProbe; }

    synchronized String receive(String packet) throws GeneralSecurityException {
        if (state.isEmpty()) throw invalid();
        String role = state.get("role");
        if (packet.startsWith("claim.")) {
            if (!role.equals("A")) return "";
            String[] p = parts(packet, 3);
            PublicKey claimant = publicKey(p[1]);
            if (!(claimant instanceof java.security.interfaces.RSAPublicKey)
                    || ((java.security.interfaces.RSAPublicKey) claimant).getModulus().bitLength() != 2048
                    || !encode(claimant.getEncoded()).equals(p[1])) throw invalid();
            String peer = encode(hash(claimant.getEncoded()));
            byte[] proof = rsa(Cipher.DECRYPT_MODE, privateKey(state.get("private")), decode(p[2]));
            if (!MessageDigest.isEqual(proof, bytes(route() + "." + state.get("secret") + "." + peer))) throw invalid();
            if (!connected()) {
                Map<String,String> next = new HashMap<>(state);
                next.put("peer", peer);
                next.put("session", encode(random(32)));
                save(next);
            }
            boolean accepted = state.get("peer").equals(peer);
            String body = accepted
                ? "accept." + peer + "." + encode(rsa(Cipher.ENCRYPT_MODE, claimant, decode(state.get("session"))))
                : "reject." + peer + ".used";
            return body + "." + encode(sign(privateKey(state.get("private")), route() + "." + body));
        }
        if (packet.startsWith("accept.") || packet.startsWith("reject.")) {
            if (!role.equals("B")) return "";
            String[] p = parts(packet, 4);
            if (!encode(hash(decode(state.get("public")))).equals(p[1])) throw invalid();
            verify(publicKey(state.get("host")), route() + "." + String.join(".", p[0],p[1],p[2]), p[3]);
            Map<String,String> next = new HashMap<>(state);
            if (p[0].equals("accept") && !state.containsKey("rejected")) {
                String session = encode(rsa(Cipher.DECRYPT_MODE, privateKey(state.get("private")), decode(p[2])));
                if (connected() && !state.get("session").equals(session)) throw invalid();
                next.put("session", session);
            } else if (!connected()) {
                next.put("rejected", "true");
            }
            save(next);
            return "";
        }
        if (packet.startsWith("probe.")) {
            String[] p = parts(packet, 4);
            if (!connected() || !p[1].equals(role.equals("A") ? "B" : "A")) throw invalid();
            byte[] nonce = decode(p[2]);
            if (nonce.length != 12) throw invalid();
            lastProbe = text(aes(Cipher.DECRYPT_MODE, decode(state.get("session")), nonce,
                route() + ".probe." + p[1], decode(p[3])));
            return "";
        }
        throw invalid();
    }

    synchronized String probe(String message) throws GeneralSecurityException {
        if (!connected() || message.isEmpty() || message.codePointCount(0, message.length()) > 100) throw invalid();
        String role = state.get("role");
        byte[] nonce = random(12);
        return "probe." + role + "." + encode(nonce) + "." + encode(aes(Cipher.ENCRYPT_MODE,
            decode(state.get("session")), nonce, route() + ".probe." + role, bytes(message)));
    }
}

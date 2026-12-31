package id.couplemood.pairing;

import android.app.*;
import android.content.*;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.widget.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;

public final class PairingActivity extends Activity {
    // Share one state owner across Activity recreation in the app process.
    private static Pairing pairing;
    private static final String POLL_CLIENT = UUID.randomUUID().toString();
    private SharedPreferences local;
    private final ExecutorService poller = Executors.newSingleThreadExecutor();
    private final ScheduledExecutorService sender = Executors.newSingleThreadScheduledExecutor();
    private volatile int generation;
    private volatile boolean visible;
    private volatile URL base;
    private EditText relayField, keyField, probeField;
    private TextView status, network, received;
    private Button create, join, copy, retry, reset, send, saveRelay;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        local = getSharedPreferences("prototype", MODE_PRIVATE);
        if (pairing == null) pairing = new Pairing(new Pairing.Store() {
            private final SharedPreferences prefs = getApplicationContext().getSharedPreferences("pairing", MODE_PRIVATE);
            public Map<String,String> read() {
                Map<String,String> result = new HashMap<>();
                for (Map.Entry<String,?> e : prefs.getAll().entrySet()) {
                    if (e.getValue() instanceof String) result.put(e.getKey(), (String)e.getValue());
                }
                return result;
            }
            public void write(Map<String,String> next) {
                SharedPreferences.Editor update = prefs.edit().clear();
                next.forEach(update::putString);
                if (!update.commit()) throw new IllegalStateException("Penyimpanan lokal gagal");
            }
        });
        ScrollView scroll = new ScrollView(this);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        int pad = (int)(20 * getResources().getDisplayMetrics().density);
        body.setPadding(pad, pad, pad, pad);
        scroll.addView(body); setContentView(scroll);
        TextView title = label(body, "Couple Mood • Prototipe pairing");
        title.setTextSize(24);
        label(body, "Gunakan jaringan lokal tepercaya. Biarkan aplikasi A dan calon pasangan terbuka selama pairing.");
        relayField = input(body, "Alamat relay, mis. http://192.168.1.10:8787");
        relayField.setText(local.getString("relay", ""));
        relayField.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        saveRelay = button(body, "Pakai alamat relay", () -> {
            if (configureRelay(true)) restartPolling();
            render();
        });
        status = label(body, "");
        network = label(body, "");
        create = button(body, "Buat Key Pasangan", () -> {
            if (!configured()) return;
            action("Membuat key…", () -> pairing.create(), () -> { restartPolling(); render(); });
        });
        copy = button(body, "Salin Key", () -> {
            String invitation = pairing.invitation();
            if (invitation.isEmpty() || pairing.connected()) return;
            ClipboardManager clipboard = (ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
            ClipData clip = ClipData.newPlainText("Key undangan", invitation);
            if (android.os.Build.VERSION.SDK_INT >= 33) {
                android.os.PersistableBundle extras = new android.os.PersistableBundle();
                extras.putBoolean("android.content.extra.IS_SENSITIVE", true);
                clip.getDescription().setExtras(extras);
            }
            clipboard.setPrimaryClip(clip);
            network.setText("Key disalin. Bagikan hanya ke perangkat yang ingin dihubungkan.");
        });
        keyField = input(body, "Tempel key undangan");
        keyField.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        join = button(body, "Hubungkan Pasangan", () -> {
            if (!configured()) return;
            final String text = keyField.getText().toString();
            if (text.trim().isEmpty()) { keyField.setError("Tempel key terlebih dahulu"); return; }
            action("Menyiapkan permintaan…", () -> pairing.join(text), () -> {
                keyField.setText(""); restartPolling(); render();
            });
        });
        retry = button(body, "Coba lagi sekarang", () -> {
            final URL host = base;
            final String route = pairing.route(), claim = pairing.claim();
            if (host != null && !claim.isEmpty()) sender.execute(() -> postClaim(host, route, claim));
        });
        probeField = input(body, "Pesan uji privat, maksimal 100 karakter");
        send = button(body, "Kirim Pesan Uji", () -> {
            final URL host = base;
            final String route = pairing.route(), text = probeField.getText().toString();
            if (host == null) return;
            action("Mengirim…", () -> {
                int code = post(host, route, pairing.probe(text));
                if (code != 202) throw new IOException("Relay tidak meneruskan pesan");
            }, () -> network.setText("Relay meneruskan pesan. Periksa layar perangkat pasangan."));
        });
        received = label(body, "");
        reset = button(body, "Batalkan atau Putus Pairing", () -> new AlertDialog.Builder(this)
            .setMessage("Key dan sesi di perangkat ini akan dihapus.")
            .setNegativeButton("Kembali", null)
            .setPositiveButton("Putus", (dialog, which) -> action("Membersihkan pairing…", () -> pairing.clear(),
                () -> { restartPolling(); network.setText(""); render(); })).show());
        configureRelay(false);
        render();
    }

    @Override protected void onStart() {
        super.onStart();
        visible = true;
        restartPolling();
        autoRetry = sender.scheduleWithFixedDelay(retryPending, 1, 2, TimeUnit.SECONDS);
    }
    private ScheduledFuture<?> autoRetry;
    private final Runnable retryPending = () -> {
        final URL host = base;
        if (!visible || host == null || !pairing.status().startsWith("Menunggu perangkat")) return;
        postClaim(host, pairing.route(), pairing.claim());
    };
    @Override protected void onStop() {
        visible = false; generation++;
        if (autoRetry != null) autoRetry.cancel(false);
        super.onStop();
    }
    @Override protected void onDestroy() {
        sender.shutdownNow(); poller.shutdownNow();
        super.onDestroy();
    }

    private TextView label(LinearLayout body, String value) {
        TextView v = new TextView(this); v.setTextSize(16); v.setText(value); body.addView(v); return v;
    }
    private EditText input(LinearLayout body, String hint) {
        EditText v = new EditText(this); v.setSingleLine(true); v.setHint(hint); body.addView(v); return v;
    }
    private Button button(LinearLayout body, String value, Runnable click) {
        Button v = new Button(this); v.setText(value); v.setOnClickListener(w -> click.run()); body.addView(v); return v;
    }
    private boolean configureRelay(boolean report) {
        try {
            URL value = new URL(relayField.getText().toString().trim());
            if (!("http".equals(value.getProtocol()) || "https".equals(value.getProtocol()))
                || value.getHost().isEmpty() || value.getUserInfo() != null || value.getQuery() != null
                || value.getRef() != null || !(value.getPath().isEmpty() || value.getPath().equals("/"))) {
                throw new IllegalArgumentException();
            }
            base = value;
            local.edit().putString("relay", value.toString()).apply();
            if (report) network.setText("Alamat relay dipakai.");
            return true;
        } catch (Exception e) {
            if (report) relayField.setError("Gunakan alamat HTTP(S) tanpa path, contoh http://192.168.1.10:8787");
            return false;
        }
    }
    private boolean configured() { return base != null || configureRelay(true); }
    private boolean busy;
    private void render() {
        boolean idle = pairing.route().isEmpty(), connected = pairing.connected();
        status.setText(pairing.status());
        create.setEnabled(!busy && idle); join.setEnabled(!busy && idle);
        copy.setVisibility(!connected && !pairing.invitation().isEmpty() ? View.VISIBLE : View.GONE);
        retry.setVisibility(pairing.status().startsWith("Menunggu perangkat") ? View.VISIBLE : View.GONE);
        reset.setEnabled(!busy && !idle);
        send.setVisibility(connected ? View.VISIBLE : View.GONE);
        send.setEnabled(!busy);
        probeField.setVisibility(connected ? View.VISIBLE : View.GONE);
        received.setText(pairing.lastProbe().isEmpty() ? "" : "Pesan privat diterima: " + pairing.lastProbe());
    }
    private interface Work { void run() throws Exception; }
    private void action(String pending, Work work, Runnable done) {
        if (busy) return;
        busy = true; network.setText(pending); render();
        sender.execute(() -> {
            String failure = null;
            try { work.run(); } catch (Exception e) { failure = e instanceof IOException ?
                "Relay tidak dapat meneruskan pesan. Periksa koneksi dan coba lagi." :
                "Operasi tidak berhasil. Periksa key atau isi pesan dan coba lagi."; }
            String result = failure;
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                busy = false;
                if (result == null) { network.setText(""); done.run(); }
                else network.setText(result);
                render();
            });
        });
    }
    private void restartPolling() {
        int token = ++generation;
        URL host = base;
        String route = pairing.route();
        if (!visible || host == null || route.isEmpty()) return;
        poller.execute(() -> {
            while (visible && token == generation) {
                HttpURLConnection connection = null;
                try {
                    connection = open(host, route);
                    if (connection.getResponseCode() == 200) {
                        String packet;
                        try (InputStream in = connection.getInputStream()) { packet = readPacket(in); }
                        if (visible && token == generation) sender.execute(() -> {
                            if (!visible || token != generation) return;
                            try {
                                String response = pairing.receive(packet);
                                if (!response.isEmpty()) post(host, route, response);
                                runOnUiThread(this::render);
                            } catch (Exception ignored) {
                                // Invalid packets and network losses do not change session UI.
                            }
                        });
                    }
                } catch (Exception ignored) {
                    if (token != generation || !visible) return;
                } finally { if (connection != null) connection.disconnect(); }
                try { Thread.sleep(125); } catch (InterruptedException e) { Thread.currentThread().interrupt(); return; }
            }
        });
    }
    private static HttpURLConnection open(URL base, String route) throws IOException {
        HttpURLConnection connection = (HttpURLConnection)new URL(base, "/" + route).openConnection();
        connection.setConnectTimeout(3500); connection.setReadTimeout(22000);
        connection.setRequestProperty("X-Poll-Client", POLL_CLIENT);
        connection.setInstanceFollowRedirects(false); connection.setUseCaches(false);
        return connection;
    }
    private static String readPacket(InputStream input) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        byte[] block = new byte[1024];
        for (int count; (count = input.read(block)) != -1;) {
            if (bytes.size() + count > 8192) throw new IOException("Pesan terlalu besar");
            bytes.write(block, 0, count);
        }
        return new String(bytes.toByteArray(), StandardCharsets.UTF_8);
    }
    private static int post(URL host, String route, String packet) throws IOException {
        HttpURLConnection connection = open(host, route);
        try {
            connection.setReadTimeout(3500); connection.setRequestMethod("POST"); connection.setDoOutput(true);
            byte[] payload = packet.getBytes(StandardCharsets.UTF_8);
            connection.setFixedLengthStreamingMode(payload.length);
            connection.setRequestProperty("Content-Type", "text/plain; charset=utf-8");
            try (OutputStream output = connection.getOutputStream()) { output.write(payload); }
            return connection.getResponseCode();
        } finally { connection.disconnect(); }
    }
    private void postClaim(URL host, String route, String claim) {
        try { post(host, route, claim); } catch (IOException ignored) { }
    }
}

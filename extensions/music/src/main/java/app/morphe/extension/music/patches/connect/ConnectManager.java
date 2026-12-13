package app.morphe.extension.music.patches.connect;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

import org.json.JSONObject;

import app.morphe.extension.music.patches.jam.IJamBridge;

/**
 * YouTube Music Connect client (remote half).
 * <p>
 * Discovers Pear Desktop hosts on the LAN via UDP {@code connect-announce} broadcasts (port 47409),
 * opens a WebSocket to {@code ws://&lt;host&gt;:&lt;port&gt;/connect}, and sends the shared v1
 * protocol commands to remote-control playback, queue and volume. Incoming state messages are
 * pushed to registered {@link Listener}s for UI rendering.
 * <p>
 * Vice-versa direction (Pear controlling Morphe): isolated in {@link #dispatchIncoming} so the
 * {@code JamBridgeService} binder limitation is explicit — {@code call("connect", ...)} is guarded
 * by {@code Trust.capability} and expects the Jam companion package, so direct control of Morphe
 * from an arbitrary Connect remote is not possible in v1 without a trusted capability channel.
 */
public class ConnectManager {

    private static final String TAG = "ConnectManager";
    private static final int DISCOVER_PORT = 47409;
    private static final int WS_CONNECT_TIMEOUT_MS = 5_000;
    private static final int WS_READ_TIMEOUT_MS = 10_000;

    private final Context context;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final CopyOnWriteArrayList<Listener> listeners = new CopyOnWriteArrayList<>();

    private DatagramSocket discoverSocket;
    private boolean discovering = false;

    private ConnectSocket activeSocket;
    private String connectedDeviceId;
    private String connectedHost;

    /** JamBridge binder for the vice-versa direction (documented limitation, see class javadoc). */
    private IJamBridge jamBridge;
    private ServiceConnection jamConnection;

    public interface Listener {
        void onDeviceFound(String deviceId, String name, String host, int port);
        void onDeviceLost(String deviceId);
        void onConnecting(String host);
        void onConnected(String deviceId);
        void onDisconnected();
        void onError(String message);
        void onState(PlayerState state);
        void onPositionChanged(int position);
        void onVolumeChanged(int volume, boolean muted);
        void onRepeatChanged(String mode);
        void onShuffleChanged(boolean enabled);
        void onVideoChanged(PlayerState.Song song);
    }

    public static class PlayerState {
        public Song song;
        public boolean isPlaying;
        public int position;
        public int volume;
        public boolean muted;
        public String repeat; // "NONE" | "ONE" | "ALL"
        public boolean shuffle;

        public static class Song {
            public String videoId;
            public String title;
            public String artist;
            public String thumbnail;
            public Integer duration;
        }
    }

    public ConnectManager(Context context) {
        this.context = context.getApplicationContext();
    }

    /** Start UDP discovery. Callbacks fire on the main thread. */
    public synchronized void startDiscovery() {
        if (discovering) return;
        discovering = true;
        new Thread(() -> {
            DatagramSocket s = null;
            try {
                s = new DatagramSocket(DISCOVER_PORT);
                s.setBroadcast(true);
                s.setSoTimeout(1000);
                discoverSocket = s;
                byte[] buf = new byte[8192];
                while (discovering) {
                    DatagramPacket p = new DatagramPacket(buf, buf.length);
                    try {
                        s.receive(p);
                    } catch (SocketTimeoutException e) {
                        continue;
                    }
                    String text = new String(p.getData(), 0, p.getLength(), StandardCharsets.UTF_8);
                    JSONObject o = new JSONObject(text);
                    if (!"connect-announce".equals(o.optString("type"))) continue;
                    if (o.optInt("version", 0) != 1) continue;
                    String deviceId = o.optString("deviceId");
                    String name = o.optString("name", "Pear Desktop");
                    int port = o.optInt("port", 26539);
                    String host = p.getAddress().getHostAddress();
                    main.post(() -> {
                        for (Listener l : listeners) l.onDeviceFound(deviceId, name, host, port);
                    });
                }
            } catch (Exception e) {
                Log.e(TAG, "discovery failed", e);
                main.post(() -> {
                    for (Listener l : listeners) l.onError("discovery: " + e.getMessage());
                });
            } finally {
                if (s != null) s.close();
                discoverSocket = null;
            }
        }, "ConnectDiscovery").start();
    }

    public synchronized void stopDiscovery() {
        discovering = false;
        DatagramSocket s = discoverSocket;
        if (s != null) { s.close(); discoverSocket = null; }
    }

    /** Add a listener. */
    public void addListener(Listener l) { listeners.add(l); }
    public void removeListener(Listener l) { listeners.remove(l); }

    /** Currently connected host, or null. */
    public synchronized String connectedHost() { return connectedHost; }

    /** Connect to a discovered host. Replaces any active connection. */
    public synchronized void connect(String deviceId, String host, int port) {
        disconnect();
        connectedHost = host;
        connectedDeviceId = deviceId;
        main.post(() -> {
            for (Listener l : listeners) l.onConnecting(host);
        });
        activeSocket = new ConnectSocket(host, port, new ConnectSocket.Callbacks() {
            @Override public void onOpen() {
                main.post(() -> {
                    for (Listener l : listeners) l.onConnected(deviceId);
                });
                sendHello();
            }
            @Override public void onMessage(String text) {
                dispatchIncoming(text);
            }
            @Override public void onClose() {
                main.post(() -> {
                    connectedHost = null;
                    connectedDeviceId = null;
                    activeSocket = null;
                    for (Listener l : listeners) l.onDisconnected();
                });
            }
            @Override public void onError(String message) {
                main.post(() -> {
                    for (Listener l : listeners) l.onError(message);
                });
            }
        });
        activeSocket.connect();
    }

    public synchronized void disconnect() {
        if (activeSocket != null) {
            activeSocket.close();
            activeSocket = null;
        }
        connectedHost = null;
        connectedDeviceId = null;
    }

    private void sendHello() {
        JSONObject p = new JSONObject();
        try {
            p.put("clientId", UUID.randomUUID().toString());
            p.put("clientName", "Morphe");
            p.put("version", "1.0.0");
        } catch (Exception ignored) {}
        send("hello", p);
    }

    public void sendSnapshot() { send("snapshot", new JSONObject()); }
    public void sendPlay() { send("play", new JSONObject()); }
    public void sendPause() { send("pause", new JSONObject()); }
    public void sendTogglePlay() { send("toggle-play", new JSONObject()); }
    public void sendNext() { send("next", new JSONObject()); }
    public void sendPrevious() { send("previous", new JSONObject()); }
    public void sendMuteUnmute() { send("mute-unmute", new JSONObject()); }
    public void sendSeek(int seconds) { send("seek", arg("seconds", seconds)); }
    public void sendVolume(int volume) { send("volume", arg("volume", volume)); }
    public void sendRepeat(String mode) { send("repeat", arg("mode", mode)); }
    public void sendShuffle(boolean enabled) { send("shuffle", arg("enabled", enabled)); }
    public void sendLike() { send("like", new JSONObject()); }
    public void sendDislike() { send("dislike", new JSONObject()); }
    public void sendAddToQueue(String videoId) { send("add-to-queue", arg("videoId", videoId)); }
    public void sendRemoveFromQueue(int index) { send("remove-from-queue", arg("index", index)); }
    public void sendMoveInQueue(int from, int to) { send("move-in-queue", arg("fromIndex", from).put("toIndex", to)); }
    public void sendSetQueueIndex(int index) { send("set-queue-index", arg("index", index)); }
    public void sendClearQueue() { send("clear-queue", new JSONObject()); }
    public void sendSearch(String query) { send("search", arg("query", query)); }

    private void send(String type, JSONObject payload) {
        if (activeSocket == null) return;
        JSONObject env = new JSONObject();
        try {
            env.put("id", UUID.randomUUID().toString());
            env.put("type", type);
            env.put("payload", payload);
            env.put("ts", System.currentTimeMillis());
        } catch (Exception ignored) {}
        activeSocket.send(env.toString());
    }

    private static JSONObject arg(String k, Object v) {
        try { return new JSONObject().put(k, v); } catch (Exception e) { return new JSONObject(); }
    }

    /** Parse an incoming v1 envelope and dispatch to listeners / JamBridge. */
    private void dispatchIncoming(String text) {
        JSONObject env;
        try { env = new JSONObject(text); } catch (Exception e) {
            Log.w(TAG, "invalid envelope", e); return;
        }
        String type = env.optString("type", null);
        if (type == null) return;
        JSONObject payload = env.optJSONObject("payload");

        switch (type) {
            case "hello-ack":
                connectedDeviceId = payload != null ? payload.optString("deviceId", connectedDeviceId) : connectedDeviceId;
                break;
            case "state":
                main.post(() -> {
                    for (Listener l : listeners) l.onState(parseState(payload));
                });
                break;
            case "player-state-changed":
                main.post(() -> {
                    for (Listener l : listeners) {
                        l.onState(partialState(payload));
                    }
                });
                break;
            case "position-changed":
                main.post(() -> {
                    int pos = payload != null ? payload.optInt("position", 0) : 0;
                    for (Listener l : listeners) l.onPositionChanged(pos);
                });
                break;
            case "volume-changed":
                main.post(() -> {
                    int vol = payload != null ? payload.optInt("volume", 0) : 0;
                    boolean muted = payload != null && payload.optBoolean("muted", false);
                    for (Listener l : listeners) l.onVolumeChanged(vol, muted);
                });
                break;
            case "repeat-changed":
                main.post(() -> {
                    String mode = payload != null ? payload.optString("mode", "NONE") : "NONE";
                    for (Listener l : listeners) l.onRepeatChanged(mode);
                });
                break;
            case "shuffle-changed":
                main.post(() -> {
                    boolean en = payload != null && payload.optBoolean("enabled", false);
                    for (Listener l : listeners) l.onShuffleChanged(en);
                });
                break;
            case "video-changed":
                main.post(() -> {
                    PlayerState.Song song = payload != null ? parseSong(payload.optJSONObject("song")) : null;
                    for (Listener l : listeners) l.onVideoChanged(song);
                });
                break;
            case "error":
                String code = payload != null ? payload.optString("code", "unknown") : "unknown";
                String msg = payload != null ? payload.optString("message", "") : "";
                main.post(() -> {
                    for (Listener l : listeners) l.onError(code + ": " + msg);
                });
                break;
            default:
                // Mutating commands from a Pear host (vice-versa) would be translated to JamBridge
                // calls here. Trust.capability rejects direct binder access from non-companion
                // packages, so this path is documented as a v1 limitation.
                Log.w(TAG, "unsupported incoming type: " + type);
                break;
        }
    }

    private PlayerState parseState(JSONObject p) {
        PlayerState s = new PlayerState();
        if (p == null) return s;
        s.song = parseSong(p.optJSONObject("song"));
        s.isPlaying = p.optBoolean("isPlaying", false);
        s.position = p.optInt("position", 0);
        s.volume = p.optInt("volume", 100);
        s.muted = p.optBoolean("muted", false);
        s.repeat = p.optString("repeat", "NONE");
        s.shuffle = p.optBoolean("shuffle", false);
        return s;
    }

    private PlayerState partialState(JSONObject p) {
        PlayerState s = new PlayerState();
        if (p == null) return s;
        s.isPlaying = p.optBoolean("isPlaying", s.isPlaying);
        s.position = p.optInt("position", s.position);
        return s;
    }

    private PlayerState.Song parseSong(JSONObject p) {
        if (p == null) return null;
        PlayerState.Song s = new PlayerState.Song();
        s.videoId = p.optString("videoId", null);
        s.title = p.optString("title", null);
        s.artist = p.optString("artist", null);
        s.thumbnail = p.optString("thumbnail", null);
        s.duration = p.optInt("duration", -1) < 0 ? null : p.optInt("duration");
        return s;
    }

    /** JamBridge service connection for the vice-versa direction (documented limitation). */
    private void bindJamBridge() {
        if (jamBridge != null) return;
        jamConnection = new ServiceConnection() {
            @Override public void onServiceConnected(ComponentName name, IBinder binder) {
                jamBridge = IJamBridge.Stub.asInterface(binder);
            }
            @Override public void onServiceDisconnected(ComponentName name) {
                jamBridge = null;
            }
        };
        Intent intent = new Intent();
        intent.setComponent(new ComponentName(
                "app.morphe.extension.music",
                "app.morphe.extension.music.patches.jam.JamBridgeService"));
        context.bindService(intent, jamConnection, Context.BIND_AUTO_CREATE);
    }

    /** Unbind JamBridge. */
    public void unbindJamBridge() {
        if (jamConnection != null) {
            try { context.unbindService(jamConnection); } catch (Exception ignored) {}
            jamConnection = null;
        }
        jamBridge = null;
    }

    /** Translate an incoming mutating command to a JamBridge call (vice-versa). May fail if the
     *  Jam companion package / capability is not set — see Trust.capability in JamBridgeService. */
    public boolean dispatchJamCommand(String op, JSONObject payload) {
        if (jamBridge == null) bindJamBridge();
        if (jamBridge == null) {
            Log.w(TAG, "JamBridge unavailable; vice-versa control requires trusted capability");
            return false;
        }
        try {
            String body = ConnectBridge.newRequest(op).toString();
            // merge payload fields into body where applicable
            if (payload != null) {
                java.util.Iterator<String> keys = payload.keys();
                while (keys.hasNext()) {
                    String k = keys.next();
                    body = merge(body, k, payload.opt(k));
                }
            }
            String result = jamBridge.call("connect", body);
            JSONObject res = new JSONObject(result);
            return res.optBoolean("ok", false);
        } catch (Exception e) {
            Log.e(TAG, "jam command failed", e);
            return false;
        }
    }

    private static String merge(String json, String k, Object v) {
        try {
            JSONObject o = new JSONObject(json);
            o.put(k, v);
            return o.toString();
        } catch (Exception e) {
            return json;
        }
    }

    /** Minimal RFC 6455 WebSocket text client (same pattern as DiscordWebSocket). */
    private static class ConnectSocket {
        private final String host;
        private final int port;
        private final Callbacks cb;
        private Socket socket;
        private OutputStream out;
        private BufferedReader in;
        private boolean running;

        ConnectSocket(String host, int port, Callbacks cb) {
            this.host = host; this.port = port; this.cb = cb;
        }

        void connect() {
            new Thread(() -> {
                try {
                    URI uri = new URI("ws://" + host + ":" + port + "/connect");
                    socket = new Socket(uri.getHost(), uri.getPort());
                    socket.setSoTimeout(WS_READ_TIMEOUT_MS);
                    out = socket.getOutputStream();
                    in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));

                    String key = base64(randomBytes(16));
                    StringBuilder req = new StringBuilder();
                    req.append("GET ").append(uri.getPath()).append(" HTTP/1.1\r\n");
                    req.append("Host: ").append(host).append(":").append(port).append("\r\n");
                    req.append("Upgrade: websocket\r\n");
                    req.append("Connection: Upgrade\r\n");
                    req.append("Sec-WebSocket-Key: ").append(key).append("\r\n");
                    req.append("Sec-WebSocket-Version: 13\r\n\r\n");
                    out.write(req.toString().getBytes(StandardCharsets.UTF_8));
                    out.flush();

                    // read handshake response (skip headers)
                    String line;
                    while ((line = in.readLine()) != null && !line.isEmpty()) {
                        // headers
                    }
                    running = true;
                    cb.onOpen();
                    char[] cbuf = new char[8192];
                    StringBuilder frame = new StringBuilder();
                    while (running) {
                        int n = in.read(cbuf);
                        if (n < 0) break;
                        frame.append(cbuf, 0, n);
                        // naive: process complete lines
                        int idx;
                        while ((idx = frame.indexOf("\n")) >= 0) {
                            String msg = frame.substring(0, idx).replace("\r", "");
                            frame.delete(0, idx + 1);
                            if (!msg.isEmpty()) cb.onMessage(msg);
                        }
                    }
                } catch (Exception e) {
                    Log.e(TAG, "websocket error", e);
                    main.post(() -> cb.onError(e.getMessage()));
                } finally {
                    running = false;
                    try { if (in != null) in.close(); } catch (Exception ignored) {}
                    try { if (out != null) out.close(); } catch (Exception ignored) {}
                    try { if (socket != null) socket.close(); } catch (Exception ignored) {}
                    in = null; out = null; socket = null;
                    main.post(cb::onClose);
                }
            }, "ConnectSocket").start();
        }

        void send(String text) {
            if (!running || out == null) return;
            try {
                byte[] payload = text.getBytes(StandardCharsets.UTF_8);
                // RFC 6455 text frame
                out.write(0x81); // FIN + text opcode
                if (payload.length <= 125) {
                    out.write(payload.length);
                } else if (payload.length <= 65535) {
                    out.write(126);
                    out.write((payload.length >>> 8) & 0xFF);
                    out.write(payload.length & 0xFF);
                } else {
                    out.write(127);
                    for (int i = 56; i >= 0; i -= 8) out.write((payload.length >>> i) & 0xFF);
                }
                out.write(payload);
                out.flush();
            } catch (Exception e) {
                Log.e(TAG, "ws send failed", e);
            }
        }

        void close() {
            running = false;
            try { socket.close(); } catch (Exception ignored) {}
        }

        interface Callbacks {
            void onOpen();
            void onMessage(String text);
            void onClose();
            void onError(String message);
        }

        static byte[] randomBytes(int n) {
            byte[] b = new byte[n];
            new java.util.Random().nextBytes(b);
            return b;
        }

        static String base64(byte[] b) {
            return android.util.Base64.encodeToString(b, android.util.Base64.NO_WRAP);
        }
    }
}

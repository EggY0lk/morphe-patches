package app.morphe.ytmconnect.extension.connect;

import app.morphe.ytmconnect.extension.R;
import android.app.Activity;
import android.content.Context;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * YouTube Music Connect remote control UI.
 * <p>
 * Lists discovered Pear Desktop hosts, connects to one, and forwards playback / queue / volume
 * commands over the shared v1 WebSocket protocol. Renders playback state pushed by the host.
 */
public class ConnectActivity extends Activity implements ConnectManager.Listener {

    private ConnectManager manager;

    private List<String> deviceIds = new ArrayList<>();
    private List<String> deviceNames = new ArrayList<>();
    private List<String> deviceHosts = new ArrayList<>();
    private List<Integer> devicePorts = new ArrayList<>();
    private ArrayAdapter<String> adapter;

    private TextView statusView;
    private TextView nowPlayingView;
    private Button scanButton;
    private Button connectButton;
    private Button prevButton, playButton, nextButton, muteButton;
    private SeekBar volumeBar;
    private TextView volumeView;

    private final Handler main = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_connect);

        statusView = findViewById(R.id.connect_status);
        nowPlayingView = findViewById(R.id.connect_now_playing);
        scanButton = findViewById(R.id.connect_scan);
        connectButton = findViewById(R.id.connect_connect);
        prevButton = findViewById(R.id.connect_prev);
        playButton = findViewById(R.id.connect_play);
        nextButton = findViewById(R.id.connect_next);
        muteButton = findViewById(R.id.connect_mute);
        volumeBar = findViewById(R.id.connect_volume);
        volumeView = findViewById(R.id.connect_volume_value);

        adapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, deviceNames);
        ((android.widget.ListView) findViewById(R.id.connect_devices)).setAdapter(adapter);
        ((android.widget.ListView) findViewById(R.id.connect_devices))
                .setOnItemClickListener((parent, view, position, id) -> select(position));

        manager = ConnectManagerHolder.get(getApplication());
        manager.addListener(this);

        scanButton.setOnClickListener(v -> {
            deviceIds.clear(); deviceNames.clear(); deviceHosts.clear(); devicePorts.clear();
            adapter.notifyDataSetChanged();
            statusView.setText(getString(R.string.morphe_music_connect_discovering));
            manager.startDiscovery();
        });

        connectButton.setOnClickListener(v -> {
            if (manager.connectedHost() != null) {
                manager.disconnect();
            } else {
                int pos = ((android.widget.ListView) findViewById(R.id.connect_devices)).getCheckedItemPosition();
                if (pos >= 0) connect(pos);
            }
        });

        prevButton.setOnClickListener(v -> manager.sendPrevious());
        playButton.setOnClickListener(v -> manager.sendTogglePlay());
        nextButton.setOnClickListener(v -> manager.sendNext());
        muteButton.setOnClickListener(v -> manager.sendMuteUnmute());

        volumeBar.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                volumeView.setText(String.valueOf(progress));
                if (fromUser) manager.sendVolume(progress);
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {}
        });

        refreshUI();
    }

    @Override
    protected void onStart() {
        super.onStart();
        refreshUI();
    }

    @Override
    protected void onStop() {
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        if (manager != null) manager.removeListener(this);
        super.onDestroy();
    }

    private void select(int position) {
        ((android.widget.ListView) findViewById(R.id.connect_devices)).setItemChecked(position, true);
        connectButton.setEnabled(true);
        connectButton.setText(position >= 0
                ? getString(R.string.morphe_music_connect_connecting)
                : getString(R.string.morphe_music_connect_connect));
    }

    private void connect(int position) {
        manager.connect(
                deviceIds.get(position),
                deviceHosts.get(position),
                devicePorts.get(position));
    }

    private void refreshUI() {
        boolean connected = manager.connectedHost() != null;
        connectButton.setText(connected
                ? getString(R.string.morphe_music_connect_disconnect)
                : getString(R.string.morphe_music_connect_connect));
        playButton.setEnabled(connected);
        prevButton.setEnabled(connected);
        nextButton.setEnabled(connected);
        muteButton.setEnabled(connected);
        volumeBar.setEnabled(connected);
        if (!connected) statusView.setText(getString(R.string.morphe_music_connect_disconnected));
    }

    // ---- ConnectManager.Listener ----

    @Override
    public void onDeviceFound(String deviceId, String name, String host, int port) {
        deviceIds.add(deviceId);
        deviceNames.add(name);
        deviceHosts.add(host);
        devicePorts.add(port);
        adapter.notifyDataSetChanged();
        statusView.setText(getString(R.string.morphe_music_connect_found, deviceNames.size()));
    }

    @Override
    public void onDeviceLost(String deviceId) {
        int idx = deviceIds.indexOf(deviceId);
        if (idx >= 0) {
            deviceIds.remove(idx); deviceNames.remove(idx);
            deviceHosts.remove(idx); devicePorts.remove(idx);
            adapter.notifyDataSetChanged();
        }
    }

    @Override
    public void onConnecting(String host) {
        statusView.setText(getString(R.string.morphe_music_connect_connecting_to, host));
        connectButton.setEnabled(false);
    }

    @Override
    public void onConnected(String deviceId) {
        statusView.setText(getString(R.string.morphe_music_connect_connected));
        refreshUI();
    }

    @Override
    public void onDisconnected() {
        statusView.setText(getString(R.string.morphe_music_connect_disconnected));
        refreshUI();
    }

    @Override
    public void onError(String message) {
        statusView.setText(message);
    }

    @Override
    public void onState(ConnectManager.PlayerState state) {
        main.post(() -> {
            StringBuilder sb = new StringBuilder();
            if (state.song != null && state.song.title != null) {
                sb.append(state.song.title);
                if (state.song.artist != null) sb.append(" — ").append(state.song.artist);
            } else {
                sb.append(getString(R.string.morphe_music_connect_no_song));
            }
            nowPlayingView.setText(sb);
            statusView.setText(state.isPlaying
                    ? getString(R.string.morphe_music_connect_playing)
                    : getString(R.string.morphe_music_connect_paused));
            volumeBar.setProgress(state.volume);
            volumeView.setText(String.valueOf(state.volume));
            playButton.setText(state.isPlaying ? "Pause" : "Play");
            refreshUI();
        });
    }

    @Override
    public void onPositionChanged(int position) {
        // optional: update a progress seekbar
    }

    @Override
    public void onVolumeChanged(int volume, boolean muted) {
        volumeBar.setProgress(volume);
        volumeView.setText(String.valueOf(volume));
        muteButton.setText(muted ? "Unmute" : "Mute");
    }

    @Override
    public void onRepeatChanged(String mode) {}

    @Override
    public void onShuffleChanged(boolean enabled) {}

    @Override
    public void onVideoChanged(ConnectManager.PlayerState.Song song) {}

    /** Holds a single ConnectManager instance bound to the application context. */
    public static class ConnectManagerHolder {
        private static ConnectManager instance;
        public static ConnectManager get(Context c) {
            if (instance == null) instance = new ConnectManager(c.getApplicationContext());
            return instance;
        }
    }

    /** Entry point called from the patched MusicActivity.onCreate. Starts LAN discovery. */
    public static void install(android.app.Activity activity) {
        ConnectManagerHolder.get(activity.getApplicationContext()).startDiscovery();
    }
}

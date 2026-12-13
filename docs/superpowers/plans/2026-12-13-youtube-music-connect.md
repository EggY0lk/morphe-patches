# YouTube Music Connect (Morphe remote) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add the remote half of "YouTube Music Connect" to Morphe: discover Pear Desktop hosts on the LAN (UDP broadcast), connect over WebSocket using the shared v1 protocol (`docs/connect-protocol.md`, identical copy in pear-devs/pear-desktop), and remote-control playback, queue, and volume — resolving MorpheApp/morphe-patches#3224 together with pear-devs/pear-desktop#4709.

**Architecture:** Morphe-side code lives in `extensions/music/` (compiled into the extension library loaded inside YouTube Music's process), following the existing "Jam queue sharing" patch (`JamBridgeService`, `IJamBridge`, `BridgeProtocol`, `JamUI`, `JamPatch.kt`) and the custom `DiscordWebSocket` client pattern (Android has no built-in WebSocket client). A new patch DSL file declares manifest permissions, settings preference, and initialization.

**Tech Stack:** Java/Kotlin, Android minSdk 26, JSON (org.json), `java.net.DatagramSocket` for discovery, custom WebSocket client (`DiscordWebSocket` pattern), AIDL `IJamBridge` binder to `JamBridgeService`.

**Verification gate:** No Android SDK is available on this machine (`ANDROID_HOME` unset), so the code cannot be compiled or instrument-tested here. Acceptance = careful review against the spec + existing Jam patterns + manifest/string consistency checks; device/emulator build required before release.

---

### Task 1: Settings toggle + strings

**Files:**
- Modify: `extensions/music/src/main/java/app/morphe/extension/music/settings/Settings.java`
- Create: `extensions/music/src/main/res/values/connect.xml` (or add to existing `values/music/strings.xml`)

- [ ] **Step 1: Add setting** — in Settings.java, after the Jam queue sharing block, add:
  `public static final BooleanSetting CONNECT_ENABLED = new BooleanSetting("morphe_music_connect_enabled", FALSE, true);`
- [ ] **Step 2: Add strings** — `morphe_music_connect_enabled` ("YouTube Music Connect"), `morphe_music_connect_discover` ("Discover desktop players"), `morphe_music_connect_remote_control` ("Remote control"), `morphe_music_connect_no_devices` ("No players found"), `morphe_music_connect_connecting` ("Connecting…"), `morphe_music_connect_connected` ("Connected"), `morphe_music_connect_disconnected` ("Disconnected").
- [ ] **Step 3: Commit** `feat(music): add YouTube Music Connect setting and strings`

### Task 2: JamBridge command builder

**Files:**
- Create: `extensions/music/src/main/java/app/morphe/extension/music/patches/connect/ConnectBridge.java`

- [ ] **Step 1: Write `ConnectBridge`** — static helpers building the JSON request bodies JamBridgeService.execute expects (see `JamBridgeService.java`):
  - `hello()` → `{op:"HELLO", id:<uuid>}`
  - `snapshot()` → `{op:"SNAPSHOT", id:<uuid>}`
  - `add(videoId, playNext)` → `{op:"ADD"|"PLAY_NEXT", id, videoId}`
  - `remove(itemId, revision, lane)` → `{op:"REMOVE", id, item, revision, lane?}`
  - `move(itemId, targetId, revision, lane)` → `{op:"MOVE", id, item, target, revision, lane?}`
  - `play(videoId, itemId, playing)` → `{op:"PLAY", id, videoId, item, playing?}`
  - `seek(videoId, position)` → `{op:"SEEK", id, videoId, position}`
  - `skipNext()` / `skipPrevious()` → `{op:"SKIP_NEXT"|"SKIP_PREVIOUS", id}`
  - `error(String)` builder mirroring `JamBridgeService.error`.
  - UUID `id` per request; revision carried from the last snapshot for mutating ops.
- [ ] **Step 2: Commit** `feat(music): add Connect JamBridge command builder`

### Task 3: Connect manager — discovery, WebSocket client, command dispatch

**Files:**
- Create: `extensions/music/src/main/java/app/morphe/extension/music/patches/connect/ConnectManager.java`

- [ ] **Step 1: Write UDP discovery** — `DatagramSocket` bound to port 47409, receive `connect-announce` broadcasts, maintain a `Map<String, AnnouncedDevice>` (deviceId → {name, port, lastSeen}) with 30s TTL; expose `startDiscovery()`/`stopDiscovery()` and a listener callback for device added/removed. (Receives Pear Desktop's v1 announce.)
- [ ] **Step 2: Write WebSocket client** — minimal RFC 6455 text client following `extensions/music/.../discordrpc/DiscordWebSocket.java` pattern (opening handshake, base64 key, frame send/receive, reconnect with backoff). Connect to `ws://<host>:<port>/connect`.
- [ ] **Step 3: Write v1 client→host sender** — methods: `play()`, `pause()`, `togglePlay()`, `next()`, `previous()`, `seek(seconds)`, `setVolume(0-100)`, `setRepeat(mode)`, `setShuffle(bool)`, `like()`, `dislike()`, `muteUnmute()`, `addToQueue(videoId)`, `removeFromQueue(index)`, `moveInQueue(from, to)`, `setQueueIndex(index)`, `clearQueue()`, `sendSnapshotRequest()`, `sendSearch(query)`. Each sends `{id, type, payload, ts}`.
- [ ] **Step 4: Write host→remote command dispatcher** — incoming v1 commands from a Pear host (vice-versa direction): parse envelope, dispatch mutating commands through `JamBridgeService` binder (`call("connect", <ConnectBridge JSON>)`) — `PLAY`/`SEEK`/`SKIP_NEXT`/`SKIP_PREVIOUS`/`ADD`/`PLAY_NEXT`/`REMOVE`/`MOVE`; reply `error` on failure. (Documented as v1 future direction; Pear-as-host is the primary path.)
- [ ] **Step 5: Lifecycle** — `ConnectManager.getInstance(context)`, bind/unbind `JamBridgeService` (explicit intent `app.morphe.extension.music.patches.jam.JamBridgeService` in the app's own package), AIDL `IJamBridge.Stub.asInterface(binder)`.
- [ ] **Step 6: Commit** `feat(music): add Connect manager (discovery, WebSocket, JamBridge dispatch)`

### Task 4: Remote control UI

**Files:**
- Create: `extensions/music/src/main/java/app/morphe/extension/music/patches/connect/ConnectActivity.java`
- Create: `extensions/music/src/main/res/layout/activity_connect.xml`
- Modify: patch DSL to inject settings preference

- [ ] **Step 1: Write layout** — device picker (list of discovered hosts with name), connect/disconnect button, remote controls (play/pause, previous, next, volume seekbar, mute), now-playing line (title/artist), state display.
- [ ] **Step 2: Write `ConnectActivity`** — binds to ConnectManager, lists devices, connects to selected, forwards button clicks to WS sender, renders state messages (`state`, `player-state-changed`, `volume-changed`, `queue-changed`, `video-changed`).
- [ ] **Step 3: Settings entry** — patch `PreferenceScreen.PLAYER` with a SwitchPreference `morphe_music_connect_enabled` (same pattern as `morphe_music_jam_enabled` in JamPatch.kt) and an entry preference launching ConnectActivity.
- [ ] **Step 4: Commit** `feat(music): add Connect remote control UI`

### Task 5: Patch registration (manifest + init)

**Files:**
- Create: `patches/src/main/kotlin/app/morphe/patches/music/interaction/connect/ConnectPatch.kt`

- [ ] **Step 1: Write patch DSL** — name "YouTube Music Connect", description, dependsOn(sharedExtensionPatch, settingsPatch, versionCheckPatch), compatibleWith(COMPATIBILITY_YOUTUBE_MUSIC):
  - `resourceXml("AndroidManifest.xml")`: add `uses-permission android:name="android.permission.INTERNET"`, `ACCESS_WIFI_STATE`, `CHANGE_WIFI_MULTICAST_STATE` if missing; declare service `app.morphe.extension.music.patches.connect.ConnectService`? (ConnectManager is a singleton initialized from an Activity hook, no separate service needed — confirm no manifest component beyond permissions.)
  - Inject `ConnectManager.init(...)` / `ConnectActivity` launch into YouTube Music's MusicActivity.onCreate via `MusicActivityOnCreateFingerprint.method.addInstructions` (same pattern as JamPatch's `EXTENSION_CLASS->install`).
- [ ] **Step 2: Commit** `feat(music): register YouTube Music Connect patch`

### Task 6: Consistency review (substitute for compile)

- [ ] **Step 1:** Review every string reference in Java/Kotlin against `strings.xml` keys.
- [ ] **Step 2:** Review every JamBridge op/payload shape against `JamBridgeService.execute` (op strings, `id` UUID, `item`/`target`/`revision`/`lane`/`videoId`/`position` fields).
- [ ] **Step 3:** Review v1 envelope types against `docs/connect-protocol.md`.
- [ ] **Step 4:** Commit `test(music): Connect protocol consistency review` (or note no tests possible without SDK).

---

**Verification notes:** No Android SDK/NDK locally (`ANDROID_HOME` unset, only adb platform-tools), so `./gradlew` cannot compile the extension/patches. All Java/Kotlin must be written to compile by inspection: match existing package names, imports (`org.json.JSONObject`, `android.net.*`, `app.morphe.extension.music.patches.jam.*`), and the JamBridgeService `call(capability, request)` contract. A real device/emulator build is required before shipping.
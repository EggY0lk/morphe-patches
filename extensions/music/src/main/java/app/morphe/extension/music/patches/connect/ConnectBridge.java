package app.morphe.extension.music.patches.connect;

import java.util.UUID;

/**
 * Builds the JSON request bodies understood by {@code JamBridgeService.execute} for the
 * vice-versa direction (Pear Desktop controlling Morphe). Every request carries a UUID {@code id}
 * and mutating operations carry the last-known {@code revision} so stale commands are rejected.
 * <p>
 * This is intentionally isolated: {@code JamBridgeService.call("connect", ...)} is guarded by
 * {@code Trust.capability} and expects the Jam companion package, so direct binder calls from an
 * arbitrary Connect remote are rejected. This builder is therefore only usable once a trusted
 * capability/channel is established; otherwise the vice-versa path is a documented limitation.
 */
public final class ConnectBridge {

    private ConnectBridge() {
    }

    public static String hello() {
        return newRequest("HELLO");
    }

    public static String snapshot() {
        return newRequest("SNAPSHOT");
    }

    public static String add(String videoId) {
        try {
            return new org.json.JSONObject()
                    .put("op", "ADD")
                    .put("id", UUID.randomUUID().toString())
                    .put("videoId", videoId)
                    .toString();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public static String playNext(String videoId) {
        try {
            return new org.json.JSONObject()
                    .put("op", "PLAY_NEXT")
                    .put("id", UUID.randomUUID().toString())
                    .put("videoId", videoId)
                    .toString();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public static String remove(String itemId, String revision) {
        try {
            return new org.json.JSONObject()
                    .put("op", "REMOVE")
                    .put("id", UUID.randomUUID().toString())
                    .put("item", itemId)
                    .put("revision", revision)
                    .toString();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public static String remove(String itemId, String revision, int lane) {
        try {
            return new org.json.JSONObject()
                    .put("op", "REMOVE")
                    .put("id", UUID.randomUUID().toString())
                    .put("item", itemId)
                    .put("revision", revision)
                    .put("lane", lane)
                    .toString();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public static String move(String itemId, String targetId, String revision) {
        try {
            return new org.json.JSONObject()
                    .put("op", "MOVE")
                    .put("id", UUID.randomUUID().toString())
                    .put("item", itemId)
                    .put("target", targetId)
                    .put("revision", revision)
                    .toString();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public static String move(String itemId, String targetId, String revision, int lane) {
        try {
            return new org.json.JSONObject()
                    .put("op", "MOVE")
                    .put("id", UUID.randomUUID().toString())
                    .put("item", itemId)
                    .put("target", targetId)
                    .put("revision", revision)
                    .put("lane", lane)
                    .toString();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public static String play(String videoId, String itemId) {
        try {
            return new org.json.JSONObject()
                    .put("op", "PLAY")
                    .put("id", UUID.randomUUID().toString())
                    .put("videoId", videoId)
                    .put("item", itemId)
                    .toString();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public static String play(String videoId, String itemId, boolean playing) {
        try {
            return new org.json.JSONObject()
                    .put("op", "PLAY")
                    .put("id", UUID.randomUUID().toString())
                    .put("videoId", videoId)
                    .put("item", itemId)
                    .put("playing", playing)
                    .toString();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public static String seek(String videoId, long position) {
        try {
            return new org.json.JSONObject()
                    .put("op", "SEEK")
                    .put("id", UUID.randomUUID().toString())
                    .put("videoId", videoId)
                    .put("position", position)
                    .toString();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public static String skipNext() {
        return newRequest("SKIP_NEXT");
    }

    public static String skipPrevious() {
        return newRequest("SKIP_PREVIOUS");
    }

    public static String error(String message) {
        try {
            return new org.json.JSONObject()
                    .put("ok", false)
                    .put("error", message == null ? "Native queue operation failed" : message)
                    .toString();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static String newRequest(String op) {
        try {
            return new org.json.JSONObject().put("op", op).put("id", UUID.randomUUID().toString()).toString();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}

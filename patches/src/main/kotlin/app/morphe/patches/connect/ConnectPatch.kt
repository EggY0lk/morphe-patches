package app.morphe.patches.connect

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.patch
import app.morphe.patcher.patch.resourceXml
import app.morphe.patcher.Fingerprint
import app.morphe.patches.connect.shared.Constants.COMPATIBILITY_YOUTUBE_MUSIC

private const val EXTENSION_CLASS = "Lapp/morphe/ytmconnect/extension/connect/ConnectActivity;"

/** Fingerprint for YouTube Music's MusicActivity.onCreate. */
private val musicActivityOnCreateFingerprint = Fingerprint(
    definingClass = "Lcom/google/android/apps/youtube/music/activities/MusicActivity;",
    name = "onCreate",
    returnType = "V",
    parameters = listOf("Landroid/os/Bundle;")
)

/** Adds INTERNET / ACCESS_WIFI_STATE / CHANGE_WIFI_MULTICAST_STATE permissions. */
private val connectResources = patch {
    execute {
        resourceXml("AndroidManifest.xml").use { manifest ->
            val perms = setOf(
                "android.permission.INTERNET",
                "android.permission.ACCESS_WIFI_STATE",
                "android.permission.CHANGE_WIFI_MULTICAST_STATE",
            )
            val existing = manifest.elements("uses-permission")
                    .associateBy { it.attribute("android:name") ?: "" }
            perms.forEach { name ->
                if (!existing.containsKey(name)) {
                    manifest.root.appendChild("uses-permission") {
                        setAttribute("android:name", name)
                    }
                }
            }
        }
    }
}

/** YouTube Music Connect: discover Pear Desktop hosts on LAN and remote-control playback. */
val youTubeMusicConnectPatch = patch(
    name = "YouTube Music Connect",
    description = "Discover Pear Desktop players on the LAN and remote-control playback, queue and volume. " +
            "Requires the YouTube Music Connect host plugin on the desktop.",
) {
    compatibleWith(COMPATIBILITY_YOUTUBE_MUSIC)

    dependsOn(
        connectResources,
    )

    extendWith("extensions/ytmconnect.mpe")

    execute {
        // Hook ConnectManager discovery startup into YouTube Music's MusicActivity.onCreate.
        musicActivityOnCreateFingerprint.method.addInstructions(
            0,
            "invoke-static/range {p0 .. p0}, $EXTENSION_CLASS->install(Landroid/app/Activity;)V",
        )
    }
}

package app.morphe.patches.music.interaction.connect

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.resourceXml
import app.morphe.patcher.patch.patch
import app.morphe.patches.music.misc.extension.sharedExtensionPatch
import app.morphe.patches.music.misc.playservice.versionCheckPatch
import app.morphe.patches.music.misc.settings.PreferenceScreen
import app.morphe.patches.music.misc.settings.settingsPatch
import app.morphe.patches.music.shared.Constants.COMPATIBILITY_YOUTUBE_MUSIC
import app.morphe.patches.music.shared.MusicActivityOnCreateFingerprint
import app.morphe.patches.shared.misc.settings.preference.NonInteractivePreference
import app.morphe.patches.shared.misc.settings.preference.PreferenceScreenPreference
import app.morphe.patches.shared.misc.settings.preference.SwitchPreference
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction

private const val EXTENSION_CLASS = "Lapp/morphe/extension/music/patches/connect/ConnectActivity;"

/** Adds INTERNET / ACCESS_WIFI_STATE / CHANGE_WIFI_MULTICAST_STATE if the patch does not already declare them. */
private val connectResources = patch {
    dependsOn(versionCheckPatch)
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
    dependsOn(
        sharedExtensionPatch,
        settingsPatch,
        connectResources,
        versionCheckPatch,
    )
    compatibleWith(COMPATIBILITY_YOUTUBE_MUSIC)

    execute {
        PreferenceScreen.PLAYER.addPreferences(
            PreferenceScreenPreference(
                key = "morphe_music_connect_probe",
                sorting = PreferenceScreenPreference.Sorting.UNSORTED,
                preferences = setOf(
                    SwitchPreference(key = "morphe_music_connect_enabled", summary = true),
                    NonInteractivePreference(
                        key = "morphe_music_connect_open",
                        tag = "app.morphe.extension.music.patches.connect.ConnectActivity",
                        selectable = true,
                    )
                )
            )
        )

        // Hook ConnectManager discovery startup into YouTube Music's MusicActivity.onCreate.
        // The exact insertion point depends on the target build; the fingerprint below mirrors
        // JamPatch's pattern and must be verified against the actual bytecode before building.
        MusicActivityOnCreateFingerprint.method.addInstructions(
            0,
            "invoke-static/range {p0 .. p0}, $EXTENSION_CLASS->install(Landroid/app/Activity;)V",
        )
    }
}

/**
 * Entry point called from the patched MusicActivity.onCreate. Implementation lives in
 * ConnectActivity.install; referenced above via the EXTENSION_CLASS smali hook.
 */

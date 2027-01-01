// SPDX-License-Identifier: AGPL-3.0
// AC adaptation of Orbis@2700785 AndroidVoiceCallAudioRouting, 2027-01-01.
package me.rerere.rikkahub.ui.pages.chat

import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build

@Suppress("DEPRECATION")
internal class CallRoute(private val audio: AudioManager) {
    private val original = audio.isSpeakerphoneOn
    private var selected = false
    private fun type() = if (Build.VERSION.SDK_INT >= 31) audio.communicationDevice?.type else null
    fun speaker() = runCatching { type()?.let { it == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER } ?: audio.isSpeakerphoneOn }.getOrDefault(false)
    fun headset() = runCatching {
        if (Build.VERSION.SDK_INT >= 31) {
            when (type()) {
                AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET,
                AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_BLE_HEADSET,
                AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> true
                else -> false
            }
        } else !audio.isSpeakerphoneOn && (audio.isWiredHeadsetOn || audio.isBluetoothScoOn)
    }.getOrDefault(false)

    fun select(speaker: Boolean): Boolean = runCatching {
        if (Build.VERSION.SDK_INT >= 31) {
            val target = if (speaker) AudioDeviceInfo.TYPE_BUILTIN_SPEAKER else AudioDeviceInfo.TYPE_BUILTIN_EARPIECE
            if (!speaker && selected) {
                audio.clearCommunicationDevice()
                selected = false
                if (headset()) return@runCatching true
            }
            val device = audio.availableCommunicationDevices.firstOrNull { it.type == target } ?: return@runCatching false
            audio.setCommunicationDevice(device).also { if (it) selected = true }
        } else {
            audio.isSpeakerphoneOn = speaker
            audio.isSpeakerphoneOn == speaker
        }
    }.getOrDefault(false)

    fun close() {
        if (Build.VERSION.SDK_INT >= 31) {
            if (selected) audio.clearCommunicationDevice()
        } else audio.isSpeakerphoneOn = original
    }
}

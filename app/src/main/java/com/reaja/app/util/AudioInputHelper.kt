package com.reaja.app.util

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper

data class MicInfo(
    val label: String,
    val isExternal: Boolean
)

object AudioInputHelper {

    fun detectPreferredMic(context: Context): MicInfo {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val inputs = am.getDevices(AudioManager.GET_DEVICES_INPUTS)
        val external = pickExternalMic(inputs)
        return if (external != null) {
            MicInfo(
                label = external.productName?.toString()?.ifBlank { null } ?: micTypeLabel(external.type),
                isExternal = true
            )
        } else {
            MicInfo(label = "Microfone do celular", isExternal = false)
        }
    }

    /**
     * Prioriza mic USB (ex.: Hollyland Lark M2) / headset com fio quando conectado.
     * CameraX usa a entrada padrao do sistema; setCommunicationDevice ajuda o roteamento.
     */
    fun preferExternalMic(context: Context): MicInfo {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val inputs = am.getDevices(AudioManager.GET_DEVICES_INPUTS)
        val external = pickExternalMic(inputs)

        if (external != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                am.setCommunicationDevice(external)
            } catch (_: Exception) {
                // Alguns dispositivos recusam; o sistema ainda pode rotear sozinho.
            }
        }

        return if (external != null) {
            MicInfo(
                label = external.productName?.toString()?.ifBlank { null } ?: micTypeLabel(external.type),
                isExternal = true
            )
        } else {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                try {
                    am.clearCommunicationDevice()
                } catch (_: Exception) {
                }
            }
            MicInfo(label = "Microfone do celular", isExternal = false)
        }
    }

    fun clearPreferredMic(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        try {
            am.clearCommunicationDevice()
        } catch (_: Exception) {
        }
    }

    fun registerDeviceCallback(
        context: Context,
        onChanged: () -> Unit
    ): AudioDeviceCallback {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val callback = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
                onChanged()
            }

            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
                onChanged()
            }
        }
        am.registerAudioDeviceCallback(callback, Handler(Looper.getMainLooper()))
        return callback
    }

    fun unregisterDeviceCallback(context: Context, callback: AudioDeviceCallback?) {
        if (callback == null) return
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        am.unregisterAudioDeviceCallback(callback)
    }

    private fun pickExternalMic(inputs: Array<AudioDeviceInfo>): AudioDeviceInfo? {
        return inputs
            .filter { it.isSource }
            .filter { isExternalMicType(it.type) }
            .sortedByDescending { priority(it.type) }
            .firstOrNull()
    }

    private fun isExternalMicType(type: Int): Boolean {
        return when (type) {
            AudioDeviceInfo.TYPE_USB_DEVICE,
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_USB_ACCESSORY,
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
            AudioDeviceInfo.TYPE_BLE_HEADSET -> true
            else -> false
        }
    }

    private fun priority(type: Int): Int {
        return when (type) {
            AudioDeviceInfo.TYPE_USB_DEVICE,
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_USB_ACCESSORY -> 3
            AudioDeviceInfo.TYPE_WIRED_HEADSET -> 2
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
            AudioDeviceInfo.TYPE_BLE_HEADSET -> 1
            else -> 0
        }
    }

    private fun micTypeLabel(type: Int): String {
        return when (type) {
            AudioDeviceInfo.TYPE_USB_DEVICE,
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_USB_ACCESSORY -> "Mic USB"
            AudioDeviceInfo.TYPE_WIRED_HEADSET -> "Mic headset"
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
            AudioDeviceInfo.TYPE_BLE_HEADSET -> "Mic Bluetooth"
            else -> "Mic externo"
        }
    }
}

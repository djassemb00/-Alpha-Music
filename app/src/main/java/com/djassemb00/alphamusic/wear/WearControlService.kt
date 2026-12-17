package com.djassemb00.alphamusic.wear

import android.os.Handler
import android.os.Looper
import com.djassemb00.alphamusic.AlphaMusicApp
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService

/**
 * Receives control messages from the watch (R32) and drives the phone's
 * player on the main thread. The watch itself never plays audio.
 */
class WearControlService : WearableListenerService() {

    override fun onMessageReceived(message: MessageEvent) {
        if (message.path != "/alpha/control") return
        val controller = (application as AlphaMusicApp).container.playerController
        val action = String(message.data, Charsets.UTF_8)
        Handler(Looper.getMainLooper()).post {
            when (action) {
                "toggle" -> controller.playPause()
                "next" -> controller.next()
                "prev" -> controller.previous()
            }
        }
    }
}

package com.djassemb00.alphamusic.wear

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.google.android.gms.wearable.DataClient
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.Wearable

/**
 * Wear OS remote for Alpha Music (R32): shows the now-playing state
 * pushed by the phone and sends play/pause/prev/next messages back.
 * Playback itself always runs on the phone.
 */
class MainActivity : Activity(), DataClient.OnDataChangedListener {

    private lateinit var titleView: TextView
    private lateinit var artistView: TextView
    private lateinit var statusView: TextView
    private lateinit var playPause: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        titleView = TextView(this).apply {
            text = "Alpha Music"
            textSize = 17f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
        }
        artistView = TextView(this).apply {
            textSize = 13f
            gravity = Gravity.CENTER
            setTextColor(Color.LTGRAY)
        }
        statusView = TextView(this).apply {
            textSize = 12f
            gravity = Gravity.CENTER
            setTextColor(Color.GRAY)
        }
        playPause = Button(this).apply {
            text = "▶"
            textSize = 22f
        }
        val prev = Button(this).apply {
            text = "⏮"
            textSize = 18f
        }
        val next = Button(this).apply {
            text = "⏭"
            textSize = 18f
        }

        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            addView(prev)
            addView(
                playPause,
                LinearLayout.LayoutParams(
                    0,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    1f,
                ),
            )
            addView(next)
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(24, 40, 24, 24)
            addView(titleView)
            addView(artistView)
            addView(controls)
            addView(statusView)
        }
        setContentView(root)

        playPause.setOnClickListener { send("toggle") }
        prev.setOnClickListener { send("prev") }
        next.setOnClickListener { send("next") }

        refreshStatus()
    }

    override fun onStart() {
        super.onStart()
        Wearable.getDataClient(this).addListener(this)
        refreshStatus()
    }

    override fun onStop() {
        Wearable.getDataClient(this).removeListener(this)
        super.onStop()
    }

    override fun onDataChanged(events: DataEventBuffer) {
        events.forEach { event ->
            val item = event.dataItem ?: return@forEach
            val path = item.uri?.path
            if (event.type == DataEvent.TYPE_CHANGED && path == STATE_PATH) {
                val map = com.google.android.gms.wearable.DataMapItem
                    .fromDataItem(item).dataMap
                val playing = map.getBoolean("p", false)
                val title = map.getString("t")?.toString().orEmpty()
                val artist = map.getString("a")?.toString().orEmpty()
                runOnUiThread {
                    titleView.text = title.ifBlank { "—" }
                    artistView.text = artist
                    playPause.text = if (playing) "⏸" else "▶"
                }
            }
        }
    }

    private fun refreshStatus() {
        Wearable.getNodeClient(this).connectedNodes.addOnSuccessListener { nodes ->
            runOnUiThread {
                statusView.text = if (nodes.isEmpty()) "الهاتف غير متصل" else ""
            }
        }
    }

    private fun send(action: String) {
        Wearable.getNodeClient(this).connectedNodes.addOnSuccessListener { nodes ->
            if (nodes.isEmpty()) {
                runOnUiThread { statusView.text = "الهاتف غير متصل" }
                return@addOnSuccessListener
            }
            Wearable.getMessageClient(this)
                .sendMessage(nodes[0].id, CONTROL_PATH, action.toByteArray())
                .addOnFailureListener {
                    runOnUiThread { statusView.text = "تعذّر الإرسال" }
                }
        }
    }

    private companion object {
        const val STATE_PATH = "/alpha/state"
        const val CONTROL_PATH = "/alpha/control"
    }
}

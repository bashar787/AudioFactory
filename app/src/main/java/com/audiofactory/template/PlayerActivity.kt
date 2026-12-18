package com.audiofactory.template

import android.app.Activity
import android.media.MediaPlayer
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import java.io.File

class PlayerActivity : Activity() {
    private var mp: MediaPlayer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.layoutDirection = View.LAYOUT_DIRECTION_LTR
        root.setPadding(48, 48, 48, 48)
        val info = TextView(this)
        info.textSize = 17f
        val btn = Button(this)
        btn.text = "Play"
        btn.isEnabled = false
        root.addView(info)
        root.addView(btn)
        setContentView(root)

        val cfg = try {
            assets.open("config.txt").bufferedReader().readText()
        } catch (e: Exception) {
            "no config: $e"
        }
        val label = applicationInfo.loadLabel(packageManager)
        var text = "GENERATED APP\n\nPackage: $packageName\nLabel: $label\n\n$cfg\n\n"

        try {
            var how = "asset file descriptor"
            var p = MediaPlayer()
            try {
                assets.openFd("audio/track.mp3").use { fd ->
                    p.setDataSource(fd.fileDescriptor, fd.startOffset, fd.length)
                }
            } catch (e: Exception) {
                p.release()
                p = MediaPlayer()
                how = "copied to cache (fd failed: $e)"
                val f = File(cacheDir, "track.mp3")
                if (!f.exists()) {
                    assets.open("audio/track.mp3").use { i ->
                        f.outputStream().use { o -> i.copyTo(o) }
                    }
                }
                p.setDataSource(f.absolutePath)
            }
            p.prepare()
            mp = p
            val sec = p.duration / 1000
            text += "Audio loaded via: $how\nDuration: ${sec / 60}:${"%02d".format(sec % 60)}\n\nTip: turn on airplane mode, then press Play."
            btn.isEnabled = true
            btn.setOnClickListener {
                if (p.isPlaying) {
                    p.pause()
                    btn.text = "Play"
                } else {
                    p.start()
                    btn.text = "Pause"
                }
            }
            p.setOnCompletionListener { btn.text = "Play" }
        } catch (e: Exception) {
            text += "AUDIO FAILED: $e"
        }
        info.text = text
    }

    override fun onDestroy() {
        mp?.release()
        super.onDestroy()
    }
}

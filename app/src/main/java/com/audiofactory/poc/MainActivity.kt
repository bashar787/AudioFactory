package com.audiofactory.poc

import android.app.Activity
import android.app.ActivityManager
import android.media.MediaCodecList
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.ScrollView
import android.widget.TextView

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val mem = ActivityManager.MemoryInfo()
        (getSystemService(ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(mem)
        val codecs = MediaCodecList(MediaCodecList.ALL_CODECS).codecInfos

        fun line(label: String, mime: String, enc: Boolean): String {
            val names = codecs
                .filter { c -> c.isEncoder == enc && c.supportedTypes.any { it.equals(mime, true) } }
                .map { it.name }
            return label + ": " + (if (names.isEmpty()) "NO" else "YES " + names.first())
        }

        val report = listOf(
            "Audio App Factory - Phase 0.1",
            "Model: ${Build.MANUFACTURER} ${Build.MODEL}",
            "Android: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})",
            "ABIs: ${Build.SUPPORTED_ABIS.joinToString()}",
            "RAM: ${mem.totalMem / 1048576} MB",
            line("AAC encoder", "audio/mp4a-latm", true),
            line("Opus encoder", "audio/opus", true),
            line("Opus decoder", "audio/opus", false),
            line("MP3 decoder", "audio/mpeg", false),
            line("FLAC encoder", "audio/flac", true),
            line("FLAC decoder", "audio/flac", false)
        ).joinToString("\n\n")

        val tv = TextView(this)
        tv.text = report
        tv.textSize = 18f
        tv.layoutDirection = View.LAYOUT_DIRECTION_LTR
        tv.setPadding(48, 160, 48, 48)
        val sv = ScrollView(this)
        sv.addView(tv)
        setContentView(sv)
    }
}

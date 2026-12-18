package com.audiofactory.template

import android.app.Activity
import android.os.Bundle
import android.view.View
import android.widget.ScrollView
import android.widget.TextView

class PlayerActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val cfg = try {
            assets.open("config.txt").bufferedReader().readText()
        } catch (e: Exception) {
            "no config: $e"
        }
        val label = applicationInfo.loadLabel(packageManager)
        val tv = TextView(this)
        tv.text = "GENERATED APP\n\nPackage: $packageName\nLabel: $label\n\nconfig.txt:\n$cfg"
        tv.textSize = 18f
        tv.layoutDirection = View.LAYOUT_DIRECTION_LTR
        tv.setPadding(48, 48, 48, 48)
        val sv = ScrollView(this)
        sv.addView(tv)
        setContentView(sv)
    }
}

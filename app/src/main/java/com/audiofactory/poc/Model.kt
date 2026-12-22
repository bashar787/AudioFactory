package com.audiofactory.poc

import java.io.File
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

fun uuid8(): String = UUID.randomUUID().toString().substring(0, 8)

class Cat(var id: String, var name: String, var desc: String = "", var cover: String = "")

class Trk(
    var id: String,
    var title: String,
    var artist: String,
    var cat: String,
    var file: String,
    var cover: String,
    var durMs: Long,
    var size: Long,
    var orig: String
)

class Dsg {
    var catStyle = "list"
    var rowSize = "normal"
    var coverShape = "rounded"
    var playBtn = "circle"
    var showMini = true
    var pSpeed = true
    var pSleep = true
    var pShuffle = true
    var pRepeat = true
    var pFav = true
    var pAdd = true
    var order = "all,cats,recent,fav,most,lists"
    var bgAlpha = 0.18

    fun orderList(): List<String> {
        val base = listOf("all", "cats", "recent", "fav", "most", "lists")
        val out = ArrayList<String>()
        for (k in order.split(",")) if (k in base && k !in out) out.add(k)
        for (k in base) if (k !in out) out.add(k)
        return out
    }

    fun toJson(): JSONObject {
        val o = JSONObject()
        o.put("catStyle", catStyle)
        o.put("rowSize", rowSize)
        o.put("coverShape", coverShape)
        o.put("playBtn", playBtn)
        o.put("showMini", showMini)
        o.put("pSpeed", pSpeed)
        o.put("pSleep", pSleep)
        o.put("pShuffle", pShuffle)
        o.put("pRepeat", pRepeat)
        o.put("pFav", pFav)
        o.put("pAdd", pAdd)
        o.put("order", order)
        o.put("bgAlpha", bgAlpha)
        return o
    }

    fun load(o: JSONObject?) {
        if (o == null) return
        catStyle = o.optString("catStyle", catStyle)
        rowSize = o.optString("rowSize", rowSize)
        coverShape = o.optString("coverShape", coverShape)
        playBtn = o.optString("playBtn", playBtn)
        showMini = o.optBoolean("showMini", showMini)
        pSpeed = o.optBoolean("pSpeed", pSpeed)
        pSleep = o.optBoolean("pSleep", pSleep)
        pShuffle = o.optBoolean("pShuffle", pShuffle)
        pRepeat = o.optBoolean("pRepeat", pRepeat)
        pFav = o.optBoolean("pFav", pFav)
        pAdd = o.optBoolean("pAdd", pAdd)
        order = o.optString("order", order)
        bgAlpha = o.optDouble("bgAlpha", bgAlpha)
    }
}

class Proj(val id: String) {
    var appName = ""
    var pkg = ""
    var developer = ""
    var description = ""
    var versionCode = 0
    var lang = "ar"
    var mode = "dark"
    var primary = "#0B6E4F"
    var accent = "#F2C14E"
    var font = "sans"
    var textScale = 1.0
    var corner = 16
    var icon = ""
    var logo = ""
    var background = ""
    var secAll = true
    var secCats = true
    var secRecent = true
    var secFav = true
    var secMost = true
    var

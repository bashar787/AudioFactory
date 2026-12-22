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
    var secLists = true
    var created = 0L
    var modified = 0L
    var builds = 0
    var lastBuild = ""
    val cats = ArrayList<Cat>()
    val tracks = ArrayList<Trk>()

    fun pkgOk(): Boolean = Regex("[a-z][a-z0-9_]*(\\.[a-z][a-z0-9_]*)+").matches(pkg)

    fun toJson(): JSONObject {
        val o = JSONObject()
        o.put("appName", appName)
        o.put("pkg", pkg)
        o.put("developer", developer)
        o.put("description", description)
        o.put("versionCode", versionCode)
        o.put("lang", lang)
        o.put("mode", mode)
        o.put("primary", primary)
        o.put("accent", accent)
        o.put("font", font)
        o.put("textScale", textScale)
        o.put("corner", corner)
        o.put("icon", icon)
        o.put("logo", logo)
        o.put("background", background)
        o.put("secAll", secAll)
        o.put("secCats", secCats)
        o.put("secRecent", secRecent)
        o.put("secFav", secFav)
        o.put("secMost", secMost)
        o.put("secLists", secLists)
        o.put("created", created)
        o.put("modified", modified)
        o.put("builds", builds)
        o.put("lastBuild", lastBuild)
        val ca = JSONArray()
        for (c in cats) {
            val j = JSONObject()
            j.put("id", c.id)
            j.put("name", c.name)
            j.put("desc", c.desc)
            j.put("cover", c.cover)
            ca.put(j)
        }
        o.put("cats", ca)
        val ta = JSONArray()
        for (t in tracks) {
            val j = JSONObject()
            j.put("id", t.id)
            j.put("title", t.title)
            j.put("artist", t.artist)
            j.put("cat", t.cat)
            j.put("file", t.file)
            j.put("cover", t.cover)
            j.put("durMs", t.durMs)
            j.put("size", t.size)
            j.put("orig", t.orig)
            ta.put(j)
        }
        o.put("tracks", ta)
        return o
    }

    private fun asset(rel: String): String = if (rel.isEmpty()) "" else "img/" + File(rel).name

    fun appConfig(): String {
        val o = JSONObject()
        o.put("schema", 1)
        o.put("appName", appName)
        o.put("developer", developer)
        o.put("description", description)
        o.put("lang", lang)
        o.put("rtl", lang == "ar")
        o.put("logo", asset(logo))
        o.put("background", asset(background))
        val th = JSONObject()
        th.put("mode", mode)
        th.put("primary", primary)
        th.put("accent", accent)
        th.put("font", font)
        th.put("textScale", textScale)
        th.put("corner", corner)
        o.put("theme", th)
        val s = JSONObject()
        s.put("all", secAll)
        s.put("cats", secCats)
        s.put("recent", secRecent)
        s.put("fav", secFav)
        s.put("most", secMost)
        s.put("lists", secLists)
        o.put("sections", s)
        val ca = JSONArray()
        for (c in cats) {
            val j = JSONObject()
            j.put("id", c.id)
            j.put("name", c.name)
            j.put("desc", c.desc)
            j.put("cover", asset(c.cover))
            ca.put(j)
        }
        o.put("categories", ca)
        val ta = JSONArray()
        for (t in tracks) {
            val j = JSONObject()
            j.put("id", t.id)
            j.put("title", t.title)
            j.put("artist", t.artist)
            j.put("cat", t.cat)
            j.put("file", "audio/" + File(t.file).name)
            j.put("cover", asset(t.cover))
            j.put("durMs", t.durMs)
            ta.put(j)
        }
        o.put("tracks", ta)
        return o.toString()
    }

    companion object {
        fun fromJson(id: String, o: JSONObject): Proj {
            val p = Proj(id)
            p.appName = o.optString("appName", "")
            p.pkg = o.optString("pkg", "")
            p.developer = o.optString("developer", "")
            p.description = o.optString("description", "")
            p.versionCode = o.optInt("versionCode", 0)
            p.lang = o.optString("lang", "ar")
            p.mode = o.optString("mode", "dark")
            p.primary = o.optString("primary", "#0B6E4F")
            p.accent = o.optString("accent", "#F2C14E")
            p.font = o.optString("font", "sans")
            p.textScale = o.optDouble("textScale", 1.0)
            p.corner = o.optInt("corner", 16)
            p.icon = o.optString("icon", "")
            p.logo = o.optString("logo", "")
            p.background = o.optString("background", "")
            p.secAll = o.optBoolean("secAll", true)
            p.secCats = o.optBoolean("secCats", true)
            p.secRecent = o.optBoolean("secRecent", true)
            p.secFav = o.optBoolean("secFav", true)
            p.secMost = o.optBoolean("secMost", true)
            p.secLists = o.optBoolean("secLists", true)
            p.created = o.optLong("created", 0)
            p.modified = o.optLong("modified", 0)
            p.builds = o.optInt("builds", 0)
            p.lastBuild = o.optString("lastBuild", "")
            val ca = o.optJSONArray("cats")
            if (ca != null) {
                for (i in 0 until ca.length()) {
                    val j = ca.optJSONObject(i) ?: continue
                    p.cats.add(Cat(j.optString("id"), j.optString("name"), j.optString("desc"), j.optString("cover")))
                }
            }
            val ta = o.optJSONArray("tracks")
            if (ta != null) {
                for (i in 0 until ta.length()) {
                    val j = ta.optJSONObject(i) ?: continue
                    p.tracks.add(
                        Trk(
                            j.optString("id"), j.optString("title"), j.optString("artist"), j.optString("cat"),
                            j.optString("file"), j.optString("cover"), j.optLong("durMs"), j.optLong("size"), j.optString("orig")
                        )
                    )
                }
            }
            return p
        }
    }
}

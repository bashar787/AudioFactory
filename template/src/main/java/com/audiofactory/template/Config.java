package com.audiofactory.template;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONObject;

final class Config {
    static final class Cat {
        String id = "", name = "", desc = "", cover = "";
    }

    static final class Track {
        String id = "", title = "", artist = "", cat = "", file = "", cover = "";
        long durMs;
    }

    String appName = "Audio", developer = "", description = "", logo = "", background = "";
    boolean rtl = true, dark = true;
    int primary, accent, bg, surface, text, textSub, corner = 16;
    boolean secAll = true, secCats = true, secRecent = true, secFav = true, secMost = true, secLists = true;
    String catStyle = "list", rowSize = "normal", coverShape = "rounded", playBtn = "circle";
    boolean showMini = true, pSpeed = true, pSleep = true, pShuffle = true, pRepeat = true, pFav = true, pAdd = true;
    float bgAlpha = 0.18f;
    final List<String> order = new ArrayList<>();
    final List<Cat> cats = new ArrayList<>();
    final List<Track> tracks = new ArrayList<>();
    final Map<String, Track> byId = new HashMap<>();
    final Map<String, Cat> catById = new HashMap<>();
    String error = null;

    static String readAsset(Context c, String path) throws Exception {
        InputStream in = c.getAssets().open(path);
        try {
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            return new String(bo.toByteArray(), StandardCharsets.UTF_8);
        } finally {
            in.close();
        }
    }

    private static int col(JSONObject o, String k, String def) {
        try {
            return Color.parseColor(o.optString(k, def));
        } catch (Exception e) {
            return Color.parseColor(def);
        }
    }

    String coverOf(Track t) {
        if (!t.cover.isEmpty()) return t.cover;
        Cat k = catById.get(t.cat);
        if (k != null && !k.cover.isEmpty()) return k.cover;
        return logo.isEmpty() ? null : logo;
    }

    int rowCover() {
        if (rowSize.equals("compact")) return 40;
        if (rowSize.equals("large")) return 64;
        return 48;
    }

    static Config load(Context c) {
        Config g = new Config();
        JSONObject o;
        try {
            o = new JSONObject(readAsset(c, "appconfig.json"));
        } catch (Exception e) {
            g.error = "appconfig.json: " + e;
            o = new JSONObject();
        }
        g.appName = o.optString("appName", "Audio");
        g.developer = o.optString("developer", "");
        g.description = o.optString("description", "");
        g.logo = o.optString("logo", "");
        g.background = o.optString("background", "");
        U.ar = o.optString("lang", "ar").equals("ar");
        g.rtl = o.optBoolean("rtl", U.ar);

        JSONObject th = o.optJSONObject("theme");
        if (th == null) th = new JSONObject();
        String mode = th.optString("mode", "dark");
        boolean night = (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        g.dark = mode.equals("dark") || (mode.equals("system") && night);
        g.primary = col(th, "primary", "#0B6E4F");
        g.accent = col(th, "accent", "#F2C14E");
        if (g.dark) {
            g.bg = col(th, "bg", "#12171C");
            g.surface = col(th, "surface", "#1C242B");
            g.text = col(th, "text", "#FFFFFF");
            g.textSub = col(th, "textSub", "#9FB0BA");
        } else {
            g.bg = col(th, "bg", "#F4F6F5");
            g.surface = col(th, "surface", "#FFFFFF");
            g.text = col(th, "text", "#14201B");
            g.textSub = col(th, "textSub", "#5C6B66");
        }
        g.corner = Math.max(0, Math.min(40, th.optInt("corner", 16)));
        U.scale = (float) Math.max(0.8, Math.min(1.4, th.optDouble("textScale", 1.0)));
        String font = th.optString("font", "sans");
        U.face = Typeface.DEFAULT;
        if (font.equals("serif")) U.face = Typeface.SERIF;
        else if (font.equals("mono")) U.face = Typeface.MONOSPACE;
        String ff = th.optString("fontFile", "");
        if (!ff.isEmpty()) {
            try {
                U.face = Typeface.createFromAsset(c.getAssets(), ff);
            } catch (Exception e) {
                // keep the default font
            }
        }

        JSONObject s = o.optJSONObject("sections");
        if (s != null) {
            g.secAll = s.optBoolean("all", true);
            g.secCats = s.optBoolean("cats", true);
            g.secRecent = s.optBoolean("recent", true);
            g.secFav = s.optBoolean("fav", true);
            g.secMost = s.optBoolean("most", true);
            g.secLists = s.optBoolean("lists", true);
        }

        JSONObject lay = o.optJSONObject("layout");
        if (lay != null) {
            g.catStyle = lay.optString("catStyle", "list");
            g.rowSize = lay.optString("rowSize", "normal");
            g.coverShape = lay.optString("coverShape", "rounded");
            g.showMini = lay.optBoolean("mini", true);
            g.bgAlpha = (float) Math.max(0.0, Math.min(0.8, lay.optDouble("bgAlpha", 0.18)));
            JSONArray oa = lay.optJSONArray("order");
            if (oa != null) {
                for (int i = 0; i < oa.length(); i++) {
                    String k = oa.optString(i, "");
                    if (!k.isEmpty() && !g.order.contains(k)) g.order.add(k);
                }
            }
        }
        String[] all = {"all", "cats", "recent", "fav", "most", "lists"};
        for (String k : all) if (!g.order.contains(k)) g.order.add(k);

        JSONObject pl = o.optJSONObject("player");
        if (pl != null) {
            g.pSpeed = pl.optBoolean("speed", true);
            g.pSleep = pl.optBoolean("sleep", true);
            g.pShuffle = pl.optBoolean("shuffle", true);
            g.pRepeat = pl.optBoolean("repeat", true);
            g.pFav = pl.optBoolean("fav", true);
            g.pAdd = pl.optBoolean("add", true);
            g.playBtn = pl.optString("playBtn", "circle");
        }

        JSONArray ca = o.optJSONArray("categories");
        if (ca != null) {
            for (int i = 0; i < ca.length(); i++) {
                JSONObject j = ca.optJSONObject(i);
                if (j == null) continue;
                Cat k = new Cat();
                k.id = j.optString("id", "");
                k.name = j.optString("name", "");
                k.desc = j.optString("desc", "");
                k.cover = j.optString("cover", "");
                if (k.id.isEmpty()) continue;
                g.cats.add(k);
                g.catById.put(k.id, k);
            }
        }
        JSONArray ta = o.optJSONArray("tracks");
        if (ta != null) {
            for (int i = 0; i < ta.length(); i++) {
                JSONObject j = ta.optJSONObject(i);
                if (j == null) continue;
                Track t = new Track();
                t.id = j.optString("id", "");
                t.title = j.optString("title", "");
                t.artist = j.optString("artist", "");
                t.cat = j.optString("cat", "");
                t.file = j.optString("file", "");
                t.cover = j.optString("cover", "");
                t.durMs = j.optLong("durMs", 0);
                if (t.id.isEmpty() || t.file.isEmpty()) continue;
                g.tracks.add(t);
                g.byId.put(t.id, t);
            }
        }
        return g;
    }
}

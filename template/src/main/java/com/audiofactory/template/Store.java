package com.audiofactory.template;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import java.util.ArrayList;
import java.util.List;

final class Store extends SQLiteOpenHelper {
    static final class PL {
        long id;
        String name;
        int n;
    }

    private static Store inst;

    static synchronized Store get(Context c) {
        if (inst == null) inst = new Store(c.getApplicationContext());
        return inst;
    }

    private Store(Context c) {
        super(c, "player.db", null, 1);
    }

    @Override
    public void onCreate(SQLiteDatabase d) {
        d.execSQL("CREATE TABLE fav(id TEXT PRIMARY KEY, t INTEGER)");
        d.execSQL("CREATE TABLE stat(id TEXT PRIMARY KEY, plays INTEGER, last INTEGER)");
        d.execSQL("CREATE TABLE lists(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT)");
        d.execSQL("CREATE TABLE items(lid INTEGER, tid TEXT, pos INTEGER)");
        d.execSQL("CREATE TABLE kv(k TEXT PRIMARY KEY, v TEXT)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase d, int o, int n) {
    }

    private List<String> ids(String sql, String... args) {
        List<String> out = new ArrayList<>();
        Cursor c = getReadableDatabase().rawQuery(sql, args);
        try {
            while (c.moveToNext()) out.add(c.getString(0));
        } finally {
            c.close();
        }
        return out;
    }

    boolean isFav(String id) {
        Cursor c = getReadableDatabase().rawQuery("SELECT 1 FROM fav WHERE id=?", new String[]{id});
        try {
            return c.moveToFirst();
        } finally {
            c.close();
        }
    }

    boolean toggleFav(String id) {
        SQLiteDatabase d = getWritableDatabase();
        if (isFav(id)) {
            d.delete("fav", "id=?", new String[]{id});
            return false;
        }
        ContentValues v = new ContentValues();
        v.put("id", id);
        v.put("t", System.currentTimeMillis());
        d.insertWithOnConflict("fav", null, v, SQLiteDatabase.CONFLICT_REPLACE);
        return true;
    }

    List<String> favs() {
        return ids("SELECT id FROM fav ORDER BY t DESC");
    }

    List<String> recent(int n) {
        return ids("SELECT id FROM stat WHERE last>0 ORDER BY last DESC LIMIT " + n);
    }

    List<String> most(int n) {
        return ids("SELECT id FROM stat WHERE plays>0 ORDER BY plays DESC, last DESC LIMIT " + n);
    }

    void addPlay(String id) {
        SQLiteDatabase d = getWritableDatabase();
        d.execSQL("INSERT OR IGNORE INTO stat(id,plays,last) VALUES(?,0,0)", new Object[]{id});
        d.execSQL("UPDATE stat SET plays=plays+1, last=? WHERE id=?", new Object[]{System.currentTimeMillis(), id});
    }

    List<PL> playlists() {
        List<PL> out = new ArrayList<>();
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT id, name, (SELECT COUNT(*) FROM items WHERE items.lid = lists.id) FROM lists ORDER BY id", null);
        try {
            while (c.moveToNext()) {
                PL p = new PL();
                p.id = c.getLong(0);
                p.name = c.getString(1);
                p.n = c.getInt(2);
                out.add(p);
            }
        } finally {
            c.close();
        }
        return out;
    }

    String listName(long id) {
        Cursor c = getReadableDatabase().rawQuery("SELECT name FROM lists WHERE id=?", new String[]{String.valueOf(id)});
        try {
            return c.moveToFirst() ? c.getString(0) : "";
        } finally {
            c.close();
        }
    }

    long createPlaylist(String name) {
        ContentValues v = new ContentValues();
        v.put("name", name);
        return getWritableDatabase().insert("lists", null, v);
    }

    void deletePlaylist(long id) {
        SQLiteDatabase d = getWritableDatabase();
        d.delete("items", "lid=?", new String[]{String.valueOf(id)});
        d.delete("lists", "id=?", new String[]{String.valueOf(id)});
    }

    void addToPlaylist(long lid, String tid) {
        SQLiteDatabase d = getWritableDatabase();
        boolean has = false;
        Cursor c = d.rawQuery("SELECT 1 FROM items WHERE lid=? AND tid=?", new String[]{String.valueOf(lid), tid});
        try {
            has = c.moveToFirst();
        } finally {
            c.close();
        }
        if (has) return;
        int pos = 1;
        c = d.rawQuery("SELECT COALESCE(MAX(pos),0)+1 FROM items WHERE lid=?", new String[]{String.valueOf(lid)});
        try {
            if (c.moveToFirst()) pos = c.getInt(0);
        } finally {
            c.close();
        }
        d.execSQL("INSERT INTO items(lid,tid,pos) VALUES(?,?,?)", new Object[]{lid, tid, pos});
    }

    void removeFromPlaylist(long lid, String tid) {
        getWritableDatabase().delete("items", "lid=? AND tid=?", new String[]{String.valueOf(lid), tid});
    }

    List<String> playlistItems(long lid) {
        return ids("SELECT tid FROM items WHERE lid=? ORDER BY pos", String.valueOf(lid));
    }

    String kv(String k, String def) {
        Cursor c = getReadableDatabase().rawQuery("SELECT v FROM kv WHERE k=?", new String[]{k});
        try {
            return c.moveToFirst() ? c.getString(0) : def;
        } finally {
            c.close();
        }
    }

    void setKv(String k, String v) {
        ContentValues cv = new ContentValues();
        cv.put("k", k);
        cv.put("v", v);
        getWritableDatabase().insertWithOnConflict("kv", null, cv, SQLiteDatabase.CONFLICT_REPLACE);
    }
}

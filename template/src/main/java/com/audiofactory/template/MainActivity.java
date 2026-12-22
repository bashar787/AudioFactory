package com.audiofactory.template;

import android.Manifest;
import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.media.AudioManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.media3.common.MediaItem;
import androidx.media3.common.Player;
import androidx.media3.session.MediaController;
import androidx.media3.session.SessionToken;
import com.google.common.util.concurrent.ListenableFuture;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class MainActivity extends Activity {
    private static final int MP = -1, WC = -2;
    private Config g;
    private Store st;
    private MediaController ctl;
    private ListenableFuture<MediaController> fut;
    private final Handler main = new Handler(Looper.getMainLooper());
    private LinearLayout list, tabBar;
    private View mini;
    private TextView miniTitle, miniSub;
    private ImageView miniCover;
    private Icon miniPlay;
    private String tab = "all", catFilter = null, shownMini = "", curId = "";
    private long plFilter = -1;
    private Runnable pending;
    private final Map<String, TextView> titles = new HashMap<>();
    private final Player.Listener plr = new Player.Listener() {
        @Override
        public void onIsPlayingChanged(boolean p) {
            updateMini();
        }

        @Override
        public void onMediaItemTransition(MediaItem m, int r) {
            updateMini();
        }

        @Override
        public void onPlaybackStateChanged(int s) {
            updateMini();
        }
    };

    private int dp(float v) {
        return U.dp(this, v);
    }

    private int radiusPx(int px) {
        if (g.coverShape.equals("circle")) return px / 2;
        if (g.coverShape.equals("square")) return 0;
        return Math.max(dp(6), dp(g.corner) / 2);
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        g = Config.load(this);
        st = Store.get(this);
        getWindow().setStatusBarColor(g.bg);
        getWindow().setNavigationBarColor(g.bg);
        if (!g.dark) {
            int f = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            if (Build.VERSION.SDK_INT >= 26) f |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            getWindow().getDecorView().setSystemUiVisibility(f);
        }
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
        List<String[]> defs = tabsDef();
        if (!defs.isEmpty()) tab = defs.get(0)[0];
        buildUi();
    }

    private boolean secOn(String k) {
        switch (k) {
            case "all": return g.secAll;
            case "cats": return g.secCats && !g.cats.isEmpty();
            case "recent": return g.secRecent;
            case "fav": return g.secFav;
            case "most": return g.secMost;
            case "lists": return g.secLists;
            default: return false;
        }
    }

    private List<String[]> tabsDef() {
        List<String[]> t = new ArrayList<>();
        for (String k : g.order) {
            if (secOn(k)) t.add(new String[]{k, U.T(k)});
        }
        return t;
    }

    private void buildUi() {
        FrameLayout frame = new FrameLayout(this);
        frame.setBackgroundColor(g.bg);
        if (!g.background.isEmpty()) {
            Bitmap bgb = Art.load(this, g.background, 900);
            if (bgb != null) {
                ImageView bi = new ImageView(this);
                bi.setScaleType(ImageView.ScaleType.CENTER_CROP);
                bi.setImageBitmap(bgb);
                bi.setAlpha(g.bgAlpha);
                frame.addView(bi, new FrameLayout.LayoutParams(MP, MP));
            }
        }
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(g.rtl ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        frame.addView(root, new FrameLayout.LayoutParams(MP, MP));

        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(16), dp(14), dp(16), dp(6));
        if (!g.logo.isEmpty() && Art.load(this, g.logo, 128) != null) {
            ImageView lg = coverView(g.logo, 36, 10);
            ((LinearLayout.LayoutParams) lg.getLayoutParams()).setMarginEnd(dp(10));
            head.addView(lg);
        }
        head.addView(U.text(this, g.appName, 22, g.text, true), new LinearLayout.LayoutParams(0, WC, 1f));
        root.addView(head, new LinearLayout.LayoutParams(MP, WC));

        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        tabBar = new LinearLayout(this);
        tabBar.setPadding(dp(12), dp(4), dp(12), dp(8));
        hs.addView(tabBar);
        root.addView(hs, new LinearLayout.LayoutParams(MP, WC));

        ScrollView sv = new ScrollView(this);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(0, 0, 0, dp(12));
        sv.addView(list);
        root.addView(sv, new LinearLayout.LayoutParams(MP, 0, 1f));

        buildMini();
        root.addView(mini, new LinearLayout.LayoutParams(MP, WC));
        setContentView(frame);
        renderTabs();
        render();
    }

    private ImageView coverViewPx(String path, int px, int radius) {
        ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        Bitmap b = Art.load(this, path, px * 2);
        iv.setImageBitmap(b != null ? b : Art.placeholder(128, g.surface, g.primary));
        U.round(iv, radius);
        iv.setLayoutParams(new LinearLayout.LayoutParams(px, px));
        return iv;
    }

    private ImageView coverView(String path, int sizeDp, int radiusDp) {
        return coverViewPx(path, dp(sizeDp), dp(radiusDp));
    }

    private void renderTabs() {
        tabBar.removeAllViews();
        for (final String[] d : tabsDef()) {
            boolean sel = d[0].equals(tab);
            TextView c = U.text(this, d[1], 14, sel ? 0xFFFFFFFF : g.text, true);
            c.setGravity(Gravity.CENTER);
            c.setPadding(dp(16), dp(8), dp(16), dp(8));
            c.setBackground(U.rect(sel ? g.primary : g.surface, dp(40)));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(WC, WC);
            lp.setMarginEnd(dp(8));
            c.setOnClickListener(v -> {
                tab = d[0];
                catFilter = null;
                plFilter = -1;
                renderTabs();
                render();
            });
            tabBar.addView(c, lp);
        }
    }

    private List<Config.Track> byIds(List<String> ids) {
        List<Config.Track> o = new ArrayList<>();
        for (String id : ids) {
            Config.Track t = g.byId.get(id);
            if (t != null) o.add(t);
        }
        return o;
    }

    private void back() {
        catFilter = null;
        plFilter = -1;
        render();
    }

    private void render() {
        list.removeAllViews();
        titles.clear();
        if (g.error != null) {
            addMsg("Config error: " + g.error);
            return;
        }
        List<Config.Track> items;
        String sub = null;
        switch (tab) {
            case "cats":
                if (catFilter == null) {
                    renderCats();
                    return;
                }
                items = new ArrayList<>();
                for (Config.Track t : g.tracks) if (catFilter.equals(t.cat)) items.add(t);
                Config.Cat ck = g.catById.get(catFilter);
                sub = ck == null ? "" : ck.name;
                break;
            case "recent":
                items = byIds(st.recent(50));
                break;
            case "fav":
                items = byIds(st.favs());
                break;
            case "most":
                items = byIds(st.most(50));
                break;
            case "lists":
                if (plFilter < 0) {
                    renderLists();
                    return;
                }
                items = byIds(st.playlistItems(plFilter));
                sub = st.listName(plFilter);
                break;
            default:
                items = g.tracks;
        }
        if (sub != null) addSubHeader(sub);
        if (items.isEmpty()) {
            addMsg(U.T("empty"));
            return;
        }
        for (int i = 0; i < items.size(); i++) addRow(items, i);
        highlight(curId);
    }

    private void addMsg(String s) {
        TextView t = U.text(this, s, 15, g.textSub, false);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(24), dp(40), dp(24), dp(24));
        list.addView(t, new LinearLayout.LayoutParams(MP, WC));
    }

    private void addSubHeader(String name) {
        LinearLayout h = new LinearLayout(this);
        h.setGravity(Gravity.CENTER_VERTICAL);
        h.setPadding(dp(12), dp(4), dp(16), dp(8));
        h.addView(new Icon(this, Icon.BACK, g.text, g.accent), new LinearLayout.LayoutParams(dp(36), dp(36)));
        TextView t = U.text(this, name, 18, g.text, true);
        t.setPadding(dp(8), 0, dp(8), 0);
        h.addView(t, new LinearLayout.LayoutParams(0, WC, 1f));
        h.setOnClickListener(v -> back());
        if (tab.equals("lists")) {
            TextView del = U.text(this, U.T("delete"), 14, g.accent, true);
            del.setPadding(dp(8), dp(8), dp(8), dp(8));
            del.setOnClickListener(v -> {
                st.deletePlaylist(plFilter);
                plFilter = -1;
                render();
            });
            h.addView(del);
        }
        list.addView(h, new LinearLayout.LayoutParams(MP, WC));
    }

    private String catName(Config.Track t) {
        Config.Cat k = g.catById.get(t.cat);
        return k == null ? "" : k.name;
    }

    private LinearLayout card() {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(10), dp(8), dp(10), dp(8));
        row.setBackground(U.rect(g.surface, dp(g.corner)));
        return row;
    }

    private void addCard(LinearLayout row) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MP, WC);
        lp.setMargins(dp(12), dp(4), dp(12), dp(4));
        list.addView(row, lp);
    }

    private LinearLayout twoLines(String a, String b) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(12), 0, dp(8), 0);
        TextView t1 = U.text(this, a, 16, g.text, true);
        t1.setMaxLines(2);
        t1.setEllipsize(TextUtils.TruncateAt.END);
        TextView t2 = U.text(this, b, 13, g.textSub, false);
        t2.setMaxLines(1);
        t2.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(t1);
        col.addView(t2);
        col.setTag(t1);
        return col;
    }

    private void addRow(final List<Config.Track> items, final int i) {
        final Config.Track t = items.get(i);
        LinearLayout row = card();
        int sz = dp(g.rowCover());
        row.addView(coverViewPx(g.coverOf(t), sz, radiusPx(sz)));
        LinearLayout col = twoLines(t.title, !t.artist.isEmpty() ? t.artist : catName(t));
        row.addView(col, new LinearLayout.LayoutParams(0, WC, 1f));
        titles.put(t.id, (TextView) col.getTag());

        final Icon fav = new Icon(this, Icon.HEART, g.textSub, g.accent);
        fav.on = st.isFav(t.id);
        fav.setOnClickListener(v -> {
            fav.on = st.toggleFav(t.id);
            fav.invalidate();
        });
        row.addView(fav, new LinearLayout.LayoutParams(dp(42), dp(42)));

        Icon more = new Icon(this, Icon.MORE, g.textSub, g.accent);
        more.setOnClickListener(v -> {
            PopupMenu pm = new PopupMenu(this, v);
            pm.getMenu().add(0, 1, 0, U.T("addToList"));
            if (tab.equals("lists") && plFilter >= 0) pm.getMenu().add(0, 2, 1, U.T("removeFromList"));
            pm.setOnMenuItemClickListener(mi -> {
                if (mi.getItemId() == 1) {
                    U.addToList(this, g, st, t);
                } else {
                    st.removeFromPlaylist(plFilter, t.id);
                    render();
                }
                return true;
            });
            pm.show();
        });
        row.addView(more, new LinearLayout.LayoutParams(dp(42), dp(42)));
        row.setOnClickListener(v -> playQueue(items, i));
        addCard(row);
    }

    private void renderCats() {
        if (g.cats.isEmpty()) {
            addMsg(U.T("empty"));
            return;
        }
        if (g.catStyle.equals("grid")) {
            renderCatsGrid();
            return;
        }
        for (final Config.Cat c : g.cats) {
            int n = 0;
            for (Config.Track t : g.tracks) if (c.id.equals(t.cat)) n++;
            LinearLayout row = card();
            int sz = dp(56);
            row.addView(coverViewPx(c.cover, sz, radiusPx(sz)));
            String sub = c.desc.isEmpty() ? n + " " + U.T("tracks") : c.desc + " · " + n;
            row.addView(twoLines(c.name, sub), new LinearLayout.LayoutParams(0, WC, 1f));
            row.setOnClickListener(v -> {
                catFilter = c.id;
                render();
            });
            addCard(row);
        }
    }

    private void renderCatsGrid() {
        int w = getResources().getDisplayMetrics().widthPixels;
        int gap = dp(8), side = dp(12);
        int cell = (w - 2 * side - gap) / 2;
        int cover = cell - dp(20);
        LinearLayout row = null;
        for (int i = 0; i < g.cats.size(); i++) {
            final Config.Cat c = g.cats.get(i);
            if (i % 2 == 0) {
                row = new LinearLayout(this);
                LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(MP, WC);
                rl.setMargins(side, dp(4), side, dp(4));
                list.addView(row, rl);
            }
            int n = 0;
            for (Config.Track t : g.tracks) if (c.id.equals(t.cat)) n++;
            LinearLayout cv = new LinearLayout(this);
            cv.setOrientation(LinearLayout.VERTICAL);
            cv.setGravity(Gravity.CENTER_HORIZONTAL);
            cv.setPadding(dp(10), dp(10), dp(10), dp(10));
            cv.setBackground(U.rect(g.surface, dp(g.corner)));
            cv.addView(coverViewPx(c.cover, cover, radiusPx(cover)));
            TextView nm = U.text(this, c.name, 15, g.text, true);
            nm.setGravity(Gravity.CENTER);
            nm.setMaxLines(2);
            nm.setEllipsize(TextUtils.TruncateAt.END);
            nm.setPadding(0, dp(8), 0, 0);
            TextView ct = U.text(this, n + " " + U.T("tracks"), 12, g.textSub, false);
            ct.setGravity(Gravity.CENTER);
            cv.addView(nm, new LinearLayout.LayoutParams(MP, WC));
            cv.addView(ct, new LinearLayout.LayoutParams(MP, WC));
            cv.setOnClickListener(v -> {
                catFilter = c.id;
                render();
            });
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(cell, WC);
            if (i % 2 == 1) cl.setMarginStart(gap);
            row.addView(cv, cl);
        }
    }

    private void renderLists() {
        LinearLayout add = card();
        add.addView(new Icon(this, Icon.PLUS, g.accent, g.accent), new LinearLayout.LayoutParams(dp(40), dp(40)));
        TextView at = U.text(this, U.T("newList"), 16, g.accent, true);
        at.setPadding(dp(10), 0, 0, 0);
        add.addView(at);
        add.setOnClickListener(v -> U.askName(this, g, n -> {
            st.createPlaylist(n);
            render();
        }));
        addCard(add);
        for (final Store.PL p : st.playlists()) {
            LinearLayout row = card();
            int sz = dp(48);
            row.addView(coverViewPx(null, sz, radiusPx(sz)));
            row.addView(twoLines(p.name, p.n + " " + U.T("tracks")), new LinearLayout.LayoutParams(0, WC, 1f));
            row.setOnClickListener(v -> {
                plFilter = p.id;
                render();
            });
            addCard(row);
        }
    }

    private void highlight(String id) {
        for (Map.Entry<String, TextView> e : titles.entrySet()) {
            e.getValue().setTextColor(e.getKey().equals(id) ? g.accent : g.text);
        }
    }

    private void buildMini() {
        LinearLayout m = new LinearLayout(this);
        m.setGravity(Gravity.CENTER_VERTICAL);
        m.setPadding(dp(12), dp(8), dp(12), dp(8));
        m.setBackground(U.rect(g.surface, 0));
        m.setVisibility(View.GONE);
        miniCover = coverView(null, 42, 8);
        m.addView(miniCover);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(12), 0, dp(8), 0);
        miniTitle = U.text(this, "", 15, g.text, true);
        miniTitle.setMaxLines(1);
        miniTitle.setEllipsize(TextUtils.TruncateAt.END);
        miniSub = U.text(this, "", 12, g.textSub, false);
        miniSub.setMaxLines(1);
        miniSub.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(miniTitle);
        col.addView(miniSub);
        m.addView(col, new LinearLayout.LayoutParams(0, WC, 1f));
        miniPlay = new Icon(this, Icon.PLAY, g.text, g.accent);
        miniPlay.setOnClickListener(v -> {
            if (ctl == null) return;
            if (ctl.isPlaying()) ctl.pause();
            else ctl.play();
        });
        m.addView(miniPlay, new LinearLayout.LayoutParams(dp(46), dp(46)));
        Icon nx = new Icon(this, Icon.NEXT, g.text, g.accent);
        nx.setOnClickListener(v -> {
            if (ctl != null) ctl.seekToNext();
        });
        m.addView(nx, new LinearLayout.LayoutParams(dp(46), dp(46)));
        m.setOnClickListener(v -> startActivity(new Intent(this, NowPlayingActivity.class)));
        mini = m;
    }

    private void updateMini() {
        if (ctl == null) return;
        MediaItem m = ctl.getCurrentMediaItem();
        if (m != null) {
            curId = m.mediaId;
            highlight(curId);
        }
        if (m == null || !g.showMini) {
            mini.setVisibility(View.GONE);
            return;
        }
        mini.setVisibility(View.VISIBLE);
        miniTitle.setText(m.mediaMetadata.title);
        miniSub.setText(m.mediaMetadata.artist);
        miniPlay.set(ctl.isPlaying() ? Icon.PAUSE : Icon.PLAY);
        if (!m.mediaId.equals(shownMini)) {
            shownMini = m.mediaId;
            Config.Track t = g.byId.get(m.mediaId);
            Bitmap b = Art.load(this, t == null ? null : g.coverOf(t), dp(84));
            miniCover.setImageBitmap(b != null ? b : Art.placeholder(128, g.bg, g.primary));
        }
    }

    private void playQueue(List<Config.Track> items, final int index) {
        final List<Config.Track> copy = new ArrayList<>(items);
        new Thread(() -> {
            final List<MediaItem> mi = new ArrayList<>();
            for (Config.Track t : copy) mi.add(Items.of(this, g, t));
            main.post(() -> {
                Runnable r = () -> {
                    if (ctl == null) return;
                    ctl.setMediaItems(mi, index, 0L);
                    ctl.prepare();
                    ctl.play();
                };
                if (ctl == null) pending = r;
                else r.run();
            });
        }).start();
    }

    private void restore() {
        String id = st.kv("last_id", "");
        int idx = 0;
        for (int i = 0; i < g.tracks.size(); i++) if (g.tracks.get(i).id.equals(id)) idx = i;
        long pos = 0;
        try {
            pos = Long.parseLong(st.kv("last_pos", "0"));
        } catch (Exception e) {
            pos = 0;
        }
        final int fi = idx;
        final long fp = pos;
        new Thread(() -> {
            final List<MediaItem> mi = new ArrayList<>();
            for (Config.Track t : g.tracks) mi.add(Items.of(this, g, t));
            main.post(() -> {
                if (ctl != null && ctl.getMediaItemCount() == 0) {
                    ctl.setMediaItems(mi, fi, fp);
                    ctl.prepare();
                }
            });
        }).start();
    }

    private void onConnected() {
        ctl.addListener(plr);
        if (pending != null) {
            Runnable r = pending;
            pending = null;
            r.run();
        } else if (ctl.getMediaItemCount() == 0 && !g.tracks.isEmpty()) {
            restore();
        }
        updateMini();
    }

    @Override
    protected void onStart() {
        super.onStart();
        SessionToken token = new SessionToken(this, new ComponentName(this, PlaybackService.class));
        final ListenableFuture<MediaController> f = new MediaController.Builder(this, token).buildAsync();
        fut = f;
        f.addListener(() -> {
            try {
                if (fut != f) return;
                ctl = f.get();
                onConnected();
            } catch (Exception e) {
                // not connected
            }
        }, r -> main.post(r));
    }

    @Override
    protected void onStop() {
        if (fut != null) {
            MediaController.releaseFuture(fut);
            fut = null;
        }
        ctl = null;
        super.onStop();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (tab.equals("recent") || tab.equals("most") || tab.equals("fav") || tab.equals("lists")) render();
    }

    @Override
    public void onBackPressed() {
        if (catFilter != null || plFilter >= 0) back();
        else super.onBackPressed();
    }
}

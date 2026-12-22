package com.audiofactory.template;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.media.AudioManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackParameters;
import androidx.media3.common.Player;
import androidx.media3.session.MediaController;
import androidx.media3.session.SessionToken;
import com.google.common.util.concurrent.ListenableFuture;

public class NowPlayingActivity extends Activity {
    private static final int MP = -1, WC = -2;
    private Config g;
    private Store st;
    private MediaController ctl;
    private ListenableFuture<MediaController> fut;
    private final Handler main = new Handler(Looper.getMainLooper());
    private ImageView cover;
    private TextView title, artist, elapsed, remain, speedTv, sleepTv;
    private SeekBar bar;
    private Icon play, shuffle, repeat, fav;
    private boolean dragging;
    private String shown = "";
    private final float[] speeds = {0.75f, 1f, 1.25f, 1.5f, 2f};
    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            progress();
            main.postDelayed(this, 500);
        }
    };
    private final Player.Listener plr = new Player.Listener() {
        @Override
        public void onIsPlayingChanged(boolean p) {
            refresh();
        }

        @Override
        public void onMediaItemTransition(MediaItem m, int r) {
            refresh();
        }

        @Override
        public void onPlaybackStateChanged(int s) {
            refresh();
        }

        @Override
        public void onRepeatModeChanged(int m) {
            refresh();
        }

        @Override
        public void onShuffleModeEnabledChanged(boolean e) {
            refresh();
        }

        @Override
        public void onPlaybackParametersChanged(PlaybackParameters p) {
            refresh();
        }
    };

    private int dp(float v) {
        return U.dp(this, v);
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

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(g.bg);
        root.setLayoutDirection(g.rtl ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        root.setPadding(dp(20), dp(12), dp(20), dp(16));
        root.setGravity(Gravity.CENTER_HORIZONTAL);

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        Icon back = new Icon(this, Icon.BACK, g.text, g.accent);
        back.setOnClickListener(v -> onBackPressed());
        top.addView(back, new LinearLayout.LayoutParams(dp(44), dp(44)));
        TextView app = U.text(this, g.appName, 15, g.textSub, true);
        app.setPadding(dp(8), 0, 0, 0);
        top.addView(app, new LinearLayout.LayoutParams(0, WC, 1f));
        root.addView(top, new LinearLayout.LayoutParams(MP, WC));

        int w = getResources().getDisplayMetrics().widthPixels;
        int cs = Math.min(w - dp(64), dp(340));
        cover = new ImageView(this);
        cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
        int rad = g.coverShape.equals("circle") ? cs / 2 : g.coverShape.equals("square") ? 0 : dp(24);
        U.round(cover, rad);
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(cs, cs);
        cl.topMargin = dp(12);
        cl.bottomMargin = dp(18);
        root.addView(cover, cl);

        title = U.text(this, "", 22, g.text, true);
        title.setGravity(Gravity.CENTER);
        title.setMaxLines(2);
        root.addView(title, new LinearLayout.LayoutParams(MP, WC));
        artist = U.text(this, "", 15, g.textSub, false);
        artist.setGravity(Gravity.CENTER);
        root.addView(artist, new LinearLayout.LayoutParams(MP, WC));

        bar = new SeekBar(this);
        bar.setProgressTintList(ColorStateList.valueOf(g.accent));
        bar.setThumbTintList(ColorStateList.valueOf(g.accent));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar s, int p, boolean user) {
                if (user) elapsed.setText(U.time(p));
            }

            @Override
            public void onStartTrackingTouch(SeekBar s) {
                dragging = true;
            }

            @Override
            public void onStopTrackingTouch(SeekBar s) {
                if (ctl != null) ctl.seekTo(s.getProgress());
                dragging = false;
            }
        });
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(MP, WC);
        bl.topMargin = dp(18);
        root.addView(bar, bl);

        LinearLayout times = new LinearLayout(this);
        times.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        elapsed = U.text(this, "0:00", 13, g.textSub, false);
        remain = U.text(this, "-0:00", 13, g.textSub, false);
        remain.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        times.addView(elapsed, new LinearLayout.LayoutParams(0, WC, 1f));
        times.addView(remain, new LinearLayout.LayoutParams(0, WC, 1f));
        root.addView(times, new LinearLayout.LayoutParams(MP, WC));

        LinearLayout ctr = new LinearLayout(this);
        ctr.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        ctr.setGravity(Gravity.CENTER);
        shuffle = new Icon(this, Icon.SHUFFLE, g.textSub, g.accent);
        shuffle.setOnClickListener(v -> {
            if (ctl != null) ctl.setShuffleModeEnabled(!ctl.getShuffleModeEnabled());
        });
        Icon prev = new Icon(this, Icon.PREV, g.text, g.accent);
        prev.setOnClickListener(v -> {
            if (ctl != null) ctl.seekToPrevious();
        });
        int white = 0xFFFFFFFF;
        play = new Icon(this, Icon.PLAY, white, white);
        if (g.playBtn.equals("flat")) {
            play.color = g.primary;
            play.onColor = g.primary;
        } else if (g.playBtn.equals("rounded")) {
            play.setBackground(U.rect(g.primary, dp(22)));
        } else {
            play.setBackground(U.rect(g.primary, dp(40)));
        }
        play.setOnClickListener(v -> {
            if (ctl == null) return;
            if (ctl.isPlaying()) ctl.pause();
            else ctl.play();
        });
        Icon next = new Icon(this, Icon.NEXT, g.text, g.accent);
        next.setOnClickListener(v -> {
            if (ctl != null) ctl.seekToNext();
        });
        repeat = new Icon(this, Icon.REPEAT, g.textSub, g.accent);
        repeat.setOnClickListener(v -> {
            if (ctl == null) return;
            int m = ctl.getRepeatMode();
            ctl.setRepeatMode(m == Player.REPEAT_MODE_OFF ? Player.REPEAT_MODE_ALL
                    : m == Player.REPEAT_MODE_ALL ? Player.REPEAT_MODE_ONE : Player.REPEAT_MODE_OFF);
        });
        if (g.pShuffle) ctr.addView(shuffle, new LinearLayout.LayoutParams(dp(48), dp(48)));
        ctr.addView(prev, new LinearLayout.LayoutParams(dp(56), dp(56)));
        LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(dp(80), dp(80));
        pl.setMargins(dp(8), 0, dp(8), 0);
        ctr.addView(play, pl);
        ctr.addView(next, new LinearLayout.LayoutParams(dp(56), dp(56)));
        if (g.pRepeat) ctr.addView(repeat, new LinearLayout.LayoutParams(dp(48), dp(48)));
        LinearLayout.LayoutParams cr = new LinearLayout.LayoutParams(MP, WC);
        cr.topMargin = dp(10);
        root.addView(ctr, cr);

        LinearLayout ex = new LinearLayout(this);
        ex.setGravity(Gravity.CENTER);
        speedTv = U.text(this, "1x", 14, g.text, true);
        speedTv.setGravity(Gravity.CENTER);
        speedTv.setBackground(U.rect(g.surface, dp(20)));
        speedTv.setPadding(dp(14), dp(8), dp(14), dp(8));
        speedTv.setOnClickListener(v -> {
            if (ctl == null) return;
            float cur = ctl.getPlaybackParameters().speed;
            int idx = 0;
            for (int i = 0; i < speeds.length; i++) if (Math.abs(speeds[i] - cur) < 0.01f) idx = i;
            ctl.setPlaybackSpeed(speeds[(idx + 1) % speeds.length]);
        });
        LinearLayout sl = new LinearLayout(this);
        sl.setGravity(Gravity.CENTER_VERTICAL);
        sl.setPadding(dp(8), 0, dp(8), 0);
        sl.addView(new Icon(this, Icon.MOON, g.text, g.accent), new LinearLayout.LayoutParams(dp(40), dp(40)));
        sleepTv = U.text(this, "", 13, g.accent, true);
        sl.addView(sleepTv);
        sl.setOnClickListener(v -> {
            final int[] mins = {0, 5, 10, 15, 30, 45, 60};
            String[] labels = new String[mins.length];
            labels[0] = U.T("off");
            for (int i = 1; i < mins.length; i++) labels[i] = mins[i] + " " + U.T("min");
            U.dialog(this, g).setTitle(U.T("sleep")).setItems(labels, (d, which) -> Sleep.set(mins[which])).show();
        });
        fav = new Icon(this, Icon.HEART, g.textSub, g.accent);
        fav.setOnClickListener(v -> {
            Config.Track t = current();
            if (t != null) {
                st.toggleFav(t.id);
                refresh();
            }
        });
        Icon add = new Icon(this, Icon.PLUS, g.text, g.accent);
        add.setOnClickListener(v -> {
            Config.Track t = current();
            if (t != null) U.addToList(this, g, st, t);
        });
        if (g.pSpeed) ex.addView(speedTv);
        if (g.pSleep) ex.addView(sl);
        if (g.pFav) ex.addView(fav, new LinearLayout.LayoutParams(dp(44), dp(44)));
        if (g.pAdd) ex.addView(add, new LinearLayout.LayoutParams(dp(44), dp(44)));
        if (ex.getChildCount() > 0) {
            LinearLayout.LayoutParams er = new LinearLayout.LayoutParams(MP, WC);
            er.topMargin = dp(18);
            root.addView(ex, er);
        }
        setContentView(root);
    }

    private Config.Track current() {
        if (ctl == null) return null;
        MediaItem m = ctl.getCurrentMediaItem();
        return m == null ? null : g.byId.get(m.mediaId);
    }

    private void refresh() {
        if (ctl == null) return;
        MediaItem m = ctl.getCurrentMediaItem();
        if (m == null) return;
        Config.Track t = g.byId.get(m.mediaId);
        title.setText(m.mediaMetadata.title);
        artist.setText(m.mediaMetadata.artist);
        if (!m.mediaId.equals(shown)) {
            shown = m.mediaId;
            Bitmap b = Art.load(this, t == null ? null : g.coverOf(t), dp(680));
            cover.setImageBitmap(b != null ? b : Art.placeholder(512, g.surface, g.primary));
        }
        play.set(ctl.isPlaying() ? Icon.PAUSE : Icon.PLAY);
        int rm = ctl.getRepeatMode();
        repeat.on = rm != Player.REPEAT_MODE_OFF;
        repeat.badge = rm == Player.REPEAT_MODE_ONE ? "1" : null;
        repeat.invalidate();
        shuffle.on = ctl.getShuffleModeEnabled();
        shuffle.invalidate();
        fav.on = t != null && st.isFav(t.id);
        fav.invalidate();
        float sp = ctl.getPlaybackParameters().speed;
        speedTv.setText((sp == (int) sp ? String.valueOf((int) sp) : String.valueOf(sp)) + "x");
        progress();
    }

    private void progress() {
        if (ctl == null) return;
        long dur = ctl.getDuration();
        if (dur == C.TIME_UNSET || dur <= 0) {
            Config.Track t = current();
            dur = t == null ? 0 : t.durMs;
        }
        long pos = ctl.getCurrentPosition();
        int max = (int) Math.max(dur, 1);
        if (!dragging) {
            bar.setMax(max);
            bar.setProgress((int) Math.min(pos, max));
            elapsed.setText(U.time(pos));
        }
        remain.setText("-" + U.time(Math.max(0, dur - pos)));
        int r = Sleep.remainingMin();
        sleepTv.setText(r > 0 ? r + " " + U.T("min") : "");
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
                ctl.addListener(plr);
                refresh();
                main.post(tick);
            } catch (Exception e) {
                // not connected
            }
        }, r -> main.post(r));
    }

    @Override
    protected void onStop() {
        main.removeCallbacks(tick);
        if (fut != null) {
            MediaController.releaseFuture(fut);
            fut = null;
        }
        ctl = null;
        super.onStop();
    }

    @Override
    public void onBackPressed() {
        if (isTaskRoot()) startActivity(new Intent(this, MainActivity.class));
        super.onBackPressed();
    }
}

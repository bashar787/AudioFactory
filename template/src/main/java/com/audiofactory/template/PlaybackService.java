package com.audiofactory.template;

import android.app.PendingIntent;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import androidx.media3.common.AudioAttributes;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.session.MediaSession;
import androidx.media3.session.MediaSessionService;

public class PlaybackService extends MediaSessionService {
    static volatile Player live;
    private MediaSession session;
    private final Handler h = new Handler(Looper.getMainLooper());
    private String counted = "";
    private final Runnable saver = new Runnable() {
        @Override
        public void run() {
            save();
            Player p = live;
            if (p != null && p.isPlaying()) h.postDelayed(this, 5000);
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        ExoPlayer p = new ExoPlayer.Builder(this)
                .setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(C.USAGE_MEDIA)
                        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                        .build(), true)
                .setHandleAudioBecomingNoisy(true)
                .setWakeMode(C.WAKE_MODE_LOCAL)
                .build();
        p.addListener(new Player.Listener() {
            @Override
            public void onIsPlayingChanged(boolean playing) {
                h.removeCallbacks(saver);
                if (playing) {
                    count();
                    h.postDelayed(saver, 5000);
                } else {
                    save();
                }
            }

            @Override
            public void onMediaItemTransition(MediaItem item, int reason) {
                counted = "";
                save();
                Player q = live;
                if (q != null && q.isPlaying()) count();
            }
        });
        Intent open = new Intent(this, NowPlayingActivity.class);
        PendingIntent pi = PendingIntent.getActivity(this, 0, open,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        session = new MediaSession.Builder(this, p).setSessionActivity(pi).build();
        live = p;
    }

    private void count() {
        Player p = live;
        if (p == null) return;
        MediaItem m = p.getCurrentMediaItem();
        if (m == null || m.mediaId.equals(counted)) return;
        counted = m.mediaId;
        Store.get(this).addPlay(m.mediaId);
    }

    private void save() {
        Player p = live;
        if (p == null) return;
        MediaItem m = p.getCurrentMediaItem();
        if (m == null) return;
        Store s = Store.get(this);
        s.setKv("last_id", m.mediaId);
        s.setKv("last_pos", String.valueOf(p.getCurrentPosition()));
    }

    @Override
    public MediaSession onGetSession(MediaSession.ControllerInfo info) {
        return session;
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        Player p = session == null ? null : session.getPlayer();
        if (p == null || !p.getPlayWhenReady() || p.getMediaItemCount() == 0) stopSelf();
    }

    @Override
    public void onDestroy() {
        h.removeCallbacksAndMessages(null);
        save();
        live = null;
        if (session != null) {
            session.getPlayer().release();
            session.release();
            session = null;
        }
        super.onDestroy();
    }
}

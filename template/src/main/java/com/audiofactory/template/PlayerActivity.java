package com.audiofactory.template;

import android.app.Activity;
import android.content.res.AssetFileDescriptor;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

public class PlayerActivity extends Activity {
    private MediaPlayer mp;

    private String readAsset(String name) throws Exception {
        InputStream in = getAssets().open(name);
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        in.close();
        return new String(bo.toByteArray(), StandardCharsets.UTF_8);
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        root.setPadding(48, 48, 48, 48);
        TextView info = new TextView(this);
        info.setTextSize(17f);
        final Button btn = new Button(this);
        btn.setText("Play");
        btn.setEnabled(false);
        root.addView(info);
        root.addView(btn);
        setContentView(root);

        String cfg;
        try {
            cfg = readAsset("config.txt");
        } catch (Exception e) {
            cfg = "no config: " + e;
        }
        CharSequence label = getApplicationInfo().loadLabel(getPackageManager());
        StringBuilder text = new StringBuilder();
        text.append("GENERATED APP (separate template)\n\nPackage: ")
            .append(getPackageName())
            .append("\nLabel: ").append(label)
            .append("\n\n").append(cfg).append("\n\n");

        try {
            String how = "asset file descriptor";
            MediaPlayer p = new MediaPlayer();
            try {
                AssetFileDescriptor fd = getAssets().openFd("audio/track.mp3");
                try {
                    p.setDataSource(fd.getFileDescriptor(), fd.getStartOffset(), fd.getLength());
                } finally {
                    fd.close();
                }
            } catch (Exception e) {
                p.release();
                p = new MediaPlayer();
                how = "copied to cache (" + e + ")";
                File f = new File(getCacheDir(), "track.mp3");
                if (!f.exists()) {
                    InputStream in = getAssets().open("audio/track.mp3");
                    OutputStream out = new FileOutputStream(f);
                    byte[] buf = new byte[65536];
                    int n;
                    while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                    out.close();
                    in.close();
                }
                p.setDataSource(f.getAbsolutePath());
            }
            p.prepare();
            mp = p;
            final MediaPlayer player = p;
            int sec = p.getDuration() / 1000;
            text.append("Audio loaded via: ").append(how)
                .append("\nDuration: ").append(sec / 60).append(":")
                .append(String.format("%02d", sec % 60));
            btn.setEnabled(true);
            btn.setOnClickListener(v -> {
                if (player.isPlaying()) {
                    player.pause();
                    btn.setText("Play");
                } else {
                    player.start();
                    btn.setText("Pause");
                }
            });
            player.setOnCompletionListener(m -> btn.setText("Play"));
        } catch (Exception e) {
            text.append("AUDIO FAILED: ").append(e);
        }
        info.setText(text.toString());
    }

    @Override
    protected void onDestroy() {
        if (mp != null) mp.release();
        super.onDestroy();
    }
}

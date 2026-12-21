package com.audiofactory.template;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MediaMetadata;
import androidx.media3.common.Player;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

final class U {
    static boolean ar = true;
    static Typeface face = Typeface.DEFAULT;
    static float scale = 1f;

    static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    static GradientDrawable rect(int color, float radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radius);
        return d;
    }

    static TextView text(Context c, String s, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp * scale);
        t.setTextColor(color);
        t.setTypeface(face, bold ? Typeface.BOLD : Typeface.NORMAL);
        t.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        return t;
    }

    static void round(View v, final int r) {
        v.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline o) {
                o.setRoundRect(0, 0, view.getWidth(), view.getHeight(), r);
            }
        });
        v.setClipToOutline(true);
    }

    static String time(long ms) {
        if (ms < 0) ms = 0;
        long s = ms / 1000;
        return (s / 60) + ":" + String.format(Locale.US, "%02d", s % 60);
    }

    static String T(String k) {
        switch (k) {
            case "all": return ar ? "الكل" : "All";
            case "cats": return ar ? "التصنيفات" : "Categories";
            case "recent": return ar ? "آخر تشغيل" : "Recent";
            case "fav": return ar ? "المفضلة" : "Favorites";
            case "most": return ar ? "الأكثر تشغيلًا" : "Most played";
            case "lists": return ar ? "القوائم" : "Playlists";
            case "empty": return ar ? "لا يوجد شيء هنا بعد" : "Nothing here yet";
            case "newList": return ar ? "قائمة جديدة" : "New playlist";
            case "ok": return ar ? "موافق" : "OK";
            case "cancel": return ar ? "إلغاء" : "Cancel";
            case "delete": return ar ? "حذف" : "Delete";
            case "addToList": return ar ? "إضافة إلى قائمة" : "Add to playlist";
            case "removeFromList": return ar ? "إزالة من القائمة" : "Remove from playlist";
            case "added": return ar ? "تمت الإضافة" : "Added";
            case "sleep": return ar ? "مؤقت النوم" : "Sleep timer";
            case "off": return ar ? "إيقاف" : "Off";
            case "min": return ar ? "د" : "min";
            case "tracks": return ar ? "ملف" : "tracks";
            default: return k;
        }
    }

    static AlertDialog.Builder dialog(Activity a, Config g) {
        return new AlertDialog.Builder(a, g.dark
                ? android.R.style.Theme_DeviceDefault_Dialog_Alert
                : android.R.style.Theme_DeviceDefault_Light_Dialog_Alert);
    }

    static void askName(final Activity a, Config g, final Consumer<String> done) {
        final EditText e = new EditText(a);
        e.setSingleLine(true);
        dialog(a, g).setTitle(T("newList")).setView(e)
                .setPositiveButton(T("ok"), (d, w) -> {
                    String n = e.getText().toString().trim();
                    if (!n.isEmpty()) done.accept(n);
                })
                .setNegativeButton(T("cancel"), null)
                .show();
    }

    static void addToList(final Activity a, final Config g, final Store st, final Config.Track t) {
        final List<Store.PL> pls = st.playlists();
        String[] names = new String[pls.size() + 1];
        names[0] = "+ " + T("newList");
        for (int i = 0; i < pls.size(); i++) names[i + 1] = pls.get(i).name;
        dialog(a, g).setTitle(T("addToList")).setItems(names, (d, w) -> {
            if (w == 0) {
                askName(a, g, n -> {
                    long id = st.createPlaylist(n);
                    st.addToPlaylist(id, t.id);
                    Toast.makeText(a, T("added"), Toast.LENGTH_SHORT).show();
                });
            } else {
                st.addToPlaylist(pls.get(w - 1).id, t.id);
                Toast.makeText(a, T("added"), Toast.LENGTH_SHORT).show();
            }
        }).show();
    }
}

final class Icon extends View {
    static final int PLAY = 0, PAUSE = 1, NEXT = 2, PREV = 3, REPEAT = 4, SHUFFLE = 5,
            HEART = 6, MOON = 7, BACK = 8, MORE = 9, NOTE = 10, PLUS = 11;
    int type, color, onColor;
    boolean on;
    String badge;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

    Icon(Context c, int type, int color, int onColor) {
        super(c);
        this.type = type;
        this.color = color;
        this.onColor = onColor;
    }

    void set(int t) {
        type = t;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas cv) {
        float w = getWidth(), h = getHeight(), s = Math.min(w, h) * 0.6f;
        cv.save();
        if (type == BACK && getLayoutDirection() == LAYOUT_DIRECTION_RTL) cv.scale(-1f, 1f, w / 2f, h / 2f);
        draw(cv, p, type, (w - s) / 2f, (h - s) / 2f, s, on ? onColor : color, on, badge);
        cv.restore();
    }

    static void draw(Canvas cv, Paint p, int type, float x, float y, float size, int color, boolean on, String badge) {
        cv.save();
        cv.translate(x, y);
        float k = size / 24f;
        cv.scale(k, k);
        p.setColor(color);
        p.setStyle(Paint.Style.FILL);
        p.setStrokeWidth(2f);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        Path a = new Path();
        switch (type) {
            case PLAY:
                a.moveTo(8, 5);
                a.lineTo(19, 12);
                a.lineTo(8, 19);
                a.close();
                cv.drawPath(a, p);
                break;
            case PAUSE:
                cv.drawRoundRect(6, 5, 10, 19, 1, 1, p);
                cv.drawRoundRect(14, 5, 18, 19, 1, 1, p);
                break;
            case NEXT:
                a.moveTo(6, 6);
                a.lineTo(16, 12);
                a.lineTo(6, 18);
                a.close();
                cv.drawPath(a, p);
                cv.drawRoundRect(17, 6, 19.5f, 18, 1, 1, p);
                break;
            case PREV:
                a.moveTo(18, 6);
                a.lineTo(8, 12);
                a.lineTo(18, 18);
                a.close();
                cv.drawPath(a, p);
                cv.drawRoundRect(4.5f, 6, 7, 18, 1, 1, p);
                break;
            case HEART:
                a.moveTo(12, 20.5f);
                a.cubicTo(4, 14.5f, 2, 10.5f, 2, 8f);
                a.cubicTo(2, 5f, 4.5f, 3.5f, 7f, 3.5f);
                a.cubicTo(9f, 3.5f, 11f, 4.8f, 12f, 6.5f);
                a.cubicTo(13f, 4.8f, 15f, 3.5f, 17f, 3.5f);
                a.cubicTo(19.5f, 3.5f, 22f, 5f, 22f, 8f);
                a.cubicTo(22f, 10.5f, 20f, 14.5f, 12f, 20.5f);
                a.close();
                p.setStyle(on ? Paint.Style.FILL : Paint.Style.STROKE);
                cv.drawPath(a, p);
                break;
            case REPEAT:
                p.setStyle(Paint.Style.STROKE);
                cv.drawLine(5, 9, 17, 9, p);
                cv.drawLine(19, 15, 7, 15, p);
                p.setStyle(Paint.Style.FILL);
                a.moveTo(17, 5.5f);
                a.lineTo(21, 9);
                a.lineTo(17, 12.5f);
                a.close();
                a.moveTo(7, 11.5f);
                a.lineTo(3, 15);
                a.lineTo(7, 18.5f);
                a.close();
                cv.drawPath(a, p);
                if (badge != null) {
                    p.setTextSize(7.5f);
                    p.setTextAlign(Paint.Align.CENTER);
                    cv.drawText(badge, 12, 14.2f, p);
                    p.setTextAlign(Paint.Align.LEFT);
                }
                break;
            case SHUFFLE:
                p.setStyle(Paint.Style.STROKE);
                a.moveTo(4, 7);
                a.lineTo(8, 7);
                a.lineTo(15, 17);
                a.lineTo(18, 17);
                a.moveTo(4, 17);
                a.lineTo(8, 17);
                a.lineTo(15, 7);
                a.lineTo(18, 7);
                cv.drawPath(a, p);
                p.setStyle(Paint.Style.FILL);
                Path b = new Path();
                b.moveTo(17, 4.5f);
                b.lineTo(21, 7);
                b.lineTo(17, 9.5f);
                b.close();
                b.moveTo(17, 14.5f);
                b.lineTo(21, 17);
                b.lineTo(17, 19.5f);
                b.close();
                cv.drawPath(b, p);
                break;
            case MOON:
                a.addCircle(12, 12, 8, Path.Direction.CW);
                Path m = new Path();
                m.addCircle(16.5f, 8.5f, 7, Path.Direction.CW);
                a.op(m, Path.Op.DIFFERENCE);
                cv.drawPath(a, p);
                break;
            case BACK:
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(2.6f);
                a.moveTo(15, 5);
                a.lineTo(8, 12);
                a.lineTo(15, 19);
                cv.drawPath(a, p);
                break;
            case MORE:
                cv.drawCircle(12, 5, 1.9f, p);
                cv.drawCircle(12, 12, 1.9f, p);
                cv.drawCircle(12, 19, 1.9f, p);
                break;
            case NOTE:
                cv.drawCircle(9, 17.5f, 3.3f, p);
                cv.drawRoundRect(11.2f, 5, 13.3f, 17.5f, 1, 1, p);
                a.moveTo(13.3f, 5);
                a.cubicTo(17, 6, 19, 8, 18.5f, 12);
                a.lineTo(16.5f, 12);
                a.cubicTo(16.5f, 9.5f, 15, 8.5f, 13.3f, 8.5f);
                a.close();
                cv.drawPath(a, p);
                break;
            case PLUS:
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(2.6f);
                cv.drawLine(12, 5, 12, 19, p);
                cv.drawLine(5, 12, 19, 12, p);
                break;
            default:
                break;
        }
        cv.restore();
    }
}

final class Art {
    private static final LruCache<String, Bitmap> cache = new LruCache<>(30);
    private static final Map<String, byte[]> jpegs = new HashMap<>();
    private static final Map<String, Bitmap> holders = new HashMap<>();

    static Bitmap load(Context c, String path, int maxPx) {
        if (path == null || path.isEmpty()) return null;
        String key = path + "@" + maxPx;
        Bitmap b = cache.get(key);
        if (b != null) return b;
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            InputStream in = c.getAssets().open(path);
            try {
                BitmapFactory.decodeStream(in, null, o);
            } finally {
                in.close();
            }
            int s = 1;
            while (o.outWidth / (s * 2) >= maxPx && o.outHeight / (s * 2) >= maxPx) s *= 2;
            o.inJustDecodeBounds = false;
            o.inSampleSize = s;
            in = c.getAssets().open(path);
            try {
                b = BitmapFactory.decodeStream(in, null, o);
            } finally {
                in.close();
            }
            if (b != null) cache.put(key, b);
            return b;
        } catch (Exception e) {
            return null;
        }
    }

    static synchronized byte[] jpeg(Context c, String path) {
        if (path == null || path.isEmpty()) return null;
        byte[] j = jpegs.get(path);
        if (j != null) return j;
        Bitmap b = load(c, path, 256);
        if (b == null) return null;
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        b.compress(Bitmap.CompressFormat.JPEG, 85, bo);
        j = bo.toByteArray();
        jpegs.put(path, j);
        return j;
    }

    static synchronized Bitmap placeholder(int size, int bg, int fg) {
        String key = size + ":" + bg + ":" + fg;
        Bitmap b = holders.get(key);
        if (b != null) return b;
        b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        cv.drawColor(bg);
        Icon.draw(cv, new Paint(Paint.ANTI_ALIAS_FLAG), Icon.NOTE, size * 0.25f, size * 0.25f, size * 0.5f, fg, true, null);
        holders.put(key, b);
        return b;
    }
}

final class Items {
    static MediaItem of(Context c, Config g, Config.Track t) {
        MediaMetadata.Builder m = new MediaMetadata.Builder()
                .setTitle(t.title)
                .setArtist(t.artist.isEmpty() ? g.appName : t.artist)
                .setAlbumTitle(g.appName);
        byte[] jp = Art.jpeg(c, g.coverOf(t));
        if (jp != null) m.setArtworkData(jp, MediaMetadata.PICTURE_TYPE_FRONT_COVER);
        return new MediaItem.Builder()
                .setMediaId(t.id)
                .setUri("asset:///" + t.file)
                .setMediaMetadata(m.build())
                .build();
    }
}

final class Sleep {
    private static final Handler h = new Handler(Looper.getMainLooper());
    private static long endAt = 0;
    private static final Runnable fire = new Runnable() {
        @Override
        public void run() {
            endAt = 0;
            Player p = PlaybackService.live;
            if (p != null) p.pause();
        }
    };

    static void set(int minutes) {
        h.removeCallbacks(fire);
        if (minutes <= 0) {
            endAt = 0;
            return;
        }
        endAt = System.currentTimeMillis() + minutes * 60000L;
        h.postDelayed(fire, minutes * 60000L);
    }

    static int remainingMin() {
        if (endAt == 0) return 0;
        return (int) Math.max(1, (endAt - System.currentTimeMillis() + 59999) / 60000);
    }
}

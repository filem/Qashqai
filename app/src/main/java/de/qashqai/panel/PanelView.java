package de.qashqai.panel;

import android.content.Context;
import android.graphics.*;
import android.view.MotionEvent;
import android.view.View;
import java.text.SimpleDateFormat;
import java.util.*;

/* Draws the whole panel in a virtual 620-wide coordinate system, made for half of a 1260x720 screen. */
public class PanelView extends View {
    public enum Mode { HOME, MUSIC, APPS }

    public interface Actions { void on(String id); }

    private static final int CYAN = 0xFF19D8F5, BG = 0xFF02070D, CARD = 0xFF08131F,
            LINE = 0xFF1C4662, GREY = 0xFF9AA9B8;

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Map<String, RectF> hits = new LinkedHashMap<>();
    private final Actions actions;
    private float scale = 1, left = 0, h = 660;
    private String pressed;

    Mode mode = Mode.HOME;
    /* Window mode: the panel takes the left half and frames the map window on the right. */
    boolean windows;
    float speed;
    int volume;
    boolean muted, playing;
    String title, artist;
    Bitmap art;
    long position, duration;

    public PanelView(Context c, Actions a) {
        super(c);
        actions = a;
    }

    /* Area for the app grid, in real pixels. */
    Rect appArea() {
        return new Rect((int) (left + 16 * scale), (int) (84 * scale),
                (int) (left + 604 * scale), (int) ((h - 136) * scale));
    }

    /* Where an app window on the left may sit: everything above the button bar. */
    Rect leftWindow() {
        return new Rect(0, 0, paneWidth(), (int) ((h - 124) * scale));
    }

    Rect rightWindow() {
        return new Rect(getWidth() / 2 + 8, 8, getWidth() - 8, getHeight() - 8);
    }

    private int paneWidth() { return windows ? getWidth() / 2 : getWidth(); }

    void layoutPane() {
        if (getWidth() == 0) return;
        scale = Math.min(paneWidth() / 620f, getHeight() / 660f);
        left = (paneWidth() - 620 * scale) / 2;
        h = getHeight() / scale;
    }

    @Override protected void onSizeChanged(int w, int height, int ow, int oh) {
        layoutPane();
    }

    @Override protected void onDraw(Canvas c) {
        c.drawColor(BG);
        hits.clear();
        if (windows) {
            RectF frame = new RectF(rightWindow());
            card(c, frame, 24);
            text(c, "Harita penceresi: dokun", frame.centerX(), frame.centerY(), 24 * scale,
                    GREY, Paint.Align.CENTER, false);
            /* Kept in panel coordinates, like every other touch target. */
            hit("right", new RectF((frame.left - left) / scale, frame.top / scale,
                    (frame.right - left) / scale, frame.bottom / scale));
        }
        c.save();
        c.translate(left, 0);
        c.scale(scale, scale);
        header(c);

        RectF main = new RectF(8, 76, 612, h - 128);
        card(c, main, 30);
        if (mode == Mode.HOME) {
            float stripTop = main.bottom - 124;
            gauge(c, main.top, stripTop);
            strip(c, new RectF(16, stripTop, 604, main.bottom - 8));
        } else if (mode == Mode.MUSIC) {
            music(c, new RectF(16, 84, 604, main.bottom - 8));
        }

        float top = h - 118, bottom = h - 8;
        button(c, "apps", "UYGULAMA", new RectF(8, top, 108, bottom), mode == Mode.APPS);
        button(c, "music", "MÜZİK", new RectF(114, top, 214, bottom), mode == Mode.MUSIC);
        button(c, "phone", "TELEFON", new RectF(220, top, 320, bottom), false);
        volumeBar(c, new RectF(326, top, 506, bottom));
        button(c, "settings", "AYARLAR", new RectF(512, top, 612, bottom), false);
        c.restore();
    }

    private void header(Canvas c) {
        /* With the gauge hidden, the speed takes the place of the title. */
        String title = mode == Mode.HOME ? "QASHQAI" : Math.round(speed) + " km/h";
        text(c, title, 12, 52, 30, Color.WHITE, Paint.Align.LEFT, true);
        String now = new SimpleDateFormat("HH:mm", Locale.GERMANY).format(new Date());
        text(c, now, 608, 54, 40, Color.WHITE, Paint.Align.RIGHT, true);
    }

    private void volumeBar(Canvas c, RectF r) {
        card(c, r, 28);
        float y = r.centerY();
        hit("down", new RectF(r.left, r.top, r.left + 60, r.bottom));
        hit("mute", new RectF(r.left + 60, r.top, r.right - 60, r.bottom));
        hit("up", new RectF(r.right - 60, r.top, r.right, r.bottom));
        text(c, "−", r.left + 30, y + 16, 50, Color.WHITE, Paint.Align.CENTER, false);
        text(c, "+", r.right - 30, y + 16, 50, Color.WHITE, Paint.Align.CENTER, false);
        icon(c, muted ? "mute" : "volume", r.centerX(), y - 20, 40, Color.WHITE);
        text(c, String.valueOf(volume), r.centerX(), y + 36, 30, Color.WHITE, Paint.Align.CENTER, true);
    }

    /* One-row player for the home screen. */
    private void strip(Canvas c, RectF r) {
        card(c, r, 24);
        float y = r.centerY();
        RectF cover = new RectF(r.left + 12, y - 42, r.left + 96, y + 42);
        cover(c, cover);
        c.save();
        c.clipRect(cover.right + 12, r.top, r.right - 262, r.bottom);
        text(c, title == null ? "Müzik" : title, cover.right + 14, y - 6, 28,
                Color.WHITE, Paint.Align.LEFT, true);
        text(c, artist == null ? "Şarkı bilgisi yok" : artist, cover.right + 14, y + 30, 22,
                GREY, Paint.Align.LEFT, false);
        c.restore();
        round(c, "prev", r.right - 216, y, 36);
        round(c, "play", r.right - 132, y, 42);
        round(c, "next", r.right - 48, y, 36);
    }

    private void cover(Canvas c, RectF cover) {
        if (art != null) {
            c.drawBitmap(art, null, cover, p);
        } else {
            p.setStyle(Paint.Style.FILL);
            p.setShader(new LinearGradient(cover.left, cover.top, cover.right, cover.bottom,
                    0xFF2A1670, 0xFFE0469C, Shader.TileMode.CLAMP));
            c.drawRoundRect(cover, 16, 16, p);
            p.setShader(null);
            icon(c, "music", cover.centerX(), cover.centerY(), cover.width() * 0.5f, Color.WHITE);
        }
        hit("player", cover);
    }

    private void gauge(Canvas c, float top, float bottom) {
        float cx = 310, r = Math.min(270, (bottom - top) * 0.62f), cy = top + 30 + r;
        RectF oval = new RectF(cx - r, cy - r, cx + r, cy + r);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        for (int w = 34; w >= 10; w -= 12) {
            p.setStrokeWidth(w);
            p.setColor(w == 10 ? LINE : 0x1419D8F5);
            c.drawArc(oval, 165, 210, false, p);
        }
        p.setStrokeWidth(10);
        p.setColor(CYAN);
        c.drawArc(oval, 165, 210 * Math.min(speed, 220) / 220f, false, p);
        p.setStrokeWidth(3);
        for (int i = 0; i <= 22; i++) {
            double a = Math.toRadians(165 + i * 210 / 22.0);
            float cos = (float) Math.cos(a), sin = (float) Math.sin(a);
            p.setColor(i * 10 <= speed ? CYAN : GREY);
            float in = i % 2 == 0 ? r - 36 : r - 26;
            c.drawLine(cx + cos * in, cy + sin * in, cx + cos * (r - 16), cy + sin * (r - 16), p);
        }
        float mid = top + (bottom - top) * 0.45f;
        text(c, String.valueOf(Math.round(speed)), cx, mid, 150, Color.WHITE, Paint.Align.CENTER, true);
        text(c, "km/h", cx, mid + 44, 34, Color.WHITE, Paint.Align.CENTER, false);

        /* Road lines and a simple generic car seen from behind. */
        float base = bottom - 14;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(4);
        p.setColor(0x9919D8F5);
        for (int s = -1; s <= 1; s += 2) {
            c.drawLine(cx + s * 90, base - 90, cx + s * 210, base, p);
            c.drawLine(cx + s * 110, base - 80, cx + s * 290, base, p);
        }
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFFDDE6EE);
        c.drawRoundRect(cx - 62, base - 62, cx + 62, base - 14, 16, 16, p);
        c.drawRoundRect(cx - 46, base - 96, cx + 46, base - 46, 22, 22, p);
        p.setColor(CARD);
        c.drawRoundRect(cx - 36, base - 87, cx + 36, base - 60, 10, 10, p);
        c.drawRect(cx - 50, base - 14, cx - 32, base, p);
        c.drawRect(cx + 32, base - 14, cx + 50, base, p);
        p.setColor(0xFFFF3B3B);
        c.drawRoundRect(cx - 56, base - 50, cx - 34, base - 40, 4, 4, p);
        c.drawRoundRect(cx + 34, base - 50, cx + 56, base - 40, 4, 4, p);
    }

    private void music(Canvas c, RectF r) {
        card(c, r, 26);
        float controls = r.bottom - 58, bar = controls - 72;
        float size = Math.max(90, Math.min(260, bar - r.top - 60));
        RectF cover = new RectF(r.left + 24, r.top + 20, r.left + 24 + size, r.top + 20 + size);
        cover(c, cover);
        c.save();
        c.clipRect(cover.right + 20, r.top, r.right - 20, bar - 20);
        text(c, title == null ? "Müzik" : title, cover.right + 24, cover.top + 40, 36,
                Color.WHITE, Paint.Align.LEFT, true);
        text(c, artist == null ? "Şarkı bilgisi yok" : artist, cover.right + 24, cover.top + 82, 28,
                GREY, Paint.Align.LEFT, false);
        c.restore();

        float x0 = r.left + 110, x1 = r.right - 110;
        float done = duration > 0 ? Math.max(0, Math.min(1, position / (float) duration)) : 0;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(8);
        p.setColor(LINE);
        c.drawLine(x0, bar, x1, bar, p);
        p.setColor(CYAN);
        c.drawLine(x0, bar, x0 + (x1 - x0) * done, bar, p);
        p.setStyle(Paint.Style.FILL);
        c.drawCircle(x0 + (x1 - x0) * done, bar, 13, p);
        text(c, time(position), r.left + 22, bar + 9, 24, GREY, Paint.Align.LEFT, false);
        text(c, time(duration), r.right - 22, bar + 9, 24, GREY, Paint.Align.RIGHT, false);

        round(c, "prev", r.centerX() - 170, controls, 40);
        round(c, "play", r.centerX(), controls, 48);
        round(c, "next", r.centerX() + 170, controls, 40);
    }

    private static String time(long ms) {
        long s = Math.max(0, ms / 1000);
        return String.format(Locale.ROOT, "%02d:%02d", s / 60, s % 60);
    }

    private void round(Canvas c, String id, float x, float y, float r) {
        RectF box = new RectF(x - r, y - r, x + r, y + r);
        if (id.equals("play") || id.equals(pressed)) glow(c, box, r);
        else card(c, box, r);
        String shape = id.equals("play") && playing ? "pause" : id;
        icon(c, shape, x, y, r, Color.WHITE);
        hit(id, box);
    }

    private void button(Canvas c, String id, String label, RectF r, boolean on) {
        if (on || id.equals(pressed)) glow(c, r, 28);
        else card(c, r, 28);
        icon(c, id, r.centerX(), r.top + 44, 46, Color.WHITE);
        text(c, label, r.centerX(), r.bottom - 16, 18, Color.WHITE, Paint.Align.CENTER, true);
        hit(id, r);
    }

    private void card(Canvas c, RectF r, float radius) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(CARD);
        c.drawRoundRect(r, radius, radius, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2);
        p.setColor(LINE);
        c.drawRoundRect(r, radius, radius, p);
    }

    private void glow(Canvas c, RectF r, float radius) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFF0B3344);
        c.drawRoundRect(r, radius, radius, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(10);
        p.setColor(0x3319D8F5);
        c.drawRoundRect(r, radius, radius, p);
        p.setStrokeWidth(3);
        p.setColor(CYAN);
        c.drawRoundRect(r, radius, radius, p);
    }

    private void text(Canvas c, String s, float x, float y, float size, int color,
                      Paint.Align align, boolean bold) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
        p.setTextSize(size);
        p.setTextAlign(align);
        p.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        c.drawText(s, x, y, p);
    }

    /* Own line icons on a 24x24 grid. */
    private void icon(Canvas c, String id, float x, float y, float size, int color) {
        c.save();
        c.translate(x - size / 2, y - size / 2);
        c.scale(size / 24, size / 24);
        p.setColor(color);
        p.setStrokeWidth(2);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setStyle(Paint.Style.STROKE);
        Path a = new Path();
        switch (id) {
            case "home":
                poly(a, 3, 11, 12, 3, 21, 11);
                poly(a, 5, 10, 5, 21, 19, 21, 19, 10);
                break;
            case "right":
                a.addRoundRect(3, 4, 21, 20, 2, 2, Path.Direction.CW);
                poly(a, 12, 4, 12, 20);
                break;
            case "music":
                poly(a, 9, 18, 9, 5, 20, 3, 20, 16);
                a.addCircle(6, 18, 3, Path.Direction.CW);
                a.addCircle(17, 16, 3, Path.Direction.CW);
                break;
            case "phone":
                a.moveTo(5, 4);
                a.lineTo(9, 4);
                a.lineTo(11, 9);
                a.lineTo(8.5f, 11);
                a.quadTo(10.5f, 15, 13, 15.5f);
                a.lineTo(15, 13);
                a.lineTo(20, 15);
                a.lineTo(20, 19);
                a.quadTo(20, 21, 17, 20.5f);
                a.quadTo(5, 18, 3.5f, 6);
                a.quadTo(3.5f, 4, 5, 4);
                break;
            case "bluetooth":
                poly(a, 7, 7, 17, 17, 12, 22, 12, 2, 17, 7, 7, 17);
                break;
            case "apps":
                for (int i = 0; i < 4; i++) {
                    float bx = 3 + (i % 2) * 11, by = 3 + (i / 2) * 11;
                    a.addRoundRect(bx, by, bx + 7, by + 7, 1.5f, 1.5f, Path.Direction.CW);
                }
                break;
            case "settings":
                a.addCircle(12, 12, 3, Path.Direction.CW);
                a.addCircle(12, 12, 7.5f, Path.Direction.CW);
                for (int i = 0; i < 8; i++) {
                    double t = i * Math.PI / 4;
                    float cos = (float) Math.cos(t), sin = (float) Math.sin(t);
                    poly(a, 12 + cos * 7.5f, 12 + sin * 7.5f, 12 + cos * 10.5f, 12 + sin * 10.5f);
                }
                break;
            case "volume":
            case "mute":
                poly(a, 3, 9, 7, 9, 12, 5, 12, 19, 7, 15, 3, 15, 3, 9);
                if (id.equals("mute")) {
                    poly(a, 16, 9, 22, 15);
                    poly(a, 22, 9, 16, 15);
                } else {
                    a.addArc(8, 7, 18, 17, -50, 100);
                    a.addArc(6, 3, 22, 21, -50, 100);
                }
                break;
            default:
                p.setStyle(Paint.Style.FILL);
                if (id.equals("play")) {
                    poly(a, 8, 5, 19, 12, 8, 19, 8, 5);
                } else if (id.equals("pause")) {
                    a.addRect(7, 5, 10, 19, Path.Direction.CW);
                    a.addRect(14, 5, 17, 19, Path.Direction.CW);
                } else if (id.equals("next")) {
                    poly(a, 5, 6, 15, 12, 5, 18, 5, 6);
                    a.addRect(16, 6, 19, 18, Path.Direction.CW);
                } else {
                    poly(a, 19, 6, 9, 12, 19, 18, 19, 6);
                    a.addRect(5, 6, 8, 18, Path.Direction.CW);
                }
        }
        c.drawPath(a, p);
        c.restore();
    }

    private static void poly(Path a, float... xy) {
        a.moveTo(xy[0], xy[1]);
        for (int i = 2; i < xy.length; i += 2) a.lineTo(xy[i], xy[i + 1]);
    }

    private void hit(String id, RectF r) { hits.put(id, new RectF(r)); }

    private String find(MotionEvent e) {
        float x = (e.getX() - left) / scale, y = e.getY() / scale;
        for (Map.Entry<String, RectF> entry : hits.entrySet())
            if (entry.getValue().contains(x, y)) return entry.getKey();
        return null;
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        String id = find(e);
        if (e.getAction() == MotionEvent.ACTION_DOWN) {
            pressed = id;
        } else if (e.getAction() == MotionEvent.ACTION_UP) {
            pressed = null;
            if (id != null) actions.on(id);
        } else if (e.getAction() == MotionEvent.ACTION_CANCEL) {
            pressed = null;
        }
        invalidate();
        return true;
    }
}

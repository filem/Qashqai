package de.qashqai.panel;

import android.content.Context;
import android.graphics.*;
import android.view.View;

public class GaugeView extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float speed;

    public GaugeView(Context c) { super(c); }

    public void setSpeed(float kmh) { speed = kmh; invalidate(); }

    @Override protected void onDraw(Canvas c) {
        float cx = getWidth() / 2f, cy = getHeight() / 2f;
        float r = Math.min(cx, cy) * 0.94f;

        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(r * 0.04f);
        p.setColor(Color.rgb(30, 190, 255));
        c.drawCircle(cx, cy, r, p);

        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(r * 0.11f);
        for (int v = 0; v <= 220; v += 10) {
            double a = angle(v);
            float cos = (float) Math.cos(a), sin = (float) Math.sin(a);
            float inner = v % 20 == 0 ? 0.84f : 0.89f;
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(r * 0.015f);
            p.setColor(Color.WHITE);
            c.drawLine(cx + cos * r * inner, cy + sin * r * inner,
                       cx + cos * r * 0.95f, cy + sin * r * 0.95f, p);
            if (v % 20 == 0) {
                p.setStyle(Paint.Style.FILL);
                c.drawText(String.valueOf(v), cx + cos * r * 0.70f,
                           cy + sin * r * 0.70f + r * 0.04f, p);
            }
        }

        double a = angle(Math.min(speed, 220));
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(r * 0.035f);
        p.setColor(Color.RED);
        c.drawLine(cx, cy, cx + (float) Math.cos(a) * r * 0.80f,
                   cy + (float) Math.sin(a) * r * 0.80f, p);

        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.DKGRAY);
        c.drawCircle(cx, cy, r * 0.08f, p);
        p.setColor(Color.WHITE);
        p.setTextSize(r * 0.28f);
        c.drawText(String.valueOf(Math.round(speed)), cx, cy + r * 0.58f, p);
        p.setTextSize(r * 0.10f);
        c.drawText("km/h", cx, cy + r * 0.72f, p);
    }

    private double angle(float v) { return Math.toRadians(135 + v / 220f * 270); }
}

package com.kaelthr.phonetime;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/** Thin multi-app ring: separate flat arcs with a clear gap and round caps on both ends. */
public final class AppRingView extends View implements ChartAnimated {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private long[] values = new long[0];
    private int[] colors = new int[0];
    private int trackColor = 0xFF2A4767;
    private float strokeDp = 6.5f;
    private float animProgress = 1f;
    private final ChartEntrance entrance = new ChartEntrance(this, new ChartEntrance.Callback() {
        @Override public void onProgress(float progress) { animProgress = progress; }
    });

    @Override
    public void playChartAnimation(long delayMs) {
        entrance.play(delayMs, 760L, null);
    }

    public AppRingView(Context context) {
        super(context);
    }

    public void setData(long[] values, int[] colors) {
        this.values = values == null ? new long[0] : values;
        this.colors = colors == null ? new int[0] : colors;
        invalidate();
    }

    public void setThinStroke(float strokeDp) {
        this.strokeDp = strokeDp;
        invalidate();
    }

    public void setTrackColor(int color) {
        this.trackColor = color;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) return;
        float stroke = dp(strokeDp);
        float cx = w / 2f;
        float cy = h / 2f;
        float r = Math.min(w, h) / 2f - stroke / 2f - dp(1.5f);

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(stroke);

        long total = 0;
        for (long v : values) total += Math.max(0, v);
        if (total <= 0) {
            // Only an empty ring keeps the placeholder track; with data there is no gray underlay.
            paint.setColor(trackColor);
            canvas.drawCircle(cx, cy, r, paint);
            return;
        }

        rect.set(cx - r, cy - r, cx + r, cy + r);
        // The round caps extend by half a stroke at each end, so the angular gap
        // has to be wider than the stroke to leave a visible air gap between arcs.
        float gapDegrees = 8.0f;
        float start = -90f;
        for (int i = 0; i < values.length && i < colors.length; i++) {
            long v = Math.max(0, values[i]);
            if (v <= 0) continue;
            float sweep = 360f * v / total;
            float from = start + gapDegrees / 2f;
            float to = start + sweep - gapDegrees / 2f;
            // One continuous progress line grows clockwise from 12 o'clock:
            // earlier segments finish first, the current one is being drawn, later ones wait.
            float drawnLimit = 360f * Math.max(0f, Math.min(1f, animProgress));
            float segmentOffset = from + 90f; // 0 = top of the ring (-90 degrees)
            float remaining = drawnLimit - segmentOffset;
            if (remaining > 0f) {
                float visibleTo = Math.min(to, from + remaining);
                paint.setColor(colors[i]);
                canvas.drawArc(rect, from, visibleTo - from, false, paint);
            }
            start += sweep;
        }
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }
}

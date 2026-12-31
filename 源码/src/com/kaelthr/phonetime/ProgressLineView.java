package com.kaelthr.phonetime;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

/** Thin rounded progress line used by ranking rows. */
public final class ProgressLineView extends View implements ChartAnimated {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private float progress = 0f;
    private int trackColor = 0xFFDCE7F4;
    private int fillColor = 0xFF3E72D8;
    private float animProgress = 1f;
    private final ChartEntrance entrance = new ChartEntrance(this, new ChartEntrance.Callback() {
        @Override public void onProgress(float p) { animProgress = p; }
    });

    @Override
    public void playChartAnimation(long delayMs) {
        entrance.play(delayMs, 560L, null);
    }

    public ProgressLineView(Context c) { super(c); }
    public ProgressLineView(Context c, AttributeSet a) { super(c, a); }

    public void setProgress(float p) {
        progress = Math.max(0f, Math.min(1f, p));
        invalidate();
    }

    public void setColors(int track, int fill) {
        trackColor = track;
        fillColor = fill;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) return;
        float r = h / 2f;
        paint.setColor(trackColor);
        rect.set(0f, 0f, w, h);
        canvas.drawRoundRect(rect, r, r, paint);
        float animated = progress * Math.max(0f, Math.min(1f, animProgress));
        if (animated > 0.001f) {
            paint.setColor(fillColor);
            float fillW = Math.min(w, Math.max(h, w * animated));
            rect.set(0f, 0f, fillW, h);
            canvas.drawRoundRect(rect, r, r, paint);
        }
    }
}

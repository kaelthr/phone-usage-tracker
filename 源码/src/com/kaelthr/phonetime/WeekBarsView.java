package com.kaelthr.phonetime;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/** Seven small rounded bars for the last seven days, today highlighted. */
public final class WeekBarsView extends View implements ChartAnimated {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private long[] values = new long[0];
    private String[] labels = new String[0];
    private float animProgress = 1f;
    private final ChartEntrance entrance = new ChartEntrance(this, new ChartEntrance.Callback() {
        @Override public void onProgress(float progress) { animProgress = progress; }
    });

    @Override
    public void playChartAnimation(long delayMs) {
        entrance.play(delayMs, 640L, null);
    }

    public WeekBarsView(Context context) {
        super(context);
    }

    public void setData(long[] values, String[] labels) {
        this.values = values == null ? new long[0] : values;
        this.labels = labels == null ? new String[0] : labels;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0 || values.length == 0) return;
        int n = values.length;
        float slot = w / (float) n;
        long max = 1;
        for (long v : values) max = Math.max(max, v);
        float labelBaseline = h - dp(1f);
        float barsBottom = h - dp(11.5f);
        float maxH = Math.max(dp(8f), barsBottom - dp(2f));
        float barW = dp(10f);
        float radius = dp(3.5f);
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        for (int i = 0; i < n; i++) {
            float cx = slot * (i + 0.5f);
            float local = Math.max(0f, Math.min(1f, (animProgress - i * 0.07f) / 0.58f));
            float targetH = Math.max(dp(2f), maxH * Math.max(0, values[i]) / (float) max);
            float bh = dp(2f) + (targetH - dp(2f)) * local;
            boolean today = i == n - 1;
            paint.setColor(today ? 0xFF2551A8 : 0xFFC9D8EA);
            rect.set(cx - barW / 2f, barsBottom - bh, cx + barW / 2f, barsBottom);
            canvas.drawRoundRect(rect, radius, radius, paint);
            if (i < labels.length && labels[i] != null) {
                paint.setTextSize(sp(9f));
                paint.setTextAlign(Paint.Align.CENTER);
                paint.setColor(today ? 0xFF2551A8 : 0xFF5B7086);
                paint.setFakeBoldText(today);
                canvas.drawText(labels[i], cx, labelBaseline, paint);
                paint.setFakeBoldText(false);
            }
        }
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }

    private float sp(float v) {
        return v * getResources().getDisplayMetrics().scaledDensity;
    }
}

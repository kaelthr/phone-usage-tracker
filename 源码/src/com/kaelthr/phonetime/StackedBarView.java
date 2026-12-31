package com.kaelthr.phonetime;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

/** A single horizontal composition bar with semantic category colors. */
public final class StackedBarView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private long[] values = new long[0];
    private int[] colors = new int[0];

    public StackedBarView(Context c) { super(c); }
    public StackedBarView(Context c, AttributeSet a) { super(c, a); }

    public void setData(long[] values, int[] colors) {
        this.values = values == null ? new long[0] : values;
        this.colors = colors == null ? new int[0] : colors;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) return;
        long total = 0;
        for (long v : values) total += Math.max(0, v);
        if (total <= 0) return;
        float gap = dp(3);
        int visible = 0;
        for (long v : values) if (v > 0) visible++;
        if (visible == 0) return;
        float available = w - gap * Math.max(0, visible - 1);
        float x = 0;
        float r = h / 2f;
        for (int i = 0; i < values.length; i++) {
            long v = Math.max(0, values[i]);
            if (v <= 0) continue;
            float sw = available * v / (float) total;
            paint.setColor(i < colors.length ? colors[i] : 0xFFA9B7C7);
            RectF rect = new RectF(x, 0, x + sw, h);
            canvas.drawRoundRect(rect, Math.min(r, sw / 2f), Math.min(r, sw / 2f), paint);
            x += sw + gap;
        }
    }

    private float dp(float v) { return v * getResources().getDisplayMetrics().density; }
}

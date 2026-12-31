package com.kaelthr.phonetime;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

/** Rounded donut used by the time-composition detail page. */
public final class DonutChartView extends View implements ChartAnimated {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private long[] values = new long[0];
    private int[] colors = new int[0];
    private int trackColor = 0xFFDCE7F4;
    private int selectedIndex = -1;
    private OnSliceSelectedListener selectedListener;
    private float animProgress = 1f;
    private final ChartEntrance entrance = new ChartEntrance(this, new ChartEntrance.Callback() {
        @Override public void onProgress(float p) { animProgress = p; }
    });

    @Override
    public void playChartAnimation(long delayMs) {
        entrance.play(delayMs, 760L, null);
    }

    public interface OnSliceSelectedListener {
        void onSliceSelected(int index);
    }

    public DonutChartView(Context context) {
        super(context);
        setClickable(true);
        setFocusable(true);
    }

    public void setOnSliceSelectedListener(OnSliceSelectedListener listener) {
        this.selectedListener = listener;
    }

    public void setSelectedIndex(int index) {
        this.selectedIndex = index;
        invalidate();
    }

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
        float stroke = Math.min(w, h) * 0.145f;
        float r = Math.min(w, h) / 2f - stroke / 2f - dp(1);
        float cx = w / 2f;
        float cy = h / 2f;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(stroke);
        long total = 0;
        for (long v : values) total += Math.max(0, v);
        if (total <= 0) {
            // Only an empty donut keeps the placeholder track; no gray underlay behind real slices.
            paint.setColor(trackColor);
            canvas.drawCircle(cx, cy, r, paint);
            return;
        }
        rect.set(cx - r, cy - r, cx + r, cy + r);
        float start = -90f;
        int n = Math.min(values.length, colors.length);
        int selectedPos = -1;
        float selectedStart = 0f;
        float selectedSweep = 0f;
        float progress = Math.max(0f, Math.min(1f, animProgress));
        float baseStart = start;
        for (int i = 0; i < n; i++) {
            long v = Math.max(0, values[i]);
            if (v <= 0) continue;
            float sweep = 360f * v / total;
            if (i == selectedIndex) {
                selectedPos = i;
                selectedStart = start;
                selectedSweep = sweep;
            }
            float fromTop = start - baseStart;
            float visible = Math.max(0f, Math.min(sweep, 360f * progress - fromTop));
            if (visible > 0.01f) {
                paint.setColor(colors[i]);
                canvas.drawArc(rect, start, visible, false, paint);
            }
            start += sweep;
        }
        if (selectedPos >= 0 && selectedSweep > 0 && progress >= 0.999f) {
            paint.setColor(colors[selectedPos]);
            paint.setStrokeWidth(stroke + dp(4));
            canvas.drawArc(rect, selectedStart, selectedSweep, false, paint);
            paint.setStrokeWidth(stroke);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) return true;
        if (event.getActionMasked() != MotionEvent.ACTION_UP) return super.onTouchEvent(event);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0 || values.length == 0) return true;
        float cx = w / 2f;
        float cy = h / 2f;
        float stroke = Math.min(w, h) * 0.145f;
        float r = Math.min(w, h) / 2f - stroke / 2f - dp(1);
        float dx = event.getX() - cx;
        float dy = event.getY() - cy;
        float dist = (float) Math.sqrt(dx * dx + dy * dy);
        // Generous vertical/horizontal ring hit area; the center hole is not a slice.
        if (dist < Math.max(0f, r - stroke / 2f - dp(14)) || dist > r + stroke / 2f + dp(12)) return true;
        long total = 0;
        for (long v : values) total += Math.max(0, v);
        if (total <= 0) return true;
        float angle = (float) Math.toDegrees(Math.atan2(dy, dx));
        angle = (angle + 90f + 360f) % 360f;
        float start = 0f;
        for (int i = 0; i < values.length; i++) {
            long v = Math.max(0, values[i]);
            if (v <= 0) continue;
            float sweep = 360f * v / total;
            if (angle >= start - 2f && angle <= start + sweep + 2f) {
                selectedIndex = i;
                invalidate();
                if (selectedListener != null) selectedListener.onSliceSelected(i);
                return true;
            }
            start += sweep;
        }
        return true;
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }
}

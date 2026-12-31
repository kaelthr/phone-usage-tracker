package com.kaelthr.phonetime;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

/** Rounded vertical bars used for 7/30-day usage trends and App detail. */
public final class BarChartView extends View implements ChartAnimated {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private long[] values = new long[0];
    private String[] labels = new String[0];
    private int highlightIndex = -1;
    private int accent = 0xFF3E72D8;
    private int faded = 0xFFB8D1F3;
    private int textColor = 0xFF5B7086;
    private int normalColor = -1;
    private int emptyColor = 0;
    private boolean drawEmpty = false;
    private boolean hourMode = false;
    private String peakLabel = null;
    private int selectedIndex = -1;
    private float downX = 0f;
    private float animProgress = 1f;
    private final ChartEntrance entrance = new ChartEntrance(this, new ChartEntrance.Callback() {
        @Override public void onProgress(float p) { animProgress = p; }
    });

    @Override
    public void playChartAnimation(long delayMs) {
        entrance.play(delayMs, 660L, new android.view.animation.DecelerateInterpolator(1.6f));
    }
    private OnBarSelectedListener selectedListener;

    public interface OnBarSelectedListener {
        void onBarSelected(int index, long seconds);
    }

    public BarChartView(Context c) { super(c); init(); }
    public BarChartView(Context c, AttributeSet a) { super(c, a); init(); }

    private void init() {
        setClickable(true);
        setFocusable(true);
    }

    public void setOnBarSelectedListener(OnBarSelectedListener listener) {
        this.selectedListener = listener;
    }

    /** Clears or sets the tapped bar. Peak highlighting and the peak label stay separate. */
    public void setSelectedIndex(int index) {
        this.selectedIndex = index;
        invalidate();
    }

    public void setData(long[] values, String[] labels, int highlightIndex) {
        this.values = values == null ? new long[0] : values;
        this.labels = labels == null ? new String[0] : labels;
        this.highlightIndex = highlightIndex;
        invalidate();
    }

    public void setColors(int accent, int faded, int textColor) {
        this.accent = accent;
        this.faded = faded;
        this.textColor = textColor;
        invalidate();
    }

    public void setRangeColors(int accent, int normal, int empty, int textColor) {
        this.accent = accent;
        this.normalColor = normal;
        this.emptyColor = empty;
        this.textColor = textColor;
        this.drawEmpty = true;
        invalidate();
    }

    public void setHourMode(boolean enabled, String peakLabel) {
        this.hourMode = enabled;
        this.peakLabel = peakLabel;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0 || values.length == 0) return;
        float labelH = dp(22);
        float chartH = h - labelH - dp(4);
        float top = peakLabel != null ? dp(19) : dp(2);
        long max = 0;
        for (long v : values) if (v > max) max = v;
        int n = values.length;
        float gap = n > 12 ? dp(3) : dp(10);
        float bw = Math.max(dp(4), (w - gap * (n - 1)) / n);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(sp(9));
        int labelStep = n > 12 ? Math.max(1, n / 6) : 1;
        for (int i = 0; i < n; i++) {
            float left = i * (bw + gap);
            float bh = max <= 0 ? 0 : chartH * Math.max(0, values[i]) / (float) max;
            float rr = Math.min(dp(6), bw / 2f);
            if (drawEmpty) {
                paint.setColor(emptyColor);
                rect.set(left, top, left + bw, top + chartH);
                canvas.drawRoundRect(rect, rr, rr, paint);
            }
            float local = Math.max(0f, Math.min(1f, (animProgress - i * 0.022f) / 0.62f));
            float animatedBh = bh * local;
            if (animatedBh > dp(0.5f)) {
                // Only a tapped bar is emphasized; the peak stays the same color until selected.
                paint.setColor(i == selectedIndex ? accent : (normalColor >= 0 ? normalColor : faded));
                rect.set(left, top + chartH - animatedBh, left + bw, top + chartH);
                canvas.drawRoundRect(rect, rr, rr, paint);
                if (i == selectedIndex) {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(Math.max(dp(1f), dp(1.4f)));
                    paint.setColor(0x662551A8);
                    float ex = dp(1f);
                    rect.set(left - ex, top + chartH - animatedBh - ex,
                            left + bw + ex, top + chartH + ex);
                    canvas.drawRoundRect(rect, rr + ex, rr + ex, paint);
                    paint.setStyle(Paint.Style.FILL);
                }
            }
            boolean showLabel = hourMode ? (labels.length > i && labels[i] != null && !labels[i].isEmpty())
                    : (n <= 12 || i % labelStep == 0 || i == n - 1);
            if (showLabel && labels.length > i) {
                paint.setColor(i == selectedIndex ? 0xFF2551A8 : textColor);
                paint.setFakeBoldText(i == selectedIndex);
                float textWidth = paint.measureText(labels[i]);
                float tx = Math.max(textWidth / 2f, Math.min(w - textWidth / 2f, left + bw / 2f));
                canvas.drawText(labels[i], tx, h - dp(4), paint);
                paint.setFakeBoldText(false);
            }
        }
        if (peakLabel != null && max > 0 && selectedIndex >= 0 && selectedIndex == highlightIndex && highlightIndex < n) {
            float cx = highlightIndex * (bw + gap) + bw / 2f;
            paint.setColor(accent);
            paint.setFakeBoldText(true);
            paint.setColor(0xFF2551A8);
            float tw = paint.measureText(peakLabel);
            float tx = Math.max(tw / 2f, Math.min(w - tw / 2f, cx));
            canvas.drawText(peakLabel, tx, top - dp(5), paint);
            paint.setFakeBoldText(false);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (values.length == 0) return super.onTouchEvent(event);
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = event.getX();
                return true;
            case MotionEvent.ACTION_UP:
                if (Math.abs(event.getX() - downX) > dp(12)) return true;
                int n = values.length;
                float gap = n > 12 ? dp(3) : dp(10);
                float bw = Math.max(dp(4), (getWidth() - gap * (n - 1)) / n);
                int idx = (int) Math.floor(event.getX() / (bw + gap));
                if (idx >= 0 && idx < n) {
                    selectedIndex = idx;
                    invalidate();
                    if (selectedListener != null) selectedListener.onBarSelected(idx, values[idx]);
                }
                return true;
            default:
                return super.onTouchEvent(event);
        }
    }

    private float dp(float v) { return v * getResources().getDisplayMetrics().density; }
    private float sp(float v) { return v * getResources().getDisplayMetrics().scaledDensity; }
}

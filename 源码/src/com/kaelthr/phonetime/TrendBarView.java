package com.kaelthr.phonetime;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.MotionEvent;
import android.view.View;

/** Upgraded trend chart: soft grid, dashed average line, gradient bars and tap-to-select. */
public final class TrendBarView extends View implements ChartAnimated {
    public interface OnBarSelectedListener {
        void onBarSelected(int index, String label, long seconds);
    }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF barRect = new RectF();
    private DashPathEffect dashedEffect;
    private LinearGradient[] normalShaders = new LinearGradient[0];
    private LinearGradient[] activeShaders = new LinearGradient[0];
    private int shaderVersion = -1;
    private int shaderCount = -1;
    private long shaderMax = -1L;
    private float shaderBottom = Float.NaN;
    private float shaderChartH = Float.NaN;
    private int dataVersion = 0;
    private long[] values = new long[0];
    private String[] labels = new String[0];
    private int highlightIndex = -1;
    private long average = 0;
    private int selectedIndex = -1;
    private OnBarSelectedListener listener;
    private float animProgress = 1f;
    private final ChartEntrance entrance = new ChartEntrance(this, new ChartEntrance.Callback() {
        @Override public void onProgress(float p) { animProgress = p; }
    });

    @Override
    public void playChartAnimation(long delayMs) {
        entrance.play(delayMs, 680L, null);
    }

    public TrendBarView(Context context) {
        super(context);
    }

    public void setData(long[] values, String[] labels, int highlightIndex, long average) {
        this.values = values == null ? new long[0] : values;
        this.labels = labels == null ? new String[0] : labels;
        this.highlightIndex = highlightIndex;
        this.average = average;
        this.selectedIndex = -1;
        this.dataVersion++;
        invalidate();
    }

    public void setOnBarSelectedListener(OnBarSelectedListener listener) {
        this.listener = listener;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        int n = values.length;
        if (n == 0) return super.onTouchEvent(event);
        if (event.getAction() == MotionEvent.ACTION_DOWN) {
            float left = dp(6);
            float right = getWidth() - dp(6);
            float slot = (right - left) / n;
            int idx = (int) ((event.getX() - left) / slot);
            idx = Math.max(0, Math.min(n - 1, idx));
            selectedIndex = idx;
            invalidate();
            if (listener != null) {
                String label = idx < labels.length ? labels[idx] : "";
                listener.onBarSelected(idx, label, values[idx]);
            }
            performClick();
            return true;
        }
        return true;
    }

    @Override
    public boolean performClick() {
        super.performClick();
        return true;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0 || values.length == 0) return;
        int n = values.length;
        float left = dp(6);
        float right = w - dp(6);
        float top = dp(24);
        float bottom = h - dp(24);
        float chartH = Math.max(1f, bottom - top);
        long max = 1;
        for (long v : values) max = Math.max(max, v);
        max = Math.max(max, Math.max(0, average));
        if (max <= 0) max = 1;

        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        float gridHi = Math.max(1f, dp(1f));
        for (int g = 0; g <= 3; g++) {
            float y = bottom - chartH * g / 3f;
            paint.setColor(g == 0 ? 0xFFD7E2F0 : 0xFFE8EEF6);
            canvas.drawRect(left, y - gridHi / 2f, right, y + gridHi / 2f, paint);
        }

        if (average > 0) {
            float ay = bottom - chartH * average / (float) max;
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(1.2f));
            paint.setColor(0xFF9BB3D1);
            if (dashedEffect == null) dashedEffect = new DashPathEffect(new float[]{dp(4f), dp(4f)}, 0f);
            paint.setPathEffect(dashedEffect);
            canvas.drawLine(left, ay, right, ay, paint);
            paint.setPathEffect(null);
            paint.setStyle(Paint.Style.FILL);
        }

        float slot = (right - left) / n;
        float barW = Math.min(dp(18f), slot * 0.56f);
        if (barW < dp(2f)) barW = dp(2f);
        float radius = Math.min(barW / 2f, dp(5f));
        int active = selectedIndex >= 0 ? selectedIndex : highlightIndex;
        // Gradients depend only on data and geometry; build them once and reuse every frame.
        if (shaderVersion != dataVersion || shaderCount != n || shaderMax != max
                || shaderBottom != bottom || shaderChartH != chartH) {
            if (normalShaders.length != n) {
                normalShaders = new LinearGradient[n];
                activeShaders = new LinearGradient[n];
            }
            for (int i = 0; i < n; i++) {
                long v = Math.max(0, values[i]);
                float fullBh = Math.max(dp(2f), chartH * v / (float) max);
                float barTop = bottom - fullBh;
                normalShaders[i] = new LinearGradient(0, barTop, 0, bottom,
                        new int[]{0xFFCBDDF5, 0xFF9FBCE7}, null, Shader.TileMode.CLAMP);
                activeShaders[i] = new LinearGradient(0, barTop, 0, bottom,
                        new int[]{0xFF6D9CEA, 0xFF2551A8}, null, Shader.TileMode.CLAMP);
            }
            shaderVersion = dataVersion;
            shaderCount = n;
            shaderMax = max;
            shaderBottom = bottom;
            shaderChartH = chartH;
        }
        for (int i = 0; i < n; i++) {
            float cx = left + slot * (i + 0.5f);
            long v = Math.max(0, values[i]);
            if (v <= 0) {
                paint.setColor(0xFFE3ECF7);
                canvas.drawRoundRect(new RectF(cx - barW / 2f, bottom - dp(2f), cx + barW / 2f, bottom),
                        dp(1f), dp(1f), paint);
                continue;
            }
            float local = Math.max(0f, Math.min(1f, (animProgress - i * (0.32f / Math.max(1, n))) / 0.68f));
            if (local <= 0f) continue;
            float fullBh = Math.max(dp(2f), chartH * v / (float) max);
            float targetTopY = bottom - fullBh;
            paint.setShader(i == active ? activeShaders[i] : normalShaders[i]);
            // Grow by scaling the already-styled bar from the baseline instead of rebuilding shaders.
            canvas.save();
            canvas.translate(0f, bottom);
            canvas.scale(1f, local);
            canvas.translate(0f, -bottom);
            barRect.set(cx - barW / 2f, targetTopY, cx + barW / 2f, bottom);
            canvas.drawRoundRect(barRect, radius, radius, paint);
            canvas.restore();
            paint.setShader(null);
        }

        paint.setTextSize(sp(9f));
        paint.setTextAlign(Paint.Align.CENTER);
        int step = n <= 7 ? 1 : (n <= 12 ? 2 : 5);
        for (int i = 0; i < n; i++) {
            if (!(i == 0 || i == n - 1 || i % step == 0)) continue;
            if (i >= labels.length || labels[i] == null) continue;
            float cx = left + slot * (i + 0.5f);
            float tw = paint.measureText(labels[i]);
            cx = Math.max(tw / 2f, Math.min(w - tw / 2f, cx));
            paint.setColor(i == highlightIndex ? 0xFF2551A8 : 0xFF5B7086);
            paint.setFakeBoldText(i == highlightIndex);
            canvas.drawText(labels[i], cx, h - dp(3f), paint);
            paint.setFakeBoldText(false);
        }

        if (active >= 0 && active < n && values[active] > 0) {
            String text = format(values[active]);
            paint.setTextSize(sp(10f));
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setColor(0xFF2551A8);
            paint.setFakeBoldText(true);
            float tw = paint.measureText(text);
            float cx = left + slot * (active + 0.5f);
            cx = Math.max(tw / 2f + dp(2f), Math.min(w - tw / 2f - dp(2f), cx));
            float barTop = bottom - chartH * values[active] / (float) max;
            float baseline = Math.max(sp(10f) + dp(2f), barTop - dp(6f));
            int valueAlpha = (int) (255f * Math.max(0f, Math.min(1f, (animProgress - 0.55f) / 0.40f)));
            if (valueAlpha > 0) {
                paint.setAlpha(valueAlpha);
                canvas.drawText(text, cx, baseline, paint);
                paint.setAlpha(255);
            }
            paint.setFakeBoldText(false);
        }
    }

    private String format(long seconds) {
        if (seconds <= 0) return "0秒";
        if (seconds < 60L) return seconds + "秒";
        long mins = seconds / 60L;
        long h = mins / 60L;
        long m = mins % 60L;
        if (h > 0) return h + "时" + (m > 0 ? m + "分" : "");
        return m + "分";
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }

    private float sp(float v) {
        return v * getResources().getDisplayMetrics().scaledDensity;
    }
}

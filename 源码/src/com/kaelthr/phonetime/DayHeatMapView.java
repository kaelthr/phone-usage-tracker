package com.kaelthr.phonetime;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

import java.util.Calendar;

/**
 * Month-style daily heatmap: seven columns (Mon..Sun), up to six week rows.
 * Each rounded cell is one day, shaded by total usage; tap a day for rich details.
 */
public final class DayHeatMapView extends View implements ChartAnimated {
    public interface OnDaySelectedListener {
        void onDaySelected(int index, long dayStartMs, long seconds);
    }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF cellRect = new RectF();
    private final RectF outlineRect = new RectF();
    private String[] dayLabels = new String[0];
    private int[] colorCache;
    private long colorMax = -1L;
    private final String[] weekNames = {"一", "二", "三", "四", "五", "六", "日"};
    private long[] dayStarts = new long[0];
    private long[] values = new long[0];
    private int firstDayOffset = 0;
    private int selectedIndex = -1;
    private OnDaySelectedListener listener;
    private float animProgress = 1f;
    private final ChartEntrance entrance = new ChartEntrance(this, new ChartEntrance.Callback() {
        @Override public void onProgress(float p) { animProgress = p; }
    });

    @Override
    public void playChartAnimation(long delayMs) {
        entrance.play(delayMs, 720L, null);
    }

    public DayHeatMapView(Context c) {
        super(c);
        setClickable(true);
        setFocusable(true);
    }

    public void setData(long[] dayStarts, long[] values) {
        this.dayStarts = dayStarts == null ? new long[0] : dayStarts;
        this.values = values == null ? new long[0] : values;
        this.selectedIndex = -1;
        this.colorCache = null;
        this.colorMax = -1L;
        Calendar cal = Calendar.getInstance();
        if (this.dayStarts.length > 0) {
            cal.setTimeInMillis(this.dayStarts[0]);
            int dow = cal.get(Calendar.DAY_OF_WEEK);
            firstDayOffset = (dow + 5) % 7;
        } else {
            firstDayOffset = 0;
        }
        int labelCount = Math.min(this.dayStarts.length, this.values.length);
        dayLabels = new String[labelCount];
        for (int i = 0; i < labelCount; i++) {
            cal.setTimeInMillis(this.dayStarts[i]);
            dayLabels[i] = String.valueOf(cal.get(Calendar.DAY_OF_MONTH));
        }
        invalidate();
    }

    public void setOnDaySelectedListener(OnDaySelectedListener listener) {
        this.listener = listener;
    }

    private int rowCount() {
        return Math.max(1, (firstDayOffset + values.length + 6) / 7);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        int n = Math.min(dayStarts.length, values.length);
        if (w <= 0 || h <= 0 || n == 0) return;
        int rows = rowCount();
        float header = dp(22);
        float gap = dp(4);
        float cw = (w - gap * 6) / 7f;
        float ch = (h - header - gap * (rows - 1)) / rows;
        long max = 1;
        for (int i = 0; i < n; i++) if (values[i] > max) max = values[i];

        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setTextSize(sp(9));
        paint.setFakeBoldText(false);
        paint.setColor(0xFF5B7086);
        paint.setTextAlign(Paint.Align.CENTER);
        for (int c = 0; c < 7; c++) {
            canvas.drawText(weekNames[c], c * (cw + gap) + cw / 2f, dp(13), paint);
        }
        if (colorCache == null || colorCache.length != n || colorMax != max) {
            colorCache = new int[n];
            for (int i = 0; i < n; i++) {
                colorCache[i] = heatColor(max <= 0 ? 0f : Math.max(0, values[i]) / (float) max);
            }
            colorMax = max;
        }
        float cellRadius = dp(8f);
        paint.setTextSize(sp(9.5f));
        boolean hasSelected = false;
        for (int i = 0; i < n; i++) {
            int pos = firstDayOffset + i;
            int col = pos % 7;
            int row = pos / 7;
            float x = col * (cw + gap);
            float y = header + row * (ch + gap);
            long v = Math.max(0, values[i]);
            float frac = max <= 0 ? 0f : v / (float) max;
            float lp = Math.max(0f, Math.min(1f, (animProgress - i * 0.016f) / 0.52f));
            if (lp > 0f) {
                float s = 0.55f + 0.45f * lp;
                float ccx = x + cw / 2f;
                float ccy = y + ch / 2f;
                float hw = cw * s / 2f;
                float hh = ch * s / 2f;
                int alpha = (int) (255f * lp);
                paint.setColor(colorCache[i]);
                paint.setAlpha(alpha);
                cellRect.set(ccx - hw, ccy - hh, ccx + hw, ccy + hh);
                canvas.drawRoundRect(cellRect, cellRadius, cellRadius, paint);
                if (i < dayLabels.length) {
                    paint.setTextAlign(Paint.Align.CENTER);
                    paint.setFakeBoldText(frac >= 0.52f);
                    paint.setColor(frac >= 0.52f ? 0xFFFFFFFF : 0xFF445C78);
                    paint.setAlpha(alpha);
                    float ty = ccy - (paint.ascent() + paint.descent()) / 2f;
                    canvas.drawText(dayLabels[i], ccx, ty, paint);
                    paint.setAlpha(255);
                }
            }
            if (i == selectedIndex && animProgress >= 0.999f) {
                outlineRect.set(x - dp(1.2f), y - dp(1.2f), x + cw + dp(1.2f), y + ch + dp(1.2f));
                hasSelected = true;
            }
        }
        paint.setFakeBoldText(false);
        if (hasSelected) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(1.8f));
            paint.setColor(0xFF2551A8);
            canvas.drawRoundRect(outlineRect, dp(9), dp(9), paint);
            paint.setStyle(Paint.Style.FILL);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (event.getAction() != MotionEvent.ACTION_DOWN) return true;
        int n = Math.min(dayStarts.length, values.length);
        if (n == 0) return true;
        int rows = rowCount();
        float w = getWidth();
        float h = getHeight();
        float header = dp(22);
        float gap = dp(4);
        float cw = (w - gap * 6) / 7f;
        float ch = (h - header - gap * (rows - 1)) / rows;
        float x = event.getX();
        float y = event.getY() - header;
        if (y < 0) return true;
        int col = (int) (x / (cw + gap));
        int row = (int) (y / (ch + gap));
        if (col < 0 || col > 6 || row < 0 || row >= rows) return true;
        int idx = row * 7 + col - firstDayOffset;
        if (idx < 0 || idx >= n) return true;
        selectedIndex = idx;
        invalidate();
        if (listener != null) listener.onDaySelected(idx, dayStarts[idx], values[idx]);
        performClick();
        return true;
    }

    @Override
    public boolean performClick() {
        super.performClick();
        return true;
    }

    private int heatColor(float f) {
        f = Math.max(0f, Math.min(1f, f));
        double t = Math.pow(f, 0.85);
        int r = (int) Math.round(226 + (63 - 226) * t);
        int g = (int) Math.round(236 + (105 - 236) * t);
        int b = (int) Math.round(248 + (184 - 248) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    private float dp(float v) { return v * getResources().getDisplayMetrics().density; }
    private float sp(float v) { return v * getResources().getDisplayMetrics().scaledDensity; }
}

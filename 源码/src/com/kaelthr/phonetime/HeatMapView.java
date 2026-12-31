package com.kaelthr.phonetime;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

/** Seven day rows x 24 hour columns; darker blue means more time. Tap a cell for its detail. */
public final class HeatMapView extends View implements ChartAnimated {
    public interface OnCellSelectedListener {
        void onCellSelected(int row, int col, long seconds, String rowLabel);
    }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF cellRect = new RectF();
    private final RectF outlineRect = new RectF();
    private int[][] colorCache;
    private long[][] values = new long[0][0];
    private String[] rowLabels = new String[0];
    private int selectedRow = -1;
    private int selectedCol = -1;
    private OnCellSelectedListener listener;
    private float animProgress = 1f;
    private final ChartEntrance entrance = new ChartEntrance(this, new ChartEntrance.Callback() {
        @Override public void onProgress(float p) { animProgress = p; }
    });

    @Override
    public void playChartAnimation(long delayMs) {
        entrance.play(delayMs, 760L, null);
    }

    public HeatMapView(Context c) { super(c); }
    public HeatMapView(Context c, android.util.AttributeSet a) { super(c, a); }

    public void setData(long[][] values, String[] rowLabels) {
        this.values = values == null ? new long[0][0] : values;
        this.rowLabels = rowLabels == null ? new String[0] : rowLabels;
        this.selectedRow = -1;
        this.selectedCol = -1;
        this.colorCache = null;
        invalidate();
    }

    public void setOnCellSelectedListener(OnCellSelectedListener listener) {
        this.listener = listener;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        int rows = Math.min(7, values.length);
        if (rows <= 0) return super.onTouchEvent(event);
        if (event.getAction() == MotionEvent.ACTION_DOWN) {
            float w = getWidth();
            float h = getHeight();
            float left = dp(24);
            float top = dp(4);
            float bottomLabel = dp(18);
            float gap = dp(3);
            float cw = (w - left - gap * 23) / 24f;
            float ch = (h - top - bottomLabel - gap * (rows - 1)) / rows;
            float x = event.getX() - left;
            float y = event.getY() - top;
            int col = (int) (x / (cw + gap));
            int row = (int) (y / (ch + gap));
            if (col >= 0 && col < 24 && row >= 0 && row < rows) {
                float cx = col * (cw + gap);
                float ry = row * (ch + gap);
                if (x >= cx && x <= cx + cw && y >= ry && y <= ry + ch) {
                    selectedRow = row;
                    selectedCol = col;
                    invalidate();
                    if (listener != null) {
                        String label = row < rowLabels.length ? rowLabels[row] : "";
                        listener.onCellSelected(row, col, values[row][col], label);
                    }
                    performClick();
                    return true;
                }
            }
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
        if (w <= 0 || h <= 0) return;
        int rows = Math.min(7, values.length);
        if (rows == 0) return;
        float left = dp(24);
        float top = dp(4);
        float bottomLabel = dp(18);
        float gap = dp(3);
        float cw = (w - left - gap * 23) / 24f;
        float ch = (h - top - bottomLabel - gap * (rows - 1)) / rows;
        long max = 1;
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < 24; c++) {
                if (values[r][c] > max) max = values[r][c];
            }
        }
        if (colorCache == null || colorCache.length != rows || colorCache[0].length != 24) {
            colorCache = new int[rows][24];
            for (int r = 0; r < rows; r++) {
                for (int c = 0; c < 24; c++) {
                    colorCache[r][c] = heatColor(values[r][c] / (float) max);
                }
            }
        }
        int[][] colorsForCells = colorCache;
        float cellRadius = dp(2f);
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setTextAlign(Paint.Align.LEFT);
        paint.setTextSize(sp(9));
        boolean hasSelected = false;
        for (int r = 0; r < rows; r++) {
            float y = top + r * (ch + gap);
            paint.setColor(0xFF5B7086);
            if (r < rowLabels.length) {
                canvas.drawText(rowLabels[r], 0, y + ch * 0.78f, paint);
            }
            for (int c = 0; c < 24; c++) {
                float x = left + c * (cw + gap);
                long v = values[r][c];
                float waveStart = (r * 24 + c) * 0.0026f;
                float lp = Math.max(0f, Math.min(1f, (animProgress - waveStart) / 0.48f));
                if (lp > 0f) {
                    float s = 0.55f + 0.45f * lp;
                    float ccx = x + cw / 2f;
                    float ccy = y + ch / 2f;
                    float hw = cw * s / 2f;
                    float hh = ch * s / 2f;
                    paint.setColor(colorsForCells[r][c]);
                    paint.setAlpha((int) (255f * lp));
                    cellRect.set(ccx - hw, ccy - hh, ccx + hw, ccy + hh);
                    canvas.drawRoundRect(cellRect, cellRadius, cellRadius, paint);
                    paint.setAlpha(255);
                }
                if (r == selectedRow && c == selectedCol && animProgress >= 0.999f) {
                    outlineRect.set(x - dp(0.7f), y - dp(0.7f), x + cw + dp(0.7f), y + ch + dp(0.7f));
                    hasSelected = true;
                }
            }
        }
        if (hasSelected) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setColor(0xFF2551A8);
            paint.setStrokeWidth(dp(1.8f));
            canvas.drawRoundRect(outlineRect, dp(3f), dp(3f), paint);
            paint.setStyle(Paint.Style.FILL);
        }
        paint.setColor(0xFF5B7086);
        paint.setTextAlign(Paint.Align.LEFT);
        canvas.drawText("00", left, h - dp(4), paint);
        paint.setTextAlign(Paint.Align.CENTER);
        canvas.drawText("06", left + (w - left) * 0.25f, h - dp(4), paint);
        canvas.drawText("12", left + (w - left) * 0.5f, h - dp(4), paint);
        canvas.drawText("18", left + (w - left) * 0.75f, h - dp(4), paint);
        paint.setTextAlign(Paint.Align.RIGHT);
        canvas.drawText("24", w, h - dp(4), paint);
    }

    private int heatColor(float f) {
        // soft blue scale matching the heat legend: #E2ECF8 -> #3F69B8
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

package com.kaelthr.phonetime;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

/** Horizontal capsule split into category shares; supports tapping a category segment. */
public final class CategorySplitBarView extends View implements ChartAnimated {
    public interface OnCategorySelectedListener {
        void onCategorySelected(int index);
    }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private long[] values = new long[0];
    private int[] colors = new int[0];
    private int selectedIndex = -1;
    private OnCategorySelectedListener listener;
    private float animProgress = 1f;
    private final ChartEntrance entrance = new ChartEntrance(this, new ChartEntrance.Callback() {
        @Override public void onProgress(float p) { animProgress = p; }
    });

    @Override
    public void playChartAnimation(long delayMs) {
        entrance.play(delayMs, 720L, null);
    }

    public CategorySplitBarView(Context context) {
        super(context);
    }

    public void setData(long[] values, int[] colors) {
        this.values = values == null ? new long[0] : values;
        this.colors = colors == null ? new int[0] : colors;
        this.selectedIndex = -1;
        invalidate();
    }

    public void setSelectedIndex(int index) {
        this.selectedIndex = index;
        invalidate();
    }

    public void setOnCategorySelectedListener(OnCategorySelectedListener listener) {
        this.listener = listener;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (event.getAction() == MotionEvent.ACTION_DOWN) {
            int touched = categoryAt(event.getX());
            if (touched >= 0) {
                if (listener != null) listener.onCategorySelected(touched);
                performClick();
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

    private int categoryAt(float x) {
        long total = 0;
        int visible = 0;
        for (int i = 0; i < values.length && i < colors.length; i++) {
            if (values[i] > 0) {
                total += values[i];
                visible++;
            }
        }
        if (total <= 0) return -1;
        float gap = dp(2f);
        float usable = getWidth() - gap * Math.max(0, visible - 1);
        float cursor = 0f;
        int lastPositive = -1;
        for (int i = 0; i < values.length && i < colors.length; i++) {
            if (values[i] <= 0) continue;
            float seg = usable * values[i] / (float) total;
            if (x >= cursor - gap / 2f && x <= cursor + seg + gap / 2f) return i;
            cursor += seg + gap;
            lastPositive = i;
        }
        return lastPositive;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) return;
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(null);
        long total = 0;
        int visible = 0;
        for (int i = 0; i < values.length && i < colors.length; i++) {
            if (values[i] > 0) {
                total += values[i];
                visible++;
            }
        }
        if (total <= 0) {
            paint.setColor(0xFFE7EFF9);
            rect.set(0f, 0f, w, h);
            canvas.drawRoundRect(rect, h / 2f, h / 2f, paint);
            return;
        }
        float gap = dp(2f);
        float usable = w - gap * Math.max(0, visible - 1);
        float x = 0f;
        float radius = h / 2f;
        float reveal = Math.max(0f, Math.min(1f, animProgress));
        canvas.save();
        canvas.clipRect(0f, 0f, w * reveal, h);
        for (int i = 0; i < values.length && i < colors.length; i++) {
            if (values[i] <= 0) continue;
            float seg = usable * values[i] / (float) total;
            boolean dim = selectedIndex >= 0 && selectedIndex != i;
            paint.setColor(colors[i]);
            paint.setAlpha(dim ? 70 : 255);
            rect.set(x, 0f, x + seg, h);
            canvas.drawRoundRect(rect, radius, radius, paint);
            x += seg + gap;
        }
        paint.setAlpha(255);
        canvas.restore();
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }
}

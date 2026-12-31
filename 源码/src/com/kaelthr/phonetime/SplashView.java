package com.kaelthr.phonetime;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.LinearInterpolator;

/**
 * 深靛蓝启动动画：时钟的长针顺时针转满一圈，时针同步走一格；
 * 外圈随长针画满，随后整层轻微上移淡出，露出首页。
 */
public final class SplashView extends View {
    private static final int NAVY = 0xFF172C48;
    private static final int RING = 0xFFA9CBFF;
    private static final int TEXT = 0xFFF7FAFF;
    private static final int SUB = 0xFFA6C0DA;
    private static final long HAND_MS = 950L;
    private static final long REVEAL_MS = 300L;

    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint handPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint titlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint subPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF ringRect = new RectF();
    private final ValueAnimator animator;
    private final Runnable onFinished;
    private final DecelerateInterpolator handEase = new DecelerateInterpolator(1.35f);
    private float handProgress = 0f;
    private float revealProgress = 0f;
    private boolean finished = false;

    public SplashView(Context context, Runnable onFinished) {
        super(context);
        this.onFinished = onFinished;
        setClickable(true);
        setContentDescription("用时启动动画");
        ringPaint.setStyle(Paint.Style.STROKE);
        ringPaint.setStrokeCap(Paint.Cap.ROUND);
        ringPaint.setColor(RING);
        handPaint.setStyle(Paint.Style.STROKE);
        handPaint.setStrokeCap(Paint.Cap.ROUND);
        handPaint.setColor(TEXT);
        titlePaint.setColor(TEXT);
        titlePaint.setTextAlign(Paint.Align.CENTER);
        subPaint.setColor(SUB);
        subPaint.setTextAlign(Paint.Align.CENTER);
        try {
            titlePaint.setTypeface(Typeface.createFromAsset(context.getAssets(), "fonts/NotoSansSC-Bold.ttf"));
            subPaint.setTypeface(Typeface.createFromAsset(context.getAssets(), "fonts/NotoSansSC-Regular.ttf"));
        } catch (Exception ignored) {
            titlePaint.setTypeface(Typeface.DEFAULT_BOLD);
            subPaint.setTypeface(Typeface.DEFAULT);
        }

        animator = ValueAnimator.ofFloat(0f, (float) (HAND_MS + REVEAL_MS));
        animator.setDuration(HAND_MS + REVEAL_MS);
        animator.setInterpolator(new LinearInterpolator());
        animator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                long elapsed = (long) ((Float) animation.getAnimatedValue()).floatValue();
                float handT = Math.min(1f, elapsed / (float) HAND_MS);
                handProgress = handEase.getInterpolation(handT);
                float revealT = Math.max(0f, Math.min(1f, (elapsed - HAND_MS) / (float) REVEAL_MS));
                revealProgress = handEase.getInterpolation(revealT);
                setAlpha(1f - revealProgress);
                setTranslationY(-revealProgress * getHeight() * 0.06f);
                invalidate();
            }
        });
        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (!finished && animation == animator) {
                    finishNow();
                }
            }
        });
    }

    public void start() {
        if (!finished && !animator.isStarted()) {
            animator.start();
        }
    }

    /** Activity 销毁时调用：停止动画，不再回调。 */
    public void cancel() {
        if (finished) return;
        finished = true;
        animator.cancel();
    }

    private void finishNow() {
        if (finished) return;
        finished = true;
        if (animator.isStarted()) animator.cancel();
        if (onFinished != null) onFinished.run();
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (event.getAction() == MotionEvent.ACTION_DOWN) {
            finishNow();
            return true;
        }
        return true;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        final float w = getWidth();
        final float h = getHeight();
        canvas.drawColor(NAVY);

        final float cx = w / 2f;
        final float cy = h * 0.40f;
        final float radius = Math.min(w * 0.245f, h * 0.11f);
        final float ringStroke = Math.max(2f, radius * 0.046f);
        final float handStroke = Math.max(2f, radius * 0.068f);

        // 细环底轨
        ringPaint.setStrokeWidth(ringStroke);
        ringPaint.setColor(RING);
        ringPaint.setAlpha(46);
        canvas.drawCircle(cx, cy, radius, ringPaint);
        // 外圈随长针从 12 点方向画满
        ringPaint.setAlpha(255);
        ringRect.set(cx - radius, cy - radius, cx + radius, cy + radius);
        canvas.drawArc(ringRect, -90f, 360f * handProgress, false, ringPaint);

        // 长针转一整圈，时针同步走 30 度（12 点 -> 1 点）
        final double minuteAngle = Math.toRadians(-90f + 360f * handProgress);
        final double hourAngle = Math.toRadians(-90f + 30f * handProgress);
        handPaint.setStrokeWidth(handStroke);
        canvas.drawLine(cx, cy,
                cx + (float) Math.cos(minuteAngle) * radius * 0.62f,
                cy + (float) Math.sin(minuteAngle) * radius * 0.62f, handPaint);
        canvas.drawLine(cx, cy,
                cx + (float) Math.cos(hourAngle) * radius * 0.42f,
                cy + (float) Math.sin(hourAngle) * radius * 0.42f, handPaint);
        handPaint.setStyle(Paint.Style.FILL);
        canvas.drawCircle(cx, cy, handStroke * 0.52f, handPaint);
        handPaint.setStyle(Paint.Style.STROKE);

        // 字标和一句说明
        final float titleSize = Math.min(w * 0.117f, h * 0.075f);
        final float subSize = Math.min(w * 0.036f, h * 0.023f);
        titlePaint.setTextSize(titleSize);
        subPaint.setTextSize(subSize);
        final float titleBaseline = cy + radius + radius * 0.30f + titleSize;
        canvas.drawText("用时", cx, titleBaseline, titlePaint);
        canvas.drawText("看见今天，时间去了哪里", cx, titleBaseline + subSize * 2.15f, subPaint);
    }
}

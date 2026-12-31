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
 * 深靛蓝启动加载动画：加载期间长针持续顺时针转圈、外圈同步画满；
 * 首页数据准备好后，让当前这一圈完整转完，再平滑淡出露出首页。
 */
public final class SplashView extends View {
    private static final int NAVY = 0xFF172C48;
    private static final int RING = 0xFFA9CBFF;
    private static final int TEXT = 0xFFF7FAFF;
    private static final int SUB = 0xFFA6C0DA;
    private static final long SPIN_MS = 900L;
    private static final long REVEAL_MS = 440L;

    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint handPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint titlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint subPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF ringRect = new RectF();
    private final ValueAnimator spinner;
    private final ValueAnimator revealer;
    private final Runnable onFinished;
    private Runnable onOpening;
    private float handProgress = 0f;
    private boolean ready = false;
    private boolean finishing = false;
    private boolean finished = false;

    public SplashView(Context context, Runnable onFinished) {
        super(context);
        this.onFinished = onFinished;
        setClickable(true);
        setContentDescription("用时启动加载动画");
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

        // 长针持续旋转，作为真正的加载指示器；首页没准备好就一直转。
        spinner = ValueAnimator.ofFloat(0f, 1f);
        spinner.setDuration(SPIN_MS);
        spinner.setRepeatCount(ValueAnimator.INFINITE);
        spinner.setInterpolator(new LinearInterpolator());
        spinner.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                if (finished || finishing) return;
                handProgress = (Float) animation.getAnimatedValue();
                invalidate();
            }
        });
        spinner.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationRepeat(Animator animation) {
                // 数据已经准备好：当前这一圈转完后进入淡出，不再重新起笔。
                if (!finished && ready && !finishing) {
                    beginReveal();
                }
            }
        });

        // 结束时整层向上抬起再淡出，同时触发首页入场动画，让首页像是被“打开”出来。
        revealer = ValueAnimator.ofFloat(0f, 1f);
        revealer.setDuration(REVEAL_MS);
        revealer.setInterpolator(new DecelerateInterpolator(1.8f));
        revealer.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                float p = (Float) animation.getAnimatedValue();
                setTranslationY(-p * getHeight() * 0.28f);
                float fade = Math.max(0f, (p - 0.42f) / 0.58f);
                setAlpha(1f - fade);
            }
        });
        revealer.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (!finished && animation == revealer) {
                    finishNow();
                }
            }
        });
    }

    public void start() {
        if (!finished && !spinner.isStarted()) {
            spinner.start();
        }
    }

    /** 首页已经可显示；等当前这一圈完整转完后淡出。 */
    public void markReady() {
        if (finished) return;
        ready = true;
    }

    /** 在准备打开首页时触发，用来同时启动首页自身的入场动画。 */
    public void setOnOpening(Runnable onOpening) {
        this.onOpening = onOpening;
    }

    /** Activity 销毁时调用：停止动画，不再回调。 */
    public void cancel() {
        if (finished) return;
        finished = true;
        spinner.cancel();
        revealer.cancel();
    }

    private void beginReveal() {
        if (finished || finishing) return;
        finishing = true;
        handProgress = 1f;
        if (onOpening != null) onOpening.run();
        spinner.cancel();
        invalidate();
        revealer.start();
    }

    private void finishNow() {
        if (finished) return;
        finished = true;
        if (spinner.isStarted()) spinner.cancel();
        if (revealer.isStarted()) revealer.cancel();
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

        // 长针转一圈，时针同步走 30 度（12 点 -> 1 点）；加载期间循环转动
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

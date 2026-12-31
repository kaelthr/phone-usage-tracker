package com.kaelthr.phonetime;

import android.animation.ValueAnimator;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

/** Small shared driver for chart entrance progress (0 → 1). */
final class ChartEntrance {
    interface Callback {
        void onProgress(float progress);
    }

    private final View view;
    private final Callback callback;
    private ValueAnimator animator;

    ChartEntrance(View view, Callback callback) {
        this.view = view;
        this.callback = callback;
    }

    void play(long delayMs, long durationMs, android.animation.TimeInterpolator interpolator) {
        cancel();
        callback.onProgress(0f);
        view.invalidate();
        animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setStartDelay(Math.max(0L, delayMs));
        animator.setDuration(Math.max(1L, durationMs));
        animator.setInterpolator(interpolator != null ? interpolator : new DecelerateInterpolator(1.8f));
        animator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                callback.onProgress((Float) animation.getAnimatedValue());
                view.invalidate();
            }
        });
        animator.start();
    }

    void cancel() {
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
    }
}

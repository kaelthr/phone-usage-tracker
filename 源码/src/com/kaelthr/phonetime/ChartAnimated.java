package com.kaelthr.phonetime;

/** Implemented by chart views that can grow/sweep in when their page opens. */
public interface ChartAnimated {
    void playChartAnimation(long delayMs);
}

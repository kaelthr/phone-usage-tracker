package com.kaelthr.phonetime;

/** Shared plain data records used by the local usage store and UI. */
public final class UsageData {
    private UsageData() {}

    public static final class AppUse {
        public String pkg;
        public long seconds;
        public int opens;
        public long firstAt;
        public long lastAt;
    }

    public static final class FirstStation {
        public String pkg;
        public int count;
    }

    public static final class Session {
        public long startMs;
        public long endMs;
        public String pkg;
    }

    public static final class UnlockEvent {
        public long atMs;
    }
}

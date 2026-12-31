package com.kaelthr.phonetime;

import android.app.AppOpsManager;
import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.ComponentName;
import android.content.Context;
import android.os.Process;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Reads UsageEvents and rebuilds a bounded day range in the local database. */
public final class UsageSync {
    private static final int JOB_ID = 4101;
    private static final long DAY_MS = 24L * 60L * 60L * 1000L;

    private UsageSync() {}

    public static final class Result {
        public final Map<String, Map<String, UsageData.AppUse>> apps = new HashMap<>();
        public final Map<String, Map<String, Integer>> first = new HashMap<>();
        public final Map<String, Integer> unlocks = new HashMap<>();
        public final List<UsageData.UnlockEvent> unlockEvents = new ArrayList<>();
        public final Map<String, Map<Integer, Long>> hourly = new HashMap<>();
        public final List<UsageData.Session> sessions = new ArrayList<>();
        public long sessionCutoff = 0L;
    }

    private static final class Ev {
        long ts;
        int type;
        String pkg;
    }

    public static boolean hasUsageAccess(Context context) {
        try {
            AppOpsManager ops = (AppOpsManager) context.getSystemService(Context.APP_OPS_SERVICE);
            if (ops == null) {
                return false;
            }
            int mode = ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
                    Process.myUid(), context.getPackageName());
            return mode == AppOpsManager.MODE_ALLOWED;
        } catch (Exception e) {
            return false;
        }
    }

    public static void schedule(Context context) {
        try {
            JobScheduler js = (JobScheduler) context.getSystemService(Context.JOB_SCHEDULER_SERVICE);
            if (js == null) {
                return;
            }
            JobInfo info = new JobInfo.Builder(JOB_ID,
                    new ComponentName(context, UsageSyncJobService.class))
                    .setPeriodic(30L * 60L * 1000L)
                    .setPersisted(true)
                    .build();
            js.schedule(info);
        } catch (Exception ignored) {
        }
    }

    public static synchronized void sync(Context context, UsageDatabase db) {
        if (!hasUsageAccess(context)) {
            return;
        }
        // Developer/demo hook: a database-only pause flag keeps a manually seeded dataset intact.
        if ("1".equals(db.getSummary("pause_sync"))) {
            return;
        }
        long now = System.currentTimeMillis();
        String today = dayKey(now);
        String lastSyncDay = db.getSummary("last_sync_day");
        boolean needYearBackfill = !"1".equals(db.getSummary("year_backfilled"));
        long rangeStart;
        long earliest = addDaysStart(now, -364);
        if (lastSyncDay == null || lastSyncDay.isEmpty() || needYearBackfill) {
            rangeStart = earliest;
        } else {
            long yesterdayStart = startOfDay(now - DAY_MS);
            long lastStart = parseDayStart(lastSyncDay);
            rangeStart = Math.min(yesterdayStart, lastStart);
            if (rangeStart < earliest) {
                rangeStart = earliest;
            }
        }
        long historyResetAt = 0L;
        try {
            String reset = db.getSummary("history_reset_at");
            if (reset != null && !reset.isEmpty()) historyResetAt = Long.parseLong(reset);
        } catch (Exception ignored) {
        }
        // "清除全部记录" sets history_reset_at: never re-import usage from before that moment.
        if (historyResetAt > 0 && rangeStart < historyResetAt) {
            rangeStart = Math.min(now, historyResetAt);
        }
        Result result = readEvents(context, rangeStart, now);
        db.replaceRange(dayKey(rangeStart), today, rangeStart, now, result);
        db.setSummary("year_backfilled", "1");
    }

    private static Result readEvents(Context context, long rangeStart, long rangeEnd) {
        Result result = new Result();
        result.sessionCutoff = rangeEnd - 32L * DAY_MS;
        UsageStatsManager usm = (UsageStatsManager) context.getSystemService(Context.USAGE_STATS_SERVICE);
        if (usm == null) {
            return result;
        }
        List<Ev> events = new ArrayList<>();
        UsageEvents ue = usm.queryEvents(rangeStart, rangeEnd);
        if (ue != null) {
            UsageEvents.Event event = new UsageEvents.Event();
            while (ue.hasNextEvent()) {
                ue.getNextEvent(event);
                Ev ev = new Ev();
                ev.ts = event.getTimeStamp();
                ev.type = event.getEventType();
                ev.pkg = event.getPackageName();
                events.add(ev);
            }
        }
        Collections.sort(events, new Comparator<Ev>() {
            @Override
            public int compare(Ev a, Ev b) {
                return Long.compare(a.ts, b.ts);
            }
        });

        boolean hasKeyguardEvents = false;
        for (Ev ev : events) {
            if (ev.type == UsageEvents.Event.KEYGUARD_HIDDEN
                    || ev.type == UsageEvents.Event.KEYGUARD_SHOWN) {
                hasKeyguardEvents = true;
                break;
            }
        }
        // Emulators and phones with no lock screen do not emit KEYGUARD_HIDDEN.
        // On those devices a screen-on event is the unlock; on normal phones only
        // KEYGUARD_HIDDEN is counted to avoid double counting the screen-on pair.
        boolean screenOnIsUnlock = !hasKeyguardEvents;

        String currentPkg = null;
        long currentStart = 0;
        boolean pendingFirst = false;
        long pendingSince = 0;
        long lastUnlockAt = -100000L;
        long lastEventTs = rangeStart;

        for (Ev ev : events) {
            long ts = Math.min(Math.max(ev.ts, rangeStart), rangeEnd);
            lastEventTs = Math.max(lastEventTs, ts);
            boolean unlockEvent = ev.type == UsageEvents.Event.KEYGUARD_HIDDEN
                    || (ev.type == UsageEvents.Event.SCREEN_INTERACTIVE && screenOnIsUnlock);
            if (unlockEvent) {
                // SCREEN_INTERACTIVE usually precedes KEYGUARD_HIDDEN by a few ms.
                // Count only KEYGUARD_HIDDEN to avoid double counting an unlock.
                if (ts - lastUnlockAt > 1500L) {
                    lastUnlockAt = ts;
                    pendingFirst = true;
                    pendingSince = ts;
                    addUnlock(result, dayKey(ts), ts);
                }
                if (currentPkg != null) {
                    addSession(result, currentPkg, currentStart, ts);
                    currentPkg = null;
                    currentStart = 0;
                }
            } else if (ev.type == UsageEvents.Event.SCREEN_NON_INTERACTIVE
                    || ev.type == UsageEvents.Event.KEYGUARD_SHOWN) {
                if (currentPkg != null) {
                    addSession(result, currentPkg, currentStart, ts);
                    currentPkg = null;
                    currentStart = 0;
                }
                pendingFirst = false;
            } else if (ev.type == UsageEvents.Event.ACTIVITY_RESUMED) {
                String pkg = ev.pkg;
                boolean noise = pkg == null || isNoise(context, pkg);
                if (currentPkg != null && !currentPkg.equals(pkg)) {
                    addSession(result, currentPkg, currentStart, ts);
                    currentPkg = null;
                    currentStart = 0;
                }
                if (!noise) {
                    if (currentPkg == null) {
                        currentPkg = pkg;
                        currentStart = ts;
                    }
                    if (pendingFirst) {
                        if (ts - pendingSince <= 120000L) {
                            addFirst(result, dayKey(ts), pkg);
                        }
                        pendingFirst = false;
                    }
                } else {
                    // Launcher/system UI resumed after unlock: keep waiting for
                    // the first actual app, unless the screen turns off first.
                }
            }
        }
        if (currentPkg != null) {
            addSession(result, currentPkg, currentStart, Math.max(currentStart, rangeEnd));
        }
        return result;
    }

    private static boolean isNoise(Context context, String pkg) {
        if (pkg == null || pkg.equals(context.getPackageName())) {
            return true;
        }
        String p = pkg.toLowerCase(Locale.ROOT);
        return p.equals("android") || p.contains("launcher") || p.contains("systemui")
                || p.contains("inputmethod") || p.contains("keyboard")
                || p.contains("permissioncontroller") || p.contains("googlesdksetup")
                || p.equals("com.android.settings");
    }

    private static void addUnlock(Result result, String day, long atMs) {
        Integer old = result.unlocks.get(day);
        result.unlocks.put(day, old == null ? 1 : old + 1);
        UsageData.UnlockEvent event = new UsageData.UnlockEvent();
        event.atMs = atMs;
        result.unlockEvents.add(event);
    }

    private static void addFirst(Result result, String day, String pkg) {
        Map<String, Integer> map = result.first.get(day);
        if (map == null) {
            map = new HashMap<>();
            result.first.put(day, map);
        }
        Integer old = map.get(pkg);
        map.put(pkg, old == null ? 1 : old + 1);
    }

    private static void addSession(Result result, String pkg, long start, long end) {
        if (pkg == null || end <= start) {
            return;
        }
        long cursor = start;
        boolean countedOpen = false;
        while (cursor < end) {
            long nextMidnight = nextMidnight(cursor);
            long segEnd = Math.min(end, nextMidnight);
            String day = dayKey(cursor);
            addApp(result, day, pkg, segEnd - cursor, countedOpen ? 0 : 1, cursor, segEnd);
            countedOpen = true;
            UsageData.Session s = new UsageData.Session();
            if (segEnd >= result.sessionCutoff) {
                s.startMs = cursor;
                s.endMs = segEnd;
                s.pkg = pkg;
                result.sessions.add(s);
            }
            cursor = segEnd;
        }
    }

    private static void addApp(Result result, String day, String pkg, long delta,
                               int opens, long start, long end) {
        Map<String, UsageData.AppUse> map = result.apps.get(day);
        if (map == null) {
            map = new HashMap<>();
            result.apps.put(day, map);
        }
        UsageData.AppUse app = map.get(pkg);
        if (app == null) {
            app = new UsageData.AppUse();
            app.pkg = pkg;
            app.firstAt = start;
            app.lastAt = end;
            map.put(pkg, app);
        }
        app.seconds += Math.max(0, delta) / 1000L;
        app.opens += opens;
        app.firstAt = Math.min(app.firstAt, start);
        app.lastAt = Math.max(app.lastAt, end);

        Map<Integer, Long> hours = result.hourly.get(day);
        if (hours == null) {
            hours = new HashMap<>();
            result.hourly.put(day, hours);
        }
        long hCursor = start;
        while (hCursor < end) {
            Calendar c = Calendar.getInstance();
            c.setTimeInMillis(hCursor);
            int hour = c.get(Calendar.HOUR_OF_DAY);
            long nextHour = hCursor + (60L * 60L * 1000L - (hCursor % (60L * 60L * 1000L)));
            nextHour = Math.min(end, nextHour);
            Long old = hours.get(hour);
            hours.put(hour, (old == null ? 0L : old) + Math.max(0, nextHour - hCursor) / 1000L);
            hCursor = nextHour;
        }
    }

    public static long startOfDay(long ms) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(ms);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    public static long addDaysStart(long ms, int days) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(ms);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        c.add(Calendar.DAY_OF_YEAR, days);
        return c.getTimeInMillis();
    }

    private static long nextMidnight(long ms) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(ms);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        c.add(Calendar.DAY_OF_YEAR, 1);
        return c.getTimeInMillis();
    }

    public static String dayKey(long ms) {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date(ms));
    }

    private static long parseDayStart(String day) {
        try {
            Date d = new SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(day);
            return d == null ? startOfDay(System.currentTimeMillis()) : startOfDay(d.getTime());
        } catch (ParseException e) {
            return startOfDay(System.currentTimeMillis());
        }
    }
}

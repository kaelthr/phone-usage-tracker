package com.kaelthr.phonetime;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Local-only SQLite store. All screen statistics are computed from these tables. */
public final class UsageDatabase extends SQLiteOpenHelper {
    private static final String DB_NAME = "usage.db";
    private static final int DB_VERSION = 2;

    public UsageDatabase(Context context) {
        super(context.getApplicationContext(), DB_NAME, null, DB_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE daily_app (day TEXT NOT NULL, package TEXT NOT NULL, " +
                "seconds INTEGER NOT NULL, opens INTEGER NOT NULL, first_at INTEGER, last_at INTEGER, " +
                "PRIMARY KEY(day, package))");
        db.execSQL("CREATE TABLE daily_first (day TEXT NOT NULL, package TEXT NOT NULL, " +
                "count INTEGER NOT NULL, PRIMARY KEY(day, package))");
        db.execSQL("CREATE TABLE daily_hour (day TEXT NOT NULL, hour INTEGER NOT NULL, " +
                "seconds INTEGER NOT NULL, PRIMARY KEY(day, hour))");
        db.execSQL("CREATE TABLE daily_unlock (day TEXT PRIMARY KEY, count INTEGER NOT NULL)");
        db.execSQL("CREATE TABLE sessions (id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "start_ms INTEGER NOT NULL, end_ms INTEGER NOT NULL, package TEXT NOT NULL, day TEXT NOT NULL)");
        db.execSQL("CREATE TABLE summary (key TEXT PRIMARY KEY, value TEXT)");
        db.execSQL("CREATE TABLE unlock_event (at_ms INTEGER PRIMARY KEY)");
        db.execSQL("CREATE INDEX idx_sessions_day ON sessions(day, start_ms)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        // Version 2 adds exact phone-unlock timestamps for the timeline.
        if (oldVersion < 2) {
            db.execSQL("CREATE TABLE IF NOT EXISTS unlock_event (at_ms INTEGER PRIMARY KEY)");
        }
    }

    public void replaceRange(String startDay, String endDay, long startMs, long endMs,
                             UsageSync.Result result) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            db.delete("daily_app", "day >= ? AND day <= ?", new String[]{startDay, endDay});
            db.delete("daily_first", "day >= ? AND day <= ?", new String[]{startDay, endDay});
            db.delete("daily_hour", "day >= ? AND day <= ?", new String[]{startDay, endDay});
            db.delete("daily_unlock", "day >= ? AND day <= ?", new String[]{startDay, endDay});
            db.delete("sessions", "day >= ? AND day <= ?", new String[]{startDay, endDay});
            db.delete("unlock_event", "at_ms >= ? AND at_ms <= ?", new String[]{String.valueOf(startMs), String.valueOf(endMs)});

            for (Map.Entry<String, Map<String, UsageData.AppUse>> dayEntry : result.apps.entrySet()) {
                for (UsageData.AppUse app : dayEntry.getValue().values()) {
                    ContentValues cv = new ContentValues();
                    cv.put("day", dayEntry.getKey());
                    cv.put("package", app.pkg);
                    cv.put("seconds", app.seconds);
                    cv.put("opens", app.opens);
                    cv.put("first_at", app.firstAt);
                    cv.put("last_at", app.lastAt);
                    db.insertOrThrow("daily_app", null, cv);
                }
            }
            for (Map.Entry<String, Map<String, Integer>> dayEntry : result.first.entrySet()) {
                for (Map.Entry<String, Integer> item : dayEntry.getValue().entrySet()) {
                    ContentValues cv = new ContentValues();
                    cv.put("day", dayEntry.getKey());
                    cv.put("package", item.getKey());
                    cv.put("count", item.getValue());
                    db.insertOrThrow("daily_first", null, cv);
                }
            }
            for (Map.Entry<String, Map<Integer, Long>> dayEntry : result.hourly.entrySet()) {
                for (Map.Entry<Integer, Long> item : dayEntry.getValue().entrySet()) {
                    if (item.getValue() <= 0) {
                        continue;
                    }
                    ContentValues cv = new ContentValues();
                    cv.put("day", dayEntry.getKey());
                    cv.put("hour", item.getKey());
                    cv.put("seconds", item.getValue());
                    db.insertOrThrow("daily_hour", null, cv);
                }
            }
            for (Map.Entry<String, Integer> item : result.unlocks.entrySet()) {
                ContentValues cv = new ContentValues();
                cv.put("day", item.getKey());
                cv.put("count", item.getValue());
                db.insertOrThrow("daily_unlock", null, cv);
            }
            for (UsageData.Session s : result.sessions) {
                ContentValues cv = new ContentValues();
                cv.put("start_ms", s.startMs);
                cv.put("end_ms", s.endMs);
                cv.put("package", s.pkg);
                cv.put("day", UsageSync.dayKey(s.startMs));
                db.insertOrThrow("sessions", null, cv);
            }
            for (UsageData.UnlockEvent u : result.unlockEvents) {
                ContentValues cv = new ContentValues();
                cv.put("at_ms", u.atMs);
                db.insertWithOnConflict("unlock_event", null, cv, SQLiteDatabase.CONFLICT_IGNORE);
            }
            putSummary(db, "last_sync_day", endDay);
            putSummary(db, "last_sync_at", String.valueOf(System.currentTimeMillis()));
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    public List<UsageData.AppUse> getAppsForDay(String day) {
        List<UsageData.AppUse> list = new ArrayList<>();
        Cursor c = getReadableDatabase().query("daily_app", null, "day=?",
                new String[]{day}, null, null, "seconds DESC");
        try {
            while (c.moveToNext()) {
                UsageData.AppUse a = new UsageData.AppUse();
                a.pkg = c.getString(c.getColumnIndexOrThrow("package"));
                a.seconds = c.getLong(c.getColumnIndexOrThrow("seconds"));
                a.opens = c.getInt(c.getColumnIndexOrThrow("opens"));
                a.firstAt = c.getLong(c.getColumnIndexOrThrow("first_at"));
                a.lastAt = c.getLong(c.getColumnIndexOrThrow("last_at"));
                list.add(a);
            }
        } finally {
            c.close();
        }
        return list;
    }

    public List<UsageData.FirstStation> getFirstStations(String day) {
        List<UsageData.FirstStation> list = new ArrayList<>();
        Cursor c = getReadableDatabase().query("daily_first", null, "day=?",
                new String[]{day}, null, null, "count DESC");
        try {
            while (c.moveToNext()) {
                UsageData.FirstStation f = new UsageData.FirstStation();
                f.pkg = c.getString(c.getColumnIndexOrThrow("package"));
                f.count = c.getInt(c.getColumnIndexOrThrow("count"));
                list.add(f);
            }
        } finally {
            c.close();
        }
        return list;
    }

    public List<UsageData.Session> getSessions(String day) {
        List<UsageData.Session> list = new ArrayList<>();
        Cursor c = getReadableDatabase().query("sessions", null, "day=?",
                new String[]{day}, null, null, "start_ms ASC");
        try {
            while (c.moveToNext()) {
                UsageData.Session s = new UsageData.Session();
                s.startMs = c.getLong(c.getColumnIndexOrThrow("start_ms"));
                s.endMs = c.getLong(c.getColumnIndexOrThrow("end_ms"));
                s.pkg = c.getString(c.getColumnIndexOrThrow("package"));
                list.add(s);
            }
        } finally {
            c.close();
        }
        return list;
    }

    public long getTotalSeconds(String day) {
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT COALESCE(SUM(seconds),0) FROM daily_app WHERE day=?", new String[]{day});
        try {
            return c.moveToFirst() ? c.getLong(0) : 0L;
        } finally {
            c.close();
        }
    }

    public int getUnlockCount(String day) {
        Cursor c = getReadableDatabase().query("daily_unlock", new String[]{"count"},
                "day=?", new String[]{day}, null, null, null);
        try {
            return c.moveToFirst() ? c.getInt(0) : 0;
        } finally {
            c.close();
        }
    }

    public List<UsageData.UnlockEvent> getUnlockEvents(long startMs, long endMs) {
        List<UsageData.UnlockEvent> list = new ArrayList<>();
        Cursor c = getReadableDatabase().query("unlock_event", new String[]{"at_ms"},
                "at_ms>=? AND at_ms<?", new String[]{String.valueOf(startMs), String.valueOf(endMs)},
                null, null, "at_ms ASC");
        try {
            while (c.moveToNext()) {
                UsageData.UnlockEvent event = new UsageData.UnlockEvent();
                event.atMs = c.getLong(0);
                list.add(event);
            }
        } finally {
            c.close();
        }
        return list;
    }

    public long[] getHourly(String day) {
        long[] out = new long[24];
        Cursor c = getReadableDatabase().query("daily_hour", new String[]{"hour", "seconds"},
                "day=?", new String[]{day}, null, null, null);
        try {
            while (c.moveToNext()) {
                int h = c.getInt(0);
                if (h >= 0 && h < 24) {
                    out[h] = c.getLong(1);
                }
            }
        } finally {
            c.close();
        }
        return out;
    }

    public long getAppSeconds(String day, String pkg) {
        Cursor c = getReadableDatabase().query("daily_app", new String[]{"seconds"},
                "day=? AND package=?", new String[]{day, pkg}, null, null, null);
        try {
            return c.moveToFirst() ? c.getLong(0) : 0L;
        } finally {
            c.close();
        }
    }

    public Map<String, Integer> getFirstStations(String startDay, String endDay) {
        Map<String, Integer> out = new HashMap<>();
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT package, SUM(count) FROM daily_first WHERE day>=? AND day<=? GROUP BY package ORDER BY SUM(count) DESC",
                new String[]{startDay, endDay});
        try {
            while (c.moveToNext()) {
                out.put(c.getString(0), c.getInt(1));
            }
        } finally {
            c.close();
        }
        return out;
    }

    public Map<String, Integer> getOpenCounts(String startDay, String endDay) {
        Map<String, Integer> out = new HashMap<>();
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT package, SUM(opens) FROM daily_app WHERE day>=? AND day<=? GROUP BY package ORDER BY SUM(opens) DESC",
                new String[]{startDay, endDay});
        try {
            while (c.moveToNext()) {
                out.put(c.getString(0), c.getInt(1));
            }
        } finally {
            c.close();
        }
        return out;
    }

    public int getTrackedDays() {
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT COUNT(DISTINCT day) FROM daily_app WHERE seconds>0", null);
        try {
            return c.moveToFirst() ? c.getInt(0) : 0;
        } finally {
            c.close();
        }
    }

    /** One row of daily per-app usage, used for CSV export and the category manager. */
    public static final class DailyAppRow {
        public String day;
        public String pkg;
        public long seconds;
        public int opens;
        public long firstAt;
        public long lastAt;
    }

    public List<DailyAppRow> getAllDailyApps() {
        List<DailyAppRow> out = new ArrayList<>();
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT day, package, seconds, opens, first_at, last_at FROM daily_app " +
                        "ORDER BY day DESC, seconds DESC", null);
        try {
            while (c.moveToNext()) {
                DailyAppRow row = new DailyAppRow();
                row.day = c.getString(0);
                row.pkg = c.getString(1);
                row.seconds = c.getLong(2);
                row.opens = c.getInt(3);
                row.firstAt = c.isNull(4) ? 0L : c.getLong(4);
                row.lastAt = c.isNull(5) ? 0L : c.getLong(5);
                out.add(row);
            }
        } finally {
            c.close();
        }
        return out;
    }

    public String getSummary(String key) {
        Cursor c = getReadableDatabase().query("summary", new String[]{"value"},
                "key=?", new String[]{key}, null, null, null);
        try {
            return c.moveToFirst() ? c.getString(0) : null;
        } finally {
            c.close();
        }
    }

    public void setSummary(String key, String value) {
        putSummary(getWritableDatabase(), key, value);
    }

    public void clearAll() {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            db.delete("daily_app", null, null);
            db.delete("daily_first", null, null);
            db.delete("daily_hour", null, null);
            db.delete("daily_unlock", null, null);
            db.delete("sessions", null, null);
            db.delete("unlock_event", null, null);
            db.delete("summary", null, null);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    private static void putSummary(SQLiteDatabase db, String key, String value) {
        ContentValues cv = new ContentValues();
        cv.put("key", key);
        cv.put("value", value);
        db.insertWithOnConflict("summary", null, cv, SQLiteDatabase.CONFLICT_REPLACE);
    }
}

package com.kaelthr.phonetime;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Locale;

/** Local category names, silent default rules and manual per-App overrides. */
public final class UsageCategories {
    public static final String LEARN = "学习";
    public static final String PLAY = "娱乐";
    public static final String TOOL = "工具";
    public static final String OTHER = "其他";
    public static final String[] NAMES = {LEARN, PLAY, TOOL, OTHER};
    private static final String PREFS = "usage_prefs";

    private UsageCategories() {}

    public static String category(Context context, String pkg, String label) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String saved = prefs.getString("cat_" + pkg, null);
        if (saved != null && isCategory(saved)) {
            return saved;
        }
        return classify(pkg, label);
    }

    public static void setCategory(Context context, String pkg, String category) {
        if (!isCategory(category)) {
            return;
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString("cat_" + pkg, category).apply();
    }

    public static void clearCategory(Context context, String pkg) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().remove("cat_" + pkg).apply();
    }

    public static boolean isCategory(String value) {
        for (String n : NAMES) {
            if (n.equals(value)) {
                return true;
            }
        }
        return false;
    }

    private static final String[] LEARN_KEYS = {
            "learn", "study", "edu", "school", "duolingo", "mooc", "ted",
            "学习", "词典", "课程", "网课", "作业", "背单词", "考研", "题库", "阅读", "得到"
    };
    private static final String[] PLAY_KEYS = {
            "douyin", "tiktok", "kuaishou", "bilibili", "xhs", "redbook", "weibo",
            "iqiyi", "youku", "mgtv", "youtube", "netflix", "game", "hok", "genshin",
            "music", "spotify", "douban", "zhihu", "小说", "漫画", "直播",
            "抖音", "快手", "哔哩", "小红书", "微博", "爱奇艺", "腾讯视频", "优酷", "芒果",
            "游戏", "王者", "和平精英", "原神", "音乐", "网易云", "视频"
    };
    private static final String[] TOOL_KEYS = {
            "wechat", "tencent.mm", "tencent.mobileqq", "tencent.tim", "dingtalk",
            "alipay", "calculator", "clock", "calendar", "file", "camera", "gallery",
            "settings", "setting", "keyboard", "inputmethod", "weather", "maps", "notes",
            "chrome", "browser", "firefox", "edge",
            "微信", "qq", "钉钉", "支付宝", "相机", "计算器", "时钟", "日历", "文件",
            "设置", "输入法", "天气", "地图", "便签", "工具"
    };

    /** Drops keyword-rule prefs left behind by very old builds; classification itself stays silent. */
    public static void dropLegacyKeywordRules(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        SharedPreferences.Editor editor = null;
        for (String key : prefs.getAll().keySet()) {
            if (key != null && key.startsWith("rules_")) {
                if (editor == null) editor = prefs.edit();
                editor.remove(key);
            }
        }
        if (editor != null) editor.apply();
    }

    public static String classify(String pkg, String label) {
        String p = pkg == null ? "" : pkg.toLowerCase(Locale.ROOT);
        String l = label == null ? "" : label.toLowerCase(Locale.ROOT);
        if (contains(p, l, LEARN_KEYS)) return LEARN;
        if (contains(p, l, PLAY_KEYS)) return PLAY;
        if (contains(p, l, TOOL_KEYS)) return TOOL;
        return OTHER;
    }

    private static boolean contains(String p, String l, String[] keys) {
        for (String k : keys) {
            if (p.contains(k) || l.contains(k)) {
                return true;
            }
        }
        return false;
    }
}

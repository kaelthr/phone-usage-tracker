package com.kaelthr.phonetime;

import android.app.Activity;
import android.app.AlertDialog;
import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Space;
import android.widget.TextView;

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

/**
 * 用时 first version. One local Activity with three bottom destinations:
 * 今日 / 趋势 / 设置, plus detail pages pushed from data rows.
 */
public final class MainActivity extends Activity {
    private static final int BG = 0xFFF3F7FB;
    private static final int INK = 0xFF172A42;
    private static final int MUTED = 0xFF5B7086;
    private static final int LINE = 0xFFD8E3F0;
    private static final int TRACK = 0xFFDCE7F4;
    private static final int PANEL = 0xFFFFFFFF;
    private static final int TICKET = 0xFF172C48;
    private static final int TICKET_MUTED = 0xFFA6C0DA;
    private static final int TICKET_TEXT = 0xFFF7FAFF;
    private static final int HERO = 0xFFA9CBFF;
    private static final int ACCENT = 0xFF3E72D8;
    private static final int ACCENT_STRONG = 0xFF2551A8;
    private static final int NAV_PILL = 0xFFDDEAFF;
    private static final int LEARN = 0xFF2C9B9B;
    private static final int LEARN_INK = 0xFF1F6D6D;
    private static final int PLAY = 0xFFC2587C;
    private static final int PLAY_INK = 0xFF92374F;
    private static final int TOOL = 0xFF7C8DA0;
    private static final int TOOL_INK = 0xFF566779;
    private static final int OTHER = 0xFFA9B7C7;
    private static final int OTHER_INK = 0xFF5E6B7A;
    private static final long DAY_MS = 24L * 60L * 60L * 1000L;

    private UsageDatabase db;
    private FrameLayout content;
    private FrameLayout navHost;
    private LinearLayout navRow;
    private View navIndicator;
    private boolean navIndicatorReady = false;
    private int activeNavIndex = -1;
    private boolean animateNextPage = false;
    private boolean iconEntrancePlayed = false;
    private final ValueAnimator[] navColorAnimators = new ValueAnimator[3];
    private final FrameLayout[] navWraps = new FrameLayout[3];
    private final ImageView[] navIcons = new ImageView[3];
    private final TextView[] navLabels = new TextView[3];
    private final Map<String, String> labelCache = new HashMap<>();
    private final Map<String, Drawable.ConstantState> iconStateCache = new HashMap<>();
    private final SimpleDateFormat clockFormat = new SimpleDateFormat("HH:mm", Locale.getDefault());
    private Typeface sans;
    private Typeface sansBold;
    private static final String APP_VERSION = "1.1.3";

    private int currentTab = 0;
    private String detailPackage = null;
    private boolean showAllTimeline = false;
    private boolean showTodayPage = false;
    private boolean showOpenRankingPage = false;
    private boolean showCategoryPage = false;
    private boolean showTrendsPage = false;
    private boolean showCategoryManagePage = false;
    private SplashView splashView;
    private int appDetailRange = 0; // 0 = last 7 days, 1 = last 30 days
    private static final int REQ_EXPORT_CSV = 4101;
    private String timelineFilter = "全部";
    private int trendsRange = 0; // 0 = week, 1 = month, 2 = year
    private int trendsCategorySelected = -1;
    private boolean syncing = false;
    private int syncSeq = 0;

    private static final class SettingRow {
        String title;
        String value;
        Runnable action;
        SettingRow(String title, String value, Runnable action) {
            this.title = title;
            this.value = value;
            this.action = action;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        final boolean playSplash = savedInstanceState == null && ValueAnimator.areAnimatorsEnabled();
        setSystemBars(playSplash);
        try {
            sans = Typeface.createFromAsset(getAssets(), "fonts/NotoSansSC-Regular.ttf");
            sansBold = Typeface.createFromAsset(getAssets(), "fonts/NotoSansSC-Bold.ttf");
        } catch (Exception e) {
            sans = Typeface.create("sans-serif", Typeface.NORMAL);
            sansBold = Typeface.create("sans-serif", Typeface.BOLD);
        }
        db = new UsageDatabase(this);
        UsageCategories.dropLegacyKeywordRules(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);

        content = new FrameLayout(this);
        root.addView(content, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        View divider = new View(this);
        divider.setBackgroundColor(LINE);
        root.addView(divider, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, dp(1))));

        navHost = new FrameLayout(this);
        navHost.setBackgroundColor(0xFFFEFDFF);
        navIndicator = new View(this);
        navIndicator.setBackground(rounded(NAV_PILL, 18, 0, 0));
        navIndicator.setLayoutParams(new FrameLayout.LayoutParams(dp(57), dp(36)));
        navHost.addView(navIndicator);
        navRow = new LinearLayout(this);
        navRow.setOrientation(LinearLayout.HORIZONTAL);
        navRow.setGravity(Gravity.CENTER_VERTICAL);
        navRow.setPadding(dp(8), 0, dp(8), dp(4));
        navHost.addView(navRow, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        root.addView(navHost, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(66)));
        navHost.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(View v, int l, int t, int r, int b,
                                       int ol, int ot, int or, int ob) {
                if (activeNavIndex >= 0) {
                    positionIndicator(activeNavIndex, false);
                }
            }
        });
        addNavItem(0, R.drawable.ic_home, "今日");
        addNavItem(1, R.drawable.ic_settings, "设置");
        setContentView(root);
        disableSounds(root);

        UsageSync.schedule(this);
        render();
        if (playSplash) {
            final SplashView splash = new SplashView(this, new Runnable() {
                @Override
                public void run() {
                    finishSplash();
                }
            });
            splashView = splash;
            splash.setOnOpening(new Runnable() {
                @Override
                public void run() {
                    animateNextPage = true;
                    render();
                }
            });
            addContentView(splash, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            splash.post(new Runnable() {
                @Override
                public void run() {
                    if (splashView == splash) splash.start();
                }
            });
            splash.postDelayed(new Runnable() {
                @Override
                public void run() {
                    if (splashView == splash) splash.markReady();
                }
            }, 6000L);
        }
    }

    private void setSystemBars(boolean darkSplash) {
        getWindow().setStatusBarColor(darkSplash ? TICKET : BG);
        getWindow().setNavigationBarColor(darkSplash ? TICKET : 0xFFFEFDFF);
        int flags = darkSplash ? 0 : (View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        getWindow().getDecorView().setSystemUiVisibility(flags);
    }

    private void finishSplash() {
        SplashView splash = splashView;
        if (splash == null) return;
        splashView = null;
        ViewGroup parent = (ViewGroup) splash.getParent();
        if (parent != null) parent.removeView(splash);
        setSystemBars(false);
    }

    private void notifySplashReady() {
        SplashView splash = splashView;
        if (splash != null) splash.markReady();
    }

    @Override
    protected void onResume() {
        super.onResume();
        syncAndRender();
    }

    @Override
    protected void onDestroy() {
        if (splashView != null) {
            splashView.cancel();
            splashView = null;
        }
        if (db != null) {
            db.close();
            db = null;
        }
        super.onDestroy();
    }

    private void addNavItem(final int index, int iconRes, String label) {
        LinearLayout item = new LinearLayout(this);
        item.setOrientation(LinearLayout.VERTICAL);
        item.setGravity(Gravity.CENTER);
        item.setClickable(true);
        item.setFocusable(true);
        item.setContentDescription(label + "，底部导航");
        item.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                selectTab(index);
            }
        });
        FrameLayout wrap = new FrameLayout(this);
        wrap.setLayoutParams(new LinearLayout.LayoutParams(dp(57), dp(37)));
        ImageView icon = new ImageView(this);
        icon.setImageResource(iconRes);
        icon.setLayoutParams(new FrameLayout.LayoutParams(dp(21), dp(21), Gravity.CENTER));
        wrap.addView(icon);
        item.addView(wrap);
        TextView text = new TextView(this);
        text.setText(label);
        text.setTextSize(12f);
        text.setTypeface(sansBold);
        text.setGravity(Gravity.CENTER);
        text.setIncludeFontPadding(false);
        LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        textLp.topMargin = dp(2);
        item.addView(text, textLp);
        navRow.addView(item, new LinearLayout.LayoutParams(0, dp(58), 1f));
        navWraps[index] = wrap;
        navIcons[index] = icon;
        navLabels[index] = text;
    }

    private void syncAndRender() {
        if (db == null) {
            return;
        }
        if (!UsageSync.hasUsageAccess(this)) {
            syncing = false;
            render();
            notifySplashReady();
            return;
        }
        final int seq = ++syncSeq;
        syncing = true;
        render();
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    UsageSync.sync(MainActivity.this, db);
                } catch (Exception ignored) {
                    // Keep the last local rollup if a transient read fails.
                }
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (seq != syncSeq || isFinishing()) {
                            return;
                        }
                        syncing = false;
                        render();
                        notifySplashReady();
                    }
                });
            }
        }, "usage-sync").start();
    }

    private void selectTab(int index) {
        currentTab = index;
        detailPackage = null;
        showAllTimeline = false;
        showTodayPage = false;
        showOpenRankingPage = false;
        showCategoryPage = false;
        showTrendsPage = false;
        trendsCategorySelected = -1;
        showCategoryManagePage = false;
        appDetailRange = 0;
        timelineFilter = "全部";
        syncSeq++;
        animateNextPage = true;
        if (UsageSync.hasUsageAccess(this) && index == 0) {
            syncAndRender();
        } else {
            render();
        }
    }

    private void openAppDetail(String pkg) {
        detailPackage = pkg;
        showAllTimeline = false;
        appDetailRange = 0;
        animateNextPage = true;
        render();
    }

    @Override
    public void onBackPressed() {
        if (detailPackage != null) {
            detailPackage = null;
            animateNextPage = true;
            render();
            return;
        }
        if (showAllTimeline) {
            showAllTimeline = false;
            animateNextPage = true;
            render();
            return;
        }
        if (showTodayPage) {
            showTodayPage = false;
            animateNextPage = true;
            render();
            return;
        }
        if (showOpenRankingPage) {
            showOpenRankingPage = false;
            animateNextPage = true;
            render();
            return;
        }
        if (showCategoryPage) {
            showCategoryPage = false;
            animateNextPage = true;
            render();
            return;
        }
        if (showTrendsPage) {
            showTrendsPage = false;
            trendsCategorySelected = -1;
            animateNextPage = true;
            render();
            return;
        }
        if (showCategoryManagePage) {
            showCategoryManagePage = false;
            animateNextPage = true;
            render();
            return;
        }
        if (currentTab != 0) {
            currentTab = 0;
            animateNextPage = true;
            render();
            return;
        }
        super.onBackPressed();
    }

    private void render() {
        if (content == null || db == null) {
            return;
        }
        View page;
        if (detailPackage != null) {
            page = buildAppDetail(detailPackage);
        } else if (showAllTimeline) {
            page = buildTimelinePage();
        } else if (showTodayPage) {
            page = buildTodayDetailPage();
        } else if (showOpenRankingPage) {
            page = buildOpenRankingPage();
        } else if (showTrendsPage) {
            page = buildTrends();
        } else if (showCategoryManagePage) {
            page = buildCategoryManagePage();
        } else if (currentTab == 0) {
            page = buildToday();
        } else {
            page = buildSettings();
        }
        content.removeAllViews();
        content.addView(page, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        disableSounds(content);
        boolean playIconEntrance = animateNextPage || !iconEntrancePlayed;
        iconEntrancePlayed = true;
        if (animateNextPage) {
            animateNextPage = false;
            page.setAlpha(0f);
            page.setTranslationY(dp(6));
            page.animate().alpha(1f).translationY(0f)
                    .setDuration(190).setInterpolator(new DecelerateInterpolator(1.8f)).start();
        }
        updateNav();
        if (playIconEntrance) animateIconsIn(page);
        animateChartsIn(page);
    }

    private void updateNav() {
        final int newIndex = currentTab;
        if (newIndex == activeNavIndex) {
            applyNavColors(newIndex);
            if (!navIndicatorReady) {
                navHost.post(new Runnable() {
                    @Override
                    public void run() {
                        positionIndicator(newIndex, false);
                    }
                });
            }
            return;
        }
        final int oldIndex = activeNavIndex;
        activeNavIndex = newIndex;
        if (oldIndex < 0) {
            applyNavColors(newIndex);
            pulseNavIcon(newIndex);
            navHost.post(new Runnable() {
                @Override
                public void run() {
                    positionIndicator(newIndex, false);
                }
            });
        } else {
            animateNavColors(oldIndex, newIndex);
            pulseNavIcon(newIndex);
            navHost.post(new Runnable() {
                @Override
                public void run() {
                    positionIndicator(newIndex, true);
                }
            });
        }
    }

    private void applyNavColors(int activeIndex) {
        for (int i = 0; i < 2; i++) {
            int color = i == activeIndex ? ACCENT_STRONG : MUTED;
            navIcons[i].setColorFilter(color);
            navLabels[i].setTextColor(color);
        }
    }

    private void animateNavColors(int oldIndex, int newIndex) {
        for (int i = 0; i < 2; i++) {
            if (navColorAnimators[i] != null) {
                navColorAnimators[i].cancel();
            }
            int start = i == oldIndex ? ACCENT_STRONG : MUTED;
            int end = i == newIndex ? ACCENT_STRONG : MUTED;
            final int index = i;
            ValueAnimator anim = ValueAnimator.ofObject(new ArgbEvaluator(), start, end);
            anim.setDuration(220).setInterpolator(new DecelerateInterpolator(1.6f));
            anim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                @Override
                public void onAnimationUpdate(ValueAnimator animation) {
                    int color = (Integer) animation.getAnimatedValue();
                    navIcons[index].setColorFilter(color);
                    navLabels[index].setTextColor(color);
                }
            });
            navColorAnimators[i] = anim;
            anim.start();
        }
    }

    private void positionIndicator(final int index, final boolean animate) {
        if (index < 0 || index >= 2 || navWraps[index] == null) {
            return;
        }
        if (navHost.getWidth() == 0) {
            navHost.post(new Runnable() {
                @Override
                public void run() {
                    positionIndicator(index, animate);
                }
            });
            return;
        }
        int[] hostLoc = new int[2];
        int[] wrapLoc = new int[2];
        navHost.getLocationInWindow(hostLoc);
        navWraps[index].getLocationInWindow(wrapLoc);
        float targetX = wrapLoc[0] - hostLoc[0];
        float targetY = wrapLoc[1] - hostLoc[1];
        if (!animate || !navIndicatorReady) {
            navIndicator.animate().cancel();
            navIndicator.setX(targetX);
            navIndicator.setY(targetY);
            navIndicatorReady = true;
        } else {
            navIndicator.animate()
                    .x(targetX)
                    .y(targetY)
                    .setDuration(240)
                    .setInterpolator(new DecelerateInterpolator(1.7f))
                    .start();
        }
    }

    // ---------------------------------------------------------------------
    // Today
    // ---------------------------------------------------------------------

    private View buildToday() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);
        scroll.setFillViewport(true);
        LinearLayout page = column();
        page.setPadding(dp(24), dp(22), dp(24), dp(24));
        scroll.addView(page);
        addHeader(page, "用时", todayLabel());

        if (!UsageSync.hasUsageAccess(this)) {
            addSpace(page, 18);
            page.addView(permissionCard());
            addSpace(page, 18);
            TextView hint = label("开启后，这里会出现今天打开最多的 App、使用时长和打开次数。\n用时只在本机读取使用情况，不联网。", 12, MUTED, false);
            hint.setLineSpacing(0, 1.45f);
            page.addView(hint);
            return scroll;
        }
        String today = todayKey();
        long total = db.getTotalSeconds(today);
        int unlocks = db.getUnlockCount(today);
        List<UsageData.AppUse> apps = db.getAppsForDay(today);
        if (syncing && total == 0 && unlocks == 0 && apps.isEmpty()) {
            addSpace(page, 18);
            TextView loading = label("正在读取使用情况…", 13, MUTED, false);
            page.addView(loading);
            return scroll;
        }

        addSpace(page, 18);
        page.addView(buildTotalHero(total, unlocks, today, false));
        addSpace(page, 12);
        page.addView(buildTopAppBlock(apps, unlocks));
        addSpace(page, 12);
        page.addView(buildTimelineCard());
        addSpace(page, 12);
        page.addView(buildWeekFooter());
        return scroll;
    }

    private View buildOpenRankingPage() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);
        scroll.setFillViewport(true);
        LinearLayout page = column();
        page.setPadding(dp(24), dp(20), dp(24), dp(24));
        scroll.addView(page);
        addBackHeader(page, "今天打开最多");

        List<UsageData.AppUse> ranked = new ArrayList<>(db.getAppsForDay(todayKey()));
        Collections.sort(ranked, new Comparator<UsageData.AppUse>() {
            @Override
            public int compare(UsageData.AppUse a, UsageData.AppUse b) {
                int cmp = Integer.compare(b.opens, a.opens);
                if (cmp != 0) return cmp;
                return Long.compare(b.seconds, a.seconds);
            }
        });
        List<UsageData.AppUse> opened = new ArrayList<>();
        for (UsageData.AppUse app : ranked) {
            if (app.opens > 0) opened.add(app);
        }
        int totalOpens = totalOpens(opened);
        UsageData.AppUse top = opened.isEmpty() ? null : opened.get(0);

        addSpace(page, 14);
        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setBackground(ticketBackground());
        hero.setPadding(dp(20), dp(19), dp(20), dp(18));
        hero.setClipToOutline(true);
        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);
        topRow.addView(label("今天共打开", 12, TICKET_MUTED, false),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        topRow.addView(label(opened.size() + " 个 App", 11, TICKET_TEXT, true));
        hero.addView(topRow);
        LinearLayout totalLine = new LinearLayout(this);
        totalLine.setOrientation(LinearLayout.HORIZONTAL);
        totalLine.setBaselineAligned(true);
        totalLine.addView(numText(String.valueOf(totalOpens), 58, TICKET_TEXT));
        TextView unit = label("次", 20, TICKET_TEXT, true);
        LinearLayout.LayoutParams unitLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        unitLp.leftMargin = dp(8);
        unitLp.bottomMargin = dp(8);
        totalLine.addView(unit, unitLp);
        LinearLayout.LayoutParams totalLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        totalLp.topMargin = dp(12);
        hero.addView(totalLine, totalLp);
        String metaText = top == null ? "今天还没有打开记录"
                : "打开最多 " + labelFor(top.pkg) + "，" + top.opens + " 次 · 占今天 "
                + Math.round(top.opens * 100f / totalOpens) + "%";
        TextView meta = label(metaText, 12, TICKET_MUTED, false);
        LinearLayout.LayoutParams metaLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        metaLp.topMargin = dp(10);
        hero.addView(meta, metaLp);
        page.addView(hero);

        addSection(page, "打开次数排行", "按打开次数排序 · 共 " + opened.size() + " 个 App");
        addSpace(page, 6);
        LinearLayout card = cardBox(12, 8, 14, 8, 14);
        if (opened.isEmpty()) {
            addSpace(card, 10);
            card.addView(label("今天还没有打开记录", 12, MUTED, false));
            addSpace(card, 10);
        } else {
            for (int i = 0; i < opened.size(); i++) {
                final UsageData.AppUse app = opened.get(i);
                String appName = labelFor(app.pkg);
                String category = UsageCategories.category(this, app.pkg, appName);
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(0, dp(10), 0, dp(10));
                row.setClickable(true);
                row.setContentDescription(appName + "，" + app.opens + " 次，查看 App 详情");
                row.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        openAppDetail(app.pkg);
                    }
                });
                row.addView(numText(String.format(Locale.US, "%02d", i + 1), 11, MUTED),
                        new LinearLayout.LayoutParams(dp(24), ViewGroup.LayoutParams.WRAP_CONTENT));
                row.addView(appIcon(app.pkg, 34), new LinearLayout.LayoutParams(dp(34), dp(34)));
                LinearLayout nameCol = new LinearLayout(this);
                nameCol.setOrientation(LinearLayout.VERTICAL);
                LinearLayout.LayoutParams nclp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                nclp.leftMargin = dp(9);
                nameCol.addView(label(appName, 14, INK, true));
                nameCol.addView(label(category + " · 平均 " + formatAverage(app.seconds, app.opens),
                        10, MUTED, false));
                row.addView(nameCol, nclp);
                LinearLayout countCol = new LinearLayout(this);
                countCol.setOrientation(LinearLayout.VERTICAL);
                countCol.setGravity(Gravity.END);
                LinearLayout countLine = new LinearLayout(this);
                countLine.setOrientation(LinearLayout.HORIZONTAL);
                countLine.setGravity(Gravity.BOTTOM);
                countLine.addView(numText(String.valueOf(app.opens), 18, ACCENT_STRONG));
                TextView cunit = label("次", 10, MUTED, true);
                LinearLayout.LayoutParams culp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                culp.leftMargin = dp(2);
                culp.bottomMargin = dp(1);
                countLine.addView(cunit, culp);
                countCol.addView(countLine);
                countCol.addView(label("占 " + Math.round(app.opens * 100f / totalOpens) + "%", 10, MUTED, false));
                row.addView(countCol, new LinearLayout.LayoutParams(dp(58), ViewGroup.LayoutParams.WRAP_CONTENT));
                LinearLayout durCol = new LinearLayout(this);
                durCol.setOrientation(LinearLayout.VERTICAL);
                durCol.setGravity(Gravity.END);
                TextView dur = label(formatCompact(app.seconds), 17, INK, true);
                dur.setGravity(Gravity.END);
                durCol.addView(dur, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                TextView durHint = label("使用时长", 10, MUTED, false);
                durHint.setGravity(Gravity.END);
                durCol.addView(durHint, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                row.addView(durCol, new LinearLayout.LayoutParams(dp(64), ViewGroup.LayoutParams.WRAP_CONTENT));
                card.addView(row);
                if (i < opened.size() - 1) {
                    View divider = new View(this);
                    divider.setBackgroundColor(LINE);
                    card.addView(divider, new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1))));
                }
            }
        }
        page.addView(card);

        if (totalOpens > 0) {
            addSpace(page, 12);
            int topN = Math.min(3, opened.size());
            int topSum = 0;
            for (int i = 0; i < topN; i++) topSum += opened.get(i).opens;
            int sharePct = Math.round(topSum * 100f / totalOpens);
            LinearLayout conc = column();
            conc.setBackground(rounded(0xFFE8F0FC, 14, 0, 0));
            conc.setPadding(dp(14), dp(12), dp(14), dp(12));
            conc.addView(label("打开集中度", 10, ACCENT_STRONG, true));
            TextView concText = label("前 " + topN + " 个 App 占今天 " + sharePct + "% 的打开次数",
                    12, INK, true);
            LinearLayout.LayoutParams ctlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            ctlp.topMargin = dp(4);
            conc.addView(concText, ctlp);
            ProgressLineView bar = new ProgressLineView(this);
            bar.setColors(0xFFD4E0F0, ACCENT);
            bar.setProgress(sharePct / 100f);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(6));
            blp.topMargin = dp(10);
            conc.addView(bar, blp);
            page.addView(conc);
        }
        addSpace(page, 12);
        TextView hint = label("点任意 App 查看今日使用、打开次数、最长单次和近 7 天趋势", 10, MUTED, false);
        hint.setLineSpacing(0, 1.3f);
        page.addView(hint);
        addSpace(page, 16);
        return scroll;
    }

    private View buildTodayDetailPage() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);
        scroll.setFillViewport(true);
        LinearLayout page = column();
        page.setPadding(dp(24), dp(20), dp(24), dp(24));
        scroll.addView(page);
        addBackHeader(page, "今天总用时");

        final String today = todayKey();
        final long total = db.getTotalSeconds(today);
        final long yesterday = db.getTotalSeconds(
                dayKey(UsageSync.startOfDay(System.currentTimeMillis()) - DAY_MS));
        final long[] hourly = db.getHourly(today);
        int peakHour = -1;
        long peakSeconds = 0;
        for (int i = 0; i < Math.min(24, hourly.length); i++) {
            if (hourly[i] > peakSeconds) {
                peakSeconds = hourly[i];
                peakHour = i;
            }
        }
        List<UsageData.AppUse> apps = db.getAppsForDay(today);
        int opens = totalOpens(apps);
        long firstAt = Long.MAX_VALUE;
        long lastAt = 0;
        for (UsageData.AppUse app : apps) {
            if (app.opens <= 0) continue;
            if (app.firstAt > 0) firstAt = Math.min(firstAt, app.firstAt);
            lastAt = Math.max(lastAt, app.lastAt);
        }
        long longest = 0;
        for (UsageData.Session s : db.getSessions(today)) {
            longest = Math.max(longest, Math.max(0, (s.endMs - s.startMs) / 1000L));
        }
        List<Long> days = dayStarts(7, 0);
        long weekSum = 0;
        for (Long d : days) weekSum += db.getTotalSeconds(UsageSync.dayKey(d));
        final long avg = weekSum / 7L;
        final boolean hasFirst = firstAt != Long.MAX_VALUE;

        // Standalone app-usage ring: same visual language as home, but no card, no legend.
        final int[] detailPalette = {0xFF4F86EC, 0xFF2FA99A, 0xFFD16786, 0xFF8D72DD, 0xFF9FB0C4};
        List<UsageData.AppUse> ringApps = new ArrayList<>();
        for (int i = 0; i < Math.min(4, apps.size()); i++) {
            UsageData.AppUse app = apps.get(i);
            if (app.seconds > 0) ringApps.add(app);
        }
        long otherSeconds = 0;
        for (int i = 4; i < apps.size(); i++) {
            UsageData.AppUse app = apps.get(i);
            if (app.seconds > 0) otherSeconds += app.seconds;
        }
        int segmentCount = ringApps.size() + (otherSeconds > 0 ? 1 : 0);
        long[] ringValues = new long[segmentCount];
        int[] ringColors = new int[segmentCount];
        for (int i = 0; i < ringApps.size(); i++) {
            ringValues[i] = ringApps.get(i).seconds;
            ringColors[i] = detailPalette[Math.min(i, detailPalette.length - 1)];
        }
        if (otherSeconds > 0) {
            ringValues[segmentCount - 1] = otherSeconds;
            ringColors[segmentCount - 1] = detailPalette[4];
        }
        LinearLayout ringWrap = new LinearLayout(this);
        ringWrap.setOrientation(LinearLayout.VERTICAL);
        ringWrap.setGravity(Gravity.CENTER_HORIZONTAL);
        FrameLayout detailRingBox = new FrameLayout(this);
        AppRingView detailRing = new AppRingView(this);
        detailRing.setTrackColor(0xFFDCE7F4);
        detailRing.setData(ringValues, ringColors);
        detailRingBox.addView(detailRing, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        LinearLayout detailCenter = column();
        detailCenter.setGravity(Gravity.CENTER);
        detailCenter.setLayoutParams(new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        TextView detailTotal = label(formatCompact(total), 24, INK, true);
        detailTotal.setGravity(Gravity.CENTER);
        detailCenter.addView(detailTotal);
        TextView detailTotalSub = label("今天总计", 10, MUTED, false);
        detailTotalSub.setGravity(Gravity.CENTER);
        detailCenter.addView(detailTotalSub);
        detailRingBox.addView(detailCenter);
        ringWrap.addView(detailRingBox, new LinearLayout.LayoutParams(dp(178), dp(178)));
        TextView ringCaption = label("按 App 用时占比", 10, MUTED, false);
        ringCaption.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams capLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        capLp.topMargin = dp(6);
        ringWrap.addView(ringCaption, capLp);
        LinearLayout.LayoutParams ringWrapLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ringWrapLp.topMargin = dp(16);
        page.addView(ringWrap, ringWrapLp);

        // Compare with the last seven days
        String compareHint;
        if (avg <= 0) {
            compareHint = "暂无近 7 天对比";
        } else if (Math.abs(total - avg) < 60) {
            compareHint = "和近 7 天日均持平";
        } else {
            compareHint = "比近 7 天日均" + (total > avg ? "多 " : "少 ")
                    + formatCompact(Math.abs(total - avg));
        }
        addSection(page, "和近 7 天比", compareHint);
        addSpace(page, 6);
        LinearLayout compareCard = cardBox(12, 10, 10, 10, 10);
        final long[] compareValues = {total, yesterday, avg};
        final String[] compareNames = {"今天", "昨天", "近 7 天日均"};
        int[] compareColors = {ACCENT_STRONG, 0xFFC4D1E2, 0xFFA9B7CF};
        long compareMax = Math.max(1, Math.max(Math.abs(total), Math.max(yesterday, avg)));
        final LinearLayout[] compareRows = new LinearLayout[3];
        final int[] compareSelected = {0};
        final int opensF = opens;
        final long weekSumF = weekSum;
        final Runnable[] updateCompare = new Runnable[1];
        for (int i = 0; i < 3; i++) {
            final int rowIdx = i;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(6), dp(8), dp(6), dp(8));
            row.setClickable(true);
            row.setFocusable(true);
            row.setContentDescription("点击查看" + compareNames[i] + "的用量信息");
            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    compareSelected[0] = rowIdx;
                    updateCompare[0].run();
                }
            });
            TextView name = label(compareNames[i], 12, i == 2 ? INK : MUTED, i == 2);
            row.addView(name, new LinearLayout.LayoutParams(dp(88), ViewGroup.LayoutParams.WRAP_CONTENT));
            ProgressLineView bar = new ProgressLineView(this);
            bar.setColors(TRACK, compareColors[i]);
            bar.setProgress(compareValues[i] <= 0 ? 0f : compareValues[i] / (float) compareMax);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, dp(11), 1f);
            blp.leftMargin = dp(5);
            blp.rightMargin = dp(12);
            row.addView(bar, blp);
            String value = compareValues[i] <= 0 && i > 0 ? "—" : formatCompact(compareValues[i]);
            TextView val = label(value, 13, INK, true);
            val.setGravity(Gravity.END);
            row.addView(val, new LinearLayout.LayoutParams(dp(80), ViewGroup.LayoutParams.WRAP_CONTENT));
            compareRows[i] = row;
            compareCard.addView(row);
        }
        final TextView compareNote = label("", 10, ACCENT_STRONG, true);
        updateCompare[0] = new Runnable() {
            @Override
            public void run() {
                int idx = compareSelected[0];
                String info;
                if (idx == 0) {
                    info = "今天用了 " + formatCompact(total) + "，打开 " + opensF + " 次";
                } else if (idx == 1) {
                    if (yesterday <= 0) {
                        info = "昨天暂无使用记录";
                    } else if (total <= 0) {
                        info = "昨天用了 " + formatCompact(yesterday) + "，今天还没有使用";
                    } else {
                        info = "昨天用了 " + formatCompact(yesterday) + "，今天比昨天"
                                + (total >= yesterday ? "多 " : "少 ") + formatCompact(Math.abs(total - yesterday));
                    }
                } else {
                    info = "近 7 天日均 " + formatCompact(avg) + "，7 天合计 " + formatCompact(weekSumF);
                }
                compareNote.setText(info);
                for (int k = 0; k < compareRows.length; k++) {
                    boolean on = k == idx;
                    compareRows[k].setBackground(rounded(on ? 0xFFEFF4FC : 0x00FFFFFF, 9, 0, 0));
                    compareRows[k].setAlpha(on ? 1f : 0.72f);
                }
            }
        };
        updateCompare[0].run();
        page.addView(compareCard);
        LinearLayout.LayoutParams compareNoteLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        compareNoteLp.topMargin = dp(6);
        compareNoteLp.leftMargin = dp(2);
        page.addView(compareNote, compareNoteLp);

        // 24 hourly bars: tap a bar to see that hour's actual usage.
        addSection(page, "24 小时分布", peakHour >= 0 ? "高峰 " + hourRange(peakHour) : "按小时 · 今天");
        addSpace(page, 6);
        LinearLayout chartCard = cardBox(12, 12, 16, 10, 16);
        final BarChartView chart = new BarChartView(this);
        chart.setContentDescription("24 小时分布柱状图，点柱子查看每小时用时");
        chart.setRangeColors(ACCENT_STRONG, ACCENT, TRACK, MUTED);
        String[] hourLabels = new String[24];
        hourLabels[0] = "00";
        hourLabels[6] = "06";
        hourLabels[12] = "12";
        hourLabels[18] = "18";
        hourLabels[23] = "24";
        String peakLabel = peakHour >= 0 ? String.format(Locale.US, "%02d时 %s", peakHour, formatCompact(peakSeconds)) : null;
        chart.setHourMode(true, peakLabel);
        chart.setData(hourly, hourLabels, peakHour);
        final TextView chartNote = label(peakHour >= 0
                ? "高峰：" + hourRange(peakHour) + "　峰值 " + formatCompact(peakSeconds) + "　·　点柱子看每小时用时"
                : "今天还没有按小时的记录", 10, MUTED, false);
        chart.setOnBarSelectedListener(new BarChartView.OnBarSelectedListener() {
            @Override
            public void onBarSelected(int index, long seconds) {
                String msg = "已选 " + hourRange(index)
                        + (seconds > 0 ? "　·　用了 " + formatCompact(seconds) : "　·　这一小时没有使用记录");
                chartNote.setText(msg);
                chartNote.setTextColor(0xFF2551A8);
                chartNote.setContentDescription(msg);
                chartNote.announceForAccessibility(msg);
            }
        });
        chartCard.addView(chart, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(188)));
        page.addView(chartCard);
        LinearLayout.LayoutParams noteLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        noteLp.topMargin = dp(6);
        page.addView(chartNote, noteLp);

        // Today's rhythm
        addSection(page, "今天的使用节奏", "首页看总览，这里看细节");
        addSpace(page, 6);
        LinearLayout rhythm = column();
        LinearLayout firstRow = new LinearLayout(this);
        firstRow.setOrientation(LinearLayout.HORIZONTAL);
        rhythm.addView(firstRow);
        rhythmCard(firstRow, "最长连续", longest > 0 ? formatCompact(longest) : "—", "最长一次连续使用");
        firstRow.addView(new Space(this), new LinearLayout.LayoutParams(dp(10), 1));
        rhythmCard(firstRow, "平均每次", opens > 0 ? formatAverage(total, opens) : "—", "打开 " + opens + " 次摊平");
        addSpace(rhythm, 10);
        LinearLayout secondRow = new LinearLayout(this);
        secondRow.setOrientation(LinearLayout.HORIZONTAL);
        rhythm.addView(secondRow);
        rhythmCard(secondRow, "首次打开", hasFirst ? timeOf(firstAt) : "—", "今天第一次进入 App");
        secondRow.addView(new Space(this), new LinearLayout.LayoutParams(dp(10), 1));
        rhythmCard(secondRow, "最后使用", lastAt > 0 ? timeOf(lastAt) : "—", "今天最后一次结束");
        page.addView(rhythm);
        appendCompositionSections(page);
        return scroll;
    }

    private void rhythmCard(LinearLayout row, String title, String value, String subtitle) {
        LinearLayout card = cardBox(12, 13, 13, 14, 14);
        card.addView(label(title, 10, MUTED, false));
        TextView val = label(value, 22, INK, true);
        LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        vlp.topMargin = dp(3);
        card.addView(val, vlp);
        TextView sub = label(subtitle, 10, MUTED, false);
        sub.setGravity(Gravity.END);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(2);
        card.addView(sub, slp);
        row.addView(card, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    }

    private String hourRange(int hour) {
        return String.format(Locale.US, "%02d:00–%02d:00", hour, (hour + 1) % 24);
    }

    private View buildTotalHero(long totalSeconds, int unlocks, String today, boolean inDetail) {
        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setBackground(ticketBackground());
        hero.setPadding(dp(14), dp(16), dp(14), dp(14));
        hero.setClipToOutline(true);
        if (!inDetail) {
            hero.setClickable(true);
            hero.setContentDescription("今日详情，今天总共用时");
            hero.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showTodayPage = true;
                    detailPackage = null;
                    showAllTimeline = false;
                    animateNextPage = true;
                    render();
                }
            });
        }

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView left = label("今天总共用时", 12, TICKET_MUTED, false);
        TextView right = label("今天解锁 " + unlocks + " 次" + (inDetail ? "" : " ›"), 11, TICKET_TEXT, true);
        top.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        top.addView(right);
        hero.addView(top);

        final int[] ringPalette = {0xFF5B93F6, 0xFF3DBB9C, 0xFFE56B8A, 0xFFA889F2, 0xFF9DB1C8};
        final List<UsageData.AppUse> ranked = db.getAppsForDay(today);
        List<UsageData.AppUse> ringApps = new ArrayList<>();
        for (int i = 0; i < Math.min(4, ranked.size()); i++) {
            UsageData.AppUse app = ranked.get(i);
            if (app.seconds > 0) ringApps.add(app);
        }
        long otherSeconds = 0;
        for (int i = 4; i < ranked.size(); i++) {
            UsageData.AppUse app = ranked.get(i);
            if (app.seconds > 0) otherSeconds += app.seconds;
        }
        int segmentCount = ringApps.size() + (otherSeconds > 0 ? 1 : 0);
        long[] ringValues = new long[segmentCount];
        int[] ringColors = new int[segmentCount];
        for (int i = 0; i < ringApps.size(); i++) {
            ringValues[i] = ringApps.get(i).seconds;
            ringColors[i] = ringPalette[Math.min(i, ringPalette.length - 1)];
        }
        if (otherSeconds > 0) {
            ringValues[segmentCount - 1] = otherSeconds;
            ringColors[segmentCount - 1] = ringPalette[4];
        }
        long ringSum = 0;
        for (long v : ringValues) ringSum += v;

        LinearLayout main = new LinearLayout(this);
        main.setOrientation(LinearLayout.HORIZONTAL);
        main.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams mainLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mainLp.topMargin = dp(8);
        FrameLayout ringBox = new FrameLayout(this);
        AppRingView ringView = new AppRingView(this);
        ringView.setData(ringValues, ringColors);
        ringBox.addView(ringView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        LinearLayout ringCenter = column();
        ringCenter.setGravity(Gravity.CENTER);
        ringCenter.setLayoutParams(new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        TextView centerTotal = label(formatCompact(totalSeconds), 19, TICKET_TEXT, true);
        centerTotal.setGravity(Gravity.CENTER);
        ringCenter.addView(centerTotal);
        TextView centerSub = label("今天总计", 10, TICKET_MUTED, false);
        centerSub.setGravity(Gravity.CENTER);
        ringCenter.addView(centerSub);
        ringBox.addView(ringCenter);
        main.addView(ringBox, new LinearLayout.LayoutParams(dp(136), dp(136)));

        LinearLayout legend = column();
        LinearLayout.LayoutParams legendLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        legendLp.leftMargin = dp(7);
        if (ringSum <= 0) {
            legend.addView(label("今天还没有 App 使用记录", 11, TICKET_MUTED, false));
        } else {
            for (int i = 0; i < ringApps.size(); i++) {
                UsageData.AppUse app = ringApps.get(i);
                legend.addView(appLegendRow(app.pkg, labelFor(app.pkg), app.seconds, ringSum,
                        ringColors[i]));
            }
            if (otherSeconds > 0) {
                legend.addView(appLegendRow(null, "其他", otherSeconds, ringSum, ringPalette[4]));
            }
        }
        main.addView(legend, legendLp);
        hero.addView(main, mainLp);

        View divider = new View(this);
        divider.setBackgroundColor(0xFF284163);
        LinearLayout.LayoutParams dividerLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1)));
        dividerLp.topMargin = dp(10);
        dividerLp.bottomMargin = dp(8);
        hero.addView(divider, dividerLp);
        LinearLayout footer = new LinearLayout(this);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setGravity(Gravity.CENTER_VERTICAL);
        footer.addView(label(overallNote(totalSeconds), 11, TICKET_MUTED, false),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (!inDetail) {
            footer.addView(label("点击看详情 ›", 10, HERO, true));
        }
        hero.addView(footer);
        return hero;
    }

    private LinearLayout appLegendRow(String pkg, String nameText, long seconds, long ringSum, int color) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(3), 0, dp(3));
        if (pkg != null) {
            row.addView(appIcon(pkg, 22), new LinearLayout.LayoutParams(dp(22), dp(22)));
        } else {
            TextView dots = new TextView(this);
            dots.setText("…");
            dots.setTextSize(9);
            dots.setGravity(Gravity.CENTER);
            dots.setTextColor(TICKET_TEXT);
            dots.setIncludeFontPadding(false);
            dots.setBackground(rounded(0xFF243F63, 11, 0, 0));
            row.addView(dots, new LinearLayout.LayoutParams(dp(22), dp(22)));
        }
        TextView name = label(nameText, 11, TICKET_TEXT, true);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        nlp.leftMargin = dp(6);
        row.addView(name, nlp);
        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setGravity(Gravity.END);
        TextView dur = label(formatCompact(seconds), 11, TICKET_TEXT, true);
        dur.setGravity(Gravity.END);
        right.addView(dur);
        TextView pct = label(Math.round(seconds * 100f / Math.max(1, ringSum)) + "%", 9, TICKET_MUTED, false);
        pct.setGravity(Gravity.END);
        right.addView(pct);
        row.addView(right);
        if (pkg != null) {
            final String targetPkg = pkg;
            row.setClickable(true);
            row.setFocusable(true);
            row.setContentDescription(nameText + "，使用 " + formatCompact(seconds) + "，查看使用详情");
            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    openAppDetail(targetPkg);
                }
            });
        }
        return row;
    }

    private String overallNote(long totalSeconds) {
        long yesterday = db.getTotalSeconds(
                dayKey(UsageSync.startOfDay(System.currentTimeMillis()) - DAY_MS));
        if (yesterday <= 0) return "今天开始记录，明天会显示和今天的变化";
        return changePhrase(totalSeconds - yesterday);
    }

    private String noteMessage(long totalSeconds, String today) {
        long yesterday = db.getTotalSeconds(dayKey(UsageSync.startOfDay(System.currentTimeMillis()) - DAY_MS));
        long playToday = categorySeconds(today, UsageCategories.PLAY);
        long playYesterday = categorySeconds(
                dayKey(UsageSync.startOfDay(System.currentTimeMillis()) - DAY_MS), UsageCategories.PLAY);
        if (yesterday <= 0) {
            return "今天开始记录，明天会显示和今天的变化";
        }
        if (playToday > 0 && playYesterday > 0) {
            return "娱乐 " + formatChinese(playToday) + "，" + changePhrase(playToday - playYesterday);
        }
        return changePhrase(totalSeconds - yesterday);
    }

    private int totalOpens(List<UsageData.AppUse> apps) {
        int total = 0;
        for (UsageData.AppUse app : apps) total += app.opens;
        return total;
    }

    private View buildTopAppBlock(List<UsageData.AppUse> apps, int unlocks) {
        LinearLayout block = cardBox(12, 16, 14, 14, 15);
        final LinearLayout card = block;
        final List<UsageData.AppUse> ranked = new ArrayList<>(apps);
        Collections.sort(ranked, new Comparator<UsageData.AppUse>() {
            @Override
            public int compare(UsageData.AppUse a, UsageData.AppUse b) {
                int cmp = Integer.compare(b.opens, a.opens);
                if (cmp != 0) return cmp;
                return Long.compare(b.seconds, a.seconds);
            }
        });
        UsageData.AppUse topApp = ranked.isEmpty() || ranked.get(0).opens <= 0 ? null : ranked.get(0);
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.addView(label("今天打开最多", 14, INK, true),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView rankingLink = label("今天共打开 " + totalOpens(apps) + " 次 ›", 11, ACCENT_STRONG, true);
        rankingLink.setPadding(dp(6), dp(4), 0, dp(4));
        rankingLink.setClickable(true);
        rankingLink.setFocusable(true);
        rankingLink.setContentDescription("今天共打开 " + totalOpens(apps) + " 次，查看打开次数排行");
        rankingLink.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openOpenRankingPage();
            }
        });
        header.addView(rankingLink);
        card.addView(header);
        if (topApp == null) {
            addSpace(card, 8);
            card.addView(label(unlocks > 0 ? "解锁后还没打开其他 App" : "今天还没有打开 App",
                    16, INK, true));
            addSpace(card, 4);
            card.addView(label("用时自己、桌面和系统界面不计入；打开其他 App 后再回来看", 11, MUTED, false));
            return card;
        }

        LinearLayout main = new LinearLayout(this);
        main.setOrientation(LinearLayout.HORIZONTAL);
        main.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams mainLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mainLp.topMargin = dp(9);
        main.addView(appIcon(topApp.pkg, 40), new LinearLayout.LayoutParams(dp(40), dp(40)));

        LinearLayout nameCol = new LinearLayout(this);
        nameCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams nclp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        nclp.leftMargin = dp(11);
        String appLabel = labelFor(topApp.pkg);
        nameCol.addView(label(appLabel, 21, INK, true));
        String cat = UsageCategories.category(this, topApp.pkg, appLabel);
        nameCol.addView(label("使用 " + formatCompact(topApp.seconds) + " · " + cat, 11, MUTED, false));
        main.addView(nameCol, nclp);

        LinearLayout countCol = new LinearLayout(this);
        countCol.setOrientation(LinearLayout.VERTICAL);
        countCol.setGravity(Gravity.END);
        LinearLayout countLine = new LinearLayout(this);
        countLine.setOrientation(LinearLayout.HORIZONTAL);
        countLine.setGravity(Gravity.BOTTOM);
        countLine.addView(numText(String.valueOf(topApp.opens), 34, ACCENT_STRONG));
        TextView unit = label("次", 12, MUTED, true);
        LinearLayout.LayoutParams unitLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        unitLp.leftMargin = dp(3);
        unitLp.bottomMargin = dp(4);
        countLine.addView(unit, unitLp);
        countCol.addView(countLine);
        countCol.addView(label("打开次数", 10, MUTED, false));
        main.addView(countCol);
        main.setClickable(true);
        main.setFocusable(true);
        main.setContentDescription(appLabel + "，今天打开 " + topApp.opens + " 次，使用 " + formatCompact(topApp.seconds) + "，查看使用详情");
        main.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openAppDetail(topApp.pkg);
            }
        });
        card.addView(main, mainLp);

        return card;
    }

    private void openOpenRankingPage() {
        showOpenRankingPage = true;
        showTodayPage = false;
        showCategoryPage = false;
        detailPackage = null;
        showAllTimeline = false;
        animateNextPage = true;
        render();
    }

    private void openCategoryPage() {
        showTodayPage = true;
        showOpenRankingPage = false;
        showCategoryPage = false;
        detailPackage = null;
        showAllTimeline = false;
        animateNextPage = true;
        render();
    }

    private int percentOf(long part, long total) {
        return total <= 0 ? 0 : Math.round(Math.max(0, part) * 100f / total);
    }

    private void appendCompositionSections(LinearLayout page) {
        final String today = todayKey();
        final String yesterdayKey = dayKey(UsageSync.startOfDay(System.currentTimeMillis()) - DAY_MS);
        List<UsageData.AppUse> apps = db.getAppsForDay(today);
        Map<String, Long> sToday = categoryTotals(apps);
        Map<String, Long> sYesterday = categoryTotals(db.getAppsForDay(yesterdayKey));
        final long[] todayValues = new long[4];
        final long[] yesterdayValues = new long[4];
        long total = 0, yesterdayTotal = 0;
        for (int i = 0; i < 4; i++) {
            Long v = sToday.get(UsageCategories.NAMES[i]);
            todayValues[i] = v == null ? 0 : v;
            Long y = sYesterday.get(UsageCategories.NAMES[i]);
            yesterdayValues[i] = y == null ? 0 : y;
            total += todayValues[i];
            yesterdayTotal += yesterdayValues[i];
        }
        if (total <= 0) {
            addSpace(page, 18);
            page.addView(label("今天还没有可分类的使用时间", 13, MUTED, false));
            return;
        }
        final int[] colors = {LEARN, PLAY, TOOL, OTHER};
        final int[] inks = {LEARN_INK, PLAY_INK, TOOL_INK, OTHER_INK};
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < 4; i++) order.add(i);
        Collections.sort(order, new Comparator<Integer>() {
            @Override
            public int compare(Integer a, Integer b) {
                return Long.compare(todayValues[b], todayValues[a]);
            }
        });
        final String[] deltaTexts = new String[4];
        for (int i = 0; i < 4; i++) {
            if (yesterdayTotal <= 0) {
                deltaTexts[i] = "昨天暂无记录";
            } else {
                int diff = percentOf(todayValues[i], total) - percentOf(yesterdayValues[i], yesterdayTotal);
                deltaTexts[i] = diff == 0 ? "和昨天持平"
                        : "比昨天" + (diff > 0 ? "多 " : "少 ") + Math.abs(diff) + " 个百分点";
            }
        }

        addSection(page, "分类占比", "点色段或图例看详情");
        addSpace(page, 6);
        LinearLayout shareCard = cardBox(12, 14, 14, 14, 14);
        LinearLayout shareRow = new LinearLayout(this);
        shareRow.setOrientation(LinearLayout.HORIZONTAL);
        shareRow.setGravity(Gravity.CENTER_VERTICAL);
        shareCard.addView(shareRow);
        FrameLayout donutBox = new FrameLayout(this);
        final DonutChartView donutView = new DonutChartView(this);
        long[] donutValues = new long[order.size()];
        int[] donutColors = new int[order.size()];
        for (int i = 0; i < order.size(); i++) {
            donutValues[i] = todayValues[order.get(i)];
            donutColors[i] = colors[order.get(i)];
        }
        donutView.setData(donutValues, donutColors);
        donutBox.addView(donutView, new FrameLayout.LayoutParams(dp(138), dp(138), Gravity.CENTER));
        LinearLayout donutCenter = column();
        donutCenter.setGravity(Gravity.CENTER);
        donutCenter.setLayoutParams(new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        final long totalF = total;
        final int topIndex = order.get(0);
        final TextView donutTitle = label(UsageCategories.NAMES[topIndex] + " " + percentOf(todayValues[topIndex], totalF) + "%",
                17, INK, true);
        donutTitle.setGravity(Gravity.CENTER);
        donutTitle.setSingleLine(true);
        donutCenter.addView(donutTitle);
        final TextView donutSub = label("用时 " + formatCompact(todayValues[topIndex]), 9, MUTED, false);
        donutSub.setGravity(Gravity.CENTER);
        donutSub.setSingleLine(true);
        donutCenter.addView(donutSub);
        donutBox.addView(donutCenter);
        shareRow.addView(donutBox, new LinearLayout.LayoutParams(dp(146), dp(146)));

        final LinearLayout legend = column();
        LinearLayout.LayoutParams legendLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        legendLp.leftMargin = dp(8);
        final LinearLayout[] legendItems = new LinearLayout[order.size()];
        final int[] selectedLegend = {0};
        final Runnable[] applyDonutSelection = new Runnable[1];
        applyDonutSelection[0] = new Runnable() {
            @Override
            public void run() {
                int pos = selectedLegend[0];
                if (pos < 0 || pos >= order.size()) return;
                int catIdx = order.get(pos);
                donutView.setSelectedIndex(pos);
                donutTitle.setText(UsageCategories.NAMES[catIdx] + " " + percentOf(todayValues[catIdx], totalF) + "%");
                donutSub.setText("用时 " + formatCompact(todayValues[catIdx]));
                for (int k = 0; k < legendItems.length; k++) {
                    LinearLayout item = legendItems[k];
                    if (item == null) continue;
                    boolean on = k == pos;
                    item.setBackground(rounded(on ? 0xFFEFF4FC : 0x00FFFFFF, 9, on ? 1 : 0, on ? 0xFFD0DFF3 : 0));
                    item.setAlpha(on ? 1f : 0.70f);
                }
            }
        };
        for (int i = 0; i < order.size(); i++) {
            final int idx = order.get(i);
            final int legendPos = i;
            LinearLayout item = column();
            item.setPadding(dp(5), dp(2), dp(4), dp(2));
            item.setClickable(true);
            item.setFocusable(true);
            item.setContentDescription("查看" + UsageCategories.NAMES[idx] + "分类的用时和占比");
            item.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    selectedLegend[0] = legendPos;
                    applyDonutSelection[0].run();
                }
            });
            LinearLayout line = new LinearLayout(this);
            line.setOrientation(LinearLayout.HORIZONTAL);
            line.setGravity(Gravity.CENTER_VERTICAL);
            addDot(line, colors[idx], 6);
            TextView name = label(UsageCategories.NAMES[idx], 12, INK, true);
            LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            nlp.leftMargin = dp(5);
            line.addView(name, nlp);
            line.addView(label(percentOf(todayValues[idx], totalF) + "%", 16, INK, true));
            item.addView(line);
            TextView delta = label(deltaTexts[idx], 10, inks[idx], false);
            delta.setGravity(Gravity.END);
            item.addView(delta, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            legendItems[i] = item;
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i < order.size() - 1) ilp.bottomMargin = dp(3);
            legend.addView(item, ilp);
        }
        donutView.setOnSliceSelectedListener(new DonutChartView.OnSliceSelectedListener() {
            @Override
            public void onSliceSelected(int index) {
                if (index >= 0 && index < order.size()) {
                    selectedLegend[0] = index;
                    applyDonutSelection[0].run();
                }
            }
        });
        shareRow.addView(legend, legendLp);
        page.addView(shareCard);
        applyDonutSelection[0].run();

        addSection(page, "各类别里谁占得多", "分类内占比 · 点 App 进详情");
        addSpace(page, 6);
        LinearLayout detailCard = cardBox(12, 10, 14, 8, 14);
        for (int oi = 0; oi < order.size(); oi++) {
            final int idx = order.get(oi);
            final String catName = UsageCategories.NAMES[idx];
            final long catSeconds = todayValues[idx];
            LinearLayout head = new LinearLayout(this);
            head.setOrientation(LinearLayout.HORIZONTAL);
            head.setGravity(Gravity.CENTER_VERTICAL);
            addDot(head, colors[idx], 6);
            TextView catLabel = label(catName, 15, INK, true);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            clp.leftMargin = dp(6);
            head.addView(catLabel, clp);
            TextView catPct = label(percentOf(catSeconds, total) + "%", 15, inks[idx], true);
            LinearLayout.LayoutParams cplp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            cplp.leftMargin = dp(7);
            head.addView(catPct, cplp);
            head.addView(label(deltaTexts[idx], 10, inks[idx], false));
            detailCard.addView(head);

            List<UsageData.AppUse> members = new ArrayList<>();
            for (UsageData.AppUse app : apps) {
                if (app.seconds <= 0) continue;
                String appName = labelFor(app.pkg);
                if (catName.equals(UsageCategories.category(this, app.pkg, appName))) members.add(app);
            }
            if (members.isEmpty()) {
                TextView empty = label("今天没有" + catName + "类 App 记录", 11, MUTED, false);
                LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                elp.topMargin = dp(5);
                elp.bottomMargin = dp(4);
                elp.leftMargin = dp(4);
                detailCard.addView(empty, elp);
            } else {
                for (UsageData.AppUse app : members) {
                    final UsageData.AppUse rowApp = app;
                    String appName = labelFor(app.pkg);
                    LinearLayout row = new LinearLayout(this);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setPadding(0, dp(6), 0, dp(6));
                    row.setClickable(true);
                    row.setContentDescription(appName + "，占本类 "
                            + percentOf(app.seconds, catSeconds) + "%，查看 App 详情");
                    row.setOnClickListener(new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            openAppDetail(rowApp.pkg);
                        }
                    });
                    row.addView(appIcon(app.pkg, 28), new LinearLayout.LayoutParams(dp(28), dp(28)));
                    LinearLayout nameCol = new LinearLayout(this);
                    nameCol.setOrientation(LinearLayout.VERTICAL);
                    LinearLayout.LayoutParams nclp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                    nclp.leftMargin = dp(8);
                    nameCol.addView(label(appName, 13, INK, true));
                    nameCol.addView(label(formatCompact(app.seconds) + " · 打开 " + app.opens + " 次",
                            10, MUTED, false));
                    row.addView(nameCol, nclp);
                    LinearLayout shareCol = new LinearLayout(this);
                    shareCol.setOrientation(LinearLayout.VERTICAL);
                    shareCol.setGravity(Gravity.END);
                    TextView appShare = label(percentOf(app.seconds, catSeconds) + "%", 15, INK, true);
                    appShare.setGravity(Gravity.END);
                    shareCol.addView(appShare, new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                    TextView shareHint = label("占本类", 9, MUTED, false);
                    shareHint.setGravity(Gravity.END);
                    shareCol.addView(shareHint, new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                    row.addView(shareCol, new LinearLayout.LayoutParams(dp(52), ViewGroup.LayoutParams.WRAP_CONTENT));
                    detailCard.addView(row);
                }
            }
            if (oi < order.size() - 1) {
                View divider = new View(this);
                divider.setBackgroundColor(LINE);
                LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1)));
                dlp.topMargin = dp(6);
                dlp.bottomMargin = dp(7);
                detailCard.addView(divider, dlp);
            } else {
                addSpace(detailCard, 5);
            }
        }
        page.addView(detailCard);

        TextView rule = label("分类规则：按本地关键词自动分类，可在 App 详情里手动修改\n占比按各类别时长计算，变化按百分点比较",
                10, MUTED, false);
        rule.setLineSpacing(0, 1.35f);
        LinearLayout.LayoutParams ruleLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ruleLp.topMargin = dp(14);
        page.addView(rule, ruleLp);
        addSpace(page, 16);
    }

    private void showTodayDetail() {
        String today = todayKey();
        long total = db.getTotalSeconds(today);
        List<UsageData.AppUse> apps = db.getAppsForDay(today);
        int opens = totalOpens(apps);
        long yesterday = db.getTotalSeconds(
                dayKey(UsageSync.startOfDay(System.currentTimeMillis()) - DAY_MS));
        StringBuilder sb = new StringBuilder();
        sb.append("总用时：").append(formatChinese(total)).append("\n");
        sb.append("解锁次数：").append(db.getUnlockCount(today)).append(" 次\n");
        sb.append("打开次数：").append(opens).append(" 次（").append(apps.size()).append(" 个 App）\n");
        if (opens > 0) sb.append("平均每次：").append(formatAverage(total, opens)).append("\n");
        sb.append("昨天总用时：").append(yesterday <= 0 ? "暂无记录" : formatChinese(yesterday)).append("\n");
        sb.append("和昨天比：").append(yesterday <= 0 ? "暂无对比" : changePhrase(total - yesterday)).append("\n");
        sb.append("娱乐对比：").append(noteMessage(total, today)).append("\n\n");
        sb.append("分类汇总\n");
        for (String name : UsageCategories.NAMES) {
            sb.append("· ").append(name).append("：")
                    .append(formatChinese(categorySeconds(today, name))).append("\n");
        }
        UsageData.AppUse top = topOpenedApp(apps);
        sb.append("\n今天打开最多：");
        if (top == null) {
            sb.append("暂无记录");
        } else {
            sb.append(labelFor(top.pkg)).append("，").append(top.opens).append(" 次，使用 ")
                    .append(formatCompact(top.seconds));
        }
        showInfo("今日详情", sb.toString());
    }

    private UsageData.AppUse topOpenedApp(List<UsageData.AppUse> apps) {
        UsageData.AppUse best = null;
        for (UsageData.AppUse app : apps) {
            if (best == null || app.opens > best.opens
                    || (app.opens == best.opens && app.seconds > best.seconds)) {
                best = app;
            }
        }
        return best == null || best.opens <= 0 ? null : best;
    }

    private void showOpenRankingDetail() {
        List<UsageData.AppUse> apps = new ArrayList<>(db.getAppsForDay(todayKey()));
        Collections.sort(apps, new Comparator<UsageData.AppUse>() {
            @Override
            public int compare(UsageData.AppUse a, UsageData.AppUse b) {
                int cmp = Integer.compare(b.opens, a.opens);
                if (cmp != 0) return cmp;
                return Long.compare(b.seconds, a.seconds);
            }
        });
        int total = totalOpens(apps);
        StringBuilder sb = new StringBuilder();
        sb.append("今天共打开 ").append(total).append(" 次，共 ").append(apps.size()).append(" 个 App\n\n");
        int shown = 0;
        for (int i = 0; i < apps.size(); i++) {
            UsageData.AppUse app = apps.get(i);
            if (app.opens <= 0) continue;
            sb.append(i + 1).append(". ").append(labelFor(app.pkg))
                    .append("　").append(app.opens).append(" 次　使用 ")
                    .append(formatCompact(app.seconds)).append("\n");
            shown++;
        }
        if (shown == 0) sb.append("今天还没有打开记录");
        showInfo("今日打开次数排行", sb.toString());
    }

    private void showCategoryDetail() {
        List<UsageData.AppUse> apps = db.getAppsForDay(todayKey());
        Map<String, Long> sums = categoryTotals(apps);
        long total = 0;
        for (Long v : sums.values()) total += v;
        StringBuilder sb = new StringBuilder();
        if (total <= 0) {
            sb.append("今天还没有可分类的使用时间");
        } else {
            for (String name : UsageCategories.NAMES) {
                Long value = sums.get(name);
                long sec = value == null ? 0 : value;
                sb.append(name).append("：").append(formatChinese(sec))
                        .append("（").append(Math.round(sec * 100f / total)).append("%）\n");
                for (UsageData.AppUse app : apps) {
                    if (app.seconds <= 0) continue;
                    String label = labelFor(app.pkg);
                    if (!name.equals(UsageCategories.category(this, app.pkg, label))) continue;
                    sb.append("  · ").append(label).append("　").append(formatCompact(app.seconds)).append("\n");
                }
                sb.append("\n");
            }
            sb.append("合计：").append(formatChinese(total));
        }
        showInfo("时间构成详情", sb.toString());
    }

    private void showWeekDetail() {
        List<Long> days = dayStarts(7, 0);
        List<Long> prevDays = dayStarts(7, -7);
        long weekSeconds = 0, prevSeconds = 0;
        int weekUnlocks = 0, weekOpens = 0, prevOpens = 0;
        for (Long d : days) {
            weekSeconds += db.getTotalSeconds(UsageSync.dayKey(d));
            weekUnlocks += db.getUnlockCount(UsageSync.dayKey(d));
        }
        for (Long d : prevDays) {
            prevSeconds += db.getTotalSeconds(UsageSync.dayKey(d));
        }
        Map<String, Integer> byApp = db.getOpenCounts(UsageSync.dayKey(days.get(0)), UsageSync.dayKey(days.get(6)));
        Map<String, Integer> prevByApp = db.getOpenCounts(UsageSync.dayKey(prevDays.get(0)), UsageSync.dayKey(prevDays.get(6)));
        for (Integer v : byApp.values()) weekOpens += v;
        for (Integer v : prevByApp.values()) prevOpens += v;
        String topName = "—";
        int topCount = 0;
        for (Map.Entry<String, Integer> e : byApp.entrySet()) {
            if (e.getValue() > topCount) {
                topCount = e.getValue();
                topName = labelFor(e.getKey());
            }
        }
        StringBuilder sb = new StringBuilder();
        sb.append("近 7 天总用时：").append(formatChinese(weekSeconds)).append("\n");
        sb.append("日均用时：").append(formatChinese(weekSeconds / 7)).append("\n");
        sb.append("本周解锁：").append(weekUnlocks).append(" 次\n");
        sb.append("本周打开：").append(weekOpens).append(" 次\n");
        sb.append("最常打开：").append(topName).append("，").append(topCount).append(" 次\n");
        if (prevOpens > 0) {
            int diff = weekOpens - prevOpens;
            int pct = Math.round(Math.abs(diff) * 100f / prevOpens);
            sb.append("和上周比：打开次数").append(diff <= 0 ? "少 " : "多 ").append(pct).append("%\n");
        } else if (prevSeconds <= 0) {
            sb.append("和上周比：上周还没有记录\n");
        }
        sb.append("\n逐日明细\n");
        for (Long d : days) {
            String key = UsageSync.dayKey(d);
            int opens = 0;
            for (Integer v : db.getOpenCounts(key, key).values()) opens += v;
            sb.append(labelDay(d)).append(" ").append(weekShort(d)).append("　")
                    .append(formatChinese(db.getTotalSeconds(key)))
                    .append("　打开 ").append(opens).append(" 次　解锁 ")
                    .append(db.getUnlockCount(key)).append(" 次\n");
        }
        showInfo("本周摘要", sb.toString());
    }

    private View buildTicket(int unlocks, List<UsageData.AppUse> apps) {
        LinearLayout ticket = new LinearLayout(this);
        ticket.setOrientation(LinearLayout.VERTICAL);
        ticket.setBackground(ticketBackground());
        ticket.setPadding(dp(20), dp(19), dp(20), 0);
        ticket.setClipToOutline(true);

        final List<UsageData.AppUse> ranked = new ArrayList<>(apps);
        Collections.sort(ranked, new Comparator<UsageData.AppUse>() {
            @Override
            public int compare(UsageData.AppUse a, UsageData.AppUse b) {
                int cmp = Integer.compare(b.opens, a.opens);
                if (cmp != 0) return cmp;
                return Long.compare(b.seconds, a.seconds);
            }
        });
        int totalOpens = 0;
        for (UsageData.AppUse app : ranked) totalOpens += app.opens;

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView left = label("今天打开最多", 11, TICKET_MUTED, false);
        TextView right = label("今天共打开 " + totalOpens + " 次", 11, TICKET_TEXT, true);
        top.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        top.addView(right);
        ticket.addView(top);

        UsageData.AppUse topApp = ranked.isEmpty() || ranked.get(0).opens <= 0 ? null : ranked.get(0);
        if (topApp == null) {
            addSpace(ticket, 10);
            ticket.addView(label(unlocks > 0 ? "解锁后还没打开其他 App" : "今天还没有打开 App",
                    25, TICKET_TEXT, true));
            addSpace(ticket, 8);
            ticket.addView(label("用时自己、桌面和系统界面不计入；打开其他 App 后再回来看", 12, TICKET_MUTED, false));
            addSpace(ticket, 20);
            return ticket;
        }

        LinearLayout main = new LinearLayout(this);
        main.setOrientation(LinearLayout.HORIZONTAL);
        main.setBaselineAligned(true);
        main.setGravity(Gravity.BOTTOM);
        LinearLayout.LayoutParams mainLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mainLp.topMargin = dp(5);
        TextView station = label(labelFor(topApp.pkg), 33, TICKET_TEXT, true);
        station.setTypeface(sansBold);
        station.setIncludeFontPadding(false);
        main.addView(station);
        TextView count = numText(String.valueOf(topApp.opens), 62, HERO);
        LinearLayout.LayoutParams countLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        countLp.leftMargin = dp(10);
        main.addView(count, countLp);
        TextView unit = label("次", 13, TICKET_MUTED, false);
        LinearLayout.LayoutParams unitLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        unitLp.leftMargin = dp(6);
        unitLp.bottomMargin = dp(8);
        main.addView(unit, unitLp);
        ticket.addView(main, mainLp);

        int[] dotColors = {HERO, 0xFF84A9E8, 0xFFB8D1F3, 0xFFC9DDF5};
        TextView meta = label("使用 " + formatCompact(topApp.seconds), 11, TICKET_MUTED, false);
        LinearLayout.LayoutParams metaLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        metaLp.topMargin = dp(3);
        ticket.addView(meta, metaLp);

        LinearLayout others = new LinearLayout(this);
        others.setOrientation(LinearLayout.HORIZONTAL);
        others.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams othersLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        othersLp.topMargin = dp(7);
        for (int i = 1; i < Math.min(ranked.size(), 3); i++) {
            UsageData.AppUse other = ranked.get(i);
            if (other.opens <= 0) continue;
            addDotText(others, labelFor(other.pkg) + " " + other.opens, dotColors[i % dotColors.length], 12, TICKET_MUTED);
        }
        ticket.addView(others, othersLp);

        addSpace(ticket, 18);
        return ticket;
    }

    private View buildTotalRow(long totalSeconds) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.BOTTOM);

        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        left.addView(label("今天总共", 11, MUTED, false));
        LinearLayout totalLine = new LinearLayout(this);
        totalLine.setOrientation(LinearLayout.HORIZONTAL);
        totalLine.setBaselineAligned(true);
        addDurationParts(totalLine, totalSeconds, 38, INK);
        left.addView(totalLine);
        row.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return row;
    }

    private View buildNote(long totalSeconds, String today) {
        long yesterday = db.getTotalSeconds(dayKey(UsageSync.startOfDay(System.currentTimeMillis()) - DAY_MS));
        long playToday = categorySeconds(today, UsageCategories.PLAY);
        long playYesterday = categorySeconds(
                dayKey(UsageSync.startOfDay(System.currentTimeMillis()) - DAY_MS), UsageCategories.PLAY);
        String msg;
        if (yesterday <= 0) {
            msg = "今天开始记录，明天会显示和今天的变化";
        } else if (playToday > 0 && playYesterday > 0) {
            long diff = playToday - playYesterday;
            msg = "娱乐 " + formatChinese(playToday) + "，" + changePhrase(diff);
        } else {
            long diff = totalSeconds - yesterday;
            msg = changePhrase(diff);
        }
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        View bar = new View(this);
        bar.setBackgroundColor(ACCENT);
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(dp(3), dp(17));
        row.addView(bar, barLp);
        TextView text = label(msg, 11, MUTED, false);
        LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        textLp.leftMargin = dp(9);
        row.addView(text, textLp);
        return row;
    }

    private String changePhrase(long diffSeconds) {
        if (Math.abs(diffSeconds) < 60) {
            return "和昨天差不多";
        }
        return diffSeconds > 0 ? "比昨天多 " + formatChinese(diffSeconds)
                : "比昨天少 " + formatChinese(-diffSeconds);
    }

    private View buildComposition(List<UsageData.AppUse> apps) {
        Map<String, Long> sums = categoryTotals(apps);
        long[] values = new long[UsageCategories.NAMES.length];
        int[] colors = {LEARN, PLAY, TOOL, OTHER};
        int[] inks = {LEARN_INK, PLAY_INK, TOOL_INK, OTHER_INK};
        for (int i = 0; i < UsageCategories.NAMES.length; i++) {
            Long v = sums.get(UsageCategories.NAMES[i]);
            values[i] = v == null ? 0 : v;
        }
        long total = 0;
        for (long v : values) total += v;
        if (total <= 0) {
            return label("还没有可分类的使用时间", 12, MUTED, false);
        }
        LinearLayout box = column();
        box.setClickable(true);
        box.setContentDescription("时间构成，查看分类详情");
        box.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openCategoryPage();
            }
        });
        StackedBarView bar = new StackedBarView(this);
        bar.setData(values, colors);
        box.addView(bar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(10)));
        LinearLayout legend = new LinearLayout(this);
        legend.setOrientation(LinearLayout.HORIZONTAL);
        legend.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams legendLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        legendLp.topMargin = dp(8);
        for (int i = 0; i < values.length; i++) {
            if (values[i] <= 0) continue;
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.HORIZONTAL);
            item.setGravity(Gravity.CENTER_VERTICAL);
            addDot(item, colors[i], 6);
            TextView name = label(UsageCategories.NAMES[i], 10, MUTED, false);
            LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            nlp.leftMargin = dp(5);
            item.addView(name, nlp);
            TextView val = label(formatCompact(values[i]), 12, INK, true);
            LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            vlp.leftMargin = dp(4);
            item.addView(val, vlp);
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            ilp.rightMargin = dp(17);
            legend.addView(item, ilp);
        }
        box.addView(legend, legendLp);
        return box;
    }

    private void addAppList(LinearLayout page, List<UsageData.AppUse> apps) {
        if (apps.isEmpty()) {
            TextView empty = label("今天还没有其他 App 记录", 13, MUTED, false);
            empty.setPadding(0, dp(12), 0, dp(12));
            page.addView(empty);
            return;
        }
        int count = Math.min(apps.size(), 5);
        for (int i = 0; i < count; i++) {
            UsageData.AppUse app = apps.get(i);
            if (app.seconds < 1) continue;
            page.addView(buildAppRow(app));
        }
    }

    private View buildAppRow(final UsageData.AppUse app) {
        String label = labelFor(app.pkg);
        String category = UsageCategories.category(this, app.pkg, label);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(10), 0, dp(10));
        row.setClickable(true);
        row.setContentDescription(label + "，" + formatChinese(app.seconds) + "，查看 App 详情");
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openAppDetail(app.pkg);
            }
        });
        row.addView(appIcon(app.pkg, 36), new LinearLayout.LayoutParams(dp(36), dp(36)));

        LinearLayout main = column();
        LinearLayout.LayoutParams mainLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        mainLp.leftMargin = dp(11);
        LinearLayout nameRow = new LinearLayout(this);
        nameRow.setOrientation(LinearLayout.HORIZONTAL);
        nameRow.setGravity(Gravity.CENTER_VERTICAL);
        nameRow.addView(label(label, 14, INK, true));
        LinearLayout.LayoutParams tagLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tagLp.leftMargin = dp(7);
        nameRow.addView(categoryTag(category), tagLp);
        main.addView(nameRow);
        TextView meta = label(app.opens + " 次打开　平均 " + formatAverage(app.seconds, app.opens),
                10, MUTED, false);
        LinearLayout.LayoutParams metaLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        metaLp.topMargin = dp(3);
        main.addView(meta, metaLp);
        row.addView(main, mainLp);
        row.addView(numText(formatCompact(app.seconds), 21, INK));
        View divider = new View(this);
        divider.setBackgroundColor(LINE);
        LinearLayout wrap = column();
        wrap.addView(row);
        wrap.addView(divider, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1))));
        return wrap;
    }

    private View buildTimelineCard() {
        LinearLayout card = cardBox(12, 13, 15, 12, 15);
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(0, dp(3), 0, dp(3));
        head.setClickable(true);
        head.setFocusable(true);
        head.setContentDescription("今日时间线，查看全部");
        head.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showAllTimeline = true;
                timelineFilter = "全部";
                animateNextPage = true;
                render();
            }
        });
        head.addView(label("今日时间线", 16, INK, true), new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        head.addView(label("查看全部 ›", 10, MUTED, false));
        card.addView(head);
        List<UsageData.Session> sessions = db.getSessions(todayKey());
        if (sessions.isEmpty()) {
            TextView empty = label("今天还没有时间线记录", 12, MUTED, false);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = dp(10);
            card.addView(empty, lp);
            return card;
        }
        int shown = Math.min(3, sessions.size());
        for (int i = 0; i < shown; i++) {
            final UsageData.Session timelineSession = sessions.get(i);
            final String appLabel = labelFor(timelineSession.pkg);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(4), 0, dp(4));
            row.setClickable(true);
            row.setFocusable(true);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.topMargin = dp(5);
            rlp.bottomMargin = dp(0);
            long rowSec = Math.max(0, (timelineSession.endMs - timelineSession.startMs) / 1000L);
            row.setContentDescription(appLabel + "，" + timeOf(timelineSession.startMs) + "，使用 " + formatCompact(rowSec) + "，查看使用详情");
            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    openAppDetail(timelineSession.pkg);
                }
            });
            TextView time = numText(timeOf(timelineSession.startMs), 10, MUTED);
            time.setPadding(0, 0, dp(8), 0);
            row.addView(time, new LinearLayout.LayoutParams(dp(48), ViewGroup.LayoutParams.WRAP_CONTENT));
            row.addView(appIcon(timelineSession.pkg, 20), new LinearLayout.LayoutParams(dp(20), dp(20)));
            TextView name = label(appLabel, 13, INK, true);
            LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            nlp.leftMargin = dp(7);
            row.addView(name, nlp);
            row.addView(label(formatCompact(rowSec), 11, MUTED, true));
            TextView rowChevron = label("›", 14, 0xFF9BB0C8, false);
            LinearLayout.LayoutParams rch = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rch.leftMargin = dp(5);
            row.addView(rowChevron, rch);
            card.addView(row, rlp);
        }
        return card;
    }

    private View buildCategorySummaryCard(final String today) {
        long tool = categorySeconds(today, UsageCategories.TOOL);
        long play = categorySeconds(today, UsageCategories.PLAY);
        long other = categorySeconds(today, UsageCategories.OTHER);
        long learn = categorySeconds(today, UsageCategories.LEARN);
        long total = tool + play + other + learn;
        final int[] colors = {0xFF637CB0, 0xFFB36883, 0xFF8796AE, 0xFF4F9C95};
        long[] values = {tool, play, other, learn};
        String[] names = {"工具", "娱乐", "其他", "学习"};
        LinearLayout card = cardBox(12, 16, 14, 16, 14);
        card.setClickable(true);
        card.setContentDescription("今天的时间花在哪，查看分类详情");
        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showTodayPage = true;
                detailPackage = null;
                showAllTimeline = false;
                animateNextPage = true;
                render();
            }
        });
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(label("今天的时间花在哪", 12, INK, true),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        head.addView(label("查看分类详情 ›", 10, ACCENT_STRONG, true));
        card.addView(head);
        CategorySplitBarView bar = new CategorySplitBarView(this);
        bar.setData(values, colors);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(7));
        blp.topMargin = dp(5);
        card.addView(bar, blp);
        LinearLayout legend = new LinearLayout(this);
        legend.setOrientation(LinearLayout.HORIZONTAL);
        legend.setGravity(Gravity.CENTER_VERTICAL);
        for (int i = 0; i < names.length; i++) {
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.HORIZONTAL);
            item.setGravity(Gravity.CENTER_VERTICAL);
            View dot = new View(this);
            dot.setBackground(rounded(colors[i], 3, 0, 0));
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dp(5), dp(5));
            dlp.rightMargin = dp(4);
            item.addView(dot, dlp);
            item.addView(label(names[i], 9, MUTED, false));
            TextView pct = label(Math.round(values[i] * 100f / Math.max(1, total)) + "%", 9, INK, true);
            LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            plp.leftMargin = dp(3);
            item.addView(pct, plp);
            legend.addView(item, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        llp.topMargin = dp(4);
        card.addView(legend, llp);
        return card;
    }

    private View buildWeekFooter() {
        List<Long> days = dayStarts(7, 0);
        long[] daily = new long[days.size()];
        String[] dayLabels = new String[days.size()];
        long weekSeconds = 0;
        for (int i = 0; i < days.size(); i++) {
            String key = UsageSync.dayKey(days.get(i));
            daily[i] = db.getTotalSeconds(key);
            weekSeconds += daily[i];
            dayLabels[i] = weekShort(days.get(i));
        }
        Map<String, Integer> weekOpens = db.getOpenCounts(
                UsageSync.dayKey(days.get(0)), UsageSync.dayKey(days.get(days.size() - 1)));
        List<Long> prevDays = dayStarts(7, -7);
        Map<String, Integer> prevOpens = db.getOpenCounts(
                UsageSync.dayKey(prevDays.get(0)), UsageSync.dayKey(prevDays.get(prevDays.size() - 1)));
        int weekTotal = 0, prevTotal = 0;
        for (Integer v : weekOpens.values()) weekTotal += v;
        for (Integer v : prevOpens.values()) prevTotal += v;
        String topName = "—";
        int topCount = 0;
        for (Map.Entry<String, Integer> e : weekOpens.entrySet()) {
            if (e.getValue() > topCount) {
                topCount = e.getValue();
                topName = labelFor(e.getKey());
            }
        }
        String delta;
        if (prevTotal <= 0) {
            delta = "开始记录";
        } else {
            int diff = weekTotal - prevTotal;
            int pct = Math.round(Math.abs(diff) * 100f / prevTotal);
            delta = (diff <= 0 ? "少 " : "多 ") + pct + "%";
        }
        LinearLayout card = cardBox(12, 16, 14, 16, 14);
        card.setClickable(true);
        card.setContentDescription("本周摘要，打开完整趋势");
        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showTrendsPage = true;
                trendsCategorySelected = -1;
                animateNextPage = true;
                render();
            }
        });
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(label("本周摘要", 13, INK, true),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        head.addView(label("趋势 ›", 10, ACCENT_STRONG, true));
        card.addView(head);

        LinearLayout summaryRow = new LinearLayout(this);
        summaryRow.setOrientation(LinearLayout.HORIZONTAL);
        summaryRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.HORIZONTAL);
        left.setGravity(Gravity.CENTER_VERTICAL);
        left.addView(label("本周共", 11, MUTED, false));
        TextView totalTv = label(formatChinese(weekSeconds), 15, INK, true);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.leftMargin = dp(3);
        left.addView(totalTv, tlp);
        summaryRow.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        String rightText = "日均 " + formatChinese(weekSeconds / 7L)
                + (prevTotal <= 0 ? "　·　开始记录" : "　·　比上周" + delta);
        summaryRow.addView(label(rightText, 10, MUTED, false));
        LinearLayout.LayoutParams srp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        srp.topMargin = dp(4);
        card.addView(summaryRow, srp);

        WeekBarsView bars = new WeekBarsView(this);
        bars.setData(daily, dayLabels);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(36));
        blp.topMargin = dp(7);
        card.addView(bars, blp);
        TextView foot = label("打开 " + weekTotal + " 次　·　最常打开 " + topName + " " + topCount + " 次", 10, MUTED, false);
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        flp.topMargin = dp(5);
        card.addView(foot, flp);
        return card;
    }

    // ---------------------------------------------------------------------
    // Timeline page
    // ---------------------------------------------------------------------

    private String timelineCategory(UsageData.Session s) {
        String name = labelFor(s.pkg);
        return UsageCategories.category(this, s.pkg, name);
    }

    private View buildTimelinePage() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);
        scroll.setFillViewport(true);
        LinearLayout page = column();
        page.setPadding(dp(24), dp(20), dp(24), dp(24));
        scroll.addView(page);
        addBackHeader(page, "今日时间线");

        final List<UsageData.Session> all = new ArrayList<>(db.getSessions(todayKey()));
        Collections.sort(all, new Comparator<UsageData.Session>() {
            @Override
            public int compare(UsageData.Session a, UsageData.Session b) {
                return Long.compare(a.startMs, b.startMs);
            }
        });
        long dayStartMs = UsageSync.startOfDay(System.currentTimeMillis());
        final List<UsageData.UnlockEvent> unlockEvents = db.getUnlockEvents(dayStartMs, dayStartMs + DAY_MS);
        if (all.isEmpty() && unlockEvents.isEmpty()) {
            addSpace(page, 18);
            page.addView(label("今天还没有时间线记录", 13, MUTED, false));
            return scroll;
        }
        int[] counts = new int[6];
        counts[0] = all.size();
        counts[5] = unlockEvents.size();
        long totalSec = 0;
        for (UsageData.Session s : all) {
            String cat = timelineCategory(s);
            counts[1 + Math.max(0, Math.min(3, indexOfCategory(cat)))]++;
            totalSec += Math.max(0, (s.endMs - s.startMs) / 1000L);
        }

        addSpace(page, 16);
        String sectionRight = "手机解锁".equals(timelineFilter)
                ? "共 " + unlockEvents.size() + " 次解锁"
                : "共 " + all.size() + " 段 · " + formatChinese(totalSec);
        addSection(page, "今天的 App 使用线", sectionRight);
        addSpace(page, 8);
        final String[] filters = {"全部", UsageCategories.NAMES[0], UsageCategories.NAMES[1],
                UsageCategories.NAMES[2], UsageCategories.NAMES[3], "手机解锁"};
        LinearLayout chips = new LinearLayout(this);
        chips.setOrientation(LinearLayout.HORIZONTAL);
        chips.setGravity(Gravity.CENTER_VERTICAL);
        for (int i = 0; i < filters.length; i++) {
            final String filter = filters[i];
            boolean active = filter.equals(timelineFilter);
            TextView chip = label(filter + " " + counts[i], 11, active ? 0xFFFFFFFF : MUTED, true);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(dp(8), dp(5), dp(8), dp(5));
            chip.setBackground(rounded(active ? ACCENT : PANEL, 13, active ? 0 : 1, active ? 0 : LINE));
            chip.setClickable(true);
            chip.setContentDescription("按" + filter + "筛选时间线");
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (!filter.equals(timelineFilter)) {
                        timelineFilter = filter;
                        render();
                    }
                }
            });
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i < filters.length - 1) clp.rightMargin = dp(5);
            chips.addView(chip, clp);
        }
        page.addView(chips);
        addSpace(page, 8);

        List<UsageData.Session> shown = new ArrayList<>();
        if (!"手机解锁".equals(timelineFilter)) {
            for (UsageData.Session s : all) {
                if ("全部".equals(timelineFilter) || timelineFilter.equals(timelineCategory(s))) shown.add(s);
            }
        }
        boolean showUnlocks = "全部".equals(timelineFilter) || "手机解锁".equals(timelineFilter);
        // One tall white card, one continuous vertical rail: sessions and unlocks merged by time.
        LinearLayout card = cardBox(12, 8, 6, 10, 8);
        int si = 0;
        int ui = 0;
        int rowsAdded = 0;
        int unlockTotal = showUnlocks ? unlockEvents.size() : 0;
        while (si < shown.size() || ui < unlockTotal) {
            boolean takeSession;
            if (ui >= unlockTotal) {
                takeSession = true;
            } else if (si >= shown.size()) {
                takeSession = false;
            } else {
                takeSession = shown.get(si).startMs <= unlockEvents.get(ui).atMs;
            }
            if (takeSession) {
                appendTimelineSessionRow(card, shown.get(si));
                si++;
            } else {
                appendTimelineUnlockRow(card, unlockEvents.get(ui).atMs);
                ui++;
            }
            rowsAdded++;
        }
        if (rowsAdded == 0) {
            addSpace(card, 10);
            String emptyMsg = "手机解锁".equals(timelineFilter) ? "今天还没有手机解锁记录" : "这个分类今天还没有使用记录";
            TextView emptyView = label(emptyMsg, 11, MUTED, false);
            LinearLayout.LayoutParams evlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            evlp.leftMargin = dp(50);
            card.addView(emptyView, evlp);
            addSpace(card, 10);
        }
        page.addView(card);
        addSpace(page, 12);
        TextView note = label("一条纵轴按时间串起 App 使用和手机解锁 · 点某一段进入 App 详情", 9.5f, MUTED, false);
        note.setLineSpacing(0, 1.3f);
        page.addView(note);
        addSpace(page, 12);
        return scroll;
    }

    private void appendTimelineSessionRow(LinearLayout card, final UsageData.Session s) {
        final String appName = labelFor(s.pkg);
        String cat = timelineCategory(s);
        int ci = Math.max(0, Math.min(3, indexOfCategory(cat)));
        int[] rings = {0xFF4F9C95, 0xFFB36883, 0xFF637CB0, 0xFF8796AE};
        int[] bgs = {0xFFE6F4F2, 0xFFF7E9EF, 0xFFE9EEF8, 0xFFEEF2F6};
        int[] inks = {0xFF2E7E77, 0xFF9C4F6B, 0xFF4F6AA0, 0xFF6B7E95};
        long sec = Math.max(0, (s.endMs - s.startMs) / 1000L);
        final String startText = timeOf(s.startMs);
        final String endText = timeOf(s.endMs);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setClickable(true);
        row.setFocusable(true);
        row.setContentDescription(appName + "，" + startText + " 开始，" + endText + " 关闭，" + formatCompact(sec) + "，查看 App 详情");
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openAppDetail(s.pkg);
            }
        });

        // Left gutter: continuous rail segment through this row + large real app icon ring.
        FrameLayout gutter = new FrameLayout(this);
        View line = new View(this);
        line.setTag("timeline_rail");
        line.setBackgroundColor(0xFFDDE9F7);
        gutter.addView(line, new FrameLayout.LayoutParams(dp(3), dp(0) + ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER_HORIZONTAL));
        FrameLayout ring = new FrameLayout(this);
        GradientDrawable ringBg = new GradientDrawable();
        ringBg.setShape(GradientDrawable.OVAL);
        ringBg.setColor(0xFFFFFFFF);
        ringBg.setStroke(Math.max(1, dp(1.6f)), rings[ci]);
        ring.setBackground(ringBg);
        View timelineIcon = appIcon(s.pkg, 30);
        timelineIcon.setTag("timeline_row_icon");
        ring.addView(timelineIcon, new FrameLayout.LayoutParams(dp(30), dp(30), Gravity.CENTER));
        gutter.addView(ring, new FrameLayout.LayoutParams(dp(40), dp(40), Gravity.CENTER));
        row.addView(gutter, new LinearLayout.LayoutParams(dp(56), ViewGroup.LayoutParams.MATCH_PARENT));

        // Middle: App name + exact start → close + category tag.
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(2), dp(9), 0, dp(9));
        TextView name = label(appName, 15, INK, true);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        content.addView(name);

        LinearLayout timeRow = new LinearLayout(this);
        timeRow.setOrientation(LinearLayout.HORIZONTAL);
        timeRow.setGravity(Gravity.CENTER_VERTICAL);
        timeRow.addView(label(startText, 11.5f, 0xFF17335A, true));
        TextView beginTag = label("开始", 8.5f, MUTED, false);
        LinearLayout.LayoutParams btlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        btlp.leftMargin = dp(3);
        timeRow.addView(beginTag, btlp);
        TextView arrow = label("→", 11, MUTED, false);
        LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        al.leftMargin = dp(6);
        timeRow.addView(arrow, al);
        TextView endTv = label(endText, 11.5f, 0xFF17335A, true);
        LinearLayout.LayoutParams etl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        etl.leftMargin = dp(6);
        timeRow.addView(endTv, etl);
        TextView closeTag = label("关闭", 8.5f, MUTED, false);
        LinearLayout.LayoutParams ctl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ctl.leftMargin = dp(3);
        timeRow.addView(closeTag, ctl);
        TextView catTag = label(cat, 8.5f, inks[ci], true);
        catTag.setPadding(dp(6), dp(2), dp(6), dp(2));
        catTag.setBackground(rounded(bgs[ci], 7, 0, 0));
        LinearLayout.LayoutParams ctg = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ctg.leftMargin = dp(7);
        timeRow.addView(catTag, ctg);
        LinearLayout.LayoutParams trlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        trlp.topMargin = dp(4);
        content.addView(timeRow, trlp);
        row.addView(content, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        // Right: duration; rows themselves are tappable to App detail.
        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setGravity(Gravity.END);
        right.setPadding(0, 0, dp(3), 0);
        TextView dur = label(formatCompact(sec), 14, INK, true);
        dur.setGravity(Gravity.END);
        right.addView(dur);
        TextView durSub = label("时长", 8.5f, MUTED, false);
        durSub.setGravity(Gravity.END);
        right.addView(durSub);
        row.addView(right, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        row.setTag("timeline_row");
        card.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private void appendTimelineUnlockRow(LinearLayout card, long atMs) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        FrameLayout gutter = new FrameLayout(this);
        View line = new View(this);
        line.setTag("timeline_rail");
        line.setBackgroundColor(0xFFDDE9F7);
        gutter.addView(line, new FrameLayout.LayoutParams(dp(3), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER_HORIZONTAL));
        View dot = new View(this);
        dot.setTag("timeline_unlock_dot");
        GradientDrawable dg = new GradientDrawable();
        dg.setShape(GradientDrawable.OVAL);
        dg.setColor(0xFFFFB648);
        dg.setStroke(Math.max(1, dp(0.8f)), 0xFFFFFFFF);
        dot.setBackground(dg);
        // Small amber unlock dot on the same vertical rail; the exact time is written on this row.
        gutter.addView(dot, new FrameLayout.LayoutParams(dp(7), dp(7), Gravity.CENTER));
        row.addView(gutter, new LinearLayout.LayoutParams(dp(56), ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.HORIZONTAL);
        content.setGravity(Gravity.CENTER_VERTICAL);
        content.setPadding(dp(2), dp(4), 0, dp(4));
        TextView label = label("手机解锁  " + timeOf(atMs), 10, 0xFF9A6516, true);
        content.addView(label);
        row.addView(content, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        row.setTag("timeline_row");
        card.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private int indexOfCategory(String cat) {
        for (int i = 0; i < UsageCategories.NAMES.length; i++) {
            if (UsageCategories.NAMES[i].equals(cat)) return i;
        }
        return 3;
    }

    // ---------------------------------------------------------------------
    // Trends
    // ---------------------------------------------------------------------

    private View buildTrends() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);
        scroll.setFillViewport(true);
        LinearLayout page = column();
        page.setPadding(dp(24), dp(20), dp(24), dp(24));
        scroll.addView(page);
        if (showTrendsPage) {
            addBackHeader(page, "趋势");
        } else {
            addHeader(page, "趋势", todayLabel());
        }
        if (!UsageSync.hasUsageAccess(this)) {
            addSpace(page, 18);
            page.addView(permissionCard());
            return scroll;
        }
        addSpace(page, 12);
        page.addView(rangeSelector());
        addSpace(page, 8);

        final boolean year = trendsRange == 2;
        final int count = year ? 12 : (trendsRange == 0 ? 7 : 30);
        final List<Long> months = monthStarts(12);
        final List<Long> days;
        final long[] totals;
        final String[] labels;
        final long[] periodStarts = new long[count];
        final long[] periodEnds = new long[count];
        final String[] fullLabels = new String[count];
        long sum = 0;
        if (year) {
            totals = new long[12];
            labels = new String[12];
            days = dayRange(months.get(0), System.currentTimeMillis());
            Calendar yearCal = Calendar.getInstance();
            yearCal.setTimeInMillis(months.get(0));
            int yearNumber = yearCal.get(Calendar.YEAR);
            for (int i = 0; i < 12; i++) {
                long ms = months.get(i);
                Calendar c = Calendar.getInstance();
                c.setTimeInMillis(ms);
                labels[i] = (c.get(Calendar.MONTH) + 1) + "月";
                long next = nextMonth(ms);
                if (i == 11) next = UsageSync.startOfDay(System.currentTimeMillis()) + DAY_MS;
                periodStarts[i] = ms;
                periodEnds[i] = next;
                fullLabels[i] = yearNumber + "年" + labels[i];
                long cur = ms;
                while (cur < next && cur <= System.currentTimeMillis()) {
                    long v = db.getTotalSeconds(UsageSync.dayKey(cur));
                    totals[i] += v;
                    cur += DAY_MS;
                }
                sum += totals[i];
            }
        } else {
            days = dayStarts(count, 0);
            totals = new long[count];
            labels = new String[count];
            for (int i = 0; i < count; i++) {
                long day = days.get(i);
                totals[i] = db.getTotalSeconds(UsageSync.dayKey(day));
                sum += totals[i];
                labels[i] = labelDay(day);
                periodStarts[i] = day;
                periodEnds[i] = day + DAY_MS;
                fullLabels[i] = labelDay(day) + " 周" + weekShort(day);
            }
        }
        final long rangeTotal = sum;
        final String rangeName = year ? "近 12 个月" : (trendsRange == 0 ? "近 7 天" : "近 30 天");
        long average = year ? sum / 12L : sum / Math.max(1, count);
        int peakIdx = 0;
        for (int i = 1; i < totals.length; i++) {
            if (totals[i] > totals[peakIdx]) peakIdx = i;
        }
        String totalTitle = year ? "近 12 个月总用时" : (trendsRange == 0 ? "近 7 天总用时" : "近 30 天总用时");
        String avgTitle = year ? "月均" : "日均";
        String peakTitle;
        if (year) peakTitle = "单月最高 · " + (peakIdx < labels.length ? labels[peakIdx] : "");
        else if (trendsRange == 0) peakTitle = "单日最高 · 周" + weekShort(days.get(peakIdx));
        else peakTitle = "单日最高 · " + labelDay(days.get(peakIdx));
        LinearLayout summary = cardBox(12, 6, 14, 6, 14);
        summary.setOrientation(LinearLayout.HORIZONTAL);
        summary.setGravity(Gravity.CENTER_VERTICAL);
        String[] cellTitles = {totalTitle, avgTitle, peakTitle};
        String[] cellValues = {formatChinese(sum), formatChinese(average), formatChinese(totals[peakIdx])};
        for (int i = 0; i < 3; i++) {
            if (i > 0) {
                View sep = new View(this);
                sep.setBackgroundColor(LINE);
                summary.addView(sep, new LinearLayout.LayoutParams(Math.max(1, dp(1)), dp(34)));
            }
            LinearLayout cell = column();
            cell.setGravity(Gravity.CENTER);
            TextView title = label(cellTitles[i], 10, MUTED, false);
            title.setGravity(Gravity.CENTER);
            cell.addView(title);
            TextView value = label(cellValues[i], 17, i == 2 ? ACCENT_STRONG : INK, true);
            value.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            vlp.topMargin = dp(4);
            cell.addView(value, vlp);
            summary.addView(cell, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        page.addView(summary);

        String startDay = UsageSync.dayKey(days.get(0));
        String endDay = UsageSync.dayKey(days.get(days.size() - 1));
        addSpace(page, 14);
        addSection(page, "使用趋势", (year ? "月均 " : "平均 ") + formatChinese(average));
        addSpace(page, 6);
        LinearLayout chartCard = cardBox(12, 14, 12, 14, 12);
        final TrendBarView chart = new TrendBarView(this);
        chart.setContentDescription("使用趋势柱状图，点击柱子查看该时段详细用时");
        chart.setData(totals, labels, count - 1, average);
        final TextView[] trendDetail = new TextView[2];
        final LinearLayout trendDetailBox = buildTrendDetailBox("点任意柱子，查看该时段的用时、占比、打开次数和最常用 App", trendDetail);
        chart.setOnBarSelectedListener(new TrendBarView.OnBarSelectedListener() {
            @Override
            public void onBarSelected(int index, String label, long seconds) {
                if (index < 0 || index >= count) return;
                String[] info = periodDetail(fullLabels[index], periodStarts[index], periodEnds[index],
                        seconds, rangeTotal, rangeName);
                setTrendDetail(trendDetail, info[0], info[1]);
                chart.announceForAccessibility(info[0] + "，" + info[1]);
            }
        });
        chartCard.addView(chart, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(178)));
        page.addView(chartCard);
        LinearLayout.LayoutParams trendDetailLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        trendDetailLp.topMargin = dp(8);
        page.addView(trendDetailBox, trendDetailLp);

        final LinearLayout.LayoutParams detailLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        detailLp.topMargin = dp(8);
        if (trendsRange == 0) {
            addSection(page, "24 小时热力图", "近 7 天");
            addSpace(page, 6);
            LinearLayout heatCard = cardBox(12, 14, 14, 14, 12);
            final List<Long> heatDays = dayStarts(7, 0);
            long[][] heat = new long[heatDays.size()][24];
            String[] heatLabels = new String[heatDays.size()];
            for (int i = 0; i < heatDays.size(); i++) {
                heat[i] = db.getHourly(UsageSync.dayKey(heatDays.get(i)));
                heatLabels[i] = weekShort(heatDays.get(i));
            }
            final HeatMapView heatView = new HeatMapView(this);
            heatView.setContentDescription("近 7 天 24 小时热力图，点击格子查看日期、时段、用时与占比");
            heatView.setData(heat, heatLabels);
            final TextView[] heatDetail = new TextView[2];
            final LinearLayout heatDetailBox = buildTrendDetailBox("点任意格子看日期、时段和用时占比", heatDetail);
            heatView.setOnCellSelectedListener(new HeatMapView.OnCellSelectedListener() {
                @Override
                public void onCellSelected(int row, int col, long seconds, String rowLabel) {
                    long dayMs = heatDays.get(row);
                    String dayKey = UsageSync.dayKey(dayMs);
                    String date = labelDay(dayMs) + " 周" + rowLabel;
                    String range = String.format(Locale.US, "%02d:00–%02d:00", col, (col + 1) % 24);
                    long dayTotal = db.getTotalSeconds(dayKey);
                    int pct = dayTotal > 0 ? Math.round(seconds * 100f / dayTotal) : 0;
                    long[] dayHours = db.getHourly(dayKey);
                    int peak = 0;
                    for (int h = 1; h < Math.min(24, dayHours.length); h++) {
                        if (dayHours[h] > dayHours[peak]) peak = h;
                    }
                    String sub = (seconds > 0 ? formatCompact(seconds) : "0秒")
                            + " · 占当天 " + pct + "%"
                            + (dayTotal > 0 ? " · 当天共 " + formatCompact(dayTotal) : "")
                            + (dayHours[peak] > 0 ? " · 当天高峰 " + hourRange(peak) + " " + formatCompact(dayHours[peak]) : "");
                    setTrendDetail(heatDetail, date + " · " + range, sub);
                    heatView.announceForAccessibility(date + " " + range + "，" + sub);
                }
            });
            heatCard.addView(heatView, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(172)));
            addHeatLegend(heatCard);
            page.addView(heatCard);
            page.addView(heatDetailBox, detailLp);
        } else if (trendsRange == 1) {
            addSection(page, "每日用时热力图", "近 30 天");
            addSpace(page, 6);
            LinearLayout heatCard = cardBox(12, 12, 12, 12, 10);
            final long[] dayStartsArr = new long[days.size()];
            for (int i = 0; i < days.size(); i++) dayStartsArr[i] = days.get(i);
            final DayHeatMapView dayHeat = new DayHeatMapView(this);
            dayHeat.setContentDescription("近 30 天每日用时热力图，颜色越深用时越长，点击某天查看详情");
            dayHeat.setData(dayStartsArr, totals);
            final TextView[] dayDetail = new TextView[2];
            final LinearLayout dayDetailBox = buildTrendDetailBox("点任意一天，看当天总用时、打开次数和最常用 App", dayDetail);
            dayHeat.setOnDaySelectedListener(new DayHeatMapView.OnDaySelectedListener() {
                @Override
                public void onDaySelected(int index, long dayStartMs, long seconds) {
                    String date = labelDay(dayStartMs) + " 周" + weekShort(dayStartMs);
                    String[] info = periodDetail(date, dayStartMs, dayStartMs + DAY_MS, seconds, rangeTotal, rangeName);
                    setTrendDetail(dayDetail, info[0], info[1]);
                    dayHeat.announceForAccessibility(info[0] + "，" + info[1]);
                }
            });
            heatCard.addView(dayHeat, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(214)));
            addHeatLegend(heatCard);
            page.addView(heatCard);
            page.addView(dayDetailBox, detailLp);
        } else {
            addSection(page, "每月用时热力图", "近 12 个月");
            addSpace(page, 6);
            LinearLayout heatCard = cardBox(12, 10, 10, 10, 10);
            long maxMonth = 1;
            for (long v : totals) if (v > maxMonth) maxMonth = v;
            final int[] tileColors = new int[count];
            final LinearLayout[] monthTiles = new LinearLayout[count];
            final TextView[] monthDetail = new TextView[2];
            final LinearLayout monthDetailBox = buildTrendDetailBox("点任意月份，看该月总用时、日均、打开次数与最常用 App", monthDetail);
            for (int r = 0; r < 4; r++) {
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                if (r > 0) rowLp.topMargin = dp(6);
                for (int c = 0; c < 3; c++) {
                    final int mi = r * 3 + c;
                    float frac = maxMonth <= 0 ? 0f : totals[mi] / (float) maxMonth;
                    int bg = trendHeatColor(frac);
                    tileColors[mi] = bg;
                    int textColor = frac >= 0.52f ? 0xFFFFFFFF : 0xFF223E62;
                    final LinearLayout tile = column();
                    tile.setTag("chart_tile");
                    tile.setGravity(Gravity.CENTER_VERTICAL);
                    tile.setPadding(dp(10), dp(6), dp(8), dp(6));
                    tile.setBackground(rounded(bg, 9, 0, 0));
                    tile.setClickable(true);
                    tile.setFocusable(true);
                    tile.setContentDescription(labels[mi] + " 用时 " + formatChinese(totals[mi]) + "，点击查看该月详情");
                    tile.addView(label(labels[mi], 11, textColor, true));
                    TextView valTv = label(formatCompact(totals[mi]), 10, textColor, false);
                    LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    vlp.topMargin = dp(2);
                    tile.addView(valTv, vlp);
                    tile.setOnClickListener(new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            for (int j = 0; j < monthTiles.length; j++) {
                                if (monthTiles[j] != null) {
                                    monthTiles[j].setBackground(rounded(tileColors[j], 9, j == mi ? 2 : 0, j == mi ? ACCENT_STRONG : 0));
                                }
                            }
                            String[] info = periodDetail(fullLabels[mi], periodStarts[mi], periodEnds[mi],
                                    totals[mi], rangeTotal, rangeName);
                            setTrendDetail(monthDetail, info[0], info[1]);
                            tile.announceForAccessibility(info[0] + "，" + info[1]);
                        }
                    });
                    monthTiles[mi] = tile;
                    LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, dp(58), 1f);
                    if (c > 0) tlp.leftMargin = dp(6);
                    row.addView(tile, tlp);
                }
                heatCard.addView(row, rowLp);
            }
            addHeatLegend(heatCard);
            page.addView(heatCard);
            page.addView(monthDetailBox, detailLp);
        }

        addSection(page, "分类时间", year ? "近 12 个月"
                : labelDay(days.get(0)) + " — " + labelDay(days.get(days.size() - 1)));
        addSpace(page, 6);
        Map<String, Long> categorySums = new HashMap<>();
        for (Long d : days) {
            Map<String, Long> daySums = categoryTotals(db.getAppsForDay(UsageSync.dayKey(d)));
            for (Map.Entry<String, Long> e : daySums.entrySet()) {
                Long old = categorySums.get(e.getKey());
                categorySums.put(e.getKey(), (old == null ? 0 : old) + e.getValue());
            }
        }
        LinearLayout categoryCard = cardBox(12, 14, 14, 14, 14);
        categoryCard.addView(buildCompositionFromSums(categorySums, days));
        page.addView(categoryCard);

        addSection(page, "打开次数排行", year ? "近 12 个月" : "近 " + count + " 天");
        addSpace(page, 6);
        Map<String, Integer> opens = db.getOpenCounts(startDay, endDay);
        page.addView(buildOpenRanking(opens));
        return scroll;
    }

    private View rangeSelector() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setBackground(rounded(0xFFFFFFFF, 21, 1, LINE));
        row.setPadding(dp(4), dp(4), dp(4), dp(4));
        String[] names = {"周", "月", "年"};
        for (int i = 0; i < names.length; i++) {
            final int index = i;
            boolean active = i == trendsRange;
            TextView tv = label(names[i], 12, active ? 0xFFFFFFFF : MUTED, true);
            tv.setGravity(Gravity.CENTER);
            tv.setPadding(0, dp(8), 0, dp(8));
            if (active) {
                GradientDrawable gd = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                        new int[]{0xFF3562BC, 0xFF244B98});
                gd.setCornerRadius(dp(17));
                tv.setBackground(gd);
            }
            tv.setClickable(true);
            tv.setContentDescription("切换到" + names[i] + "趋势");
            tv.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (trendsRange != index) {
                        trendsRange = index;
                        trendsCategorySelected = -1;
                        render();
                    }
                }
            });
            row.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        return row;
    }

    private View buildCompositionFromSums(Map<String, Long> sums, List<Long> days) {
        final String[] names = UsageCategories.NAMES;
        final long[] values = new long[names.length];
        final int[] colors = {0xFF4F9C95, 0xFFB36883, 0xFF637CB0, 0xFF8796AE};
        for (int i = 0; i < values.length; i++) {
            Long v = sums.get(names[i]);
            values[i] = v == null ? 0 : v;
        }
        final List<Map<String, Long>> byCategory = new ArrayList<>();
        final List<Map<String, Integer>> opensByCategory = new ArrayList<>();
        for (int i = 0; i < names.length; i++) {
            byCategory.add(new HashMap<String, Long>());
            opensByCategory.add(new HashMap<String, Integer>());
        }
        for (Long d : days) {
            for (UsageData.AppUse app : db.getAppsForDay(UsageSync.dayKey(d))) {
                if (app.seconds <= 0) continue;
                String cat = UsageCategories.category(this, app.pkg, labelFor(app.pkg));
                int ci = Math.max(0, Math.min(names.length - 1, indexOfCategory(cat)));
                Map<String, Long> m = byCategory.get(ci);
                Long old = m.get(app.pkg);
                m.put(app.pkg, (old == null ? 0 : old) + app.seconds);
                Map<String, Integer> om = opensByCategory.get(ci);
                Integer oldOpens = om.get(app.pkg);
                om.put(app.pkg, (oldOpens == null ? 0 : oldOpens) + Math.max(0, app.opens));
            }
        }
        LinearLayout box = column();
        final CategorySplitBarView bar = new CategorySplitBarView(this);
        bar.setData(values, colors);
        bar.setContentDescription("分类时间占比条，点击色段查看该分类各 App 用时");
        box.addView(bar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(10)));
        final int[] selected = {trendsCategorySelected};
        final LinearLayout detailBox = column();
        detailBox.setBackground(rounded(0xFFF6F9FD, 10, 0, 0));
        detailBox.setPadding(dp(11), dp(8), dp(11), dp(8));
        detailBox.setVisibility(View.GONE);
        final TextView[] legendNames = new TextView[names.length];
        final TextView[] legendVals = new TextView[names.length];
        LinearLayout legend = new LinearLayout(this);
        legend.setOrientation(LinearLayout.HORIZONTAL);
        legend.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        llp.topMargin = dp(8);
        for (int i = 0; i < values.length; i++) {
            if (values[i] <= 0) continue;
            final int categoryIndex = i;
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.HORIZONTAL);
            item.setGravity(Gravity.CENTER_VERTICAL);
            item.setPadding(dp(4), dp(4), dp(4), dp(4));
            item.setClickable(true);
            item.setFocusable(true);
            item.setContentDescription(names[i] + "，点击查看各 App 用时");
            addDot(item, colors[i], 6);
            TextView name = label(names[i], 10, MUTED, false);
            LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            nlp.leftMargin = dp(5);
            item.addView(name, nlp);
            TextView val = label(formatChinese(values[i]), 12, INK, true);
            LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            vlp.leftMargin = dp(4);
            item.addView(val, vlp);
            legendNames[i] = name;
            legendVals[i] = val;
            item.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    int newSel = selected[0] == categoryIndex ? -1 : categoryIndex;
                    applyTrendCategory(newSel, selected, bar, detailBox, legendNames, legendVals,
                            byCategory, opensByCategory, days.size(), names, colors);
                }
            });
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            ilp.rightMargin = dp(6);
            legend.addView(item, ilp);
        }
        bar.setOnCategorySelectedListener(new CategorySplitBarView.OnCategorySelectedListener() {
            @Override
            public void onCategorySelected(int index) {
                int newSel = selected[0] == index ? -1 : index;
                applyTrendCategory(newSel, selected, bar, detailBox, legendNames, legendVals,
                        byCategory, opensByCategory, days.size(), names, colors);
            }
        });
        box.addView(legend, llp);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dlp.topMargin = dp(8);
        box.addView(detailBox, dlp);
        if (selected[0] >= 0) {
            if (selected[0] < values.length && values[selected[0]] > 0) {
                applyTrendCategory(selected[0], selected, bar, detailBox, legendNames, legendVals,
                        byCategory, opensByCategory, days.size(), names, colors);
            } else {
                selected[0] = -1;
                trendsCategorySelected = -1;
            }
        }
        return box;
    }

    private void applyTrendCategory(int newSel, int[] selected, CategorySplitBarView bar, LinearLayout detailBox,
                                    TextView[] legendNames, TextView[] legendVals,
                                    List<Map<String, Long>> byCategory, List<Map<String, Integer>> opensByCategory,
                                    int rangeDays, String[] names, int[] colors) {
        selected[0] = newSel;
        trendsCategorySelected = newSel;
        bar.setSelectedIndex(newSel);
        for (int i = 0; i < legendNames.length; i++) {
            if (legendNames[i] == null) continue;
            boolean on = i == newSel;
            legendNames[i].setTextColor(on ? ACCENT_STRONG : MUTED);
            legendNames[i].setTypeface(on ? sansBold : sans);
            if (legendVals[i] != null) legendVals[i].setTextColor(on ? ACCENT_STRONG : INK);
        }
        detailBox.removeAllViews();
        if (newSel < 0) {
            detailBox.setVisibility(View.GONE);
            return;
        }
        detailBox.setVisibility(View.VISIBLE);
        List<Map.Entry<String, Long>> entries = new ArrayList<>(byCategory.get(newSel).entrySet());
        long categoryTotal = 0;
        for (Long v : byCategory.get(newSel).values()) categoryTotal += v;
        long totalForPct = Math.max(1L, categoryTotal);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        addDot(header, colors[newSel], 6);
        TextView title = label(names[newSel] + " · 各 App 用时", 10, MUTED, true);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.leftMargin = dp(6);
        header.addView(title, tlp);
        detailBox.addView(header);
        if (entries.isEmpty()) {
            TextView empty = label("这段时间还没有 App 记录", 11, MUTED, false);
            LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            elp.topMargin = dp(7);
            detailBox.addView(empty, elp);
            return;
        }
        TextView summary = label("合计 " + formatChinese(categoryTotal) + " · 日均 "
                + formatChinese(categoryTotal / Math.max(1, rangeDays)), 10, INK, true);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(6);
        detailBox.addView(summary, slp);

        Collections.sort(entries, new Comparator<Map.Entry<String, Long>>() {
            @Override
            public int compare(Map.Entry<String, Long> a, Map.Entry<String, Long> b) {
                return Long.compare(b.getValue(), a.getValue());
            }
        });
        Map<String, Integer> opensMap = opensByCategory != null ? opensByCategory.get(newSel) : null;
        for (int k = 0; k < entries.size(); k++) {
            final String pkg = entries.get(k).getKey();
            long sec = entries.get(k).getValue();
            int opens = 0;
            if (opensMap != null && opensMap.get(pkg) != null) opens = opensMap.get(pkg);
            final String appName = labelFor(pkg);
            final int rowOpens = opens;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(6), 0, dp(6));
            row.setClickable(true);
            row.setFocusable(true);
            row.setContentDescription(appName + " " + formatChinese(sec) + "，打开 " + opens + " 次，占本类 "
                    + Math.round(sec * 100f / totalForPct) + "%，点击进入 App 详情");
            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    openAppDetail(pkg);
                }
            });
            row.addView(appIcon(pkg, 22), new LinearLayout.LayoutParams(dp(22), dp(22)));
            LinearLayout nameCol = column();
            nameCol.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams nclp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            nclp.leftMargin = dp(7);
            TextView name = label(appName, 11, INK, true);
            name.setSingleLine(true);
            name.setEllipsize(TextUtils.TruncateAt.END);
            nameCol.addView(name);
            TextView sub = label("打开 " + rowOpens + " 次 · 占本类 " + Math.round(sec * 100f / totalForPct) + "%",
                    9, MUTED, false);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            clp.topMargin = dp(2);
            nameCol.addView(sub, clp);
            row.addView(nameCol, nclp);
            row.addView(label(formatChinese(sec), 11, INK, true));
            detailBox.addView(row);
            if (k < entries.size() - 1) {
                View divider = new View(this);
                divider.setBackgroundColor(0xFFE3EBF5);
                detailBox.addView(divider, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1))));
            }
        }
    }

    // ---------------------------------------------------------------------
    // Trends detail helpers
    // ---------------------------------------------------------------------

    private LinearLayout buildTrendDetailBox(String hint, TextView[] outViews) {
        LinearLayout box = column();
        box.setBackground(rounded(0xFFF6F9FD, 10, 0, 0));
        box.setPadding(dp(11), dp(8), dp(11), dp(8));
        TextView title = label(hint, 10, MUTED, false);
        box.addView(title);
        TextView sub = label("", 10, 0xFF4B6280, false);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(3);
        sub.setLineSpacing(0, 1.25f);
        sub.setVisibility(View.GONE);
        box.addView(sub, slp);
        outViews[0] = title;
        outViews[1] = sub;
        return box;
    }

    private void setTrendDetail(TextView[] views, String title, String sub) {
        views[0].setText(title);
        views[0].setTextColor(INK);
        views[1].setText(sub);
        views[1].setVisibility(sub == null || sub.isEmpty() ? View.GONE : View.VISIBLE);
    }

    /** Rich detail for one bar / one tile / one day: range share, opens, top app and main category. */
    private String[] periodDetail(String periodName, long startMs, long endMs, long seconds,
                                  long rangeTotal, String rangeName) {
        String title = periodName + " · " + formatChinese(seconds);
        if (seconds <= 0) return new String[]{title, "这段时间没有使用记录"};
        String startDay = UsageSync.dayKey(startMs);
        long endBoundary = Math.max(startMs, endMs - 1000L);
        String endDay = UsageSync.dayKey(endBoundary);
        int opens = 0;
        Map<String, Long> appSeconds = new HashMap<>();
        for (UsageDatabase.DailyAppRow row : db.getAllDailyApps()) {
            if (row.day == null || row.day.compareTo(startDay) < 0 || row.day.compareTo(endDay) > 0) continue;
            opens += Math.max(0, row.opens);
            Long old = appSeconds.get(row.pkg);
            appSeconds.put(row.pkg, (old == null ? 0 : old) + Math.max(0, row.seconds));
        }
        String topPkg = null;
        long topSeconds = 0;
        for (Map.Entry<String, Long> e : appSeconds.entrySet()) {
            if (e.getValue() > topSeconds) {
                topSeconds = e.getValue();
                topPkg = e.getKey();
            }
        }
        Map<String, Long> catSeconds = new HashMap<>();
        for (Map.Entry<String, Long> e : appSeconds.entrySet()) {
            if (e.getValue() <= 0) continue;
            String cat = UsageCategories.category(this, e.getKey(), labelFor(e.getKey()));
            Long old = catSeconds.get(cat);
            catSeconds.put(cat, (old == null ? 0 : old) + e.getValue());
        }
        String topCat = null;
        long topCatSec = 0;
        for (Map.Entry<String, Long> e : catSeconds.entrySet()) {
            if (e.getValue() > topCatSec) {
                topCatSec = e.getValue();
                topCat = e.getKey();
            }
        }
        float pct = rangeTotal > 0 ? seconds * 100f / rangeTotal : 0f;
        String pctText = pct < 10f ? String.format(Locale.US, "%.1f%%", pct) : Math.round(pct) + "%";
        StringBuilder sb = new StringBuilder();
        sb.append("占").append(rangeName).append(" ").append(pctText);
        if (opens > 0) sb.append(" · 打开 ").append(opens).append(" 次");
        if (topPkg != null) sb.append(" · 最常用 ").append(labelFor(topPkg)).append(" ").append(formatCompact(topSeconds));
        if (topCat != null) sb.append(" · 主要分类 ").append(topCat);
        return new String[]{title, sb.toString()};
    }

    private int trendHeatColor(float f) {
        f = Math.max(0f, Math.min(1f, f));
        double t = Math.pow(f, 0.85);
        int r = (int) Math.round(226 + (63 - 226) * t);
        int g = (int) Math.round(236 + (105 - 236) * t);
        int b = (int) Math.round(248 + (184 - 248) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    private void addHeatLegend(LinearLayout parent) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
        row.addView(label("少", 9, MUTED, false));
        int[] legendShades = {0xFFE2ECF8, 0xFFC2D6F0, 0xFF8FB0E2, 0xFF4D77C6};
        for (int i = 0; i < legendShades.length; i++) {
            View swatch = new View(this);
            swatch.setBackground(rounded(legendShades[i], 2, 0, 0));
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(dp(7), dp(7));
            slp.leftMargin = dp(3);
            row.addView(swatch, slp);
        }
        LinearLayout.LayoutParams moreLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        moreLp.leftMargin = dp(4);
        row.addView(label("多", 9, MUTED, false), moreLp);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = dp(7);
        parent.addView(row, rlp);
    }

    private View buildOpenRanking(Map<String, Integer> first) {
        LinearLayout card = cardBox(12, 14, 8, 14, 10);
        if (first.isEmpty()) {
            card.addView(label("这段时间还没有打开记录", 12, MUTED, false));
            return card;
        }
        List<Map.Entry<String, Integer>> rows = new ArrayList<>(first.entrySet());
        Collections.sort(rows, new Comparator<Map.Entry<String, Integer>>() {
            @Override
            public int compare(Map.Entry<String, Integer> a, Map.Entry<String, Integer> b) {
                return Integer.compare(b.getValue(), a.getValue());
            }
        });
        int max = Math.max(1, rows.get(0).getValue());
        for (int i = 0; i < Math.min(5, rows.size()); i++) {
            Map.Entry<String, Integer> e = rows.get(i);
            final String pkg = e.getKey();
            String appName = labelFor(pkg);
            LinearLayout item = column();
            item.setPadding(0, dp(6), 0, dp(4));
            item.setClickable(true);
            item.setFocusable(true);
            item.setContentDescription(appName + " 打开 " + e.getValue() + " 次，查看 App 详情");
            item.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    openAppDetail(pkg);
                }
            });
            LinearLayout top = new LinearLayout(this);
            top.setOrientation(LinearLayout.HORIZONTAL);
            top.setGravity(Gravity.CENTER_VERTICAL);
            TextView rank = numText(String.format(Locale.US, "%02d", i + 1), 9, MUTED);
            top.addView(rank, new LinearLayout.LayoutParams(dp(22), ViewGroup.LayoutParams.WRAP_CONTENT));
            top.addView(appIcon(pkg, 18), new LinearLayout.LayoutParams(dp(18), dp(18)));
            TextView name = label(appName, 12, INK, true);
            name.setSingleLine(true);
            name.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            nlp.leftMargin = dp(7);
            top.addView(name, nlp);
            top.addView(numText(String.valueOf(e.getValue()), 14, INK));
            LinearLayout.LayoutParams unitLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            unitLp.leftMargin = dp(2);
            top.addView(label("次", 9, MUTED, false), unitLp);
            item.addView(top);
            ProgressLineView bar = new ProgressLineView(this);
            bar.setColors(0xFFE8F0FA, i == 0 ? 0xFF2551A8 : 0xFF5B84D6);
            bar.setProgress(e.getValue() / (float) max);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, dp(4), 1f);
            blp.topMargin = dp(5);
            if (i == 0) blp.rightMargin = dp(1);
            LinearLayout barRow = new LinearLayout(this);
            barRow.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams indent = new LinearLayout.LayoutParams(dp(29), ViewGroup.LayoutParams.WRAP_CONTENT);
            barRow.addView(new Space(this), indent);
            barRow.addView(bar, blp);
            item.addView(barRow);
            card.addView(item);
        }
        return card;
    }

    // ---------------------------------------------------------------------
    // Settings
    // ---------------------------------------------------------------------

    private View buildSettings() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);
        scroll.setFillViewport(true);
        LinearLayout page = column();
        page.setPadding(dp(24), dp(20), dp(24), dp(24));
        scroll.addView(page);
        addHeader(page, "设置", todayLabel());
        addSpace(page, 14);
        page.addView(permissionCard());

        addGroupTitle(page, "数据与隐私");
        page.addView(buildLocalDataCard());
        addSpace(page, 8);
        page.addView(buildDataActionsCard());

        addGroupTitle(page, "分类管理");
        page.addView(buildCategoryManageEntry());

        addGroupTitle(page, "隐私与关于");
        page.addView(buildAboutCard());

        addSpace(page, 14);
        page.addView(buildPromiseFooter());
        addSpace(page, 10);
        return scroll;
    }

    private void addGroupTitle(LinearLayout page, String title) {
        TextView tv = label(title, 11, MUTED, true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(16);
        lp.bottomMargin = dp(6);
        lp.leftMargin = dp(2);
        page.addView(tv, lp);
    }

    private View permissionCard() {
        final boolean granted = UsageSync.hasUsageAccess(this);
        LinearLayout card = cardBox(12, 16, 12, 16, 12);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setClickable(true);
        card.setFocusable(true);
        card.setContentDescription(granted ? "使用情况访问已开启" : "去开启使用情况访问");
        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openUsageAccess();
            }
        });
        FrameLayout iconBox = new FrameLayout(this);
        iconBox.setBackground(rounded(NAV_PILL, 9, 0, 0));
        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.ic_lock);
        icon.setColorFilter(ACCENT_STRONG);
        icon.setLayoutParams(new FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER));
        iconBox.addView(icon);
        card.addView(iconBox, new LinearLayout.LayoutParams(dp(32), dp(32)));
        LinearLayout middle = column();
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        mlp.leftMargin = dp(10);
        middle.addView(label("使用情况访问", 14, INK, true));
        middle.addView(label("只在本机读取使用记录，不联网", 10, MUTED, false));
        card.addView(middle, mlp);
        if (granted) {
            LinearLayout pill = new LinearLayout(this);
            pill.setOrientation(LinearLayout.HORIZONTAL);
            pill.setGravity(Gravity.CENTER_VERTICAL);
            pill.setBackground(rounded(0xFFE4F3EF, 14, 0, 0));
            pill.setPadding(dp(9), dp(5), dp(9), dp(5));
            View dot = new View(this);
            dot.setBackground(rounded(0xFF2C9E94, 2, 0, 0));
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dp(4), dp(4));
            dlp.rightMargin = dp(4);
            pill.addView(dot, dlp);
            pill.addView(label("已开启", 11, 0xFF1D766C, true));
            card.addView(pill);
        } else {
            TextView go = label("去开启", 11, 0xFFFFFFFF, true);
            go.setBackground(rounded(ACCENT_STRONG, 14, 0, 0));
            go.setPadding(dp(10), dp(5), dp(10), dp(5));
            card.addView(go);
        }
        return card;
    }

    private View buildLocalDataCard() {
        LinearLayout card = cardBox(12, 16, 12, 16, 12);
        card.setClickable(true);
        card.setFocusable(true);
        card.setContentDescription("本地数据，查看详情");
        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showSettingsSheet("local");
            }
        });
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(label("本地数据", 14, INK, true),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        head.addView(label("查看详情 ›", 10, ACCENT_STRONG, true));
        card.addView(head);
        LinearLayout metrics = new LinearLayout(this);
        metrics.setOrientation(LinearLayout.HORIZONTAL);
        metrics.setGravity(Gravity.CENTER_VERTICAL);
        addDataMetric(metrics, String.valueOf(db.getTrackedDays()), "天记录", false);
        addMetricSeparator(metrics);
        addDataMetric(metrics, "本机", "存储位置", true);
        addMetricSeparator(metrics);
        addDataMetric(metrics, "无", "网络权限", true);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mlp.topMargin = dp(10);
        card.addView(metrics, mlp);
        View line = new View(this);
        line.setBackgroundColor(0xFFE8EEF6);
        LinearLayout.LayoutParams lineLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1)));
        lineLp.topMargin = dp(10);
        card.addView(line, lineLp);
        TextView note = label("卸载应用或在系统里清除应用数据会删除全部记录", 10, MUTED, false);
        LinearLayout.LayoutParams noteLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        noteLp.topMargin = dp(8);
        card.addView(note, noteLp);
        return card;
    }

    private void addDataMetric(LinearLayout row, String value, String labelText, boolean small) {
        LinearLayout col = column();
        col.setGravity(Gravity.CENTER);
        TextView v = label(value, small ? 15 : 19, INK, true);
        v.setGravity(Gravity.CENTER);
        col.addView(v);
        TextView l = label(labelText, 9, MUTED, false);
        l.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(2);
        col.addView(l, lp);
        row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    }

    private void addMetricSeparator(LinearLayout row) {
        View sep = new View(this);
        sep.setBackgroundColor(0xFFE4ECF5);
        row.addView(sep, new LinearLayout.LayoutParams(Math.max(1, dp(1)), dp(30)));
    }

    private View buildAboutCard() {
        LinearLayout card = cardBox(12, 16, 0, 16, 0);
        card.addView(buildAboutRow("隐私说明", "不联网 · 不登录 · 不云同步 · 不读通知和相册", null,
                new Runnable() {
                    @Override
                    public void run() {
                        showSettingsSheet("privacy");
                    }
                }));
        View divider = new View(this);
        divider.setBackgroundColor(0xFFE4ECF5);
        card.addView(divider, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1))));
        card.addView(buildAboutRow("关于用时", "本地注意力手账", APP_VERSION, new Runnable() {
            @Override
            public void run() {
                showSettingsSheet("about");
            }
        }));
        return card;
    }

    private LinearLayout buildAboutRow(String title, String subtitle, String pillText, final Runnable action) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(12), 0, dp(12));
        row.setClickable(true);
        row.setFocusable(true);
        row.setContentDescription(title + "，" + subtitle);
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                action.run();
            }
        });
        LinearLayout txt = column();
        txt.addView(label(title, 14, INK, true));
        TextView sub = label(subtitle, 10, MUTED, false);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(3);
        txt.addView(sub, slp);
        row.addView(txt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (pillText != null) {
            TextView ver = label(pillText, 10, ACCENT_STRONG, true);
            ver.setBackground(rounded(NAV_PILL, 10, 0, 0));
            ver.setPadding(dp(8), dp(4), dp(8), dp(4));
            LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            vlp.rightMargin = dp(6);
            row.addView(ver, vlp);
        }
        row.addView(label("›", 21, MUTED, false));
        return row;
    }

    private View buildPromiseFooter() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.HORIZONTAL);
        box.setGravity(Gravity.CENTER);
        box.setBackground(rounded(0xFFEAF1FB, 13, 0, 0));
        box.setPadding(dp(10), dp(10), dp(10), dp(10));
        ImageView lock = new ImageView(this);
        lock.setImageResource(R.drawable.ic_lock);
        lock.setColorFilter(0xFF466180);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(12), dp(12));
        ilp.rightMargin = dp(6);
        box.addView(lock, ilp);
        box.addView(label("所有使用记录只保存在这台设备", 10, 0xFF466180, false));
        return box;
    }

    private View buildDataActionsCard() {
        LinearLayout card = cardBox(12, 16, 0, 16, 0);
        card.addView(buildSettingsActionRow("导出 CSV", "导出每日各 App 使用记录（CSV 文件）", false,
                new Runnable() {
                    @Override
                    public void run() {
                        startExportCsv();
                    }
                }));
        View divider = new View(this);
        divider.setBackgroundColor(0xFFE4ECF5);
        card.addView(divider, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1))));
        card.addView(buildSettingsActionRow("清除全部记录", "删除本机全部使用记录，无法恢复", true,
                new Runnable() {
                    @Override
                    public void run() {
                        showClearAllConfirm();
                    }
                }));
        return card;
    }

    private LinearLayout buildSettingsActionRow(String title, String subtitle, boolean danger,
                                                final Runnable action) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(12), 0, dp(12));
        row.setClickable(true);
        row.setFocusable(true);
        row.setContentDescription(title + "，" + subtitle);
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                action.run();
            }
        });
        LinearLayout txt = column();
        txt.addView(label(title, 14, danger ? 0xFFB03A35 : INK, true));
        TextView sub = label(subtitle, 10, MUTED, false);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(3);
        txt.addView(sub, slp);
        row.addView(txt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(label("›", 21, danger ? 0xFFB03A35 : MUTED, false));
        return row;
    }

    private View buildCategoryManageEntry() {
        LinearLayout card = cardBox(12, 16, 14, 16, 14);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setClickable(true);
        card.setFocusable(true);
        card.setContentDescription("管理 App 分类");
        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showCategoryManagePage = true;
                animateNextPage = true;
                render();
            }
        });
        LinearLayout txt = column();
        txt.addView(label("管理 App 分类", 14, INK, true));
        TextView sub = label("给用过的 App 指定学习 / 娱乐 / 工具 / 其他", 10, MUTED, false);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(3);
        txt.addView(sub, slp);
        card.addView(txt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(label("›", 21, MUTED, false));
        return card;
    }

    private View buildCategoryManagePage() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);
        scroll.setFillViewport(true);
        LinearLayout page = column();
        page.setPadding(dp(24), dp(20), dp(24), dp(24));
        scroll.addView(page);
        addBackHeader(page, "管理 App 分类");
        addSpace(page, 8);
        TextView hint = label("给用过的 App 指定分类；点 App 图标或名称可查看它的使用详情。修改只保存在本机，首页、详情和趋势会按新分类重新统计。", 10, MUTED, false);
        hint.setLineSpacing(0, 1.3f);
        page.addView(hint);
        addSpace(page, 12);

        final Map<String, Long> secondsByPkg = new HashMap<>();
        final Map<String, Integer> opensByPkg = new HashMap<>();
        for (UsageDatabase.DailyAppRow r : db.getAllDailyApps()) {
            if (r.pkg == null) continue;
            Long old = secondsByPkg.get(r.pkg);
            secondsByPkg.put(r.pkg, (old == null ? 0 : old) + r.seconds);
            Integer oldOpens = opensByPkg.get(r.pkg);
            opensByPkg.put(r.pkg, (oldOpens == null ? 0 : oldOpens) + r.opens);
        }
        List<Map.Entry<String, Long>> apps = new ArrayList<>(secondsByPkg.entrySet());
        Collections.sort(apps, new Comparator<Map.Entry<String, Long>>() {
            @Override
            public int compare(Map.Entry<String, Long> a, Map.Entry<String, Long> b) {
                return Long.compare(b.getValue(), a.getValue());
            }
        });
        if (apps.isEmpty()) {
            addSpace(page, 14);
            page.addView(label("还没有使用过的 App 可以管理", 13, MUTED, false));
            return scroll;
        }
        final String[] names = UsageCategories.NAMES;
        final int[] colors = {0xFF4F9C95, 0xFFB36883, 0xFF637CB0, 0xFF8796AE};
        LinearLayout card = cardBox(12, 14, 8, 14, 10);
        for (int ai = 0; ai < apps.size(); ai++) {
            final String pkg = apps.get(ai).getKey();
            final long sec = apps.get(ai).getValue();
            Integer openObj = opensByPkg.get(pkg);
            final int opens = openObj == null ? 0 : openObj;
            final String appName = labelFor(pkg);
            final int[] selectedCat = {indexOfCategory(UsageCategories.category(this, pkg, appName))};
            final LinearLayout row = column();
            row.setPadding(0, dp(10), 0, dp(10));
            row.setContentDescription(appName + "，当前分类" + names[selectedCat[0]]);
            LinearLayout top = new LinearLayout(this);
            top.setOrientation(LinearLayout.HORIZONTAL);
            top.setGravity(Gravity.CENTER_VERTICAL);
            top.setPadding(0, dp(3), 0, dp(3));
            top.setClickable(true);
            top.setFocusable(true);
            top.setContentDescription(appName + "，" + formatChinese(sec) + "，" + opens + " 次打开，点击查看应用使用详情");
            top.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    openAppDetail(pkg);
                }
            });
            top.addView(appIcon(pkg, 24), new LinearLayout.LayoutParams(dp(24), dp(24)));
            LinearLayout info = column();
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            ilp.leftMargin = dp(9);
            TextView nameView = label(appName, 13, INK, true);
            nameView.setSingleLine(true);
            nameView.setEllipsize(TextUtils.TruncateAt.END);
            info.addView(nameView);
            TextView sub = label(formatChinese(sec) + "　·　" + opens + " 次打开", 9, MUTED, false);
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            slp.topMargin = dp(2);
            info.addView(sub, slp);
            top.addView(info, ilp);
            TextView openChevron = label("›", 17, 0xFF9BB0C8, false);
            LinearLayout.LayoutParams oclp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            oclp.leftMargin = dp(4);
            top.addView(openChevron, oclp);
            row.addView(top);
            LinearLayout pills = new LinearLayout(this);
            pills.setOrientation(LinearLayout.HORIZONTAL);
            pills.setGravity(Gravity.CENTER_VERTICAL);
            final TextView[] pillViews = new TextView[names.length];
            for (int i = 0; i < names.length; i++) {
                final int catIdx = i;
                final TextView pill = label(names[i], 10, 0xFFFFFFFF, true);
                pill.setGravity(Gravity.CENTER);
                pill.setPadding(0, dp(6), 0, dp(6));
                pill.setClickable(true);
                pill.setFocusable(true);
                pill.setContentDescription(appName + " 分类设为" + names[i]);
                styleCategoryPill(pill, catIdx, catIdx == selectedCat[0], colors);
                pill.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        if (selectedCat[0] == catIdx) return;
                        selectedCat[0] = catIdx;
                        UsageCategories.setCategory(MainActivity.this, pkg, names[catIdx]);
                        for (int j = 0; j < names.length; j++) {
                            styleCategoryPill(pillViews[j], j, j == selectedCat[0], colors);
                        }
                        row.setContentDescription(appName + "，当前分类" + names[selectedCat[0]]);
                    }
                });
                pillViews[i] = pill;
                LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                plp.leftMargin = dp(2);
                plp.rightMargin = dp(2);
                pills.addView(pill, plp);
            }
            LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            plp.topMargin = dp(8);
            row.addView(pills, plp);
            card.addView(row);
            if (ai < apps.size() - 1) {
                View divider = new View(this);
                divider.setBackgroundColor(0xFFE4ECF5);
                card.addView(divider, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1))));
            }
        }
        page.addView(card);
        addSpace(page, 10);
        return scroll;
    }

    private void styleCategoryPill(TextView pill, int idx, boolean selected, int[] colors) {
        if (selected) {
            pill.setBackground(rounded(colors[idx], 13, 0, 0));
            pill.setTextColor(0xFFFFFFFF);
        } else {
            pill.setBackground(rounded(0xFFF3F7FB, 13, 1, 0xFFE1EAF5));
            pill.setTextColor(MUTED);
        }
    }

    private void startExportCsv() {
        if (db.getAllDailyApps().isEmpty()) {
            android.widget.Toast.makeText(this, "还没有可导出的记录", android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("text/csv");
            intent.putExtra(Intent.EXTRA_TITLE,
                    "用时_使用记录_" + new SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(new Date()) + ".csv");
            startActivityForResult(intent, REQ_EXPORT_CSV);
        } catch (Exception e) {
            android.widget.Toast.makeText(this, "没有找到可用的文件管理器", android.widget.Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_EXPORT_CSV && resultCode == RESULT_OK && data != null && data.getData() != null) {
            exportCsvToUri(data.getData());
        }
    }

    private void exportCsvToUri(final android.net.Uri uri) {
        final List<UsageDatabase.DailyAppRow> rows = db.getAllDailyApps();
        if (rows.isEmpty()) {
            android.widget.Toast.makeText(this, "还没有可导出的记录", android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        final SimpleDateFormat timeFmt = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
        StringBuilder sb = new StringBuilder("\ufeff日期,App名称,包名,分类,使用秒数,使用时长,打开次数,首次使用,最后使用\n");
        for (UsageDatabase.DailyAppRow r : rows) {
            String appName = labelFor(r.pkg);
            String cat = UsageCategories.category(this, r.pkg, appName);
            sb.append(csvField(r.day)).append(',')
                    .append(csvField(appName)).append(',')
                    .append(csvField(r.pkg)).append(',')
                    .append(csvField(cat)).append(',')
                    .append(r.seconds).append(',')
                    .append(csvField(formatChinese(r.seconds))).append(',')
                    .append(r.opens).append(',')
                    .append(csvField(r.firstAt > 0 ? timeFmt.format(new Date(r.firstAt)) : "")).append(',')
                    .append(csvField(r.lastAt > 0 ? timeFmt.format(new Date(r.lastAt)) : "")).append('\n');
        }
        final String content = sb.toString();
        final int count = rows.size();
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    java.io.OutputStream os = getContentResolver().openOutputStream(uri, "w");
                    if (os == null) throw new java.io.IOException("no output stream");
                    try {
                        os.write(content.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                        os.flush();
                    } finally {
                        os.close();
                    }
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            android.widget.Toast.makeText(MainActivity.this, "已导出 " + count + " 条记录",
                                    android.widget.Toast.LENGTH_SHORT).show();
                        }
                    });
                } catch (Exception e) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            android.widget.Toast.makeText(MainActivity.this, "导出失败，请重试",
                                    android.widget.Toast.LENGTH_SHORT).show();
                        }
                    });
                }
            }
        }, "usage-export").start();
    }

    private String csvField(String s) {
        if (s == null) return "\"\"";
        return "\"" + s.replace("\"", "\"\"") + "\"";
    }

    private void showClearAllConfirm() {
        final android.app.Dialog dialog = new android.app.Dialog(this);
        dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        LinearLayout outer = column();
        outer.setPadding(dp(10), dp(10), dp(10), dp(14));
        LinearLayout sheet = column();
        sheet.setBackground(rounded(0xFFFFFFFF, 22, 0, 0));
        sheet.setPadding(dp(22), dp(10), dp(22), dp(18));
        View handle = new View(this);
        handle.setBackground(rounded(0xFFD7E2F0, 2, 0, 0));
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(dp(34), dp(4));
        hlp.gravity = Gravity.CENTER_HORIZONTAL;
        hlp.bottomMargin = dp(14);
        sheet.addView(handle, hlp);
        sheet.addView(label("数据与隐私", 10, ACCENT_STRONG, true));
        TextView title = label("清除全部记录？", 20, INK, true);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = dp(4);
        sheet.addView(title, tlp);
        TextView desc = label("会删除本机所有使用记录，无法恢复。之后从清除时刻重新记录，App 分类偏好会保留。", 11, MUTED, false);
        desc.setLineSpacing(0, 1.35f);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dlp.topMargin = dp(8);
        sheet.addView(desc, dlp);
        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        TextView cancel = label("取消", 13, INK, true);
        cancel.setGravity(Gravity.CENTER);
        cancel.setBackground(rounded(0xFFF0F4FA, 14, 0, 0));
        cancel.setPadding(0, dp(12), 0, dp(12));
        cancel.setClickable(true);
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
            }
        });
        TextView confirm = label("清除全部记录", 13, 0xFFFFFFFF, true);
        confirm.setGravity(Gravity.CENTER);
        confirm.setBackground(rounded(0xFFB03A35, 14, 0, 0));
        confirm.setPadding(0, dp(12), 0, dp(12));
        confirm.setClickable(true);
        confirm.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
                clearAllRecords();
            }
        });
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        blp.rightMargin = dp(8);
        buttons.addView(cancel, blp);
        buttons.addView(confirm, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams blp2 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp2.topMargin = dp(18);
        sheet.addView(buttons, blp2);
        outer.addView(sheet, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        dialog.setContentView(outer);
        android.view.Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0x00000000));
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            window.setGravity(Gravity.BOTTOM);
        }
        dialog.setCanceledOnTouchOutside(true);
        dialog.show();
    }

    private void clearAllRecords() {
        db.clearAll();
        db.setSummary("history_reset_at", String.valueOf(System.currentTimeMillis()));
        syncSeq++;
        animateNextPage = false;
        render();
        android.widget.Toast.makeText(this, "已清除全部记录", android.widget.Toast.LENGTH_SHORT).show();
    }

    private void showSettingsSheet(final String kind) {
        final android.app.Dialog dialog = new android.app.Dialog(this);
        dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        LinearLayout outer = column();
        outer.setPadding(dp(10), dp(10), dp(10), dp(14));
        LinearLayout sheet = column();
        sheet.setBackground(rounded(0xFFFFFFFF, 22, 0, 0));
        sheet.setPadding(dp(22), dp(10), dp(22), dp(18));
        View handle = new View(this);
        handle.setBackground(rounded(0xFFD7E2F0, 2, 0, 0));
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(dp(34), dp(4));
        hlp.gravity = Gravity.CENTER_HORIZONTAL;
        hlp.bottomMargin = dp(14);
        sheet.addView(handle, hlp);

        String eyebrow;
        String title;
        String subtitle;
        if ("local".equals(kind)) {
            eyebrow = "数据与隐私";
            title = "本地数据";
            subtitle = "记录只保存在这台设备";
        } else if ("privacy".equals(kind)) {
            eyebrow = "隐私与关于";
            title = "隐私说明";
            subtitle = "用时只读取 Android 使用情况统计";
        } else {
            eyebrow = "隐私与关于";
            title = "关于用时";
            subtitle = "";
        }
        sheet.addView(label(eyebrow, 10, ACCENT_STRONG, true));
        TextView titleView = label(title, 20, INK, true);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = dp(4);
        sheet.addView(titleView, tlp);
        if (!subtitle.isEmpty()) {
            TextView sub = label(subtitle, 11, MUTED, false);
            sub.setLineSpacing(0, 1.25f);
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            slp.topMargin = dp(4);
            sheet.addView(sub, slp);
        }

        String[] bullets;
        if ("local".equals(kind)) {
            LinearLayout stats = new LinearLayout(this);
            stats.setOrientation(LinearLayout.HORIZONTAL);
            stats.setGravity(Gravity.CENTER_VERTICAL);
            stats.setBackground(rounded(0xFFF6F9FD, 13, 0, 0));
            stats.setPadding(dp(10), dp(10), dp(10), dp(10));
            addDataMetric(stats, String.valueOf(db.getTrackedDays()), "天记录", false);
            addMetricSeparator(stats);
            addDataMetric(stats, "本机", "存储位置", true);
            addMetricSeparator(stats);
            addDataMetric(stats, "无", "网络权限", true);
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            slp.topMargin = dp(14);
            sheet.addView(stats, slp);
            bullets = new String[]{
                    "记录只保存在本机应用数据库（SQLite）",
                    "不申请网络权限，不会上传",
                    "卸载应用或在系统设置里清除应用数据会删除全部记录"
            };
        } else if ("privacy".equals(kind)) {
            TextView strip = label("纯本地 · 不联网 · 不登录", 11, ACCENT_STRONG, true);
            strip.setGravity(Gravity.CENTER);
            strip.setBackground(rounded(0xFFEAF1FB, 12, 0, 0));
            strip.setPadding(0, dp(10), 0, dp(10));
            LinearLayout.LayoutParams stp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            stp.topMargin = dp(14);
            sheet.addView(strip, stp);
            bullets = new String[]{
                    "只在本机读取 Android 使用情况统计",
                    "不提供账号，不登录、不云同步",
                    "不申请网络权限，不上传任何数据",
                    "不读取通知、短信、相册或联系人"
            };
        } else {
            LinearLayout brand = column();
            brand.setBackground(ticketBackground());
            brand.setPadding(dp(16), dp(14), dp(16), dp(14));
            LinearLayout brandTop = new LinearLayout(this);
            brandTop.setOrientation(LinearLayout.HORIZONTAL);
            brandTop.setGravity(Gravity.CENTER_VERTICAL);
            brandTop.addView(label("用时", 24, TICKET_TEXT, true),
                    new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView ver = label("v" + APP_VERSION, 10, TICKET_TEXT, true);
            ver.setBackground(rounded(0xFF2B4A72, 10, 0, 0));
            ver.setPadding(dp(8), dp(4), dp(8), dp(4));
            brandTop.addView(ver);
            brand.addView(brandTop);
            TextView tag = label("本地注意力手账", 11, TICKET_MUTED, false);
            LinearLayout.LayoutParams tagLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            tagLp.topMargin = dp(4);
            brand.addView(tag, tagLp);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            blp.topMargin = dp(14);
            sheet.addView(brand, blp);
            bullets = new String[]{
                    "记录今天打开最多的 App、使用节奏和时间去向",
                    "数据只保存在本机，不登录、不联网、不云同步"
            };
        }

        for (String bullet : bullets) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            View dot = new View(this);
            dot.setBackground(rounded(0xFF6E8FC7, 2, 0, 0));
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dp(5), dp(5));
            dlp.rightMargin = dp(8);
            row.addView(dot, dlp);
            TextView tv = label(bullet, 12, INK, false);
            tv.setLineSpacing(0, 1.25f);
            row.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.topMargin = dp(10);
            sheet.addView(row, rlp);
        }

        TextView button = label("知道了", 13, 0xFFFFFFFF, true);
        button.setGravity(Gravity.CENTER);
        button.setBackground(rounded(ACCENT_STRONG, 14, 0, 0));
        button.setPadding(0, dp(12), 0, dp(12));
        button.setClickable(true);
        button.setFocusable(true);
        button.setContentDescription("知道了，关闭");
        button.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
            }
        });
        LinearLayout.LayoutParams btnLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        btnLp.topMargin = dp(18);
        sheet.addView(button, btnLp);
        outer.addView(sheet, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        dialog.setContentView(outer);
        android.view.Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0x00000000));
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            window.setGravity(Gravity.BOTTOM);
        }
        dialog.setCanceledOnTouchOutside(true);
        dialog.show();
    }

    private void showInfo(String title, String message) {
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton("知道了", null)
                .create();
        dialog.show();
        if (dialog.getWindow() != null) {
            disableSounds(dialog.getWindow().getDecorView());
        }
    }

    /** Android plays a click sound by default on every clickable view; this app is silent. */
    private void disableSounds(View view) {
        if (view == null) {
            return;
        }
        view.setSoundEffectsEnabled(false);
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                disableSounds(group.getChildAt(i));
            }
        }
    }

    private void openUsageAccess() {
        try {
            Intent intent = new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS);
            startActivity(intent);
        } catch (Exception ignored) {
        }
    }

    // ---------------------------------------------------------------------
    // App detail
    // ---------------------------------------------------------------------

    private View buildAppDetail(final String pkg) {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);
        scroll.setFillViewport(true);
        LinearLayout page = column();
        page.setPadding(dp(24), dp(20), dp(24), dp(24));
        scroll.addView(page);
        addBackHeader(page, "App 详情");

        final String label = labelFor(pkg);
        final String[] currentCategory = {UsageCategories.category(this, pkg, label)};
        final int count = appDetailRange == 0 ? 7 : 30;
        final List<Long> days = dayStarts(count, 0);
        final long[] values = new long[count];
        final String[] labels = new String[count];
        long total = 0;
        int maxIdx = 0;
        for (int i = 0; i < count; i++) {
            long value = db.getAppSeconds(UsageSync.dayKey(days.get(i)), pkg);
            values[i] = value;
            total += value;
            if (value > values[maxIdx]) maxIdx = i;
            labels[i] = labelDay(days.get(i));
        }
        final long average = total / count;
        String startKey = UsageSync.dayKey(days.get(0));
        String endKey = UsageSync.dayKey(days.get(days.size() - 1));
        int opensRange = 0;
        long lastAt = 0;
        for (UsageDatabase.DailyAppRow r : db.getAllDailyApps()) {
            if (!pkg.equals(r.pkg)) continue;
            if (r.day.compareTo(startKey) >= 0 && r.day.compareTo(endKey) <= 0) opensRange += r.opens;
            if (r.lastAt > lastAt) lastAt = r.lastAt;
        }

        // Dark app identity card: icon, name, package, current category, range total and daily average.
        addSpace(page, 12);
        LinearLayout hero = column();
        GradientDrawable heroBg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF1B3A63, 0xFF172E4E, 0xFF13243E});
        heroBg.setCornerRadius(dp(20));
        hero.setBackground(heroBg);
        hero.setPadding(dp(15), dp(14), dp(15), dp(13));
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(appIcon(pkg, 32), new LinearLayout.LayoutParams(dp(32), dp(32)));
        LinearLayout info = column();
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        ilp.leftMargin = dp(10);
        TextView name = label(label, 22, TICKET_TEXT, true);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        info.addView(name);
        TextView pkgView = label(pkg, 9, TICKET_MUTED, false);
        LinearLayout.LayoutParams pkgLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pkgLp.topMargin = dp(3);
        info.addView(pkgView, pkgLp);
        top.addView(info, ilp);
        final TextView categoryTag = label(currentCategory[0], 11, TICKET_TEXT, true);
        categoryTag.setPadding(dp(9), dp(5), dp(9), dp(5));
        applyAppCategoryTag(categoryTag, currentCategory[0]);
        top.addView(categoryTag);
        hero.addView(top);
        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        bottom.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout sumCol = column();
        sumCol.addView(label(appDetailRange == 0 ? "近 7 天总用时" : "近 30 天总用时", 10, TICKET_MUTED, false));
        TextView big = label(formatChinese(total), 32, TICKET_TEXT, true);
        LinearLayout.LayoutParams bigLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bigLp.topMargin = dp(3);
        sumCol.addView(big, bigLp);
        bottom.addView(sumCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView avgPill = label("日均 " + formatChinese(average), 10, TICKET_TEXT, true);
        avgPill.setBackground(rounded(0x1CFFFFFF, 14, 1, 0x22FFFFFF));
        avgPill.setPadding(dp(9), dp(6), dp(9), dp(6));
        bottom.addView(avgPill);
        LinearLayout.LayoutParams bottomLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bottomLp.topMargin = dp(16);
        hero.addView(bottom, bottomLp);
        page.addView(hero);

        // Range switch: last 7 days / last 30 days.
        addSpace(page, 10);
        LinearLayout rangeRow = new LinearLayout(this);
        rangeRow.setOrientation(LinearLayout.HORIZONTAL);
        rangeRow.setBackground(rounded(0xFFFFFFFF, 21, 1, LINE));
        rangeRow.setPadding(dp(4), dp(4), dp(4), dp(4));
        String[] rangeNames = {"近 7 天", "近 30 天"};
        for (int i = 0; i < rangeNames.length; i++) {
            final int idx = i;
            boolean active = appDetailRange == i;
            TextView tv = label(rangeNames[i], 12, active ? 0xFFFFFFFF : MUTED, true);
            tv.setGravity(Gravity.CENTER);
            tv.setPadding(0, dp(8), 0, dp(8));
            if (active) {
                GradientDrawable gd = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                        new int[]{0xFF3562BC, 0xFF244B98});
                gd.setCornerRadius(dp(17));
                tv.setBackground(gd);
            }
            tv.setClickable(true);
            tv.setContentDescription("查看" + rangeNames[i] + "数据");
            tv.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (appDetailRange != idx) {
                        appDetailRange = idx;
                        animateNextPage = false;
                        render();
                    }
                }
            });
            rangeRow.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        page.addView(rangeRow);

        // Range overview: highest day, opens, last used.
        addSpace(page, 8);
        LinearLayout overview = cardBox(12, 6, 10, 6, 10);
        overview.setOrientation(LinearLayout.HORIZONTAL);
        overview.setGravity(Gravity.CENTER_VERTICAL);
        long maxDaySeconds = values[maxIdx];
        String maxDate;
        if (maxDaySeconds > 0) {
            maxDate = new SimpleDateFormat("M月d日", Locale.CHINA).format(new Date(days.get(maxIdx)))
                    + " 周" + weekShort(days.get(maxIdx));
        } else {
            maxDate = "暂无使用记录";
        }
        String recentMain = "—";
        String recentSub = "还没有使用记录";
        if (lastAt > 0) {
            recentMain = new SimpleDateFormat("M月d日", Locale.CHINA).format(new Date(lastAt));
            recentSub = timeOf(lastAt) + " 最后结束";
        }
        String opensSub = String.format(Locale.US, "平均每天 %.1f 次", opensRange / (float) count);
        addAppOverviewCell(overview, "最高一天", maxDaySeconds > 0 ? formatChinese(maxDaySeconds) : "—", maxDate, false);
        addOverviewSeparator(overview);
        addAppOverviewCell(overview, "打开次数", opensRange + " 次", opensSub, false);
        addOverviewSeparator(overview);
        addAppOverviewCell(overview, "最近使用", recentMain, recentSub, true);
        page.addView(overview);

        // Trend chart.
        addSpace(page, 14);
        addSection(page, "使用趋势", "日均 " + formatChinese(average) + "　·　点柱子看当天");
        addSpace(page, 6);
        LinearLayout chartCard = cardBox(12, 14, 12, 14, 12);
        final TrendBarView chart = new TrendBarView(this);
        chart.setContentDescription("使用趋势柱状图，点击柱子查看当天用时");
        chart.setData(values, labels, count - 1, average);
        chart.setOnBarSelectedListener(new TrendBarView.OnBarSelectedListener() {
            @Override
            public void onBarSelected(int index, String labelText, long seconds) {
                chart.announceForAccessibility(labelText + " 用时 " + formatChinese(seconds));
            }
        });
        chartCard.addView(chart, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(178)));
        page.addView(chartCard);

        // Category pills: change in place, no scroll jump.
        addSpace(page, 14);
        addSection(page, "分类", "只保存在本机");
        addSpace(page, 6);
        LinearLayout catCard = cardBox(12, 12, 12, 12, 12);
        LinearLayout cats = new LinearLayout(this);
        cats.setOrientation(LinearLayout.HORIZONTAL);
        cats.setGravity(Gravity.CENTER_VERTICAL);
        final String[] names = UsageCategories.NAMES;
        final TextView[] pills = new TextView[names.length];
        for (int i = 0; i < names.length; i++) {
            final int catIdx = i;
            final String catName = names[i];
            final TextView pill = label(catName, 11, 0xFF384E67, true);
            pill.setGravity(Gravity.CENTER);
            pill.setPadding(0, dp(8), 0, dp(8));
            pill.setClickable(true);
            pill.setFocusable(true);
            pill.setContentDescription("把 " + label + " 分为 " + catName);
            styleAppCategoryPill(pill, catIdx, catName.equals(currentCategory[0]));
            pill.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (catName.equals(currentCategory[0])) return;
                    currentCategory[0] = catName;
                    UsageCategories.setCategory(MainActivity.this, pkg, catName);
                    for (int j = 0; j < names.length; j++) {
                        styleAppCategoryPill(pills[j], j, j == catIdx);
                    }
                    applyAppCategoryTag(categoryTag, catName);
                    pill.announceForAccessibility("已改为" + catName);
                    android.widget.Toast.makeText(MainActivity.this, label + " 已归类为 " + catName,
                            android.widget.Toast.LENGTH_SHORT).show();
                }
            });
            pills[i] = pill;
            LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            plp.leftMargin = dp(2);
            plp.rightMargin = dp(2);
            cats.addView(pill, plp);
        }
        catCard.addView(cats);
        TextView catNote = label("修改后首页、今日详情和趋势会按新分类重新统计", 10, MUTED, false);
        catNote.setLineSpacing(0, 1.25f);
        LinearLayout.LayoutParams cnlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cnlp.topMargin = dp(10);
        catCard.addView(catNote, cnlp);
        page.addView(catCard);

        addSpace(page, 14);
        LinearLayout foot = new LinearLayout(this);
        foot.setOrientation(LinearLayout.HORIZONTAL);
        foot.setGravity(Gravity.CENTER_VERTICAL);
        ImageView lock = new ImageView(this);
        lock.setImageResource(R.drawable.ic_lock);
        lock.setColorFilter(0xFF466180);
        LinearLayout.LayoutParams lockLp = new LinearLayout.LayoutParams(dp(12), dp(12));
        lockLp.rightMargin = dp(6);
        foot.addView(lock, lockLp);
        foot.addView(label("只在本机统计，不上传；打开次数按前台切换计算", 9, 0xFF5B7086, false));
        page.addView(foot);
        addSpace(page, 12);
        return scroll;
    }

    private void addAppOverviewCell(LinearLayout row, String title, String valueText, String sub, boolean accent) {
        LinearLayout col = column();
        col.setGravity(Gravity.CENTER);
        TextView t = label(title, 9, MUTED, false);
        t.setGravity(Gravity.CENTER);
        col.addView(t);
        TextView v = label(valueText, 16, accent ? ACCENT_STRONG : INK, true);
        v.setGravity(Gravity.CENTER);
        v.setSingleLine(true);
        LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        vlp.topMargin = dp(3);
        col.addView(v, vlp);
        TextView s = label(sub, 8.5f, MUTED, false);
        s.setGravity(Gravity.CENTER);
        s.setSingleLine(true);
        s.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(2);
        col.addView(s, slp);
        row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    }

    private void addOverviewSeparator(LinearLayout row) {
        View sep = new View(this);
        sep.setBackgroundColor(0xFFE4ECF5);
        row.addView(sep, new LinearLayout.LayoutParams(Math.max(1, dp(1)), dp(34)));
    }

    private void styleAppCategoryPill(TextView pill, int idx, boolean selected) {
        int[] colors = {0xFF4F9C95, 0xFFB36883, 0xFF637CB0, 0xFF8796AE};
        int[] bgs = {0xFFE6F4F2, 0xFFF8E9EE, 0xFFE9EEF8, 0xFFEDF1F6};
        if (selected) {
            GradientDrawable gd = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                    new int[]{appMixColor(colors[idx], 0xFFFFFFFF, 0.16f), appMixColor(colors[idx], 0xFF000000, 0.10f)});
            gd.setCornerRadius(dp(15));
            pill.setBackground(gd);
            pill.setTextColor(0xFFFFFFFF);
        } else {
            pill.setBackground(rounded(bgs[idx], 15, 0, 0));
            pill.setTextColor(0xFF384E67);
        }
    }

    private void applyAppCategoryTag(TextView tag, String category) {
        int idx = Math.max(0, Math.min(3, indexOfCategory(category)));
        int[] texts = {0xFFB9ECE5, 0xFFFFC8D7, 0xFFD5E1FF, 0xFFE0E8F5};
        int[] bgs = {0x334F9C95, 0x33B36883, 0x33637CB0, 0x338796AE};
        tag.setText(category);
        tag.setTextColor(texts[idx]);
        tag.setBackground(rounded(bgs[idx], 12, 1, 0x26FFFFFF));
    }

    private static int appMixColor(int a, int b, float t) {
        int ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int br = (b >> 16) & 0xFF, bgc = (b >> 8) & 0xFF, bb = b & 0xFF;
        int r = Math.round(ar + (br - ar) * t);
        int g = Math.round(ag + (bgc - ag) * t);
        int bl = Math.round(ab + (bb - ab) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }

    private void addMetric(LinearLayout row, String label, String value) {
        LinearLayout col = column();
        col.addView(label(label, 10, MUTED, false));
        col.addView(numText(value, 15, INK));
        row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    }

    // ---------------------------------------------------------------------
    // Common view helpers
    // ---------------------------------------------------------------------

    private LinearLayout column() {
        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        v.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return v;
    }

    private void addHeader(LinearLayout page, String title, String right) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.BOTTOM);
        TextView h = label(title, 34, INK, true);
        h.setTypeface(sansBold);
        row.addView(h, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(label(right, 11, MUTED, false));
        page.addView(row);
    }

    private void addBackHeader(LinearLayout page, String title) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView back = label("‹ 返回", 13, ACCENT_STRONG, true);
        back.setPadding(0, dp(8), dp(12), dp(8));
        back.setClickable(true);
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onBackPressed();
            }
        });
        row.addView(back, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView heading = label(title, 17, INK, true);
        heading.setGravity(Gravity.CENTER);
        row.addView(heading, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Space end = new Space(this);
        row.addView(end, new LinearLayout.LayoutParams(dp(50), 1));
        page.addView(row);
    }

    private void addSection(LinearLayout page, String title, String hint) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.BOTTOM);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(19);
        lp.bottomMargin = dp(4);
        row.addView(label(title, 16, INK, true), new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(label(hint == null ? "" : hint, 10, MUTED, false));
        page.addView(row, lp);
    }

    private void addSpace(LinearLayout parent, int dp) {
        Space s = new Space(this);
        parent.addView(s, new LinearLayout.LayoutParams(dp, dp(dp)));
    }

    private void addSpace(LinearLayout parent, int widthDp, int heightDp) {
        Space s = new Space(this);
        parent.addView(s, new LinearLayout.LayoutParams(dp(widthDp), dp(heightDp)));
    }

    private TextView label(String text, float size, int color, boolean bold) {
        TextView tv = new TextView(this);
        tv.setText(text == null ? "" : text);
        tv.setTextSize(size);
        tv.setTextColor(color);
        tv.setTypeface(bold ? sansBold : sans);
        tv.setIncludeFontPadding(false);
        tv.setLineSpacing(0, 1.18f);
        return tv;
    }

    private TextView numText(String text, float size, int color) {
        TextView tv = new TextView(this);
        tv.setText(text == null ? "" : text);
        tv.setTextSize(size);
        tv.setTextColor(color);
        tv.setTypeface(sansBold);
        tv.setIncludeFontPadding(false);
        return tv;
    }

    private void addDurationParts(LinearLayout row, long seconds, float numberSp, int color) {
        if (seconds < 60L) {
            row.addView(numText(String.valueOf(Math.max(0, seconds)), numberSp, color));
            row.addView(label("秒", 19, color, false));
            return;
        }
        long mins = Math.max(0, seconds / 60L);
        long hours = mins / 60L;
        long rest = mins % 60L;
        if (hours > 0) {
            row.addView(numText(String.valueOf(hours), numberSp, color));
            row.addView(label("时", 19, color, false));
            if (rest > 0) {
                row.addView(numText(String.valueOf(rest), numberSp, color));
                row.addView(label("分", 19, color, false));
            }
        } else {
            row.addView(numText(String.valueOf(rest), numberSp, color));
            row.addView(label("分", 19, color, false));
        }
    }

    private View dot(int color, int sizeDp) {
        View v = new View(this);
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.OVAL);
        gd.setColor(color);
        v.setBackground(gd);
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp)));
        return v;
    }

    private void addDot(LinearLayout row, int color, int sizeDp) {
        row.addView(dot(color, sizeDp));
    }

    private void addDotText(LinearLayout row, String text, int dotColor, float sizeSp, int textColor) {
        LinearLayout item = new LinearLayout(this);
        item.setOrientation(LinearLayout.HORIZONTAL);
        item.setGravity(Gravity.CENTER_VERTICAL);
        addDot(item, dotColor, 7);
        TextView tv = label(text, sizeSp, textColor, false);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = dp(5);
        lp.rightMargin = dp(12);
        item.addView(tv, lp);
        row.addView(item);
    }

    private GradientDrawable rounded(int fill, float radiusDp, int strokeDp, int strokeColor) {
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.RECTANGLE);
        gd.setColor(fill);
        gd.setCornerRadius(dp(radiusDp));
        if (strokeDp > 0) {
            gd.setStroke(dp(strokeDp), strokeColor);
        }
        return gd;
    }

    private GradientDrawable ticketBackground() {
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.RECTANGLE);
        gd.setColor(TICKET);
        float r = dp(22);
        float b = dp(8);
        gd.setCornerRadii(new float[]{r, r, r, r, b, b, b, b});
        return gd;
    }

    private LinearLayout cardBox(int radiusDp, int leftDp, int topDp, int rightDp, int bottomDp) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(rounded(PANEL, radiusDp, 1, LINE));
        card.setPadding(dp(leftDp), dp(topDp), dp(rightDp), dp(bottomDp));
        return card;
    }

    private View categoryTag(String category) {
        int ink = categoryInk(category);
        LinearLayout tag = new LinearLayout(this);
        tag.setOrientation(LinearLayout.HORIZONTAL);
        tag.setGravity(Gravity.CENTER_VERTICAL);
        tag.setPadding(dp(6), dp(2), dp(6), dp(2));
        tag.setBackground(rounded(Color.argb(22, Color.red(categoryColor(category)),
                Color.green(categoryColor(category)), Color.blue(categoryColor(category))), 5, 0, 0));
        View d = dot(ink, 5);
        tag.addView(d);
        TextView tv = label(category, 9, ink, true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = dp(4);
        tag.addView(tv, lp);
        return tag;
    }

    private int categoryColor(String c) {
        if (UsageCategories.LEARN.equals(c)) return LEARN;
        if (UsageCategories.PLAY.equals(c)) return PLAY;
        if (UsageCategories.TOOL.equals(c)) return TOOL;
        return OTHER;
    }

    private int categoryInk(String c) {
        if (UsageCategories.LEARN.equals(c)) return LEARN_INK;
        if (UsageCategories.PLAY.equals(c)) return PLAY_INK;
        if (UsageCategories.TOOL.equals(c)) return TOOL_INK;
        return OTHER_INK;
    }

    /**
     * Charts animate every time a page (re)renders: rings sweep, bars rise, donuts rotate in,
     * heatmaps pop cell by cell, category strips reveal from left and ranking lines fill.
     * Month heatmap tiles are regular views tagged chart_tile and pop with a soft stagger.
     */
    private void animateChartsIn(View root) {
        final List<View> charts = new ArrayList<>();
        collectChartViews(root, charts);
        if (charts.isEmpty()) return;
        new ChartRevealController(root, charts).attach();
    }

    /**
     * Starts each chart only when it actually enters the visible part of its ScrollView.
     * Charts already on screen animate right away; charts below the fold wait for the scroll
     * that brings them into view, so every chart animates exactly once per render.
     */
    private final class ChartRevealController implements Runnable,
            ViewTreeObserver.OnScrollChangedListener, ViewTreeObserver.OnGlobalLayoutListener,
            View.OnAttachStateChangeListener {
        private final View root;
        private final List<View> charts;
        private final boolean[] started;
        private final int[] rootLoc = new int[2];
        private final int[] chartLoc = new int[2];
        // Layout offsets inside the scroll content are cached per layout pass; scrolling then
        // only compares these values with getScrollY(), instead of locating every pending view.
        private final int[] contentTop;
        private final int[] contentBottom;
        private boolean offsetsValid = false;
        private boolean cleaned = false;

        ChartRevealController(View root, List<View> charts) {
            this.root = root;
            this.charts = charts;
            this.started = new boolean[charts.size()];
            this.contentTop = new int[charts.size()];
            this.contentBottom = new int[charts.size()];
        }

        void attach() {
            ViewTreeObserver vto = root.getViewTreeObserver();
            vto.addOnScrollChangedListener(this);
            vto.addOnGlobalLayoutListener(this);
            root.addOnAttachStateChangeListener(this);
            root.post(this);
        }

        @Override
        public void run() {
            checkVisible();
        }

        @Override
        public void onScrollChanged() {
            checkVisible();
        }

        @Override
        public void onGlobalLayout() {
            offsetsValid = false;
            checkVisible();
        }

        private boolean measureOffsets() {
            root.getLocationOnScreen(rootLoc);
            int scrollY = root.getScrollY();
            boolean ready = true;
            for (int i = 0; i < charts.size(); i++) {
                if (started[i]) continue;
                View chart = charts.get(i);
                int height = chart.getHeight();
                if (height <= 0) {
                    ready = false;
                    continue;
                }
                chart.getLocationOnScreen(chartLoc);
                contentTop[i] = chartLoc[1] - rootLoc[1] + scrollY;
                contentBottom[i] = contentTop[i] + height;
            }
            return ready;
        }

        private void checkVisible() {
            if (cleaned) return;
            int rootHeight = root.getHeight();
            if (rootHeight <= 0) return;
            if (!offsetsValid) {
                offsetsValid = measureOffsets();
                if (!offsetsValid) return;
            }
            int scrollY = root.getScrollY();
            int visibleTop = scrollY;
            int visibleBottom = scrollY + rootHeight;
            int triggeredOrder = 0;
            boolean allStarted = true;
            for (int i = 0; i < charts.size(); i++) {
                if (started[i]) continue;
                View chart = charts.get(i);
                int chartTop = contentTop[i];
                int chartBottom = contentBottom[i];
                boolean timelineRow = "timeline_row".equals(chart.getTag());
                int preload = timelineRow ? dp(160) : 0;
                if (chartBottom > visibleTop - preload && chartTop < visibleBottom + preload) {
                    started[i] = true;
                    long delay = timelineRow ? (50L + Math.min(triggeredOrder, 5) * 45L)
                            : (70L + Math.min(triggeredOrder, 6) * 55L);
                    triggeredOrder++;
                    startChartEntrance(chart, delay);
                } else {
                    allStarted = false;
                }
            }
            if (allStarted) cleanup();
        }

        private void cleanup() {
            if (cleaned) return;
            cleaned = true;
            ViewTreeObserver vto = root.getViewTreeObserver();
            if (vto.isAlive()) {
                vto.removeOnScrollChangedListener(this);
                vto.removeOnGlobalLayoutListener(this);
            }
            root.removeOnAttachStateChangeListener(this);
        }

        @Override
        public void onViewAttachedToWindow(View v) {
        }

        @Override
        public void onViewDetachedFromWindow(View v) {
            cleanup();
        }
    }

    private void startChartEntrance(final View chart, long delay) {
        if ("timeline_row".equals(chart.getTag())) {
            // Timeline-specific effect: the vertical rail draws downward through the row,
            // then the icon ring / unlock dot at the node pops in. Text never moves or fades.
            chart.animate().cancel();
            chart.setAlpha(1f);
            chart.setTranslationX(0f);
            chart.setTranslationY(0f);
            View rail = findTaggedView(chart, "timeline_rail");
            if (rail != null) {
                rail.animate().cancel();
                rail.setPivotY(0f);
                rail.setScaleY(0f);
                rail.animate()
                        .scaleY(1f)
                        .setStartDelay(delay)
                        .setDuration(290L)
                        .setInterpolator(new DecelerateInterpolator(1.5f))
                        .start();
            }
            ImageView rowIcon = findRowIcon(chart);
            if (rowIcon != null) {
                rowIcon.animate().cancel();
                rowIcon.setAlpha(1f);
                rowIcon.setScaleX(0.42f);
                rowIcon.setScaleY(0.42f);
                rowIcon.setRotation(-12f);
                rowIcon.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .rotation(0f)
                        .setStartDelay(delay + 85L)
                        .setDuration(330L)
                        .setInterpolator(new OvershootInterpolator(2.0f))
                        .start();
            }
            View unlockDot = findTaggedView(chart, "timeline_unlock_dot");
            if (unlockDot != null) {
                unlockDot.animate().cancel();
                unlockDot.setPivotX(dp(3.5f));
                unlockDot.setPivotY(dp(3.5f));
                unlockDot.setScaleX(0f);
                unlockDot.setScaleY(0f);
                unlockDot.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .setStartDelay(delay + 35L)
                        .setDuration(300L)
                        .setInterpolator(new OvershootInterpolator(2.4f))
                        .start();
            }
        } else if (chart instanceof ChartAnimated) {
            ((ChartAnimated) chart).playChartAnimation(delay);
        } else if ("chart_tile".equals(chart.getTag())) {
            chart.animate().cancel();
            chart.setAlpha(0f);
            chart.setScaleX(0.72f);
            chart.setScaleY(0.72f);
            chart.animate()
                    .alpha(1f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .setStartDelay(delay)
                    .setDuration(380L)
                    .setInterpolator(new OvershootInterpolator(1.6f))
                    .start();
        }
    }

    private View findTaggedView(View root, String tag) {
        if (root == null) return null;
        if (tag.equals(root.getTag())) return root;
        if (root instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) root;
            for (int i = 0; i < g.getChildCount(); i++) {
                View found = findTaggedView(g.getChildAt(i), tag);
                if (found != null) return found;
            }
        }
        return null;
    }

    private ImageView findRowIcon(View row) {

        View icon = findTaggedView(row, "timeline_row_icon");

        return icon instanceof ImageView ? (ImageView) icon : null;

    }


    private void collectChartViews(View view, List<View> out) {
        if (view == null) return;
        if (view instanceof ChartAnimated || "chart_tile".equals(view.getTag()) || "timeline_row".equals(view.getTag())) {
            out.add(view);
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                collectChartViews(group.getChildAt(i), out);
            }
        }
    }

    /** Page-entry motion: App icons pop in with a small stagger; lock and other glyph icons get a softer fade-scale. */
    private void animateIconsIn(View root) {
        final List<ImageView> icons = new ArrayList<>();
        collectImageViews(root, icons);
        if (icons.isEmpty()) return;
        int order = 0;
        for (int i = 0; i < icons.size(); i++) {
            final ImageView icon = icons.get(i);
            final boolean isApp = "usage_app_icon".equals(icon.getTag());
            final long delay = Math.min(order, 12) * 38L;
            order++;
            icon.animate().cancel();
            icon.setAlpha(0f);
            icon.setScaleX(isApp ? 0.32f : 0.55f);
            icon.setScaleY(isApp ? 0.32f : 0.55f);
            if (isApp) icon.setRotation(-14f);
            icon.animate()
                    .alpha(1f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .rotation(0f)
                    .setStartDelay(delay)
                    .setDuration(isApp ? 360L : 250L)
                    .setInterpolator(isApp ? new OvershootInterpolator(1.9f) : (android.view.animation.Interpolator) new DecelerateInterpolator(1.8f))
                    .start();
        }
    }

    private void collectImageViews(View view, List<ImageView> out) {
        if (view == null) return;
        if (view instanceof ImageView) {
            if (!"timeline_row_icon".equals(view.getTag())) out.add((ImageView) view);
            return;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                collectImageViews(group.getChildAt(i), out);
            }
        }
    }

    private void pulseNavIcon(int index) {
        if (index < 0 || index >= navIcons.length || navIcons[index] == null) return;
        final ImageView icon = navIcons[index];
        icon.animate().cancel();
        icon.setScaleX(0.82f);
        icon.setScaleY(0.82f);
        icon.animate()
                .scaleX(1f)
                .scaleY(1f)
                .setStartDelay(40L)
                .setDuration(330L)
                .setInterpolator(new OvershootInterpolator(2.0f))
                .start();
    }

    private View appIcon(String pkg, int sizeDp) {

        ImageView iv = new ImageView(this);

        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);

        iv.setImageDrawable(appIconDrawable(pkg));

        iv.setContentDescription(labelFor(pkg));

        iv.setTag("usage_app_icon");

        return iv;

    }



    /** Reuses the icon ConstantState; each ImageView still gets its own drawable instance. */

    private Drawable appIconDrawable(String pkg) {

        Drawable.ConstantState cached = iconStateCache.get(pkg);

        if (cached != null) {

            Drawable copy = cached.newDrawable(getResources());

            if (copy != null) return copy;

        }

        try {

            Drawable icon = getPackageManager().getApplicationIcon(pkg);

            if (icon != null) {

                Drawable.ConstantState state = icon.getConstantState();

                if (state != null) {

                    iconStateCache.put(pkg, state);

                    Drawable copy = state.newDrawable(getResources());

                    if (copy != null) return copy;

                }

                return icon;

            }

        } catch (Exception ignored) {

        }

        return getResources().getDrawable(android.R.drawable.sym_def_app_icon, getTheme());

    }



    // ---------------------------------------------------------------------
    // Data helpers
    // ---------------------------------------------------------------------

    private String labelFor(String pkg) {
        if (pkg == null) return "";
        String cached = labelCache.get(pkg);
        if (cached != null) return cached;
        String label;
        try {
            CharSequence cs = getPackageManager().getApplicationLabel(
                    getPackageManager().getApplicationInfo(pkg, 0));
            label = cs == null ? pkg : cs.toString();
        } catch (Exception e) {
            label = pkg;
        }
        labelCache.put(pkg, label);
        return label;
    }

    private Map<String, Long> categoryTotals(List<UsageData.AppUse> apps) {
        Map<String, Long> sums = new HashMap<>();
        for (UsageData.AppUse app : apps) {
            String label = labelFor(app.pkg);
            String cat = UsageCategories.category(this, app.pkg, label);
            Long old = sums.get(cat);
            sums.put(cat, (old == null ? 0 : old) + app.seconds);
        }
        return sums;
    }

    private long categorySeconds(String day, String category) {
        Map<String, Long> sums = categoryTotals(db.getAppsForDay(day));
        Long v = sums.get(category);
        return v == null ? 0 : v;
    }

    private List<Long> dayStarts(int count, int endOffset) {
        List<Long> out = new ArrayList<>();
        long today = UsageSync.startOfDay(System.currentTimeMillis());
        for (int i = count - 1; i >= 0; i--) {
            Calendar c = Calendar.getInstance();
            c.setTimeInMillis(today);
            c.add(Calendar.DAY_OF_YEAR, -i + endOffset);
            out.add(c.getTimeInMillis());
        }
        return out;
    }

    private List<Long> monthStarts(int count) {
        List<Long> out = new ArrayList<>();
        Calendar c = Calendar.getInstance();
        c.set(Calendar.DAY_OF_MONTH, 1);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        c.add(Calendar.MONTH, -(count - 1));
        for (int i = 0; i < count; i++) {
            out.add(c.getTimeInMillis());
            c.add(Calendar.MONTH, 1);
        }
        return out;
    }

    private long nextMonth(long ms) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(ms);
        c.add(Calendar.MONTH, 1);
        return c.getTimeInMillis();
    }

    private List<Long> dayRange(long start, long end) {
        List<Long> out = new ArrayList<>();
        long today = UsageSync.startOfDay(end);
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(UsageSync.startOfDay(start));
        while (c.getTimeInMillis() <= today) {
            out.add(c.getTimeInMillis());
            c.add(Calendar.DAY_OF_YEAR, 1);
        }
        return out;
    }

    private String todayKey() {
        return UsageSync.dayKey(System.currentTimeMillis());
    }

    private String dayKey(long ms) {
        return UsageSync.dayKey(ms);
    }

    private String todayLabel() {
        Calendar c = Calendar.getInstance();
        String[] w = {"周日", "周一", "周二", "周三", "周四", "周五", "周六"};
        return (c.get(Calendar.MONTH) + 1) + "月" + c.get(Calendar.DAY_OF_MONTH) + "日 "
                + w[c.get(Calendar.DAY_OF_WEEK) - 1];
    }

    private String labelDay(long ms) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(ms);
        return (c.get(Calendar.MONTH) + 1) + "/" + c.get(Calendar.DAY_OF_MONTH);
    }

    private String weekShort(long ms) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(ms);
        String[] w = {"日", "一", "二", "三", "四", "五", "六"};
        return w[c.get(Calendar.DAY_OF_WEEK) - 1];
    }

    private String timeOf(long ms) {
        return clockFormat.format(new Date(ms));
    }

    private String formatChinese(long seconds) {
        if (seconds <= 0) return "0秒";
        if (seconds < 60L) return seconds + "秒";
        long mins = seconds / 60L;
        long h = mins / 60L;
        long m = mins % 60L;
        if (h > 0) {
            return h + "时" + (m > 0 ? m + "分" : "");
        }
        return m + "分";
    }

    private String formatCompact(long seconds) {
        if (seconds <= 0) return "0秒";
        if (seconds < 60L) return seconds + "秒";
        long mins = seconds / 60L;
        if (mins < 60) return mins + "分";
        long h = mins / 60L;
        long m = mins % 60L;
        if (h >= 10) return h + "时";
        return m == 0 ? h + "时" : h + "时" + m + "分";
    }

    private String formatAverage(long seconds, int opens) {
        if (opens <= 0) return "—";
        long avg = seconds / opens;
        if (avg < 60) return avg + "秒";
        long m = avg / 60L;
        long s = avg % 60L;
        if (m >= 60) {
            return (m / 60) + "时" + (m % 60 > 0 ? (m % 60) + "分" : "");
        }
        return m + "分" + (s > 0 ? s + "秒" : "");
    }

    private int dp(float value) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                getResources().getDisplayMetrics()));
    }
}

package com.pixelspark.freebuds;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothProfile;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.method.ScrollingMovementMethod;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.ImageView;
import android.widget.Toast;
import android.widget.SeekBar;
import android.widget.EditText;
import android.net.Uri;
import android.content.ClipData;
import android.content.ClipboardManager;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

import java.lang.reflect.Method;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

/** BudsMate, bilingual companion app for HUAWEI FreeBuds earbuds. */
public class MainActivity extends Activity implements SppClient.Listener {
    private static final int REQ_PERMISSIONS = 100;
    // iOS-style palette, resolved per light/dark mode in onCreate.
    private int BG, CARD, INK, MUTED, LINE, DISC, NAV_ACTIVE_BG, BTN_DISABLED, BTN_NEUTRAL;
    private static final int RED = Color.parseColor("#FF3B30");
    private static final int BLUE = Color.parseColor("#007AFF");
    private static final int GREEN = Color.parseColor("#34C759");
    private boolean fa;
    private boolean dark;
    private final LowBatteryTracker lowBattery = new LowBatteryTracker();
    private HistoryChartView historyChart;
    private TextView historyEmpty, modelNote, titleText, firmwareText;
    private String detectedModel = "";

    private String s(int id, Object... args) { return getString(id, args); }
    private String pctSign() { return fa ? "٪" : "%"; }
    private String chevron() { return fa ? "‹" : "›"; }
    private String stateLabel(ConnState st) { return fa ? st.labelFa() : st.labelEn(); }
    private boolean advancedOk() { return ModelSupport.advancedSupported(detectedModel); }
    private ModelSupport.Features features() { return ModelSupport.featuresFor(detectedModel); }
    private LinearLayout dynamicSettings;
    private View settingsOverlay;
    private View settingsContent;
    private final Map<String, TextView> toggleChecks = new LinkedHashMap<String, TextView>();
    private final Map<String, Boolean> toggleStates = new LinkedHashMap<String, Boolean>();
    private final Map<String, TextView> ancChecks = new LinkedHashMap<String, TextView>();
    private String ancMode = "";
    private final int[] customBands = new int[10];
    private Typeface fontRegular, fontBold;
    private Button powerBtn;
    /** Manual disconnect suppresses auto-reconnect until user taps connect. */
    private boolean suppressAutoConnect = false;
    private boolean lowLatencyOn = false;
    private TextView lowLatencyCheck;
    private final Map<String, TextView> gestureValueViews =
            new LinkedHashMap<String, TextView>();
    private final Map<String, Integer> gestureValues =
            new LinkedHashMap<String, Integer>();

    private boolean connected() { return spp != null && spp.isConnected(); }
    private boolean connecting() {
        return spp != null && (spp.isConnecting()
                || spp.getState() == ConnState.DISCONNECTING);
    }

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final StringBuilder logBuffer = new StringBuilder();
    private final Map<String, BluetoothDevice> foundDevices = new LinkedHashMap<String, BluetoothDevice>();

    private BluetoothAdapter adapter;
    private SppClient spp;
    private BluetoothDevice selected;
    /** Address whose pairing was started inside the app; only that
     *  device may auto-connect when bonding finishes. */
    private String pairingInitiatedAddress;
    private final AtomicBoolean updateCheckInFlight = new AtomicBoolean(false);

    private TextView statusText, deviceText, infoText, logText;
    private TextView leftPct, rightPct, casePct, chargingText;
    private BatteryIconView leftBar, rightBar, caseBar;
    private LinearLayout deviceList, eqRow;
    private View connectBtn, unpairBtn, scanBtn, btSettingsBtn;
    private TextView hintText;
    private final List<TextView> eqChecks = new ArrayList<TextView>();
    private final List<Integer> eqCheckIds = new ArrayList<Integer>();
    private int currentEq = -1;
    private final java.util.List<View> pages = new ArrayList<View>();
    private final java.util.List<LinearLayout> pageContents = new ArrayList<LinearLayout>();
    private LinearLayout navBar;
    private View heroArt;
    private final java.util.List<LinearLayout> navItems = new ArrayList<LinearLayout>();
    private int currentPage = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        fa = "fa".equals(Locale.getDefault().getLanguage());
        dark = (getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        if (dark) {
            BG = Color.parseColor("#000000"); CARD = Color.parseColor("#1C1C1E");
            INK = Color.parseColor("#F2F2F7"); MUTED = Color.parseColor("#98989F");
            LINE = Color.parseColor("#38383A"); DISC = Color.parseColor("#2C2C2E");
            NAV_ACTIVE_BG = Color.parseColor("#0A2A4D");
            BTN_DISABLED = Color.parseColor("#48484A"); BTN_NEUTRAL = Color.parseColor("#2C2C2E");
        } else {
            BG = Color.parseColor("#F2F2F7"); CARD = Color.WHITE;
            INK = Color.parseColor("#1C1C1E"); MUTED = Color.parseColor("#8A8A8E");
            LINE = Color.parseColor("#E5E5EA"); DISC = Color.parseColor("#E9E9EE");
            NAV_ACTIVE_BG = Color.parseColor("#E3F0FF");
            BTN_DISABLED = Color.parseColor("#AEAEB2"); BTN_NEUTRAL = Color.parseColor("#E9E9EB");
        }
        if (fa) {
            try {
                fontRegular = Typeface.createFromAsset(getAssets(), "fonts/Vazirmatn-Regular.ttf");
                fontBold = Typeface.createFromAsset(getAssets(), "fonts/Vazirmatn-Bold.ttf");
            } catch (Exception e) {
                fontRegular = Typeface.DEFAULT; fontBold = Typeface.DEFAULT_BOLD;
            }
        } else {
            fontRegular = Typeface.create("sans-serif", Typeface.NORMAL);
            fontBold = Typeface.create("sans-serif", Typeface.BOLD);
        }
        spp = new SppClient(this);
        adapter = BluetoothAdapter.getDefaultAdapter();
        buildUi();
        registerReceivers();
        log("App started, Android " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + "), lang=" + (fa ? "fa" : "en") + ", dark=" + dark);
        if (adapter == null) {
            setStatus(s(R.string.no_bluetooth));
            return;
        }
        if (hasPermissions()) {
            onPermissionsReady();
        } else {
            requestNeededPermissions();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Battery refreshes on app open; then every 20 s via batteryTimer.
        if (connected()) {
            requestBattery();
            startBatteryTimer();
        }
    }

    @Override
    protected void onDestroy() {
        try { unregisterReceiver(receiver); } catch (Exception ignored) {}
        ui.removeCallbacksAndMessages(null);
        stopBatteryTimer();
        cancelBatteryNotification();
        if (spp != null) spp.disconnect("بستن اپ");
        super.onDestroy();
    }

    // UI (iOS / AirPods style)
    private LinearLayout pageRoot() {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.VERTICAL);
        r.setLayoutDirection(fa ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        r.setPadding(dp(16), dp(24), dp(16), dp(24));
        return r;
    }
    /** Content column width: full width on phones, capped+centered on tablets. */
    private int contentWidthPx() {
        int screenDp = getResources().getConfiguration().screenWidthDp;
        if (screenDp <= 0) screenDp = 360;
        return dp(Math.min(screenDp, 640));
    }
    private void applyResponsiveLayout() {
        int w = contentWidthPx();
        for (LinearLayout c : pageContents) {
            c.setLayoutParams(new FrameLayout.LayoutParams(
                    w, -2, Gravity.CENTER_HORIZONTAL));
        }
        if (navBar != null) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(w, dp(72));
            lp.gravity = Gravity.CENTER_HORIZONTAL;
            lp.setMargins(dp(12), dp(6), dp(12), dp(12));
            navBar.setLayoutParams(lp);
        }
        if (heroArt != null) {
            // Shorter hero in landscape / short screens so controls stay visible.
            int hDp = getResources().getConfiguration().screenHeightDp;
            heroArt.setLayoutParams(new LinearLayout.LayoutParams(
                    -1, dp(hDp > 0 && hDp < 480 ? 130 : 210)));
        }
    }
    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        applyResponsiveLayout();
    }
    private ScrollView pageScroll(LinearLayout content) {
        ScrollView sc = new ScrollView(this);
        sc.setBackgroundColor(BG);
        sc.setFillViewport(true);
        pageContents.add(content);
        sc.addView(content, new FrameLayout.LayoutParams(
                contentWidthPx(), -2, Gravity.CENTER_HORIZONTAL));
        sc.setLayoutParams(new LinearLayout.LayoutParams(-1, 0, 1f));
        return sc;
    }
    private void showPage(int idx) {
        currentPage = idx;
        for (int i = 0; i < pages.size(); i++) pages.get(i).setVisibility(i == idx ? View.VISIBLE : View.GONE);
        for (int i = 0; i < navItems.size(); i++) {
            LinearLayout item = navItems.get(i);
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(18));
            bg.setColor(i == idx ? NAV_ACTIVE_BG : Color.TRANSPARENT);
            item.setBackground(bg);
            for (int j = 0; j < item.getChildCount(); j++) {
                View c = item.getChildAt(j);
                if (c instanceof TextView) ((TextView) c).setTextColor(i == idx ? BLUE : MUTED);
                if (c instanceof NavIconView) ((NavIconView) c).setActive(i == idx);
            }
        }
    }
    private LinearLayout navItem(int kind, String label, final int idx) {
        LinearLayout item = new LinearLayout(this);
        item.setOrientation(LinearLayout.VERTICAL);
        item.setGravity(Gravity.CENTER);
        item.setPadding(dp(6), dp(6), dp(6), dp(6));
        item.setLayoutParams(new LinearLayout.LayoutParams(0, -1, 1f));
        NavIconView icon = new NavIconView(this, kind);
        icon.setLayoutParams(new LinearLayout.LayoutParams(dp(26), dp(26)));
        item.addView(icon);
        TextView t = text(label, 12, MUTED, true);
        t.setGravity(Gravity.CENTER);
        item.addView(t);
        item.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showPage(idx); }
        });
        navItems.add(item);
        return item;
    }
    /** Vector nav icons: 0=home 1=settings gear 2=report doc 3=about info */
    private class NavIconView extends View {
        private final int kind; private boolean active;
        NavIconView(Context ctx, int kind) { super(ctx); this.kind = kind; }
        void setActive(boolean a) { active = a; invalidate(); }
        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(active ? BLUE : MUTED);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(2));
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
            float w = getWidth(), h = getHeight(), cx = w/2f, cy = h/2f;
            if (kind == 0) {
                Path roof = new Path();
                roof.moveTo(w*0.18f, h*0.48f); roof.lineTo(cx, h*0.16f); roof.lineTo(w*0.82f, h*0.48f);
                canvas.drawPath(roof, p);
                canvas.drawRoundRect(new RectF(w*0.28f, h*0.44f, w*0.72f, h*0.86f), dp(4), dp(4), p);
                p.setStyle(Paint.Style.FILL);
                canvas.drawCircle(cx, h*0.66f, dp(3), p);
            } else if (kind == 1) {
                canvas.drawCircle(cx, cy, w*0.20f, p);
                for (int i = 0; i < 8; i++) {
                    double a = i * Math.PI / 4;
                    canvas.drawLine(cx + (float)Math.cos(a)*w*0.30f, cy + (float)Math.sin(a)*w*0.30f,
                            cx + (float)Math.cos(a)*w*0.42f, cy + (float)Math.sin(a)*w*0.42f, p);
                }
            } else if (kind == 3) {
                canvas.drawCircle(cx, cy, w*0.38f, p);
                p.setStyle(Paint.Style.FILL);
                canvas.drawCircle(cx, h*0.32f, dp(3), p);
                p.setStyle(Paint.Style.STROKE);
                canvas.drawLine(cx, h*0.46f, cx, h*0.72f, p);
            } else {
                canvas.drawRoundRect(new RectF(w*0.28f, h*0.14f, w*0.72f, h*0.88f), dp(5), dp(5), p);
                canvas.drawLine(w*0.40f, h*0.38f, w*0.62f, h*0.38f, p);
                canvas.drawLine(w*0.40f, h*0.55f, w*0.62f, h*0.55f, p);
                canvas.drawLine(w*0.40f, h*0.72f, w*0.54f, h*0.72f, p);
            }
        }
    }

    private void buildUi() {
        LinearLayout shell = new LinearLayout(this);
        shell.setOrientation(LinearLayout.VERTICAL);
        shell.setLayoutDirection(fa ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        shell.setBackgroundColor(BG);
        LinearLayout root = pageRoot();
        LinearLayout settingsRoot = pageRoot();
        LinearLayout aboutRoot = pageRoot();
        LinearLayout reportRoot = pageRoot();
        ScrollView homeScroll = pageScroll(root);
        ScrollView settingsScroll = pageScroll(settingsRoot);
        ScrollView aboutScroll = pageScroll(aboutRoot);
        ScrollView reportScroll = pageScroll(reportRoot);
        // Settings page: content + Instagram-style full-page blur cover.
        settingsContent = settingsScroll;
        FrameLayout settingsPage = new FrameLayout(this);
        settingsPage.setLayoutParams(new LinearLayout.LayoutParams(-1, 0, 1f));
        settingsScroll.setLayoutParams(new FrameLayout.LayoutParams(-1, -1));
        settingsPage.addView(settingsScroll);
        settingsOverlay = buildSettingsOverlay();
        settingsPage.addView(settingsOverlay,
                new FrameLayout.LayoutParams(-1, -1));
        pages.add(homeScroll); pages.add(settingsPage);
        pages.add(aboutScroll); pages.add(reportScroll);
        shell.addView(homeScroll); shell.addView(settingsPage);
        shell.addView(aboutScroll); shell.addView(reportScroll);

        titleText = text(s(R.string.app_name), 28, INK, true);
        root.addView(titleText);
        statusText = text(s(R.string.preparing), 15, MUTED, false);
        statusText.setPadding(0, dp(4), 0, 0);
        root.addView(statusText);
        deviceText = text("", 13, MUTED, false);
        root.addView(deviceText);
        infoText = text("", 12, MUTED, false);
        root.addView(infoText);

        // Hero card: illustration + battery like the iOS AirPods popup
        LinearLayout hero = card();
        BudsIllustrationView art = new BudsIllustrationView(this);
        heroArt = art;
        art.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(210)));
        hero.addView(art);

        LinearLayout batteryRow = new LinearLayout(this);
        batteryRow.setOrientation(LinearLayout.HORIZONTAL);
        batteryRow.setPadding(0, dp(6), 0, 0);
        leftPct = batteryColumn(batteryRow, s(R.string.left_bud)); leftBar = lastIcon;
        rightPct = batteryColumn(batteryRow, s(R.string.right_bud)); rightBar = lastIcon;
        casePct = batteryColumn(batteryRow, s(R.string.case_label)); caseBar = lastIcon;
        hero.addView(batteryRow);
        chargingText = text("", 13, GREEN, true);
        chargingText.setGravity(Gravity.CENTER);
        chargingText.setPadding(0, dp(6), 0, 0);
        hero.addView(chargingText);

        powerBtn = new Button(this);
        powerBtn.setAllCaps(false);
        powerBtn.setTypeface(fontBold);
        powerBtn.setTextSize(16);
        powerBtn.setTextColor(Color.WHITE);
        LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(-1, dp(50));
        pLp.topMargin = dp(14);
        powerBtn.setLayoutParams(pLp);
        powerBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                ConnState st = spp.getState();
                log("دکمه اتصال زده شد؛ وضعیت فعلی: " + st.labelFa());
                if (st == ConnState.CONNECTING) {
                    suppressAutoConnect = true;
                    spp.disconnect("لغو اتصال توسط کاربر");
                } else if (st == ConnState.CONNECTED) {
                    manualDisconnect();
                } else if (st == ConnState.DISCONNECTING) {
                    toast(s(R.string.wait_disconnect));
                } else {
                    suppressAutoConnect = false;
                    connectSelected();
                    profileConnectDisconnect(true);
                }
            }
        });
        hero.addView(powerBtn);
        root.addView(hero);

        hintText = text("", 13, RED, false);
        hintText.setPadding(dp(8), dp(10), dp(8), 0);
        hintText.setVisibility(View.GONE);
        root.addView(hintText);
        modelNote = text("", 13, MUTED, false);
        modelNote.setPadding(dp(8), dp(10), dp(8), 0);
        modelNote.setVisibility(View.GONE);
        root.addView(modelNote);

        root.addView(sectionLabel(s(R.string.battery_history)));
        LinearLayout historyCard = card();
        historyChart = new HistoryChartView(this);
        historyChart.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(140)));
        historyCard.addView(historyChart);
        historyEmpty = text(s(R.string.history_empty), 13, MUTED, false);
        historyEmpty.setGravity(Gravity.CENTER);
        historyCard.addView(historyEmpty);
        TextView legend = text(s(R.string.history_legend), 12, MUTED, false);
        legend.setGravity(Gravity.CENTER);
        historyCard.addView(legend);
        root.addView(historyCard);
        loadHistory();

        // Model-specific settings (rebuilt when the model is detected)
        settingsRoot.addView(text(s(R.string.settings), 26, INK, true));
        dynamicSettings = new LinearLayout(this);
        dynamicSettings.setOrientation(LinearLayout.VERTICAL);
        settingsRoot.addView(dynamicSettings);
        rebuildDynamicSettings();
        updateSettingsOverlay(false);

        // Devices grouped list
        settingsRoot.addView(sectionLabel(s(R.string.devices)));
        LinearLayout devCard = card();
        devCard.setPadding(0, 0, 0, 0);
        deviceList = new LinearLayout(this);
        deviceList.setOrientation(LinearLayout.VERTICAL);
        devCard.addView(deviceList);
        scanBtn = actionRow(devCard, s(R.string.search_device), BLUE, true);
        scanBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startScan(); }
        });
        connectBtn = actionRow(devCard, s(R.string.connect_buds), BLUE, true);
        connectBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { connectSelected(); }
        });
        btSettingsBtn = actionRow(devCard, s(R.string.bt_settings), INK, true);
        btSettingsBtn.setVisibility(View.GONE);
        btSettingsBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openBluetoothSettings(); }
        });
        unpairBtn = actionRow(devCard, s(R.string.unpair), RED, true);
        unpairBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { confirmUnpair(); }
        });
        settingsRoot.addView(devCard);

        aboutRoot.addView(text(s(R.string.about), 26, INK, true));
        LinearLayout aboutCard = card();
        aboutCard.setPadding(0, 0, 0, 0);
        // Header: app icon + name + version (read from the installed build)
        LinearLayout aboutHeader = new LinearLayout(this);
        aboutHeader.setOrientation(LinearLayout.HORIZONTAL);
        aboutHeader.setGravity(Gravity.CENTER_VERTICAL);
        aboutHeader.setPadding(dp(16), dp(14), dp(16), dp(14));
        ImageView aboutIcon = new ImageView(this);
        aboutIcon.setImageResource(R.mipmap.ic_launcher);
        aboutIcon.setLayoutParams(new LinearLayout.LayoutParams(dp(56), dp(56)));
        aboutHeader.addView(aboutIcon);
        LinearLayout aboutTitles = new LinearLayout(this);
        aboutTitles.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams titlesLp = new LinearLayout.LayoutParams(0, -2, 1f);
        titlesLp.setMarginStart(dp(14));
        aboutTitles.setLayoutParams(titlesLp);
        aboutTitles.addView(text(s(R.string.app_name), 20, INK, true));
        aboutTitles.addView(text(s(R.string.version, appVersionName()), 14, MUTED, false));
        aboutHeader.addView(aboutTitles);
        aboutCard.addView(aboutHeader);
        aboutCard.addView(separator());
        aboutCard.addView(listRow(
                s(R.string.developer_row, s(R.string.developer_name)), INK, false));
        aboutCard.addView(separator());
        firmwareText = text(s(R.string.firmware_row, s(R.string.firmware_unknown)),
                16, INK, false);
        firmwareText.setPadding(dp(16), dp(13), dp(16), dp(13));
        firmwareText.setMinimumHeight(dp(50));
        aboutCard.addView(firmwareText);
        View contactBtn = actionRow(aboutCard,
                s(R.string.contact_row, s(R.string.contact_email)), BLUE, true);
        contactBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { contactDeveloper(); }
        });
        final String ghRepo = s(R.string.github_repo);
        final boolean ghReady = !ghRepo.startsWith("YOUR_GITHUB_USERNAME");
        View githubBtn = actionRow(aboutCard,
                ghReady ? s(R.string.github_row) : s(R.string.github_coming_soon),
                ghReady ? BLUE : MUTED, true);
        githubBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (ghReady) {
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW,
                                Uri.parse("https://github.com/" + ghRepo)));
                    } catch (Exception e) { toast(s(R.string.github_coming_soon)); }
                } else {
                    toast(s(R.string.github_coming_soon));
                }
            }
        });
        TextView disclaimer = text(s(R.string.about_disclaimer), 13, MUTED, false);
        disclaimer.setPadding(dp(16), dp(12), dp(16), dp(4));
        aboutCard.addView(separator());
        aboutCard.addView(disclaimer);
        View updBtn = actionRow(aboutCard, s(R.string.check_updates), BLUE, true);
        updBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { checkForUpdates(); }
        });
        aboutRoot.addView(aboutCard);

        // Log grouped card
        reportRoot.addView(text(s(R.string.report), 26, INK, true));
        reportRoot.addView(sectionLabel(s(R.string.error_log)));
        LinearLayout logCard = card();
        logText = text("", 11, MUTED, false);
        logText.setMovementMethod(new ScrollingMovementMethod());
        logText.setMaxLines(12);
        logText.setTextDirection(View.TEXT_DIRECTION_LTR);
        logCard.addView(logText);
        reportRoot.addView(logCard);
        LinearLayout shareCard = card();
        shareCard.setPadding(0, 0, 0, 0);
        View share = actionRow(shareCard, s(R.string.share_log), BLUE, false);
        share.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { shareLog(); }
        });
        View copy = actionRow(shareCard, s(R.string.copy_log), BLUE, true);
        copy.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { copyLog(); }
        });
        reportRoot.addView(shareCard);

        LinearLayout nav = new LinearLayout(this);
        navBar = nav;
        nav.setOrientation(LinearLayout.HORIZONTAL);
        nav.setLayoutDirection(fa ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        nav.setPadding(dp(12), dp(8), dp(12), dp(10));
        GradientDrawable navBg = new GradientDrawable();
        navBg.setColor(CARD);
        navBg.setCornerRadius(dp(24));
        nav.setBackground(navBg);
        LinearLayout.LayoutParams navLp = new LinearLayout.LayoutParams(-1, dp(72));
        navLp.setMargins(dp(12), dp(6), dp(12), dp(12));
        nav.setLayoutParams(navLp);
        nav.addView(navItem(0, s(R.string.home), 0));
        nav.addView(navItem(1, s(R.string.settings), 1));
        nav.addView(navItem(3, s(R.string.about), 2));
        nav.addView(navItem(2, s(R.string.report), 3));
        shell.addView(nav);
        applyResponsiveLayout();
        setContentView(shell);
        showPage(0);
        updatePowerButton();
        updateEqButtons();
    }

    private TextView sectionLabel(String s) {
        TextView t = text(s, 13, MUTED, false);
        t.setPadding(dp(16), dp(22), dp(16), dp(6));
        return t;
    }

    private View separator() {
        View v = new View(this);
        v.setBackgroundColor(LINE);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, Math.max(1, dp(1) / 2));
        lp.setMarginStart(dp(16));
        v.setLayoutParams(lp);
        return v;
    }

    /** iOS-style list row: title at start, caller may append checkmark/chevron. */
    private LinearLayout listRow(String title, int color, boolean bold) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(13), dp(16), dp(13));
        row.setMinimumHeight(dp(50));
        TextView t = text(title, 16, color, bold);
        t.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
        row.addView(t);
        return row;
    }

    private View actionRow(LinearLayout card, String title, int color, boolean withSeparator) {
        if (withSeparator) card.addView(separator());
        LinearLayout row = listRow(title, color, false);
        row.addView(text(chevron(), 20, Color.parseColor("#C7C7CC"), false));
        card.addView(row);
        return row;
    }

    private void updatePowerButton() {
        if (powerBtn == null) return;
        ConnState st = spp == null ? ConnState.IDLE : spp.getState();
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(18));
        powerBtn.setEnabled(st != ConnState.DISCONNECTING);
        if (connectBtn != null) connectBtn.setEnabled(st == ConnState.IDLE);
        if (st == ConnState.CONNECTING) {
            bg.setColor(BTN_DISABLED);
            powerBtn.setText(s(R.string.connecting_cancel));
        } else if (st == ConnState.DISCONNECTING) {
            bg.setColor(BTN_DISABLED);
            powerBtn.setText(s(R.string.disconnecting));
        } else if (st == ConnState.CONNECTED) {
            bg.setColor(BTN_NEUTRAL);
            powerBtn.setTextColor(RED);
            powerBtn.setText(s(R.string.disconnect));
            powerBtn.setBackground(bg);
            return;
        } else {
            bg.setColor(BLUE);
            powerBtn.setText(s(R.string.connect));
        }
        powerBtn.setTextColor(Color.WHITE);
        powerBtn.setBackground(bg);
    }

    private BatteryIconView lastIcon;

    private TextView batteryColumn(LinearLayout parent, String label) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        c.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
        TextView name = text(label, 13, MUTED, false);
        name.setGravity(Gravity.CENTER);
        c.addView(name);
        TextView pct = text("—", 20, INK, true);
        pct.setGravity(Gravity.CENTER);
        pct.setPadding(0, dp(2), 0, dp(4));
        c.addView(pct);
        BatteryIconView icon = new BatteryIconView(this);
        icon.setLayoutParams(new LinearLayout.LayoutParams(dp(34), dp(16)));
        c.addView(icon);
        parent.addView(c);
        lastIcon = icon;
        return pct;
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(CARD);
        bg.setCornerRadius(dp(20));
        bg.setStroke(Math.max(1, dp(1)/2), LINE);
        c.setBackground(bg);
        c.setPadding(dp(16), dp(14), dp(16), dp(14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(4);
        c.setLayoutParams(lp);
        return c;
    }

    private TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setTypeface(bold ? fontBold : fontRegular);
        return t;
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    /** Small iOS-style battery pill with fill level. */
    private class BatteryIconView extends View {
        private int level = -1;
        private boolean charging = false;
        BatteryIconView(Context ctx) { super(ctx); }
        void setLevel(int v, boolean ch) { level = v; charging = ch; invalidate(); }
        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            float w = getWidth(), h = getHeight();
            float capW = w * 0.08f, bodyW = w - capW - dp(2);
            RectF body = new RectF(1, 1, bodyW, h - 1);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1f, dp(1) * 0.8f));
            p.setColor(Color.parseColor("#C7C7CC"));
            canvas.drawRoundRect(body, h * 0.32f, h * 0.32f, p);
            p.setStyle(Paint.Style.FILL);
            canvas.drawRoundRect(new RectF(bodyW + dp(1), h * 0.32f, w - 1, h * 0.68f),
                    h * 0.16f, h * 0.16f, p);
            if (level >= 0) {
                p.setColor(level <= 20 && !charging ? RED : GREEN);
                float inset = dp(2);
                float fillW = (bodyW - inset * 2) * Math.min(100, level) / 100f;
                if (fillW > 0) {
                    canvas.drawRoundRect(new RectF(inset, inset, inset + fillW, h - inset),
                            h * 0.24f, h * 0.24f, p);
                }
                if (charging) {
                    p.setColor(Color.WHITE);
                    Path bolt = new Path();
                    float cx = bodyW / 2f, cy = h / 2f, s = h * 0.34f;
                    bolt.moveTo(cx + s * 0.25f, cy - s);
                    bolt.lineTo(cx - s * 0.55f, cy + s * 0.15f);
                    bolt.lineTo(cx - s * 0.02f, cy + s * 0.15f);
                    bolt.lineTo(cx - s * 0.25f, cy + s);
                    bolt.lineTo(cx + s * 0.55f, cy - s * 0.15f);
                    bolt.lineTo(cx + s * 0.02f, cy - s * 0.15f);
                    bolt.close();
                    canvas.drawPath(bolt, p);
                }
            }
        }
    }

    /** Minimal earbuds + case illustration, drawn in code. */
    private class BudsIllustrationView extends View {
        BudsIllustrationView(Context ctx) { super(ctx); }
        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            float w = getWidth(), h = getHeight();
            float cx = w / 2f;
            p.setColor(DISC);
            canvas.drawCircle(cx, h * 0.52f, Math.min(w, h) * 0.46f, p);
            // case
            float caseW = w * 0.34f, caseH = h * 0.34f;
            float caseL = cx - caseW / 2f, caseT = h * 0.58f;
            int budFill = dark ? Color.parseColor("#F2F2F7") : Color.WHITE;
            int budStroke = dark ? Color.parseColor("#48484A") : Color.parseColor("#D1D1D6");
            p.setColor(budFill);
            canvas.drawRoundRect(new RectF(caseL, caseT, caseL + caseW, caseT + caseH),
                    caseW * 0.22f, caseW * 0.22f, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(1));
            p.setColor(budStroke);
            canvas.drawRoundRect(new RectF(caseL, caseT, caseL + caseW, caseT + caseH),
                    caseW * 0.22f, caseW * 0.22f, p);
            canvas.drawLine(caseL + caseW * 0.08f, caseT + caseH * 0.34f,
                    caseL + caseW * 0.92f, caseT + caseH * 0.34f, p);
            p.setStyle(Paint.Style.FILL);
            p.setColor(GREEN);
            canvas.drawCircle(cx, caseT + caseH * 0.62f, dp(3), p);
            drawBud(canvas, cx - w * 0.17f, h * 0.30f, w * 0.085f, true, budFill, budStroke);
            drawBud(canvas, cx + w * 0.17f, h * 0.30f, w * 0.085f, false, budFill, budStroke);
        }

        private void drawBud(Canvas canvas, float cx, float cy, float r, boolean left,
                             int fill, int stroke) {
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            float dir = left ? -1f : 1f;
            // stem
            RectF stem = new RectF(cx - r * 0.34f, cy + r * 0.35f, cx + r * 0.34f, cy + r * 2.5f);
            p.setColor(fill);
            canvas.drawRoundRect(stem, r * 0.34f, r * 0.34f, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(1));
            p.setColor(stroke);
            canvas.drawRoundRect(stem, r * 0.34f, r * 0.34f, p);
            p.setStyle(Paint.Style.FILL);
            // head
            p.setColor(fill);
            canvas.drawCircle(cx, cy, r, p);
            p.setStyle(Paint.Style.STROKE);
            p.setColor(stroke);
            canvas.drawCircle(cx, cy, r, p);
            p.setStyle(Paint.Style.FILL);
            // speaker mesh
            p.setColor(dark ? Color.parseColor("#C7C7CC") : Color.parseColor("#E5E5EA"));
            canvas.drawCircle(cx - dir * r * 0.35f, cy - r * 0.1f, r * 0.28f, p);
            // touch sensor dot
            p.setColor(dark ? Color.parseColor("#8E8E93") : Color.parseColor("#C7C7CC"));
            canvas.drawCircle(cx + dir * r * 0.30f, cy + r * 0.25f, r * 0.10f, p);
        }
    }

    /** Battery history line chart (left blue, right green, case gray). */
    private class HistoryChartView extends View {
        private List<BatteryHistory.Sample> samples = new ArrayList<BatteryHistory.Sample>();
        HistoryChartView(Context ctx) { super(ctx); }
        void setSamples(List<BatteryHistory.Sample> s2) { samples = s2; invalidate(); }
        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            float w = getWidth(), h = getHeight();
            float padL = dp(28), padR = dp(8), padT = dp(8), padB = dp(8);
            p.setColor(LINE); p.setStrokeWidth(1f);
            for (int i = 0; i <= 4; i++) {
                float y = padT + (h - padT - padB) * i / 4f;
                canvas.drawLine(padL, y, w - padR, y, p);
            }
            p.setColor(MUTED); p.setTextSize(dp(10)); p.setTypeface(fontRegular);
            canvas.drawText("100", 0, padT + dp(4), p);
            canvas.drawText("0", dp(12), h - padB, p);
            if (samples.size() < 2) return;
            long t0 = samples.get(0).time;
            long t1 = samples.get(samples.size() - 1).time;
            if (t1 <= t0) t1 = t0 + 1;
            int[] colors = {BLUE, GREEN, MUTED};
            for (int series = 0; series < 3; series++) {
                p.setColor(colors[series]);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(dp(2));
                p.setStrokeCap(Paint.Cap.ROUND);
                Path path = new Path();
                boolean started = false;
                for (BatteryHistory.Sample sm : samples) {
                    int v = series == 0 ? sm.left : series == 1 ? sm.right : sm.caseLevel;
                    if (v < 0 || v > 100) { started = false; continue; }
                    float x = padL + (w - padL - padR) * (sm.time - t0) / (float) (t1 - t0);
                    float y = padT + (h - padT - padB) * (100 - v) / 100f;
                    if (!started) { path.moveTo(x, y); started = true; }
                    else path.lineTo(x, y);
                }
                canvas.drawPath(path, p);
                p.setStyle(Paint.Style.FILL);
            }
        }
    }

    private void loadHistory() {
        SharedPreferences p = getSharedPreferences(BatteryWidget.PREFS, MODE_PRIVATE);
        List<BatteryHistory.Sample> samples =
                BatteryHistory.decode(p.getString("history", ""));
        if (historyChart != null) historyChart.setSamples(samples);
        if (historyEmpty != null) {
            historyEmpty.setVisibility(samples.size() < 2 ? View.VISIBLE : View.GONE);
        }
    }

    private void recordBattery(int left, int right, int caseLevel) {
        SharedPreferences p = getSharedPreferences(BatteryWidget.PREFS, MODE_PRIVATE);
        List<BatteryHistory.Sample> samples = BatteryHistory.add(
                BatteryHistory.decode(p.getString("history", "")),
                new BatteryHistory.Sample(System.currentTimeMillis(), left, right, caseLevel));
        p.edit().putString("history", BatteryHistory.encode(samples))
                .putInt("left", left).putInt("right", right).putInt("case", caseLevel)
                .putString("model", detectedModel.isEmpty()
                        ? s(R.string.app_name) : detectedModel)
                .apply();
        if (historyChart != null) historyChart.setSamples(samples);
        if (historyEmpty != null) {
            historyEmpty.setVisibility(samples.size() < 2 ? View.VISIBLE : View.GONE);
        }
        BatteryWidget.refresh(this);
    }

    // Permissions
    private String[] neededPermissions() {
        if (Build.VERSION.SDK_INT >= 31) {
            return new String[]{Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN};
        }
        return new String[]{Manifest.permission.ACCESS_FINE_LOCATION};
    }

    private boolean hasPermissions() {
        // Android 5 and older: permissions are granted at install time.
        if (Build.VERSION.SDK_INT < 23) return true;
        for (String p : neededPermissions()) {
            if (checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) return false;
        }
        return true;
    }

    private void requestNeededPermissions() {
        if (Build.VERSION.SDK_INT < 23) { onPermissionsReady(); return; }
        setStatus(s(R.string.perm_needed));
        requestPermissions(neededPermissions(), REQ_PERMISSIONS);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        super.onRequestPermissionsResult(code, perms, results);
        if (code == REQ_PERMISSIONS) {
            if (hasPermissions()) onPermissionsReady();
            else setStatus(s(R.string.perm_denied));
        }
    }

    @SuppressLint("MissingPermission")
    private void onPermissionsReady() {
        if (!adapter.isEnabled()) {
            setStatus(s(R.string.bt_off));
            try {
                startActivity(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE));
            } catch (Exception e) {
                log("درخواست روشن‌کردن بلوتوث ناموفق: " + e.getMessage());
            }
            return;
        }
        refreshBondedList(true);
    }

    // Devices
    @SuppressLint("MissingPermission")
    private void refreshBondedList(boolean autoConnect) {
        deviceList.removeAllViews();
        Set<BluetoothDevice> bonded = adapter.getBondedDevices();
        BluetoothDevice freebuds = null;
        if (bonded != null) {
            for (BluetoothDevice d : bonded) {
                String name = safeName(d);
                boolean isBuds = ModelSupport.isFreeBuds(name);
                addDeviceRow(d, name + "  (" + s(R.string.paired_suffix) + ")");
                if (isBuds && freebuds == null) freebuds = d;
            }
        }
        if (freebuds != null) {
            select(freebuds);
            if (autoConnect && !suppressAutoConnect
                    && spp.getState() == ConnState.IDLE) {
                setStatus(s(R.string.found_auto));
                connectSelected();
            } else if (spp.getState() == ConnState.IDLE) {
                setStatus(s(R.string.ready_connect));
            }
        } else {
            setStatus(s(R.string.not_paired_found));
        }
    }

    private void addDeviceRow(final BluetoothDevice d, String label) {
        if (deviceList.getChildCount() > 0) deviceList.addView(separator());
        LinearLayout row = listRow(label, INK, false);
        row.addView(text(chevron(), 20, Color.parseColor("#C7C7CC"), false));
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                select(d);
                if (d.getBondState() == BluetoothDevice.BOND_BONDED) connectSelected();
                else pair(d);
            }
        });
        deviceList.addView(row);
    }

    @SuppressLint("MissingPermission")
    private void select(BluetoothDevice d) {
        // Never retarget the model/settings to another device while a
        // connection to the current one is live or in progress.
        if (spp != null && spp.getState() != ConnState.IDLE
                && selected != null
                && !selected.getAddress().equals(d.getAddress())) {
            toast(s(R.string.current_state, stateLabel(spp.getState())));
            return;
        }
        selected = d;
        detectedModel = safeName(d);
        if (titleText != null && ModelSupport.isFreeBuds(detectedModel)) {
            titleText.setText(detectedModel);
        }
        updateModelNote();
        rebuildDynamicSettings();
        deviceText.setText(s(R.string.selected_device, safeName(d), bondLabel(d.getBondState())));
    }

    private String bondLabel(int state) {
        if (state == BluetoothDevice.BOND_BONDED) return s(R.string.bonded);
        if (state == BluetoothDevice.BOND_BONDING) return s(R.string.bonding);
        return s(R.string.not_bonded);
    }

    private void updateModelNote() {
        if (modelNote == null) return;
        if (ModelSupport.isUntestedFreeBuds(detectedModel)) {
            modelNote.setText(s(R.string.untested_model, detectedModel));
            modelNote.setVisibility(View.VISIBLE);
        } else {
            modelNote.setVisibility(View.GONE);
        }
    }

    @SuppressLint("MissingPermission")
    private String safeName(BluetoothDevice d) {
        try {
            // Bluetooth names are untrusted: strip control/Bidi chars
            // and cap the length before showing or matching them.
            String n = Privacy.sanitizeText(d.getName(), 64);
            return n.isEmpty() ? d.getAddress() : n;
        } catch (SecurityException e) {
            return d.getAddress();
        }
    }

    @SuppressLint("MissingPermission")
    private void startScan() {
        if (!hasPermissions()) { requestNeededPermissions(); return; }
        foundDevices.clear();
        deviceList.removeAllViews();
        TextView searching = text(s(R.string.searching), 14, MUTED, false);
        searching.setPadding(dp(16), dp(13), dp(16), dp(13));
        deviceList.addView(searching);
        if (adapter.isDiscovering()) adapter.cancelDiscovery();
        boolean started = adapter.startDiscovery();
        log("شروع جست‌وجو: " + started);
        if (!started) setStatus(s(R.string.scan_failed));
    }

    @SuppressLint("MissingPermission")
    private void pair(BluetoothDevice d) {
        suppressAutoConnect = false;
        select(d);
        if (adapter.isDiscovering()) adapter.cancelDiscovery();
        setStatus(s(R.string.pairing, safeName(d)));
        log("درخواست Pair داخل اپ ثبت شد");
        pairingInitiatedAddress = d.getAddress();
        boolean ok = d.createBond();
        if (!ok) {
            pairingInitiatedAddress = null;
            setStatus(s(R.string.pair_failed));
        }
    }

    @SuppressLint("MissingPermission")
    private void connectSelected() {
        if (selected == null) {
            toast(s(R.string.select_first));
            return;
        }
        if (spp.getState() != ConnState.IDLE) {
            toast(s(R.string.current_state, stateLabel(spp.getState())));
            return;
        }
        if (!hasPermissions()) { requestNeededPermissions(); return; }
        if (selected.getBondState() != BluetoothDevice.BOND_BONDED) {
            // SPP only ever connects to bonded devices; pair first
            // (in-app, so the bond receiver may auto-connect after).
            if (selected.getBondState() == BluetoothDevice.BOND_BONDING) {
                setStatus(s(R.string.bonding));
            } else {
                log("اتصال مستقیم رد شد؛ دستگاه Pair نشده، Pair داخل اپ شروع می‌شود");
                pair(selected);
            }
            return;
        }
        if (adapter != null && adapter.isDiscovering()) adapter.cancelDiscovery();
        hideHint();
        setStatus(s(R.string.connecting_to, safeName(selected)));
        spp.connect(selected);
        updatePowerButton();
    }

    private void showHint(String s) {
        hintText.setText(s);
        hintText.setVisibility(View.VISIBLE);
        if (btSettingsBtn != null) btSettingsBtn.setVisibility(View.VISIBLE);
    }

    private void hideHint() {
        hintText.setVisibility(View.GONE);
        if (btSettingsBtn != null) btSettingsBtn.setVisibility(View.GONE);
    }

    private void openBluetoothSettings() {
        try {
            startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS));
        } catch (Exception e) {
            log("باز کردن تنظیمات بلوتوث ناموفق: " + e.getMessage());
            toast(s(R.string.bt_settings_failed));
        }
    }

    private void confirmUnpair() {
        if (selected == null) { toast(s(R.string.select_first)); return; }
        new AlertDialog.Builder(this)
                .setTitle(s(R.string.unpair_title))
                .setMessage(s(R.string.unpair_msg, safeName(selected)))
                .setPositiveButton(s(R.string.yes_remove), new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) { unpair(); }
                })
                .setNegativeButton(s(R.string.no), null)
                .show();
    }

    private boolean tryRemoveBond() {
        if (selected == null) return false;
        try {
            Method m = selected.getClass().getMethod("removeBond");
            boolean ok = Boolean.TRUE.equals(m.invoke(selected));
            log("removeBond نتیجه: " + ok);
            return ok;
        } catch (Exception e) {
            log("removeBond خطا: " + e);
            return false;
        }
    }

    private void unpair() {
        suppressAutoConnect = true;
        spp.disconnect("Unpair");
        updatePowerButton();
        if (tryRemoveBond()) {
            setStatus(s(R.string.unpaired));
            ui.postDelayed(new Runnable() {
                @Override public void run() { refreshBondedList(false); }
            }, 1200);
        } else {
            // Android 14 blocks removeBond reflection for normal apps.
            showForgetDialog();
        }
    }

    /** removeBond is blocked on newer Android; send the user to BT settings. */
    private void showForgetDialog() {
        setStatus(s(R.string.forget_title));
        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle(s(R.string.forget_title))
.setMessage(s(R.string.forget_msg, safeName(selected)))
                .setPositiveButton(s(R.string.open_bt_settings), new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
openBluetoothSettings();
                    }
                })
                .setNegativeButton(s(R.string.close), null);
        b.show();
    }

    // SPP callbacks (state machine is source of truth)
    @Override public void onStateChanged(final ConnState state, final String reason) {
        ui.post(new Runnable() {
            @Override public void run() {
                log("رابط کاربری با وضعیت جدید همگام شد: " + state.labelFa());
                updatePowerButton();
                updateSettingsOverlay(true);
                if (state == ConnState.CONNECTED) {
                    hideHint();
                    setStatus(s(R.string.connected_reading));
                    requestBattery();
                    spp.send(Protocol.infoReadRequest(), "info");
                    log("Detected model: " + detectedModel + " -> "
                            + ModelSupport.detect(detectedModel));
                    requestFeatureStates();
                    startBatteryTimer();
                    if (Build.VERSION.SDK_INT >= 33
                            && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                                    != PackageManager.PERMISSION_GRANTED) {
                        requestPermissions(
                                new String[]{Manifest.permission.POST_NOTIFICATIONS}, 101);
                    }
                } else if (state == ConnState.IDLE) {
                    stopBatteryTimer();
                    cancelBatteryNotification();
                    if (reason.contains("برقرار نشد")) {
                        setStatus(s(R.string.connect_failed));
                        if (selected != null
                                && selected.getBondState() == BluetoothDevice.BOND_BONDED) {
showHint(s(R.string.repair_hint));
                        }
                    } else {
                        setStatus(s(R.string.disconnected));
                    }
                } else if (state == ConnState.DISCONNECTING) {
                    setStatus(s(R.string.disconnecting));
                }
            }
        });
    }

    private void manualDisconnect() {
        suppressAutoConnect = true;
        spp.disconnect("قطع دستی توسط کاربر");
        // SPP is only the control channel; also drop A2DP/HFP audio so the
        // earbuds really disconnect from this phone.
        profileConnectDisconnect(false);
    }

    /** Best-effort A2DP + Headset profile connect/disconnect via reflection. */
    @SuppressLint("MissingPermission")
    private void profileConnectDisconnect(final boolean connect) {
        if (selected == null || adapter == null) return;
        if (connect && selected.getBondState() != BluetoothDevice.BOND_BONDED) return;
        final BluetoothDevice device = selected;
        final int[] profiles = {BluetoothProfile.A2DP, BluetoothProfile.HEADSET};
        final String[] names = {"A2DP (صدا)", "Headset (مکالمه)"};
        for (int i = 0; i < profiles.length; i++) {
            final String name = names[i];
            adapter.getProfileProxy(this, new BluetoothProfile.ServiceListener() {
                @Override public void onServiceConnected(int profile, BluetoothProfile proxy) {
                    try {
                        Method m = proxy.getClass().getMethod(
                                connect ? "connect" : "disconnect", BluetoothDevice.class);
                        Object r = m.invoke(proxy, device);
                        log((connect ? "اتصال" : "قطع") + " پروفایل " + name
                                + " نتیجه: " + r);
                    } catch (Exception e) {
                        log((connect ? "اتصال" : "قطع") + " پروفایل " + name
                                + " ممکن نشد: " + e.getClass().getSimpleName()
                                + " (اندروید ممکن است مسدود کند؛ از تنظیمات بلوتوث هم می‌شود)");
                    } finally {
                        adapter.closeProfileProxy(profile, proxy);
                    }
                }
                @Override public void onServiceDisconnected(int profile) {}
            }, profiles[i]);
        }
    }

    // Battery auto-refresh every 20 s while connected + stale-link watchdog.
    // (Also refreshed on connect and on app open/resume; no manual button.)
    private final Runnable batteryTimer = new Runnable() {
        @Override public void run() {
            if (!connected()) return;
            long silentMs = System.currentTimeMillis() - spp.lastRxAt();
            if (silentMs > 90000) {
                log("۹۰ ثانیه هیچ پاسخی از هندزفری نیامد؛ اتصال مرده فرض می‌شود");
                spp.disconnect("بی‌پاسخی هندزفری (watchdog)");
                return;
            }
            requestBattery();
            ui.postDelayed(this, 20000);
        }
    };

    private void startBatteryTimer() {
        ui.removeCallbacks(batteryTimer);
        ui.postDelayed(batteryTimer, 20000);
    }

    private void stopBatteryTimer() {
        ui.removeCallbacks(batteryTimer);
    }

    // ---------- Dynamic per-model settings ----------
    /** Rebuild Settings sections for the detected model. */

    /**
     * Instagram-style full-page blur cover over the whole Settings page
     * until earbuds connect: heavy real blur on Android 12+, a strong
     * translucent veil below that (content unreadable either way).
     */
    private View buildSettingsOverlay() {
        LinearLayout ov = new LinearLayout(this);
        ov.setOrientation(LinearLayout.VERTICAL);
        ov.setGravity(Gravity.CENTER);
        ov.setPadding(dp(28), dp(28), dp(28), dp(28));
        ov.setLayoutDirection(fa ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        boolean realBlur = Build.VERSION.SDK_INT >= 31;
        GradientDrawable bg = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                dark ? new int[]{Color.argb(realBlur ? 110 : 238, 28, 28, 30),
                                 Color.argb(realBlur ? 150 : 245, 0, 0, 0)}
                     : new int[]{Color.argb(realBlur ? 105 : 238, 255, 255, 255),
                                 Color.argb(realBlur ? 145 : 245, 242, 242, 247)});
        ov.setBackground(bg);
        // Consume taps so covered items cannot be pressed.
        ov.setClickable(true);
        ov.setFocusable(true);
        BudsIllustrationView art = new BudsIllustrationView(this);
        art.setLayoutParams(new LinearLayout.LayoutParams(dp(150), dp(120)));
        ov.addView(art);
        TextView title = text(s(R.string.connect_earbuds_title), 19, INK, true);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, dp(10), 0, 0);
        ov.addView(title);
        TextView sub = text(s(R.string.connect_earbuds_sub), 13, MUTED, false);
        sub.setGravity(Gravity.CENTER);
        sub.setPadding(0, dp(6), 0, 0);
        ov.addView(sub);
        Button connect = new Button(this);
        connect.setAllCaps(false);
        connect.setTypeface(fontBold);
        connect.setTextSize(16);
        connect.setTextColor(Color.WHITE);
        connect.setText(s(R.string.connect_buds));
        GradientDrawable btnBg = new GradientDrawable();
        btnBg.setColor(BLUE);
        btnBg.setCornerRadius(dp(25));
        connect.setBackground(btnBg);
        LinearLayout.LayoutParams btnLp = new LinearLayout.LayoutParams(dp(220), dp(50));
        btnLp.topMargin = dp(20);
        connect.setLayoutParams(btnLp);
        connect.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                suppressAutoConnect = false;
                connectSelected();
                profileConnectDisconnect(true);
            }
        });
        ov.addView(connect);
        return ov;
    }

    private void updateSettingsOverlay(boolean animate) {
        if (settingsOverlay == null) return;
        boolean show = !connected();
        // Heavy real blur of the whole settings page on Android 12+;
        // the strong translucent veil covers older versions.
        if (Build.VERSION.SDK_INT >= 31 && settingsContent != null) {
            settingsContent.setRenderEffect(show
                    ? android.graphics.RenderEffect.createBlurEffect(
                            dp(32), dp(32), android.graphics.Shader.TileMode.CLAMP)
                    : null);
        }
        if (show) {
            settingsOverlay.animate().cancel();
            settingsOverlay.setVisibility(View.VISIBLE);
            if (animate) {
                settingsOverlay.setAlpha(0f);
                settingsOverlay.animate().alpha(1f).setDuration(300).start();
            } else {
                settingsOverlay.setAlpha(1f);
            }
        } else if (settingsOverlay.getVisibility() == View.VISIBLE) {
            if (animate) {
                settingsOverlay.animate().cancel();
                settingsOverlay.animate().alpha(0f).setDuration(350)
                        .withEndAction(new Runnable() {
                            @Override public void run() {
                                settingsOverlay.setVisibility(View.GONE);
                                settingsOverlay.setAlpha(1f);
                            }
                        }).start();
            } else {
                settingsOverlay.setVisibility(View.GONE);
            }
        }
    }

    private void rebuildDynamicSettings() {
        if (dynamicSettings == null) return;
        dynamicSettings.removeAllViews();
        eqChecks.clear(); eqCheckIds.clear();
        gestureValueViews.clear(); toggleChecks.clear(); ancChecks.clear();
        ModelSupport.Features f = features();

        TextView note = text(detectedModel == null || detectedModel.isEmpty()
                ? s(R.string.connect_first_features)
                : s(R.string.detected_model, ModelSupport.displayName(
                        ModelSupport.detect(detectedModel))), 13, MUTED, false);
        note.setPadding(dp(16), dp(8), dp(16), 0);
        dynamicSettings.addView(note);

        if (f.anc) {
            dynamicSettings.addView(sectionLabel(s(R.string.noise_control)));
            LinearLayout ancCard = card(); ancCard.setPadding(0, 0, 0, 0);
            addAncRow(ancCard, s(R.string.anc_off), "off", false);
            if (f.ancLevels) {
                addAncRow(ancCard, s(R.string.anc_comfort), "comfort", true);
                addAncRow(ancCard, s(R.string.anc_general), "general", true);
                addAncRow(ancCard, s(R.string.anc_ultra), "ultra", true);
            } else {
                addAncRow(ancCard, s(R.string.anc_on), "general", true);
            }
            if (f.dynamicAnc) addAncRow(ancCard, s(R.string.anc_dynamic), "dynamic", true);
            addAncRow(ancCard, s(R.string.anc_awareness), "awareness", true);
            if (f.voiceBoost) addAncRow(ancCard, s(R.string.anc_voice_boost), "voice", true);
            dynamicSettings.addView(ancCard);
            updateAncViews();
        }

        if (f.eqPresets || f.eqCustom) {
            dynamicSettings.addView(sectionLabel(s(R.string.equalizer)));
            LinearLayout eqCard = card(); eqCard.setPadding(0, 0, 0, 0);
            eqRow = new LinearLayout(this);
            eqRow.setOrientation(LinearLayout.VERTICAL);
            for (int i = 0; i < Protocol.EQ_PRESET_IDS.length; i++) {
                final int presetId = Protocol.EQ_PRESET_IDS[i];
                if (i > 0) eqRow.addView(separator());
                LinearLayout row = listRow(fa ? Protocol.EQ_PRESET_NAMES[i]
                        : Protocol.EQ_PRESET_NAMES_EN[i], INK, false);
                TextView check = text("✓", 17, BLUE, true);
                check.setVisibility(View.INVISIBLE);
                row.addView(check);
                eqChecks.add(check); eqCheckIds.add(presetId);
                row.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { setEq(presetId); }
                });
                eqRow.addView(row);
            }
            if (f.eqCustom) {
                for (int i = 0; i < Protocol.EXTRA_EQ_BANDS.length; i++) {
                    final int idx = i;
                    eqRow.addView(separator());
                    LinearLayout row = listRow(fa ? Protocol.EXTRA_EQ_NAMES[i]
                            : Protocol.EXTRA_EQ_NAMES_EN[i], INK, false);
                    row.setOnClickListener(new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            if (!connected()) { toast(s(R.string.not_connected)); return; }
                            if (spp.send(Protocol.eqCustomSetRequest(100 + idx,
                                    Protocol.EXTRA_EQ_NAMES_EN[idx],
                                    Protocol.EXTRA_EQ_BANDS[idx]), "eq-extra")) {
                                toast(s(R.string.custom_eq_applied));
                            }
                        }
                    });
                    eqRow.addView(row);
                }
            }
            eqCard.addView(eqRow);
            dynamicSettings.addView(eqCard);
            updateEqButtons();
        }

        if (f.eqCustom) {
            dynamicSettings.addView(sectionLabel(s(R.string.custom_eq)));
            LinearLayout customCard = card();
            for (int i = 0; i < 10; i++) {
                final int band = i;
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                TextView lbl = text(String.valueOf(i + 1), 13, MUTED, false);
                lbl.setLayoutParams(new LinearLayout.LayoutParams(dp(28), -2));
                row.addView(lbl);
                SeekBar bar = new SeekBar(this);
                bar.setMax(120);
                bar.setProgress(customBands[i] + 60);
                bar.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
                bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                    @Override public void onProgressChanged(SeekBar sb, int p, boolean user) {
                        customBands[band] = p - 60;
                    }
                    @Override public void onStartTrackingTouch(SeekBar sb) {}
                    @Override public void onStopTrackingTouch(SeekBar sb) {}
                });
                row.addView(bar);
                customCard.addView(row);
            }
            View apply = actionRow(customCard, s(R.string.custom_eq_apply), BLUE, true);
            apply.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (!connected()) { toast(s(R.string.not_connected)); return; }
                    if (spp.send(Protocol.eqCustomSetRequest(102, "Custom", customBands),
                            "eq-custom")) {
                        toast(s(R.string.custom_eq_applied));
                    }
                }
            });
            View savePreset = actionRow(customCard,
                    s(R.string.eq_preset_save), BLUE, true);
            savePreset.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { promptSaveEqPreset(); }
            });
            java.util.List<CustomEqPresets.Preset> saved = loadEqPresets();
            if (!saved.isEmpty()) {
                TextView presetHint = text(s(R.string.eq_preset_hint),
                        12, MUTED, false);
                presetHint.setPadding(dp(16), dp(10), dp(16), dp(2));
                customCard.addView(presetHint);
                for (final CustomEqPresets.Preset preset : saved) {
                    View row = actionRow(customCard, preset.name, INK, true);
                    row.setOnClickListener(new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            applyEqPreset(preset);
                        }
                    });
                    row.setOnLongClickListener(new View.OnLongClickListener() {
                        @Override public boolean onLongClick(View v) {
                            confirmDeleteEqPreset(preset);
                            return true;
                        }
                    });
                }
            }
            dynamicSettings.addView(customCard);
        }

        boolean anyGesture = f.doubleTap || f.tripleTap || f.longTap || f.swipe || f.pinch;
        if (anyGesture || f.lowLatency) {
            dynamicSettings.addView(sectionLabel(s(R.string.gestures_sound)));
            LinearLayout gCard = card(); gCard.setPadding(0, 0, 0, 0);
            if (f.doubleTap) {
                addGestureRow(gCard, s(R.string.double_left), "double_left",
                        Protocol.CMD_DOUBLE_TAP_WRITE, 1, true);
                addGestureRow(gCard, s(R.string.double_right), "double_right",
                        Protocol.CMD_DOUBLE_TAP_WRITE, 2, true);
            }
            if (f.tripleTap) {
                addGestureRow(gCard, s(R.string.triple_left), "triple_left",
                        Protocol.CMD_TRIPLE_TAP_WRITE, 1, true);
                addGestureRow(gCard, s(R.string.triple_right), "triple_right",
                        Protocol.CMD_TRIPLE_TAP_WRITE, 2, true);
            }
            if (f.longTap) {
                addGestureRow(gCard, s(R.string.long_left), "long_left",
                        Protocol.CMD_LONG_TAP_WRITE_BASE, 1, true);
                addGestureRow(gCard, s(R.string.long_right), "long_right",
                        Protocol.CMD_LONG_TAP_WRITE_BASE, 2, true);
            }
            if (f.swipe) {
                addGestureRow(gCard, s(R.string.swipe_up), "swipe_left",
                        Protocol.CMD_SWIPE_WRITE, 1, true);
            }
            if (f.pinch) {
                for (int slot = 0; slot < 3; slot++) {
                    final int sl = slot;
                    if (gCard.getChildCount() > 0) gCard.addView(separator());
                    LinearLayout row = listRow(s(R.string.pinch_slot, slot + 1), INK, false);
                    TextView check = text("✓", 17, BLUE, true);
                    check.setVisibility(Boolean.TRUE.equals(
                            toggleStates.get("pinch" + slot)) ? View.VISIBLE : View.INVISIBLE);
                    row.addView(check);
                    toggleChecks.put("pinch" + slot, check);
                    row.setOnClickListener(new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            if (!connected()) { toast(s(R.string.not_connected)); return; }
                            boolean target = !Boolean.TRUE.equals(
                                    toggleStates.get("pinch" + sl));
                            if (spp.send(Protocol.pinchSetRequest(sl, target), "pinch")) {
                                toggleStates.put("pinch" + sl, target);
                                updateToggleViews();
                                toast(s(R.string.feature_set));
                            }
                        }
                    });
                    gCard.addView(row);
                }
            }
            if (f.lowLatency) {
                LinearLayout llRow = listRow(s(R.string.low_latency), INK, false);
                lowLatencyCheck = text("✓", 17, BLUE, true);
                lowLatencyCheck.setVisibility(View.INVISIBLE);
                llRow.addView(lowLatencyCheck);
                llRow.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { toggleLowLatency(); }
                });
                if (gCard.getChildCount() > 0) gCard.addView(separator());
                gCard.addView(llRow);
                updateLowLatencyView();
            }
            dynamicSettings.addView(gCard);
            updateGestureViews();
        }

        boolean anyMore = f.wearDetection || f.dualConnect || f.findEarbuds
                || f.soundQuality || f.spatialAudio;
        if (anyMore) {
            dynamicSettings.addView(sectionLabel(s(R.string.more_features)));
            LinearLayout mCard = card(); mCard.setPadding(0, 0, 0, 0);
            if (f.wearDetection) addToggleRow(mCard, s(R.string.wear_detection), "wear",
                    Protocol.CMD_AUTO_PAUSE_WRITE, Protocol.CMD_AUTO_PAUSE_READ);
            if (f.dualConnect) addToggleRow(mCard, s(R.string.dual_connect), "dual",
                    Protocol.CMD_DUAL_CONNECT_WRITE, Protocol.CMD_DUAL_CONNECT_READ);
            if (f.soundQuality) addSpecialToggleRow(mCard, s(R.string.sound_quality), "sqp");
            if (f.spatialAudio) addSpecialToggleRow(mCard, s(R.string.spatial_audio), "spatial");
            if (f.findEarbuds) {
                View find = actionRow(mCard, s(R.string.find_earbuds), BLUE,
                        mCard.getChildCount() > 0);
                find.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        if (!connected()) { toast(s(R.string.not_connected)); return; }
                        boolean ok = spp.send(Protocol.findEarbudsRequest(0), "find-left");
                        ok = spp.send(Protocol.findEarbudsRequest(1), "find-right") || ok;
                        if (ok) toast(s(R.string.find_sent));
                    }
                });
                View findStop = actionRow(mCard, s(R.string.find_stop), BLUE, true);
                findStop.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        if (!connected()) { toast(s(R.string.not_connected)); return; }
                        boolean ok = spp.send(Protocol.findEarbudsStopRequest(0),
                                "find-stop-left");
                        ok = spp.send(Protocol.findEarbudsStopRequest(1),
                                "find-stop-right") || ok;
                        if (ok) toast(s(R.string.find_stop_sent));
                    }
                });
                ModelSupport.Model model = ModelSupport.detect(detectedModel);
                if (model != ModelSupport.Model.BUDS6I
                        && model != ModelSupport.Model.BUDS7I) {
                    // Ring is documented only for 6i/7i; be honest that
                    // other models may simply ignore the command.
                    TextView findNote = text(s(R.string.find_untested),
                            12, MUTED, false);
                    findNote.setPadding(dp(16), dp(8), dp(16), dp(12));
                    mCard.addView(findNote);
                }
            }
            if (mCard.getChildCount() > 0) dynamicSettings.addView(mCard);
            updateToggleViews();
        }
    }

    // Named custom-EQ presets: stored only in private preferences.
    private java.util.List<CustomEqPresets.Preset> loadEqPresets() {
        return CustomEqPresets.decode(getSharedPreferences(
                BatteryWidget.PREFS, MODE_PRIVATE).getString("eq_presets", ""));
    }

    private void storeEqPresets(java.util.List<CustomEqPresets.Preset> presets) {
        getSharedPreferences(BatteryWidget.PREFS, MODE_PRIVATE).edit()
                .putString("eq_presets", CustomEqPresets.encode(presets)).apply();
    }

    private void promptSaveEqPreset() {
        final EditText input = new EditText(this);
        input.setHint(s(R.string.eq_preset_name_hint));
        input.setSingleLine(true);
        new AlertDialog.Builder(this)
                .setTitle(s(R.string.eq_preset_save))
                .setView(input)
                .setPositiveButton(s(R.string.eq_preset_save_btn),
                        new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface d, int w) {
                                String name = CustomEqPresets.sanitizeName(
                                        input.getText().toString());
                                if (name.isEmpty()) {
                                    toast(s(R.string.eq_preset_name_needed));
                                    return;
                                }
                                java.util.List<CustomEqPresets.Preset> presets =
                                        loadEqPresets();
                                boolean exists = false;
                                for (CustomEqPresets.Preset p : presets) {
                                    if (p.name.equalsIgnoreCase(name)) exists = true;
                                }
                                if (!exists && presets.size()
                                        >= CustomEqPresets.MAX_PRESETS) {
                                    toast(s(R.string.eq_preset_limit));
                                    return;
                                }
                                storeEqPresets(CustomEqPresets.upsert(presets,
                                        new CustomEqPresets.Preset(name,
                                                customBands.clone())));
                                toast(s(R.string.eq_preset_saved, name));
                                rebuildDynamicSettings();
                            }
                        })
                .setNegativeButton(s(R.string.close), null)
                .show();
    }

    private void applyEqPreset(CustomEqPresets.Preset preset) {
        int[] bands = CustomEqPresets.clampBands(preset.bands);
        System.arraycopy(bands, 0, customBands, 0, customBands.length);
        rebuildDynamicSettings();
        if (!connected()) { toast(s(R.string.not_connected)); return; }
        // Local presets share one device slot (103); the named list
        // itself stays on the phone, so nothing is lost on the device.
        if (spp.send(Protocol.eqCustomSetRequest(103, preset.name, bands),
                "eq-preset")) {
            toast(s(R.string.custom_eq_applied));
        }
    }

    private void confirmDeleteEqPreset(final CustomEqPresets.Preset preset) {
        new AlertDialog.Builder(this)
                .setTitle(s(R.string.eq_preset_delete_title, preset.name))
                .setPositiveButton(s(R.string.yes_remove),
                        new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface d, int w) {
                                storeEqPresets(CustomEqPresets.remove(
                                        loadEqPresets(), preset.name));
                                toast(s(R.string.eq_preset_deleted, preset.name));
                                rebuildDynamicSettings();
                            }
                        })
                .setNegativeButton(s(R.string.no), null)
                .show();
    }

    private void addAncRow(LinearLayout card, String title, final String mode,
                           boolean withSeparator) {
        if (withSeparator && card.getChildCount() > 0) card.addView(separator());
        LinearLayout row = listRow(title, INK, false);
        TextView check = text("✓", 17, BLUE, true);
        check.setVisibility(View.INVISIBLE);
        row.addView(check);
        ancChecks.put(mode, check);
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { setAnc(mode); }
        });
        card.addView(row);
    }

    private void setAnc(String mode) {
        if (!connected()) { toast(s(R.string.not_connected)); return; }
        if (spp.send(Protocol.ancSetRequest(mode), "anc-" + mode)) {
            ancMode = mode;
            updateAncViews();
            toast(s(R.string.feature_set));
            ui.postDelayed(new Runnable() {
                @Override public void run() {
                    spp.send(Protocol.ancReadRequest(), "anc-reread");
                }
            }, 600);
        }
    }

    private void updateAncViews() {
        for (Map.Entry<String, TextView> e : ancChecks.entrySet()) {
            e.getValue().setVisibility(e.getKey().equals(ancMode)
                    ? View.VISIBLE : View.INVISIBLE);
        }
    }

    private void addToggleRow(LinearLayout card, String title, final String key,
                              final int writeCmd, final int readCmd) {
        if (card.getChildCount() > 0) card.addView(separator());
        LinearLayout row = listRow(title, INK, false);
        TextView check = text("✓", 17, BLUE, true);
        check.setVisibility(View.INVISIBLE);
        row.addView(check);
        toggleChecks.put(key, check);
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (!connected()) { toast(s(R.string.not_connected)); return; }
                boolean target = !Boolean.TRUE.equals(toggleStates.get(key));
                if (spp.send(Protocol.toggleSetRequest(writeCmd, target), key + "-set")) {
                    toggleStates.put(key, target);
                    updateToggleViews();
                    toast(s(R.string.feature_set));
                    ui.postDelayed(new Runnable() {
                        @Override public void run() {
                            spp.send(Protocol.toggleReadRequest(readCmd), key + "-reread");
                        }
                    }, 600);
                }
            }
        });
        card.addView(row);
    }

    /** Toggles with non-generic framing: sound-quality, spatial. */
    private void addSpecialToggleRow(LinearLayout card, String title, final String key) {
        if (card.getChildCount() > 0) card.addView(separator());
        LinearLayout row = listRow(title, INK, false);
        TextView check = text("✓", 17, BLUE, true);
        check.setVisibility(View.INVISIBLE);
        row.addView(check);
        toggleChecks.put(key, check);
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (!connected()) { toast(s(R.string.not_connected)); return; }
                boolean target = !Boolean.TRUE.equals(toggleStates.get(key));
                byte[] frame = "sqp".equals(key)
                        ? Protocol.sqpSetRequest(target)
                        : Protocol.spatialSetRequest(target);
                if (spp.send(frame, key + "-set")) {
                    toggleStates.put(key, target);
                    updateToggleViews();
                    toast(s(R.string.feature_set));
                }
            }
        });
        card.addView(row);
    }

    private void updateToggleViews() {
        for (Map.Entry<String, TextView> e : toggleChecks.entrySet()) {
            e.getValue().setVisibility(Boolean.TRUE.equals(toggleStates.get(e.getKey()))
                    ? View.VISIBLE : View.INVISIBLE);
        }
    }

    private void chooseSwipeAction(String title, final String key) {
        if (!connected()) { toast(s(R.string.not_connected)); return; }
        final String[] items = {s(R.string.anc_off), s(R.string.swipe_volume)};
        Integer cur = gestureValues.get(key);
        int checked = cur == null ? -1 : (cur == 0 ? 1 : 0);
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setSingleChoiceItems(items, checked,
                        new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface d, int which) {
                                int code = which == 1 ? 0 : -1;
                                // Swipe write: p1 = p2 = value
                                byte[] frame = Protocol.buildFrame(Protocol.CMD_SWIPE_WRITE,
                                        1, new byte[]{(byte) code},
                                        2, new byte[]{(byte) code});
                                if (spp.send(frame, "swipe-set")) {
                                    gestureValues.put(key, code);
                                    updateGestureViews();
                                    toast(s(R.string.gesture_set));
                                }
                                d.dismiss();
                            }
                        })
                .setNegativeButton(s(R.string.close), null)
                .show();
    }

    /** Read current state of every feature this model has. */
    private void requestFeatureStates() {
        if (!connected()) return;
        ModelSupport.Features f = features();
        if (f.eqPresets || f.eqCustom) requestEq();
        if (f.doubleTap) spp.send(Protocol.gestureReadRequest(
                Protocol.CMD_DOUBLE_TAP_READ), "double-tap-read");
        if (f.tripleTap) spp.send(Protocol.gestureReadRequest(
                Protocol.CMD_TRIPLE_TAP_READ), "triple-tap-read");
        if (f.longTap) spp.send(Protocol.gestureReadRequest(
                Protocol.CMD_LONG_TAP_READ_BASE), "long-tap-read");
        if (f.swipe) spp.send(Protocol.gestureReadRequest(
                Protocol.CMD_SWIPE_READ), "swipe-read");
        if (f.lowLatency) spp.send(Protocol.lowLatencyReadRequest(), "low-latency-read");
        if (f.wearDetection) spp.send(Protocol.toggleReadRequest(
                Protocol.CMD_AUTO_PAUSE_READ), "wear-read");
        if (f.dualConnect) spp.send(Protocol.toggleReadRequest(
                Protocol.CMD_DUAL_CONNECT_READ), "dual-read");
        if (f.anc) spp.send(Protocol.ancReadRequest(), "anc-read");
        if (f.soundQuality) spp.send(Protocol.sqpReadRequest(), "sqp-read");
        if (f.spatialAudio) spp.send(Protocol.spatialReadRequest(), "spatial-read");
    }

    // Gestures / low latency
    private void addGestureRow(LinearLayout card, String title, final String key,
                               final int writeCmd, final int paramType,
                               boolean withSeparator) {
        int readCmd = writeCmd == Protocol.CMD_DOUBLE_TAP_WRITE ? Protocol.CMD_DOUBLE_TAP_READ
                : writeCmd == Protocol.CMD_TRIPLE_TAP_WRITE ? Protocol.CMD_TRIPLE_TAP_READ
                : writeCmd == Protocol.CMD_SWIPE_WRITE ? Protocol.CMD_SWIPE_READ
                : Protocol.CMD_LONG_TAP_READ_BASE;
        addGestureRow(card, title, key, writeCmd, readCmd, paramType, withSeparator);
    }

    private void addGestureRow(LinearLayout card, String title, final String key,
                               final int writeCmd, final int readCmd,
                               final int paramType, boolean withSeparator) {
        if (withSeparator && card.getChildCount() > 0) card.addView(separator());
        LinearLayout row = listRow(title, INK, false);
        TextView value = text("—", 14, MUTED, false);
        row.addView(value);
        row.addView(text(" " + chevron(), 20, Color.parseColor("#C7C7CC"), false));
        gestureValueViews.put(key, value);
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                chooseGestureAction(title, key, writeCmd, readCmd, paramType);
            }
        });
        card.addView(row);
    }

    private void chooseGestureAction(String title, final String key,
                                     final int writeCmd, final int readCmd,
                                     final int paramType) {
        if (!connected()) { toast(s(R.string.not_connected)); return; }
        if (!connected()) { toast(s(R.string.not_connected)); return; }
        if (key.startsWith("swipe")) { chooseSwipeAction(title, key); return; }
        int cur = gestureValues.containsKey(key) ? gestureValues.get(key) : Integer.MIN_VALUE;
        int checked = -1;
        for (int i = 0; i < Protocol.TAP_ACTION_CODES.length; i++) {
            if (Protocol.TAP_ACTION_CODES[i] == cur) checked = i;
        }
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setSingleChoiceItems(fa ? Protocol.TAP_ACTION_NAMES : Protocol.TAP_ACTION_NAMES_EN, checked,
                        new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface d, int which) {
                                int code = Protocol.TAP_ACTION_CODES[which];
                                if (spp.send(Protocol.gestureSetRequest(writeCmd, paramType, code),
                                        key + "-set")) {
                                    gestureValues.put(key, code);
                                    updateGestureViews();
                                    toast(s(R.string.gesture_set));
                                    ui.postDelayed(new Runnable() {
                                        @Override public void run() {
                                            spp.send(Protocol.gestureReadRequest(readCmd),
                                                    key + "-reread");
                                        }
                                    }, 600);
                                }
                                d.dismiss();
                            }
                        })
                .setNegativeButton(s(R.string.close), null)
                .show();
    }

    private void updateGestureViews() {
        for (Map.Entry<String, TextView> e : gestureValueViews.entrySet()) {
            Integer v = gestureValues.get(e.getKey());
            if (v == null) e.getValue().setText("—");
            else if (e.getKey().startsWith("swipe"))
                e.getValue().setText(v == 0 ? s(R.string.swipe_volume) : s(R.string.anc_off));
            else e.getValue().setText(Protocol.tapActionName(v, fa));
        }
    }

    private void toggleLowLatency() {
        if (!connected()) { toast(s(R.string.not_connected)); return; }
        if (!connected()) { toast(s(R.string.not_connected)); return; }
        boolean target = !lowLatencyOn;
        if (spp.send(Protocol.lowLatencySetRequest(target), "low-latency-set")) {
            lowLatencyOn = target;
            updateLowLatencyView();
            toast(target ? s(R.string.ll_on) : s(R.string.ll_off));
            ui.postDelayed(new Runnable() {
                @Override public void run() {
                    spp.send(Protocol.lowLatencyReadRequest(), "low-latency-reread");
                }
            }, 800);
        }
    }

    private void updateLowLatencyView() {
        if (lowLatencyCheck != null) {
            lowLatencyCheck.setVisibility(lowLatencyOn ? View.VISIBLE : View.INVISIBLE);
        }
    }

    // Battery notification
    private void showBatteryNotification(int left, int right, int caseLevel) {
        try {
            NotificationManager nm =
                    (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm == null) return;
            if (Build.VERSION.SDK_INT >= 33
                    && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                            != PackageManager.PERMISSION_GRANTED) {
                return;
            }
            if (Build.VERSION.SDK_INT >= 26) {
                nm.createNotificationChannel(new NotificationChannel(
                        "battery", s(R.string.battery_channel), NotificationManager.IMPORTANCE_LOW));
            }
            Notification.Builder b = Build.VERSION.SDK_INT >= 26
                    ? new Notification.Builder(this, "battery")
                    : new Notification.Builder(this);
            b.setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
                    .setContentTitle(s(R.string.connected_title, detectedModel.isEmpty() ? s(R.string.app_name) : detectedModel))
.setContentText(s(R.string.battery_line, pct(left), pct(right), pct(caseLevel)))
                    .setOngoing(true);
            nm.notify(42, b.build());
        } catch (Exception e) {
            log("نمایش اعلان شارژ ناموفق: " + e.getMessage());
        }
    }

    private String pct(int v) { return v < 0 || v > 100 ? "—" : v + pctSign(); }

    private void cancelBatteryNotification() {
        try {
            NotificationManager nm =
                    (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm != null) nm.cancel(42);
        } catch (Exception ignored) {}
    }

    @Override public void onFrame(final Protocol.Frame frame) {
        ui.post(new Runnable() {
            @Override public void run() { handleFrame(frame); }
        });
    }

    @Override public void onLog(final String line) {
        ui.post(new Runnable() {
            @Override public void run() { log(line); }
        });
    }

    private void handleFrame(Protocol.Frame f) {
        if (f.command == Protocol.CMD_BATTERY_READ || f.command == Protocol.CMD_BATTERY_NOTIFY) {
            Protocol.Battery b = Protocol.parseBattery(f);
            if (b.hasData()) {
                setBattery(leftPct, leftBar, b.left, b.chargingLeft);
                setBattery(rightPct, rightBar, b.right, b.chargingRight);
                setBattery(casePct, caseBar, b.caseLevel, b.chargingCase);
                chargingText.setText(b.charging ? s(R.string.charging_status) : "");
                setStatus(s(R.string.connected_updated));
                showBatteryNotification(b.left, b.right, b.caseLevel);
                recordBattery(b.left, b.right, b.caseLevel);
                checkLowBattery(b);
            } else {
                log("پاسخ باتری خالی بود");
            }
        } else if (f.command == Protocol.CMD_EQ_READ) {
            int cur = Protocol.parseEqCurrent(f);
            if (cur >= 0) {
                currentEq = cur;
                updateEqButtons();
                log("اکولایزر فعلی: " + cur);
            }
        } else if (f.command == Protocol.CMD_EQ_SET) {
            log("پاسخ تنظیم اکولایزر رسید");
            requestEq();
        } else if (f.command == Protocol.CMD_DOUBLE_TAP_READ
                || f.command == Protocol.CMD_TRIPLE_TAP_READ) {
            String prefix = f.command == Protocol.CMD_DOUBLE_TAP_READ ? "double" : "triple";
            int l = Protocol.parseGesture(f, 1);
            int r = Protocol.parseGesture(f, 2);
            if (l != Integer.MIN_VALUE) gestureValues.put(prefix + "_left", l);
            if (r != Integer.MIN_VALUE) gestureValues.put(prefix + "_right", r);
            updateGestureViews();
            log("حرکت لمسی " + prefix + ": چپ=" + l + " راست=" + r);
        } else if (f.command == Protocol.CMD_LOW_LATENCY) {
            int v = Protocol.parseLowLatency(f);
            if (v >= 0) {
                lowLatencyOn = v == 1;
                updateLowLatencyView();
                log("حالت تأخیر کم: " + (lowLatencyOn ? "روشن" : "خاموش"));
            }
        } else if (f.command == Protocol.CMD_AUTO_PAUSE_READ
                || f.command == Protocol.CMD_DUAL_CONNECT_READ) {
            String key = f.command == Protocol.CMD_AUTO_PAUSE_READ ? "wear" : "dual";
            int v = Protocol.parseToggle(f);
            if (v >= 0) { toggleStates.put(key, v == 1); updateToggleViews(); }
            log(key + " state: " + v);
        } else if (f.command == Protocol.CMD_SQP_READ) {
            int v = Protocol.parseSqp(f);
            if (v >= 0) { toggleStates.put("sqp", v == 1); updateToggleViews(); }
        } else if (f.command == Protocol.CMD_SPATIAL) {
            int v = Protocol.parseSpatial(f);
            if (v >= 0) { toggleStates.put("spatial", v != 0); updateToggleViews(); }
        } else if (f.command == Protocol.CMD_SWIPE_READ
                || f.command == Protocol.CMD_LONG_TAP_READ_BASE) {
            String prefix = f.command == Protocol.CMD_SWIPE_READ ? "swipe" : "long";
            int l = Protocol.parseGesture(f, 1);
            int r = Protocol.parseGesture(f, 2);
            if (l != Integer.MIN_VALUE) gestureValues.put(prefix + "_left", l);
            if (r != Integer.MIN_VALUE) gestureValues.put(prefix + "_right", r);
            updateGestureViews();
            log(prefix + " gesture: left=" + l + " right=" + r);
        } else if (f.command == Protocol.CMD_ANC_READ) {
            String m = Protocol.parseAncMode(f);
            if (!m.isEmpty()) { ancMode = m; updateAncViews(); }
            log("ANC mode: " + ancMode);
        } else if (f.command == Protocol.CMD_ANC_EVENT) {
            log("ANC/in-ear event received");
            if (features().anc) spp.send(Protocol.ancReadRequest(), "anc-event-reread");
        } else if (f.command == Protocol.CMD_INFO) {
            // Untrusted device strings: UTF-8 decode, strip control /
            // Bidi characters, cap at 64 chars before display/matching.
            String model = Privacy.sanitizeDeviceString(f.param(15));
            String sw = Privacy.sanitizeDeviceString(f.param(7));
            if (!model.isEmpty() || !sw.isEmpty()) {
                infoText.setText(s(R.string.model_info, model, sw));
                if (firmwareText != null && !sw.isEmpty()) {
                    firmwareText.setText(s(R.string.firmware_row, sw));
                }
                if (!model.isEmpty()
                        && ModelSupport.detect(model) != ModelSupport.Model.UNKNOWN) {
                    detectedModel = model;
                    if (titleText != null) titleText.setText(model);
                    updateModelNote();
                    rebuildDynamicSettings();
                    if (connected()) requestFeatureStates();
                }
            }
        }
    }

    private void setBattery(TextView pct, BatteryIconView icon, int value) {
        setBattery(pct, icon, value, false);
    }

    private void setBattery(TextView pct, BatteryIconView icon, int value, boolean charging) {
        if (value < 0 || value > 100) {
            pct.setText("—");
            icon.setLevel(-1, false);
        } else {
            pct.setText(value + pctSign());
            icon.setLevel(value, charging);
        }
    }

    private void requestBattery() {
        if (connecting()) { toast(s(R.string.wait_disconnect)); return; }
        if (!spp.send(Protocol.batteryReadRequest(), "battery")) {
            setStatus(s(R.string.not_connected_connect));
        }
    }

    private void requestEq() {
        spp.send(Protocol.eqReadRequest(), "eq-read");
    }

    private void setEq(final int presetId) {
        if (!connected()) { toast(s(R.string.not_connected)); return; }
        if (spp.send(Protocol.eqSetRequest(presetId), "eq-set-" + presetId)) {
            currentEq = presetId;
            updateEqButtons();
            toast(s(R.string.eq_changing));
            ui.postDelayed(new Runnable() {
                @Override public void run() { requestEq(); }
            }, 600);
        } else {
            setStatus(s(R.string.connect_first_eq));
        }
    }

    private void updateEqButtons() {
        for (int i = 0; i < eqChecks.size(); i++) {
            eqChecks.get(i).setVisibility(
                    eqCheckIds.get(i) == currentEq ? View.VISIBLE : View.INVISIBLE);
        }
    }

    private int indexOfPreset(int id) {
        for (int i = 0; i < Protocol.EQ_PRESET_IDS.length; i++) {
            if (Protocol.EQ_PRESET_IDS[i] == id) return i;
        }
        return 0;
    }

    // Broadcasts
    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        @Override public void onReceive(Context context, Intent intent) {
            String action = intent.getAction();
            if (BluetoothDevice.ACTION_FOUND.equals(action)) {
                BluetoothDevice d = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                if (d == null) return;
                String name = safeName(d);
                if (foundDevices.containsKey(d.getAddress())) return;
                // Show FreeBuds/HUAWEI first-class; keep others too but only named ones
                if (name.equals(d.getAddress())) return;
                foundDevices.put(d.getAddress(), d);
                log("دستگاه جدید در جست‌وجو پیدا شد؛ مجموع: " + foundDevices.size());
                addDeviceRow(d, name + "  •  " + bondLabel(d.getBondState()) + "  (" + s(R.string.tap_pair) + ")");
            } else if (BluetoothDevice.ACTION_BOND_STATE_CHANGED.equals(action)) {
                BluetoothDevice d = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                int state = intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, -1);
                log("وضعیت Pair عوض شد: " + state);
                boolean initiatedHere = d != null
                        && pairingInitiatedAddress != null
                        && pairingInitiatedAddress.equals(d.getAddress());
                if (state == BluetoothDevice.BOND_BONDED
                        || state == BluetoothDevice.BOND_NONE) {
                    if (initiatedHere) pairingInitiatedAddress = null;
                }
                if (d != null && state == BluetoothDevice.BOND_BONDED) {
                    if (initiatedHere) {
                        select(d);
                        if (!suppressAutoConnect
                                && spp.getState() == ConnState.IDLE) {
                            setStatus(s(R.string.found_auto));
                            connectSelected();
                        }
                    } else {
                        // Bonded outside the app (e.g. system settings):
                        // refresh the list but never auto-connect.
                        log("Pair خارج از اپ انجام شد؛ اتصال خودکار انجام نمی‌شود");
                        if (spp.getState() == ConnState.IDLE) {
                            refreshBondedList(false);
                        }
                    }
                } else if (state == BluetoothDevice.BOND_NONE) {
                    boolean relevant = initiatedHere || (d != null
                            && selected != null
                            && d.getAddress().equals(selected.getAddress()));
                    if (relevant && spp.getState() == ConnState.IDLE) {
                        setStatus(s(R.string.not_bonded));
                    }
                    if (relevant && d != null) select(d);
                }
            } else if (BluetoothAdapter.ACTION_DISCOVERY_FINISHED.equals(action)) {
                log("جست‌وجو تمام شد، " + foundDevices.size() + " دستگاه");
                if (foundDevices.isEmpty()) {
                    setStatus(s(R.string.found_none));
                }
            } else if (BluetoothDevice.ACTION_ACL_DISCONNECTED.equals(action)) {
                BluetoothDevice d = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                log("لینک بلوتوث قطع شد");
                if (d != null && selected != null
                        && d.getAddress().equals(selected.getAddress())
                        && spp.getState() != ConnState.IDLE) {
                    spp.disconnect("قطع لینک بلوتوث (ACL)");
                }
            } else if (BluetoothDevice.ACTION_ACL_CONNECTED.equals(action)) {
                BluetoothDevice d = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                log("لینک بلوتوث وصل شد");
            } else if (BluetoothAdapter.ACTION_STATE_CHANGED.equals(action)) {
                int state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1);
                if (state == BluetoothAdapter.STATE_ON && hasPermissions()) refreshBondedList(true);
                if (state == BluetoothAdapter.STATE_OFF) {
                    if (spp.getState() != ConnState.IDLE) spp.disconnect("بلوتوث خاموش شد");
                    setStatus(s(R.string.bt_turned_off));
                }
            }
        }
    };

    private void registerReceivers() {
        IntentFilter f = new IntentFilter();
        f.addAction(BluetoothDevice.ACTION_FOUND);
        f.addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED);
        f.addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED);
        f.addAction(BluetoothAdapter.ACTION_STATE_CHANGED);
        f.addAction(BluetoothDevice.ACTION_ACL_CONNECTED);
        f.addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED);
        if (Build.VERSION.SDK_INT >= 33) {
            // System Bluetooth broadcasts still arrive; other apps
            // cannot send intents to this receiver.
            registerReceiver(receiver, f, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(receiver, f);
        }
    }

    // Misc
    private void setStatus(String s) {
        statusText.setText(s);
        log("وضعیت: " + s);
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    private static final int LOG_MAX_CHARS = 30000;

    private void log(final String line) {
        // Callers include background threads (update check, profile
        // callbacks); the log view may only be touched on the UI thread.
        if (Looper.myLooper() != Looper.getMainLooper()) {
            ui.post(new Runnable() {
                @Override public void run() { log(line); }
            });
            return;
        }
        // Central privacy gate: no full MAC address ever reaches the
        // diagnostic log (which users may share), from any caller.
        String safeLine = Privacy.maskMacAddresses(line);
        String time = new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date());
        logBuffer.append(time).append(' ').append(safeLine).append('\n');
        if (logBuffer.length() > LOG_MAX_CHARS) {
            int cut = logBuffer.indexOf("\n", logBuffer.length() - LOG_MAX_CHARS);
            if (cut >= 0) logBuffer.delete(0, cut + 1);
        }
        if (logText != null) {
            logText.setText(logBuffer.toString());
            logText.post(new Runnable() {
                @Override public void run() {
                    int scroll = logText.getLayout() == null ? 0
                            : logText.getLayout().getLineTop(logText.getLineCount()) - logText.getHeight();
                    logText.scrollTo(0, Math.max(0, scroll));
                }
            });
        }
    }

    private void copyLog() {
        ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("FreeBuds log", logBuffer.toString()));
            toast(s(R.string.log_copied));
        }
    }

    private void shareLog() {
        try {
            File f = new File(getCacheDir(), LogFileProvider.LOG_FILE_NAME);
            OutputStreamWriter w = new OutputStreamWriter(
                    new FileOutputStream(f), "UTF-8");
            w.write(logBuffer.toString());
            w.close();
            Uri uri = new Uri.Builder()
                    .scheme("content")
                    .authority("com.pixelspark.freebuds.logprovider")
                    .appendPath(LogFileProvider.LOG_FILE_NAME)
                    .build();
            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType("text/plain");
            i.putExtra(Intent.EXTRA_SUBJECT, "BudsMate debug log");
            i.putExtra(Intent.EXTRA_STREAM, uri);
            // ClipData carries the raw URI so the read grant reaches
            // the receiving app on all Android versions.
            i.setClipData(ClipData.newRawUri("BudsMate debug log", uri));
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(i, s(R.string.share_chooser)));
        } catch (Exception e) {
            log("اشتراک‌گذاری فایل گزارش ناموفق: " + e.getMessage());
            toast(s(R.string.log_share_failed));
        }
    }

    // Low battery
    private void checkLowBattery(Protocol.Battery b) {
        int mask = lowBattery.check(b.left, b.right, b.caseLevel, b.charging);
        if (mask == 0) return;
        String[] names = {s(R.string.left_bud), s(R.string.right_bud), s(R.string.case_label)};
        int[] levels = {b.left, b.right, b.caseLevel};
        try {
            NotificationManager nm =
                    (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm == null) return;
            if (Build.VERSION.SDK_INT >= 33
                    && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                            != PackageManager.PERMISSION_GRANTED) return;
            if (Build.VERSION.SDK_INT >= 26) {
                nm.createNotificationChannel(new NotificationChannel(
                        "low_battery", s(R.string.low_battery_channel),
                        NotificationManager.IMPORTANCE_DEFAULT));
            }
            for (int i = 0; i < 3; i++) {
                if ((mask & (1 << i)) == 0) continue;
                Notification.Builder nb = Build.VERSION.SDK_INT >= 26
                        ? new Notification.Builder(this, "low_battery")
                        : new Notification.Builder(this);
                nb.setSmallIcon(android.R.drawable.stat_sys_warning)
                        .setContentTitle(s(R.string.low_battery_title, names[i]))
                        .setContentText(s(R.string.low_battery_text, names[i], pct(levels[i])))
                        .setAutoCancel(true);
                nm.notify(50 + i, nb.build());
                log("Low battery alert: " + names[i] + " " + levels[i] + "%");
            }
        } catch (Exception e) {
            log("Low battery notification failed: " + e.getMessage());
        }
    }

    // About helpers
    private String appVersionName() {
        try {
            String v = getPackageManager()
                    .getPackageInfo(getPackageName(), 0).versionName;
            if (v != null && v.length() > 0) return v;
        } catch (Exception ignored) { }
        return "2.6.0";
    }

    private void contactDeveloper() {
        String email = s(R.string.contact_email);
        Intent mail = new Intent(Intent.ACTION_SENDTO,
                Uri.parse("mailto:" + email));
        mail.putExtra(Intent.EXTRA_SUBJECT, s(R.string.email_subject));
        try {
            startActivity(mail);
        } catch (Exception e) {
            toast(s(R.string.no_email_app, email));
        }
    }

    // GitHub update check: single-flight, HTTPS to api.github.com only,
    // no redirects, HTTP 200 required, response capped at 64 KB, and
    // compared against the real installed version name.
    private void checkForUpdates() {
        final String repo = s(R.string.github_repo);
        if (!repo.matches("[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+")) {
            toast(s(R.string.update_not_configured));
            return;
        }
        if (!updateCheckInFlight.compareAndSet(false, true)) {
            toast(s(R.string.update_checking));
            return;
        }
        final String current = appVersionName();
        toast(s(R.string.update_checking));
        new Thread(new Runnable() {
            @Override public void run() {
                String tag = null;
                HttpURLConnection c = null;
                try {
                    c = (HttpURLConnection) new URL(
                            "https://api.github.com/repos/" + repo + "/releases/latest")
                            .openConnection();
                    c.setConnectTimeout(8000);
                    c.setReadTimeout(8000);
                    c.setInstanceFollowRedirects(false);
                    c.setRequestProperty("Accept", "application/vnd.github+json");
                    if (c.getResponseCode() != HttpURLConnection.HTTP_OK) {
                        throw new java.io.IOException(
                                "HTTP " + c.getResponseCode());
                    }
                    InputStream in = c.getInputStream();
                    try {
                        ByteArrayOutputStream body = new ByteArrayOutputStream();
                        byte[] buf = new byte[4096];
                        int n;
                        while ((n = in.read(buf)) >= 0) {
                            if (body.size() + n > 65536) {
                                throw new java.io.IOException(
                                        "response too large");
                            }
                            body.write(buf, 0, n);
                        }
                        java.util.regex.Matcher m = java.util.regex.Pattern
                                .compile("\"tag_name\"\\s*:\\s*\"([^\"]+)\"")
                                .matcher(body.toString("UTF-8"));
                        if (m.find()) {
                            tag = Privacy.sanitizeText(m.group(1), 64);
                        }
                    } finally {
                        in.close();
                    }
                } catch (Exception e) {
                    log("Update check failed: " + e.getMessage());
                } finally {
                    if (c != null) c.disconnect();
                    updateCheckInFlight.set(false);
                }
                final String found = tag;
                ui.post(new Runnable() {
                    @Override public void run() {
                        if (isFinishing() || isDestroyed()) return;
                        if (found == null || found.isEmpty()) {
                            toast(s(R.string.update_failed));
                        } else if (VersionCompare.isNewer(found, current)) {
                            new AlertDialog.Builder(MainActivity.this)
                                    .setMessage(s(R.string.update_available, found))
                                    .setPositiveButton(s(R.string.update_open),
                                            new DialogInterface.OnClickListener() {
                                                @Override public void onClick(
                                                        DialogInterface d, int w) {
                                                    try {
                                                        startActivity(new Intent(
                                                                Intent.ACTION_VIEW, Uri.parse(
                                                                "https://github.com/" + repo
                                                                        + "/releases/latest")));
                                                    } catch (Exception ignored) {}
                                                }
                                            })
                                    .setNegativeButton(s(R.string.later), null)
                                    .show();
                        } else {
                            toast(s(R.string.update_latest, current));
                        }
                    }
                });
            }
        }).start();
    }

}

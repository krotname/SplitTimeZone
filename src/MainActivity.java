package io.github.krotname.splittimezone;

import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.text.*;
import android.view.*;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.util.*;
import org.json.JSONObject;

/** View state belongs to Android. Only committed settings go to private storage. */
public final class MainActivity extends Activity implements Control.Listener {
    private static final int HOME = 0, RULES = 1, SERVICE = 2, SETTINGS = 3,
            DETAIL = 4, TEST = 5, PREVIEW = 6, ABOUT = 7;
    private static final int ID_DOMAINS = 102;

    private boolean ru, dark, ime, rootRunning, visible, backRegistered;
    private boolean refreshOnStart, checkReturn, wideLayout, compactLayout;
    private int current = -1, lastLayoutW, lastLayoutH;
    private Palette pal;

    private final List<View> actions = new ArrayList<>();
    private final List<Dialog> openDialogs = new ArrayList<>();
    private final List<View> compactOptional = new ArrayList<>();
    private final LinearLayout[] pages = new LinearLayout[8];
    private final LinearLayout[] navTabs = new LinearLayout[4];
    private final FrameLayout[] navPills = new FrameLayout[4];
    private final ImageView[] navIcons = new ImageView[4];
    private final TextView[] navLabels = new TextView[4];
    private String[] titles;

    // Top bar & chrome
    private FrameLayout root;
    private LinearLayout top, navigation, homeBody, homeHero, homeInfo;
    private FrameLayout stage, backBtn, refreshBtn, infoTopBtn;
    private ImageView logo, refreshIcon;
    private TextView heading, modeBadgeText;
    private LinearLayout modeBadge;
    private ImageView modeBadgeIcon;

    // Hero power button & status
    private FrameLayout powerFrame;
    private StatusGlow glow;
    private GradientDrawable powerFill;
    private ValueAnimator tintAnim;
    private int[] shownColors;
    private UiState.Tone shownTone;
    private TextView heroHeadline, heroSubtitle;
    private LinearLayout problemChip;
    private TextView problemChipText;
    private UiState.Fix currentFix = UiState.Fix.NONE;
    private boolean currentRunning;

    // Clocks & summary tiles
    private TextView deviceZoneText, exitZoneText, exitBadge, rulesTileSub, diagTileSub;
    private TextClock lastClock;
    private ImageView exitIconView;
    private FrameLayout exitIconBubble;

    // Rules & test
    private EditText domains, sampleDomain, connectionPort;
    private TextView rulesCountPill, rulesErrorText, testResultTitle, testResultSub;
    private LinearLayout testResultCard;
    private ImageView testResultIcon;
    private View rulesSaveBtn;

    // Service page
    private LinearLayout modeCardWifi, modeCardRoot, serviceDetailCard;
    private TextView pairPill, homePill, notifPill, rootAutoPill;
    private LinearLayout rootActionBtn;
    private TextView rootActionText;
    private ImageView rootActionIcon;

    // Details & preview
    private TextView metricTabs, metricScans, metricExits;
    private Pages details, preview;
    private String lastDetailBody = "";
    private UiState.ViewModel lastVm;

    private final android.window.OnBackInvokedCallback backCallback = this::goBack;
    private final BroadcastReceiver tzReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            if (deviceZoneText != null) deviceZoneText.setText(TimeZone.getDefault().getID());
        }
    };
    private boolean tzRegistered;

    private final Runnable refreshStatus = () -> {
        if (rootMode()) {
            checkReturn = true;
            command("status", "");
        }
    };
    private final Runnable verifyPause = () -> {
        if (current == HOME && rootMode() && hasWindowFocus() && !isInMultiWindowMode())
            command("status", "");
    };
    private final Runnable adaptivePass = this::applyAdaptiveLayout;

    private String tr(String en, String other) { return ru ? other : en; }
    private int px(int dp) { return Math.round(dp * getResources().getDisplayMetrics().density); }
    private LinearLayout.LayoutParams wrap() { return new LinearLayout.LayoutParams(-1, -2); }
    private LinearLayout.LayoutParams grow() { return new LinearLayout.LayoutParams(-1, 0, 1); }
    private Typeface mediumFont() { return Typeface.create("sans-serif-medium", Typeface.NORMAL); }
    private Typeface boldFont() { return Typeface.create("sans-serif-medium", Typeface.BOLD); }
    private boolean rootMode() { return getPreferences(0).getBoolean("magisk", false); }

    @Override public void onCreate(Bundle state) {
        Configuration cfg = getResources().getConfiguration();
        ru = cfg.getLocales().get(0).getLanguage().equals("ru");
        int theme = getPreferences(0).getInt("theme", 0);
        dark = theme == 2 || (theme == 0 && cfg.isNightModeActive());
        setTheme(dark ? android.R.style.Theme_Material_NoActionBar : android.R.style.Theme_Material_Light_NoActionBar);
        super.onCreate(state);
        pal = new Palette(dark);

        Window win = getWindow();
        win.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN
                | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        win.setDecorFitsSystemWindows(false);

        root = new FrameLayout(this) {
            @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
                super.onSizeChanged(w, h, oldw, oldh);
                scheduleAdaptive();
            }
        };
        root.setBackgroundColor(pal.bg);
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars()
                    | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
            boolean imeNow = insets.isVisible(WindowInsets.Type.ime());
            if (imeNow != ime) { ime = imeNow; scheduleAdaptive(); }
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return WindowInsets.CONSUMED;
        });

        LinearLayout shell = column();
        shell.setFocusableInTouchMode(true);
        root.addView(shell, new FrameLayout.LayoutParams(-1, -1));

        // Centered content frame capped cleanly in onMeasure (never uses stale v.getWidth()).
        LinearLayout content = new LinearLayout(this) {
            @Override protected void onMeasure(int widthSpec, int heightSpec) {
                int cap = px(wideLayout ? 880 : 620);
                int w = Math.min(MeasureSpec.getSize(widthSpec), cap);
                super.onMeasure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), heightSpec);
            }
        };
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(px(16), px(2), px(16), px(6));
        LinearLayout.LayoutParams contentLp = new LinearLayout.LayoutParams(-1, 0, 1);
        contentLp.gravity = Gravity.CENTER_HORIZONTAL;
        shell.addView(content, contentLp);

        titles = new String[]{
                tr("Home", "Обзор"), tr("Rules", "Правила"), tr("Service", "Служба"),
                tr("Settings", "Настройки"), tr("Diagnostics", "Диагностика"),
                tr("Test domain", "Проверка домена"), tr("Profile JSON", "Профиль JSON"),
                tr("About", "О приложении")
        };

        buildTopBar(content);
        stage = new FrameLayout(this);
        content.addView(stage, grow());
        for (int i = 0; i < pages.length; i++) {
            pages[i] = column();
            pages[i].setPadding(0, px(2), 0, px(4));
            stage.addView(pages[i], new FrameLayout.LayoutParams(-1, -1));
        }

        buildHomePage();
        buildRulesPage();
        buildServicePage();
        buildSettingsPage();
        buildDetailPage();
        buildPreviewPage();
        buildBottomNav(shell);

        // Samsung PhoneWindow requires an installed decor view before querying system bar controller.
        setContentView(root);
        applySystemBars();

        if (state != null) {
            preview.set(state.getString("preview", ""));
            lastDetailBody = state.getString("details", "");
            if (!lastDetailBody.isEmpty()) details.set(lastDetailBody);
            if (sampleDomain != null) sampleDomain.setText(state.getString("sample", ""));
            String trTitle = state.getString("testTitle", "");
            String trSub = state.getString("testSub", "");
            if (!trTitle.isEmpty()) showTestResult(trTitle, trSub, state.getInt("testKind", 0));
            if (connectionPort != null) connectionPort.setText(state.getString("connPort", ""));
        }
        updateRulesBadge();
        updateServiceCards();
        display(state == null ? HOME : state.getInt("page", HOME));
        refreshOnStart = state == null || android.os.Process.myPid() != state.getInt("process");
        scheduleAdaptive();
    }

    private void applySystemBars() {
        WindowInsetsController controller = getWindow().getInsetsController();
        if (controller != null) {
            int bars = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                    | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            controller.setSystemBarsAppearance(dark ? 0 : bars, bars);
        }
    }

    private void hideIme() {
        WindowInsetsController controller = getWindow().getInsetsController();
        if (controller != null) controller.hide(WindowInsets.Type.ime());
        InputMethodManager imm = getSystemService(InputMethodManager.class);
        if (imm != null && stage != null && stage.getWindowToken() != null)
            imm.hideSoftInputFromWindow(stage.getWindowToken(), 0);
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("process", android.os.Process.myPid());
        out.putInt("page", current);
        out.putString("preview", preview.body);
        out.putString("details", details.body);
        if (sampleDomain != null) out.putString("sample", sampleDomain.getText().toString());
        if (testResultTitle != null) out.putString("testTitle", testResultTitle.getText().toString());
        if (testResultSub != null) out.putString("testSub", testResultSub.getText().toString());
        if (testResultCard != null && testResultCard.getTag() instanceof Integer)
            out.putInt("testKind", (Integer) testResultCard.getTag());
        if (connectionPort != null) out.putString("connPort", connectionPort.getText().toString());
    }

    @Override protected void onStart() {
        super.onStart();
        visible = true;
        if (!tzRegistered) {
            registerReceiver(tzReceiver, new IntentFilter(Intent.ACTION_TIMEZONE_CHANGED),
                    Context.RECEIVER_NOT_EXPORTED);
            tzRegistered = true;
        }
        if (deviceZoneText != null) deviceZoneText.setText(TimeZone.getDefault().getID());
        updateServiceCards();
        Control.attach(this);
        if (refreshOnStart && rootMode()) {
            render("", true);
            top.removeCallbacks(refreshStatus);
            top.postDelayed(refreshStatus, 450);
        }
        refreshOnStart = true;
    }

    @Override protected void onStop() {
        visible = false;
        if (tzRegistered) {
            try { unregisterReceiver(tzReceiver); } catch (RuntimeException ignored) {}
            tzRegistered = false;
        }
        if (glow != null) glow.stop();
        if (tintAnim != null) { tintAnim.cancel(); tintAnim = null; }
        shownTone = null;
        Control.detach(this);
        checkReturn = false;
        top.removeCallbacks(refreshStatus);
        top.removeCallbacks(verifyPause);
        super.onStop();
    }

    @Override protected void onDestroy() {
        if (backRegistered) {
            try { getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(backCallback); }
            catch (RuntimeException ignored) {}
            backRegistered = false;
        }
        for (Dialog d : new ArrayList<>(openDialogs)) {
            d.setOnDismissListener(null);
            if (d.isShowing()) d.dismiss();
        }
        openDialogs.clear();
        if (glow != null) glow.stop();
        if (tintAnim != null) { tintAnim.cancel(); tintAnim = null; }
        super.onDestroy();
    }

    private void scheduleAdaptive() {
        if (root == null) return;
        root.removeCallbacks(adaptivePass);
        root.post(adaptivePass);
    }

    private void applyAdaptiveLayout() {
        if (root == null) return;
        int w = root.getWidth() - root.getPaddingLeft() - root.getPaddingRight();
        int h = root.getHeight() - root.getPaddingTop() - root.getPaddingBottom();
        if (w <= 0 || h <= 0) return;
        float scale = getResources().getConfiguration().fontScale;
        boolean editor = current == RULES || current == TEST || current == SERVICE;
        boolean compact = h < px(620) || (scale > 1.25f && h < px(720));
        boolean narrow = w < px(350) || scale > 1.3f;
        boolean wide = w >= px(580) && w > h;
        boolean compactChanged = compact != compactLayout;
        compactLayout = compact;
        if (compactChanged && powerFrame != null) powerFrame.requestLayout();
        boolean wideChanged = wide != wideLayout;
        wideLayout = wide;

        if (navigation != null) {
            int navVis = ((ime && editor) || current > SETTINGS) ? View.GONE : View.VISIBLE;
            if (navigation.getVisibility() != navVis) navigation.setVisibility(navVis);
        }
        if (top != null) {
            int topVis = (ime && editor && h < px(300)) ? View.GONE : View.VISIBLE;
            if (top.getVisibility() != topVis) top.setVisibility(topVis);
        }
        if (modeBadge != null) {
            int badgeVis = (current == HOME && !narrow && h >= px(360)) ? View.VISIBLE : View.GONE;
            if (modeBadge.getVisibility() != badgeVis) modeBadge.setVisibility(badgeVis);
        }
        boolean hideOptional = compact || ime || h < px(460);
        for (View v : compactOptional) {
            int vis = hideOptional ? View.GONE : View.VISIBLE;
            if (v.getVisibility() != vis) v.setVisibility(vis);
        }
        boolean iconOnlyNav = h < px(460) || scale > 1.45f || w < px(310);
        for (TextView lbl : navLabels) {
            if (lbl == null) continue;
            int vis = iconOnlyNav ? View.GONE : View.VISIBLE;
            if (lbl.getVisibility() != vis) lbl.setVisibility(vis);
        }

        // Switch Home between single column (portrait) and balanced two-pane (landscape / tablet / Fold inner).
        if (homeBody != null && (wideChanged || w != lastLayoutW || h != lastLayoutH)) {
            int targetOrientation = wide ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL;
            if (homeBody.getOrientation() != targetOrientation) {
                homeBody.setOrientation(targetOrientation);
                homeBody.setGravity(wide ? Gravity.CENTER_VERTICAL : Gravity.NO_GRAVITY);
                if (wide) {
                    LinearLayout.LayoutParams lpHero = new LinearLayout.LayoutParams(0, -1, 0.95f);
                    lpHero.setMarginEnd(px(14));
                    homeHero.setLayoutParams(lpHero);
                    homeInfo.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1.05f));
                } else {
                    homeHero.setLayoutParams(new LinearLayout.LayoutParams(-1, 0, 1f));
                    homeInfo.setLayoutParams(wrap());
                }
            }
            if (wideChanged) root.requestLayout();
        }
        lastLayoutW = w;
        lastLayoutH = h;
    }

    private void buildTopBar(LinearLayout parent) {
        top = row(parent);
        top.setPadding(0, px(4), 0, px(6));
        top.setMinimumHeight(px(50));

        backBtn = iconButton(top, Mark.BACK, pal.ink, tr("Back", "Назад"), v -> goBack());
        logo = new ImageView(this);
        logo.setImageDrawable(getApplicationInfo().loadIcon(getPackageManager()));
        logo.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams logoLp = new LinearLayout.LayoutParams(px(28), px(28));
        logoLp.setMarginEnd(px(10));
        top.addView(logo, logoLp);

        heading = new TextView(this);
        heading.setText("SplitTimeZone");
        heading.setTextSize(20);
        heading.setTextColor(pal.header);
        heading.setTypeface(boldFont());
        heading.setMaxLines(1);
        heading.setEllipsize(TextUtils.TruncateAt.END);
        heading.setAccessibilityHeading(true);
        top.addView(heading, new LinearLayout.LayoutParams(0, -2, 1));

        // Mode pill (tappable -> jumps to Service tab)
        modeBadge = new LinearLayout(this);
        modeBadge.setOrientation(LinearLayout.HORIZONTAL);
        modeBadge.setGravity(Gravity.CENTER_VERTICAL);
        modeBadge.setPadding(px(10), px(5), px(10), px(5));
        modeBadge.setClickable(true);
        modeBadge.setFocusable(true);
        modeBadge.setOnClickListener(v -> display(SERVICE));
        modeBadgeIcon = new ImageView(this);
        modeBadgeIcon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams mbiLp = new LinearLayout.LayoutParams(px(14), px(14));
        mbiLp.setMarginEnd(px(5));
        modeBadge.addView(modeBadgeIcon, mbiLp);
        modeBadgeText = new TextView(this);
        modeBadgeText.setTextSize(12);
        modeBadgeText.setTypeface(mediumFont());
        modeBadgeText.setSingleLine(true);
        modeBadge.addView(modeBadgeText, new LinearLayout.LayoutParams(-2, -2));
        LinearLayout.LayoutParams mbLp = new LinearLayout.LayoutParams(-2, -2);
        mbLp.setMarginEnd(px(4));
        top.addView(modeBadge, mbLp);
        styleModeBadge();

        infoTopBtn = iconButton(top, Mark.INFO, pal.muted, tr("Diagnostics", "Диагностика"), v -> display(DETAIL));
        refreshBtn = iconButton(top, Mark.REFRESH, pal.ink, tr("Refresh status", "Обновить статус"),
                v -> command("status", ""));
        refreshIcon = (ImageView) refreshBtn.getChildAt(0);
        actions.add(refreshBtn);
    }

    private void styleModeBadge() {
        if (modeBadge == null) return;
        boolean r = rootMode();
        int fg = r ? pal.violet : pal.teal;
        int bg = r ? pal.violetBg : pal.tealBg;
        modeBadge.setBackground(pal.ripple(bg, 0, 0, px(14)));
        modeBadgeIcon.setImageDrawable(new Mark(r ? Mark.SHIELD : Mark.WIFI, fg, px(14), 2.1f));
        modeBadgeText.setText(r ? "Root" : "Wi-Fi ADB");
        modeBadgeText.setTextColor(fg);
        modeBadge.setContentDescription(tr("Mode: ", "Режим: ") + (r ? "Root" : "Wi-Fi ADB"));
    }

    private void buildHomePage() {
        LinearLayout home = pages[HOME];
        homeBody = column();
        home.addView(homeBody, grow());

        // Left / Top: Hero interactive power button + clear status headline + subtitle/problem chip
        homeHero = column();
        homeHero.setGravity(Gravity.CENTER);
        homeBody.addView(homeHero, grow());

        homeHero.addView(new Space(this), new LinearLayout.LayoutParams(1, 0, 1));
        int minBtn = px(84), capBtn = px(152);
        powerFrame = new FrameLayout(this) {
            @Override protected void onMeasure(int widthSpec, int heightSpec) {
                int target = compactLayout ? px(112) : capBtn;
                int maxW = MeasureSpec.getSize(widthSpec);
                int size = Math.max(minBtn, Math.min(maxW, target));
                int spec = MeasureSpec.makeMeasureSpec(size, MeasureSpec.EXACTLY);
                super.onMeasure(spec, spec);
            }
        };
        LinearLayout.LayoutParams pfLp = new LinearLayout.LayoutParams(-2, -2);
        pfLp.gravity = Gravity.CENTER_HORIZONTAL;
        homeHero.addView(powerFrame, pfLp);

        glow = new StatusGlow(this);
        powerFrame.addView(glow, new FrameLayout.LayoutParams(-1, -1));

        View core = new View(this);
        core.setElevation(px(5));
        powerFill = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{pal.offStart, pal.offEnd});
        powerFill.setShape(GradientDrawable.OVAL);
        core.setBackground(new InsetDrawable(powerFill, 0.11f));
        core.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        powerFrame.addView(core, new FrameLayout.LayoutParams(-1, -1));

        ImageView pIcon = new ImageView(this);
        pIcon.setImageDrawable(new InsetDrawable(new Mark(Mark.POWER, pal.onPower, px(56), 2.2f), 0.31f));
        pIcon.setScaleType(ImageView.ScaleType.FIT_XY);
        pIcon.setElevation(px(6));
        pIcon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        powerFrame.addView(pIcon, new FrameLayout.LayoutParams(-1, -1));

        powerFrame.setClickable(true);
        powerFrame.setFocusable(true);
        powerFrame.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK);
            bounce(v);
            toggleService();
        });
        powerFrame.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(Switch.class.getName());
                info.setCheckable(true);
                info.setChecked(currentRunning);
            }
        });
        actions.add(powerFrame);

        heroHeadline = new TextView(this);
        heroHeadline.setTextSize(21);
        heroHeadline.setTypeface(boldFont());
        heroHeadline.setTextColor(pal.ink);
        heroHeadline.setGravity(Gravity.CENTER);
        heroHeadline.setMaxLines(2);
        heroHeadline.setEllipsize(TextUtils.TruncateAt.END);
        heroHeadline.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        LinearLayout.LayoutParams hlLp = wrap();
        hlLp.topMargin = px(14);
        homeHero.addView(heroHeadline, hlLp);

        FrameLayout msgSlot = new FrameLayout(this);
        LinearLayout.LayoutParams msgLp = wrap();
        msgLp.topMargin = px(4);
        msgLp.bottomMargin = px(8);
        homeHero.addView(msgSlot, msgLp);

        heroSubtitle = new TextView(this);
        heroSubtitle.setTextSize(13);
        heroSubtitle.setTextColor(pal.muted);
        heroSubtitle.setGravity(Gravity.CENTER);
        heroSubtitle.setMaxLines(2);
        heroSubtitle.setEllipsize(TextUtils.TruncateAt.END);
        heroSubtitle.setPadding(px(8), px(4), px(8), px(4));
        msgSlot.addView(heroSubtitle, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));

        problemChip = new LinearLayout(this);
        problemChip.setOrientation(LinearLayout.HORIZONTAL);
        problemChip.setGravity(Gravity.CENTER);
        problemChip.setPadding(px(14), px(8), px(14), px(8));
        problemChip.setMinimumHeight(px(40));
        problemChip.setClickable(true);
        problemChip.setFocusable(true);
        problemChip.setBackground(pal.ripple(pal.roseBg, pal.rose, px(1), px(20)));
        ImageView warnIco = new ImageView(this);
        warnIco.setImageDrawable(new Mark(Mark.WARNING, pal.rose, px(17), 2.0f));
        warnIco.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams wiLp = new LinearLayout.LayoutParams(px(17), px(17));
        wiLp.setMarginEnd(px(6));
        problemChip.addView(warnIco, wiLp);
        problemChipText = new TextView(this);
        problemChipText.setTextSize(13);
        problemChipText.setTypeface(mediumFont());
        problemChipText.setTextColor(pal.rose);
        problemChipText.setMaxLines(1);
        problemChipText.setEllipsize(TextUtils.TruncateAt.END);
        problemChip.addView(problemChipText, new LinearLayout.LayoutParams(-2, -2));
        problemChip.setVisibility(View.GONE);
        problemChip.setOnClickListener(v -> runFix(currentFix));
        msgSlot.addView(problemChip, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        homeHero.addView(new Space(this), new LinearLayout.LayoutParams(1, 0, 1));

        // Right / Bottom: Compact Time Zones Card (NetMode style) + 2 Quick Summary Tiles (ADB SSH style)
        homeInfo = column();
        homeBody.addView(homeInfo, wrap());

        LinearLayout tzCard = card(homeInfo, false);
        tzCard.setPadding(px(14), px(6), px(14), px(6));
        deviceZoneText = buildClockRow(tzCard, Mark.PHONE, pal.blue, pal.blueBg, "Android", true);
        addDivider(tzCard, px(48));
        exitZoneText = buildClockRow(tzCard, Mark.GLOBE, pal.teal, pal.tealBg,
                tr("Proxy exit", "Выход Chrome"), false);

        LinearLayout tilesRow = row(homeInfo);
        LinearLayout.LayoutParams trLp = wrap();
        trLp.topMargin = px(10);
        tilesRow.setLayoutParams(trLp);
        rulesTileSub = buildQuickTile(tilesRow, Mark.RULES, pal.violet, pal.violetBg,
                titles[RULES], v -> display(RULES), false);
        tilesRow.addView(new Space(this), new LinearLayout.LayoutParams(px(10), 1));
        diagTileSub = buildQuickTile(tilesRow, Mark.ACTIVITY, pal.blue, pal.blueBg,
                titles[DETAIL], v -> display(DETAIL), false);
    }

    private TextView buildClockRow(LinearLayout parent, int icon, int fg, int bg, String title, boolean local) {
        LinearLayout r = row(parent);
        r.setPadding(0, px(8), 0, px(8));
        r.setMinimumHeight(px(56));

        FrameLayout bubble = iconBubble(icon, fg, bg, px(38), px(20));
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(px(38), px(38));
        bLp.setMarginEnd(px(12));
        r.addView(bubble, bLp);
        if (!local) {
            exitIconBubble = bubble;
            exitIconView = (ImageView) bubble.getChildAt(0);
        }

        LinearLayout textCol = column();
        r.addView(textCol, new LinearLayout.LayoutParams(0, -2, 1));
        TextView name = new TextView(this);
        name.setText(title);
        name.setTextSize(15);
        name.setTypeface(mediumFont());
        name.setTextColor(pal.ink);
        name.setMaxLines(1);
        textCol.addView(name, wrap());

        TextView zone = new TextView(this);
        zone.setText(local ? TimeZone.getDefault().getID() : tr("Not verified yet", "Ещё не проверен"));
        zone.setTextSize(12);
        zone.setTextColor(pal.muted);
        zone.setMaxLines(1);
        zone.setEllipsize(TextUtils.TruncateAt.END);
        textCol.addView(zone, wrap());

        FrameLayout rightSlot = new FrameLayout(this);
        LinearLayout.LayoutParams rsLp = new LinearLayout.LayoutParams(-2, -2);
        rsLp.setMarginStart(px(10));
        r.addView(rightSlot, rsLp);

        TextClock clock = new TextClock(this);
        clock.setFormat12Hour("HH:mm");
        clock.setFormat24Hour("HH:mm");
        clock.setTextSize(24);
        clock.setTypeface(boldFont());
        clock.setTextColor(local ? pal.ink : pal.teal);
        clock.setFontFeatureSettings("tnum");
        clock.setIncludeFontPadding(false);
        rightSlot.addView(clock, new FrameLayout.LayoutParams(-2, -2, Gravity.END | Gravity.CENTER_VERTICAL));

        if (!local) {
            lastClock = clock;
            clock.setVisibility(View.GONE);
            exitBadge = pill(tr("waiting", "ждёт"), pal.gray, pal.grayBg);
            rightSlot.addView(exitBadge, new FrameLayout.LayoutParams(-2, -2, Gravity.END | Gravity.CENTER_VERTICAL));
        }
        return zone;
    }

    private TextView buildQuickTile(LinearLayout parent, int icon, int fg, int bg,
                                    String title, View.OnClickListener click, boolean fullWidth) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.HORIZONTAL);
        tile.setGravity(Gravity.CENTER_VERTICAL);
        tile.setPadding(px(12), px(11), px(12), px(11));
        tile.setMinimumHeight(px(62));
        tile.setBackground(pal.ripple(pal.surface, pal.line, px(1), px(18)));
        tile.setClickable(true);
        tile.setFocusable(true);
        tile.setOnClickListener(click);
        parent.addView(tile, fullWidth ? wrap() : new LinearLayout.LayoutParams(0, -2, 1));

        FrameLayout bubble = iconBubble(icon, fg, bg, px(34), px(18));
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(px(34), px(34));
        bLp.setMarginEnd(px(10));
        tile.addView(bubble, bLp);

        LinearLayout labels = column();
        tile.addView(labels, new LinearLayout.LayoutParams(0, -2, 1));
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(14);
        t.setTypeface(mediumFont());
        t.setTextColor(pal.ink);
        t.setMaxLines(1);
        t.setEllipsize(TextUtils.TruncateAt.END);
        labels.addView(t, wrap());

        TextView sub = new TextView(this);
        sub.setText("—");
        sub.setTextSize(12);
        sub.setTextColor(pal.muted);
        sub.setMaxLines(1);
        sub.setEllipsize(TextUtils.TruncateAt.END);
        labels.addView(sub, wrap());
        return sub;
    }

    private void buildRulesPage() {
        LinearLayout list = pages[RULES];
        LinearLayout box = card(list, true);
        box.setPadding(px(14), px(12), px(14), px(12));

        LinearLayout hdr = row(box);
        FrameLayout bbl = iconBubble(Mark.RULES, pal.violet, pal.violetBg, px(34), px(18));
        LinearLayout.LayoutParams bblLp = new LinearLayout.LayoutParams(px(34), px(34));
        bblLp.setMarginEnd(px(10));
        hdr.addView(bbl, bblLp);
        TextView cap = new TextView(this);
        cap.setText(tr("Proxied domains", "Домены за прокси"));
        cap.setTextSize(16);
        cap.setTypeface(boldFont());
        cap.setTextColor(pal.ink);
        cap.setLabelFor(ID_DOMAINS);
        cap.setMaxLines(1);
        cap.setEllipsize(TextUtils.TruncateAt.END);
        hdr.addView(cap, new LinearLayout.LayoutParams(0, -2, 1));
        rulesCountPill = pill("", pal.violet, pal.violetBg);
        hdr.addView(rulesCountPill, new LinearLayout.LayoutParams(-2, -2));

        TextView hint = new TextView(this);
        hint.setText(tr("One per line. Subdomains inherit the same proxy exit.",
                "По одному на строку. Поддомены используют тот же выход."));
        hint.setTextSize(12);
        hint.setTextColor(pal.muted);
        hint.setMaxLines(2);
        LinearLayout.LayoutParams hintLp = wrap();
        hintLp.topMargin = px(6);
        hintLp.bottomMargin = px(8);
        box.addView(hint, hintLp);
        compactOptional.add(hint);

        domains = new EditText(this);
        domains.setId(ID_DOMAINS);
        domains.setHint("example.org\nnews.example.com");
        domains.setGravity(Gravity.TOP | Gravity.START);
        domains.setTextSize(15);
        domains.setTypeface(Typeface.MONOSPACE);
        domains.setTextColor(pal.ink);
        domains.setHintTextColor(pal.muted);
        domains.setBackground(Palette.bordered(pal.surface2, pal.line, px(1), px(14)));
        domains.setPadding(px(12), px(10), px(12), px(10));
        domains.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        domains.setFilters(new InputFilter[]{new InputFilter.LengthFilter(8193)});
        domains.setText(getPreferences(0).getString("domains", ""));
        domains.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        domains.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) { updateRulesBadge(); }
            public void afterTextChanged(Editable s) {}
        });
        LinearLayout.LayoutParams domLp = grow();
        domLp.topMargin = px(4);
        box.addView(domains, domLp);

        rulesErrorText = inlineError(box);

        LinearLayout bar = row(list);
        LinearLayout.LayoutParams barLp = wrap();
        barLp.topMargin = px(10);
        bar.setLayoutParams(barLp);
        FrameLayout testBtn = squareIconBtn(bar, Mark.SEARCH, pal.ink, titles[TEST], v -> display(TEST));
        actions.add(testBtn);
        bar.addView(new Space(this), new LinearLayout.LayoutParams(px(8), 1));
        FrameLayout prevBtn = squareIconBtn(bar, Mark.PREVIEW, pal.ink,
                tr("Preview exit A as JSON", "Показать JSON выхода A"), v -> openPreview());
        actions.add(prevBtn);
        bar.addView(new Space(this), new LinearLayout.LayoutParams(px(8), 1));
        rulesSaveBtn = ctaButton(bar, Mark.WIFI, tr("Save & use Wi-Fi", "Запомнить Wi-Fi"), true, v -> configure());
        actions.add(rulesSaveBtn);

        buildTestPage();
    }

    private void buildTestPage() {
        LinearLayout page = pages[TEST];
        LinearLayout box = card(page, false);
        box.setPadding(px(14), px(14), px(14), px(14));

        LinearLayout hdr = row(box);
        FrameLayout bbl = iconBubble(Mark.SEARCH, pal.blue, pal.blueBg, px(34), px(18));
        LinearLayout.LayoutParams bblLp = new LinearLayout.LayoutParams(px(34), px(34));
        bblLp.setMarginEnd(px(10));
        hdr.addView(bbl, bblLp);
        TextView cap = new TextView(this);
        cap.setText(tr("Test draft rule offline", "Проверка черновика без сети"));
        cap.setTextSize(16);
        cap.setTypeface(boldFont());
        cap.setTextColor(pal.ink);
        hdr.addView(cap, new LinearLayout.LayoutParams(0, -2, 1));

        sampleDomain = styledInput(box, "calendar.example.org",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI, 255);
        ((LinearLayout.LayoutParams) sampleDomain.getLayoutParams()).topMargin = px(12);
        sampleDomain.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (testResultCard != null) testResultCard.setVisibility(View.GONE);
            }
            public void afterTextChanged(Editable s) {}
        });

        testResultCard = new LinearLayout(this);
        testResultCard.setOrientation(LinearLayout.HORIZONTAL);
        testResultCard.setGravity(Gravity.CENTER_VERTICAL);
        testResultCard.setPadding(px(14), px(12), px(14), px(12));
        testResultCard.setVisibility(View.GONE);
        testResultCard.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        LinearLayout.LayoutParams resLp = wrap();
        resLp.topMargin = px(12);
        box.addView(testResultCard, resLp);

        testResultIcon = new ImageView(this);
        testResultIcon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams riLp = new LinearLayout.LayoutParams(px(22), px(22));
        riLp.setMarginEnd(px(10));
        testResultCard.addView(testResultIcon, riLp);

        LinearLayout resCol = column();
        testResultCard.addView(resCol, new LinearLayout.LayoutParams(0, -2, 1));
        testResultTitle = new TextView(this);
        testResultTitle.setTextSize(15);
        testResultTitle.setTypeface(boldFont());
        resCol.addView(testResultTitle, wrap());
        testResultSub = new TextView(this);
        testResultSub.setTextSize(13);
        testResultSub.setTextColor(pal.muted);
        resCol.addView(testResultSub, wrap());

        page.addView(new Space(this), grow());

        LinearLayout bar = row(page);
        LinearLayout.LayoutParams barLp = wrap();
        barLp.topMargin = px(10);
        bar.setLayoutParams(barLp);
        ctaButton(bar, Mark.SEARCH, tr("Check domain", "Проверить домен"), true, v -> runDomainCheck());
    }

    private void showTestResult(String title, String sub, int kind) {
        if (testResultCard == null) return;
        int fg = kind == 1 ? pal.teal : kind == 2 ? pal.rose : pal.muted;
        int bg = kind == 1 ? pal.tealBg : kind == 2 ? pal.roseBg : pal.surface2;
        int sym = kind == 1 ? Mark.CHECK : kind == 2 ? Mark.WARNING : Mark.INFO;
        testResultCard.setTag(kind);
        testResultCard.setBackground(Palette.bordered(bg, fg, px(1), px(14)));
        testResultIcon.setImageDrawable(new Mark(sym, fg, px(22), 2.1f));
        testResultTitle.setText(title);
        testResultTitle.setTextColor(fg);
        testResultSub.setText(sub);
        testResultSub.setVisibility(sub.isEmpty() ? View.GONE : View.VISIBLE);
        testResultCard.setVisibility(View.VISIBLE);
    }

    private void runDomainCheck() {
        hideIme();
        try {
            RoutePolicy rules = RoutePolicy.singleExit(Domains.parse(domains.getText().toString()));
            String input = sampleDomain.getText().toString().trim();
            String match = rules.match(input);
            if (match.isEmpty()) {
                showTestResult(tr("No matching rule", "Нет совпадения"),
                        tr("Keeps Android system time zone", "Останется системный часовой пояс Android"), 0);
            } else {
                showTestResult(tr("Matches proxy exit", "Совпадение с правилом"),
                        match + " → " + tr("Proxy exit A", "Выход A"), 1);
            }
        } catch (IllegalArgumentException invalid) {
            showTestResult(tr("Check input", "Проверьте ввод"),
                    tr("Verify the domain list and the test hostname", "Проверьте список доменов и тестовый домен"), 2);
        }
    }

    private void openPreview() {
        try {
            preview.set(RoutePolicy.singleExitProfile(Domains.parse(domains.getText().toString())));
            display(PREVIEW);
        } catch (IllegalArgumentException invalid) {
            updateRulesBadge();
            if (rulesErrorText != null && rulesErrorText.getVisibility() != View.VISIBLE) {
                rulesErrorText.setText(tr("Check the domain list", "Проверьте список доменов"));
                rulesErrorText.setVisibility(View.VISIBLE);
            }
        }
    }

    private void updateRulesBadge() {
        String raw = domains == null ? getPreferences(0).getString("domains", "") : domains.getText().toString();
        UiState.DomainStats stats = UiState.inspectDomains(raw, ru);
        if (rulesCountPill != null) {
            int fg = stats.valid ? pal.teal : stats.empty ? pal.gray : pal.rose;
            int bg = stats.valid ? pal.tealBg : stats.empty ? pal.grayBg : pal.roseBg;
            rulesCountPill.setText(stats.valid || stats.empty ? stats.message : tr("Error", "Ошибка"));
            rulesCountPill.setTextColor(fg);
            rulesCountPill.setBackground(Palette.rounded(bg, px(12)));
        }
        if (rulesErrorText != null) {
            boolean err = !stats.valid && !stats.empty;
            rulesErrorText.setVisibility(err ? View.VISIBLE : View.GONE);
            if (err) rulesErrorText.setText(stats.message);
        }
        if (rulesTileSub != null) {
            String saved = getPreferences(0).getString("domains", "");
            UiState.DomainStats savedStats = UiState.inspectDomains(saved, ru);
            rulesTileSub.setText(savedStats.valid ? savedStats.message : tr("Add domains", "Добавить"));
        }
    }

    private void buildServicePage() {
        LinearLayout page = pages[SERVICE];

        // Mode selector: two visual cards side by side
        LinearLayout modeRow = row(page);
        LinearLayout.LayoutParams mrLp = wrap();
        mrLp.bottomMargin = px(10);
        modeRow.setLayoutParams(mrLp);
        modeCardWifi = buildModeCard(modeRow, Mark.WIFI, "Wi-Fi ADB", tr("No root", "Без root"),
                v -> switchMode(false));
        modeRow.addView(new Space(this), new LinearLayout.LayoutParams(px(10), 1));
        modeCardRoot = buildModeCard(modeRow, Mark.SHIELD, "Root", "Magisk / KernelSU",
                v -> switchMode(true));

        serviceDetailCard = card(page, false);
        serviceDetailCard.setPadding(px(14), px(12), px(14), px(12));

        if (rootMode()) {
            buildChecklistRow(serviceDetailCard, Mark.SHIELD, pal.violet, pal.violetBg,
                    tr("Root provider", "Провайдер root"), "Magisk / KernelSU", null);
            addDivider(serviceDetailCard, px(46));
            rootAutoPill = buildChecklistRow(serviceDetailCard, Mark.POWER, pal.teal, pal.tealBg,
                    tr("Startup service", "Автозапуск службы"), "—", null);
            addDivider(serviceDetailCard, px(46));

            TextView desc = new TextView(this);
            desc.setText(tr("Power starts the saved profile on home Wi-Fi. Stopping removes automatic startup. Stop before uninstalling.",
                    "Кнопка питания запускает сохранённый профиль дома. Остановка убирает автозапуск. Остановите перед удалением."));
            desc.setTextSize(13);
            desc.setTextColor(pal.muted);
            desc.setLineSpacing(0, 1.2f);
            LinearLayout.LayoutParams dLp = wrap();
            dLp.topMargin = px(10);
            serviceDetailCard.addView(desc, dLp);
            page.addView(new Space(this), grow());

            LinearLayout bar = row(page);
            LinearLayout.LayoutParams barLp = wrap();
            barLp.topMargin = px(10);
            bar.setLayoutParams(barLp);
            rootActionBtn = ctaButton(bar, Mark.POWER, tr("Resume service", "Включить службу"), true,
                    v -> toggleService());
            rootActionIcon = (ImageView) rootActionBtn.getChildAt(0);
            rootActionText = (TextView) rootActionBtn.getChildAt(2);
            actions.add(rootActionBtn);
        } else {
            pairPill = buildChecklistRow(serviceDetailCard, Mark.LINK, pal.blue, pal.blueBg,
                    tr("Wireless pairing", "Сопряжение по коду"), "—", v -> pairing());
            addDivider(serviceDetailCard, px(46));
            homePill = buildChecklistRow(serviceDetailCard, Mark.WIFI, pal.teal, pal.tealBg,
                    tr("Home Wi-Fi & rules", "Домашняя сеть и правила"), "—", v -> display(RULES));
            addDivider(serviceDetailCard, px(46));
            notifPill = buildChecklistRow(serviceDetailCard, Mark.BELL, pal.amber, pal.amberBg,
                    tr("Stop notification", "Уведомление остановки"), "—", v -> requestOrOpenNotifications());

            TextView portLbl = new TextView(this);
            portLbl.setText(tr("Connection port (optional, leave blank for auto-discovery)",
                    "Порт подключения (необязательно, пусто — автопоиск)"));
            portLbl.setTextSize(12);
            portLbl.setTextColor(pal.muted);
            LinearLayout.LayoutParams plLp = wrap();
            plLp.topMargin = px(10);
            plLp.bottomMargin = px(4);
            serviceDetailCard.addView(portLbl, plLp);
            compactOptional.add(portLbl);

            connectionPort = styledInput(serviceDetailCard, tr("Port (auto)", "Порт (авто)"),
                    InputType.TYPE_CLASS_NUMBER, 5);
            page.addView(new Space(this), grow());

            LinearLayout bar = row(page);
            LinearLayout.LayoutParams barLp = wrap();
            barLp.topMargin = px(10);
            bar.setLayoutParams(barLp);
            ctaButton(bar, Mark.TERMINAL, tr("Dev options", "Разработчику"), false, v -> openDeveloperOptions());
            bar.addView(new Space(this), new LinearLayout.LayoutParams(px(8), 1));
            View pairBtn = ctaButton(bar, Mark.LINK, tr("Pair phone", "Сопряжение"), true, v -> pairing());
            actions.add(pairBtn);
        }
    }

    private LinearLayout buildModeCard(LinearLayout parent, int icon, String title, String sub,
                                       View.OnClickListener click) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.HORIZONTAL);
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.setPadding(px(12), px(12), px(12), px(12));
        c.setMinimumHeight(px(62));
        c.setClickable(true);
        c.setFocusable(true);
        c.setOnClickListener(click);
        parent.addView(c, new LinearLayout.LayoutParams(0, -2, 1));

        boolean isRootCard = "Root".equals(title);
        boolean active = isRootCard == rootMode();
        int fg = isRootCard ? pal.violet : pal.teal;
        int bg = isRootCard ? pal.violetBg : pal.tealBg;
        c.setBackground(pal.ripple(active ? bg : pal.surface, active ? fg : pal.line, active ? px(2) : px(1), px(18)));

        FrameLayout bbl = iconBubble(icon, active ? fg : pal.muted, active ? pal.surface : pal.surface2, px(34), px(18));
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(px(34), px(34));
        bLp.setMarginEnd(px(10));
        c.addView(bbl, bLp);

        LinearLayout col = column();
        c.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(15);
        t.setTypeface(boldFont());
        t.setTextColor(active ? fg : pal.ink);
        t.setMaxLines(1);
        col.addView(t, wrap());
        TextView s = new TextView(this);
        s.setText(sub);
        s.setTextSize(11);
        s.setTextColor(pal.muted);
        s.setMaxLines(1);
        s.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(s, wrap());
        return c;
    }

    private TextView buildChecklistRow(LinearLayout parent, int icon, int fg, int bg,
                                       String title, String badgeText, View.OnClickListener click) {
        LinearLayout r = row(parent);
        r.setPadding(px(4), px(9), px(4), px(9));
        r.setMinimumHeight(px(50));
        if (click != null) {
            r.setClickable(true);
            r.setFocusable(true);
            r.setBackground(pal.borderlessRipple(px(12)));
            r.setOnClickListener(click);
        }
        FrameLayout bbl = iconBubble(icon, fg, bg, px(34), px(18));
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(px(34), px(34));
        bLp.setMarginEnd(px(12));
        r.addView(bbl, bLp);

        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(14);
        t.setTypeface(mediumFont());
        t.setTextColor(pal.ink);
        t.setMaxLines(1);
        t.setEllipsize(TextUtils.TruncateAt.END);
        r.addView(t, new LinearLayout.LayoutParams(0, -2, 1));

        TextView p = pill(badgeText, fg, bg);
        LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(-2, -2);
        pLp.setMarginStart(px(8));
        r.addView(p, pLp);
        return p;
    }

    private void updateServiceCards() {
        SharedPreferences prefs = getPreferences(0);
        if (pairPill != null) {
            boolean paired = prefs.getBoolean("paired", false);
            setPill(pairPill, paired ? tr("Done", "Готово") : tr("Needed", "Нужно"),
                    paired ? pal.teal : pal.amber, paired ? pal.tealBg : pal.amberBg);
        }
        if (homePill != null) {
            boolean hasHome = prefs.contains("home") && !prefs.getString("domains", "").isEmpty();
            setPill(homePill, hasHome ? tr("Saved", "Сохранена") : tr("Not set", "Не задана"),
                    hasHome ? pal.teal : pal.gray, hasHome ? pal.tealBg : pal.grayBg);
        }
        if (notifPill != null) {
            boolean granted = checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                    == PackageManager.PERMISSION_GRANTED;
            setPill(notifPill, granted ? tr("On", "Вкл") : tr("Off", "Выкл"),
                    granted ? pal.teal : pal.amber, granted ? pal.tealBg : pal.amberBg);
        }
        if (rootAutoPill != null) {
            boolean active = rootRunning || prefs.getBoolean("rootActive", false);
            setPill(rootAutoPill, active ? tr("Active", "Активен") : tr("Off", "Выключен"),
                    active ? pal.teal : pal.gray, active ? pal.tealBg : pal.grayBg);
        }
        if (rootActionText != null && rootActionIcon != null) {
            boolean active = currentRunning;
            rootActionText.setText(active ? tr("Stop & remove startup", "Стоп и убрать автозапуск")
                    : tr("Start saved profile", "Включить профиль"));
            rootActionIcon.setImageDrawable(new Mark(active ? Mark.STOP : Mark.START, pal.ctaInk, px(18), 2.1f));
        }
    }

    private void switchMode(boolean wantRoot) {
        if (wantRoot == rootMode()) return;
        if (WirelessService.started || rootRunning || getPreferences(0).getBoolean("rootActive", false)) {
            display(HOME);
            render("stop-first", false);
            return;
        }
        getPreferences(0).edit().putBoolean("magisk", wantRoot).apply();
        Control.clear();
        recreate();
    }

    private void buildSettingsPage() {
        LinearLayout page = pages[SETTINGS];
        LinearLayout group = card(page, false);
        group.setPadding(px(14), px(4), px(14), px(4));

        String themeVal = themeName(getPreferences(0).getInt("theme", 0));
        String langVal = languageName();
        buildSettingsRow(group, Mark.SUN, pal.amber, pal.amberBg,
                tr("Appearance", "Оформление"), themeVal, v -> appearance());
        addDivider(group, px(48));
        buildSettingsRow(group, Mark.LANGUAGE, pal.violet, pal.violetBg,
                tr("Language", "Язык"), langVal, v -> language());
        addDivider(group, px(48));
        buildSettingsRow(group, Mark.INFO, pal.blue, pal.blueBg,
                titles[ABOUT], "SplitTimeZone " + version(), v -> display(ABOUT));

        LinearLayout privacy = card(page, false);
        ((LinearLayout.LayoutParams) privacy.getLayoutParams()).topMargin = px(12);
        privacy.setPadding(px(14), px(12), px(14), px(12));
        LinearLayout pr = row(privacy);
        FrameLayout pb = iconBubble(Mark.SHIELD, pal.teal, pal.tealBg, px(34), px(18));
        LinearLayout.LayoutParams pbLp = new LinearLayout.LayoutParams(px(34), px(34));
        pbLp.setMarginEnd(px(12));
        pr.addView(pb, pbLp);
        LinearLayout pc = column();
        pr.addView(pc, new LinearLayout.LayoutParams(0, -2, 1));
        TextView pt = new TextView(this);
        pt.setText(tr("On-device privacy", "Приватность на устройстве"));
        pt.setTextSize(14);
        pt.setTypeface(mediumFont());
        pt.setTextColor(pal.ink);
        pc.addView(pt, wrap());
        TextView ps = new TextView(this);
        ps.setText(tr("Tab addresses never leave this phone. Exit checks send only the external IP.",
                "Адреса вкладок остаются здесь. Проверки передают только внешний IP выхода."));
        ps.setTextSize(12);
        ps.setTextColor(pal.muted);
        ps.setLineSpacing(0, 1.15f);
        pc.addView(ps, wrap());

        // About subpage
        LinearLayout aboutPage = pages[ABOUT];
        LinearLayout aboutCard = card(aboutPage, false);
        aboutCard.setPadding(px(16), px(14), px(16), px(14));
        LinearLayout aHdr = row(aboutCard);
        ImageView aLogo = new ImageView(this);
        aLogo.setImageDrawable(getApplicationInfo().loadIcon(getPackageManager()));
        aLogo.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams alLp = new LinearLayout.LayoutParams(px(40), px(40));
        alLp.setMarginEnd(px(12));
        aHdr.addView(aLogo, alLp);
        LinearLayout aCol = column();
        aHdr.addView(aCol, new LinearLayout.LayoutParams(0, -2, 1));
        TextView aName = new TextView(this);
        aName.setText("SplitTimeZone");
        aName.setTextSize(18);
        aName.setTypeface(boldFont());
        aName.setTextColor(pal.ink);
        aCol.addView(aName, wrap());
        TextView aVer = new TextView(this);
        aVer.setText(tr("Version ", "Версия ") + version());
        aVer.setTextSize(13);
        aVer.setTextColor(pal.muted);
        aCol.addView(aVer, wrap());

        TextView aInfo = new TextView(this);
        aInfo.setText(tr("Tab addresses stay on this device. Exit checks share only the exit IP with cleanip.io, ipinfo.io and ipwho.is.",
                "Адреса вкладок остаются на телефоне. При проверке выхода cleanip.io, ipinfo.io и ipwho.is получают только внешний IP."));
        aInfo.setTextSize(14);
        aInfo.setTextColor(pal.muted);
        aInfo.setLineSpacing(0, 1.2f);
        LinearLayout.LayoutParams aiLp = wrap();
        aiLp.topMargin = px(12);
        aboutCard.addView(aInfo, aiLp);

        LinearLayout links = card(aboutPage, false);
        ((LinearLayout.LayoutParams) links.getLayoutParams()).topMargin = px(12);
        links.setPadding(px(14), px(4), px(14), px(4));
        buildSettingsRow(links, Mark.EXTERNAL, pal.teal, pal.tealBg,
                tr("Updates", "Обновления"), "github.com/krotname/SplitTimeZone", v -> open("/releases/latest"));
        addDivider(links, px(48));
        buildSettingsRow(links, Mark.EXTERNAL, pal.blue, pal.blueBg,
                tr("Source and help", "Код и справка"), "MIT License", v -> open(ru ? "/blob/main/README.ru.md" : ""));
    }

    private void buildSettingsRow(LinearLayout parent, int icon, int fg, int bg,
                                  String title, String subtitle, View.OnClickListener click) {
        LinearLayout r = row(parent);
        r.setPadding(px(2), px(12), px(2), px(12));
        r.setMinimumHeight(px(58));
        r.setClickable(true);
        r.setFocusable(true);
        r.setBackground(pal.borderlessRipple(px(12)));
        r.setOnClickListener(click);

        FrameLayout bbl = iconBubble(icon, fg, bg, px(36), px(18));
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(px(36), px(36));
        bLp.setMarginEnd(px(12));
        r.addView(bbl, bLp);

        LinearLayout col = column();
        r.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(15);
        t.setTypeface(mediumFont());
        t.setTextColor(pal.ink);
        t.setMaxLines(1);
        col.addView(t, wrap());
        TextView s = new TextView(this);
        s.setText(subtitle);
        s.setTextSize(12);
        s.setTextColor(pal.muted);
        s.setMaxLines(1);
        s.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(s, wrap());

        ImageView chev = new ImageView(this);
        chev.setImageDrawable(new Mark(Mark.NEXT, pal.muted, px(18), 1.9f));
        chev.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        r.addView(chev, new LinearLayout.LayoutParams(px(18), px(18)));
    }

    private void buildDetailPage() {
        LinearLayout page = pages[DETAIL];
        LinearLayout metrics = row(page);
        LinearLayout.LayoutParams mLp = wrap();
        mLp.bottomMargin = px(10);
        metrics.setLayoutParams(mLp);
        metricTabs = buildMetricTile(metrics, tr("Tabs", "Вкладки"), pal.teal);
        metrics.addView(new Space(this), new LinearLayout.LayoutParams(px(8), 1));
        metricScans = buildMetricTile(metrics, tr("Scans", "Проверки"), pal.blue);
        metrics.addView(new Space(this), new LinearLayout.LayoutParams(px(8), 1));
        metricExits = buildMetricTile(metrics, tr("Exits", "Выходы"), pal.violet);
        compactOptional.add(metrics);

        details = new Pages(false);
        page.addView(details, grow());
    }

    private TextView buildMetricTile(LinearLayout parent, String caption, int accentColor) {
        LinearLayout c = column();
        c.setGravity(Gravity.CENTER);
        c.setPadding(px(8), px(10), px(8), px(10));
        c.setBackground(Palette.bordered(pal.surface, pal.line, px(1), px(16)));
        parent.addView(c, new LinearLayout.LayoutParams(0, -2, 1));
        TextView val = new TextView(this);
        val.setText("0");
        val.setTextSize(20);
        val.setTypeface(boldFont());
        val.setTextColor(accentColor);
        val.setFontFeatureSettings("tnum");
        c.addView(val, new LinearLayout.LayoutParams(-2, -2));
        TextView cap = new TextView(this);
        cap.setText(caption);
        cap.setTextSize(11);
        cap.setTextColor(pal.muted);
        cap.setMaxLines(1);
        c.addView(cap, new LinearLayout.LayoutParams(-2, -2));
        return val;
    }

    private void buildPreviewPage() {
        LinearLayout page = pages[PREVIEW];
        preview = new Pages(true);
        page.addView(preview, grow());
        LinearLayout bar = row(page);
        LinearLayout.LayoutParams barLp = wrap();
        barLp.topMargin = px(10);
        bar.setLayoutParams(barLp);
        ctaButton(bar, Mark.COPY, tr("Copy JSON", "Копировать JSON"), true, v -> {
            android.content.ClipboardManager cb = getSystemService(android.content.ClipboardManager.class);
            if (cb != null && !preview.body.isEmpty()) {
                cb.setPrimaryClip(ClipData.newPlainText("SplitTimeZone profile", preview.body));
                Toast.makeText(this, tr("Copied", "Скопировано"), Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void buildBottomNav(LinearLayout shell) {
        navigation = column();
        navigation.setBackgroundColor(pal.navBar);
        View topLine = new View(this);
        topLine.setBackgroundColor(pal.line);
        navigation.addView(topLine, new LinearLayout.LayoutParams(-1, px(1)));

        LinearLayout navRow = row(navigation);
        navRow.setPadding(px(8), px(6), px(8), px(6));
        int[] sym = {Mark.HOME, Mark.RULES, Mark.LINK, Mark.SETTINGS};
        for (int i = 0; i < 4; i++) {
            final int which = i;
            LinearLayout tab = column();
            tab.setGravity(Gravity.CENTER);
            tab.setClickable(true);
            tab.setFocusable(true);
            tab.setMinimumHeight(px(52));
            tab.setContentDescription(titles[i]);
            tab.setTooltipText(titles[i]);
            tab.setBackground(pal.borderlessRipple(px(14)));
            tab.setOnClickListener(v -> display(which));

            FrameLayout pillBox = new FrameLayout(this);
            LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(px(54), px(30));
            tab.addView(pillBox, pLp);
            ImageView ico = new ImageView(this);
            ico.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            pillBox.addView(ico, new FrameLayout.LayoutParams(px(21), px(21), Gravity.CENTER));

            TextView lbl = new TextView(this);
            lbl.setText(titles[i]);
            lbl.setTextSize(11);
            lbl.setSingleLine(true);
            lbl.setEllipsize(TextUtils.TruncateAt.END);
            lbl.setIncludeFontPadding(false);
            LinearLayout.LayoutParams lLp = new LinearLayout.LayoutParams(-2, -2);
            lLp.topMargin = px(3);
            tab.addView(lbl, lLp);

            navTabs[i] = tab;
            navPills[i] = pillBox;
            navIcons[i] = ico;
            navLabels[i] = lbl;
            ico.setTag(sym[i]);
            navRow.addView(tab, new LinearLayout.LayoutParams(0, -2, 1));
        }
        shell.addView(navigation, wrap());
    }

    private void goBack() {
        display(current == TEST || current == PREVIEW ? RULES : current == ABOUT ? SETTINGS : HOME);
    }

    private void display(int index) {
        if (index < 0 || index >= pages.length) index = HOME;
        if (current >= 0 && current != index) {
            View focus = getCurrentFocus();
            if (focus != null) focus.clearFocus();
            hideIme();
        }
        if (!backRegistered && index > HOME) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, backCallback);
            backRegistered = true;
        } else if (backRegistered && index == HOME) {
            getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(backCallback);
            backRegistered = false;
        }
        current = index;
        for (int i = 0; i < pages.length; i++)
            pages[i].setVisibility(i == index ? View.VISIBLE : View.GONE);
        for (int i = 0; i < navTabs.length; i++) {
            boolean sel = i == index;
            navTabs[i].setSelected(sel);
            int col = sel ? pal.ink : pal.muted;
            int sym = (Integer) navIcons[i].getTag();
            navIcons[i].setImageDrawable(new Mark(sym, col, px(21), sel ? 2.15f : 1.8f));
            navLabels[i].setTextColor(col);
            navLabels[i].setTypeface(sel ? boldFont() : Typeface.DEFAULT);
            navPills[i].setBackground(sel ? Palette.rounded(pal.navPill, px(15)) : null);
        }
        heading.setText(index == HOME ? "SplitTimeZone" : titles[index]);
        logo.setVisibility(index == HOME ? View.VISIBLE : View.GONE);
        backBtn.setVisibility(index > SETTINGS ? View.VISIBLE : View.GONE);
        infoTopBtn.setVisibility(index == HOME ? View.VISIBLE : View.GONE);
        refreshBtn.setVisibility(index == HOME || index == DETAIL ? View.VISIBLE : View.GONE);
        stage.setAccessibilityPaneTitle(titles[index]);
        scheduleAdaptive();
    }

    private void toggleService() {
        if (currentRunning) {
            if (rootMode()) {
                showTracked(new AlertDialog.Builder(this)
                        .setTitle(tr("Stop service?", "Остановить службу?"))
                        .setMessage(tr("Stop the service and remove automatic startup?",
                                "Остановить службу и убрать автозапуск?"))
                        .setNegativeButton(android.R.string.cancel, null)
                        .setPositiveButton(tr("Stop", "Остановить"), (d, i) -> command("disable", ""))
                        .create());
            } else {
                command("disable", "");
            }
        } else {
            if (!rootMode() && !getPreferences(0).getBoolean("paired", false)) {
                display(SERVICE);
                pairing();
                return;
            }
            command("resume", "");
        }
    }

    private void runFix(UiState.Fix fix) {
        switch (fix) {
            case PAIR: display(SERVICE); pairing(); break;
            case RULES: display(RULES); break;
            case SERVICE: display(SERVICE); break;
            case RETRY: command("resume", ""); break;
            case CHECK_STATUS: command("status", ""); break;
            default: display(DETAIL); break;
        }
    }

    private void command(String action, String names) {
        top.removeCallbacks(verifyPause);
        if (rootMode()) {
            if (WirelessService.started) { render("stop-first", false); return; }
            Control.submit(getApplicationContext(), action, names);
            return;
        }
        Intent service = new Intent(this, WirelessService.class);
        if (action.equals("status")) {
            render(WirelessService.started ? WirelessService.state : "disabled", false);
            return;
        }
        if (action.equals("disable")) {
            if (WirelessService.started) {
                WirelessService.stoppingManually = true;
                stopService(service);
            } else {
                Control.wirelessChanged("disabled");
            }
            return;
        }
        if (!getPreferences(0).getBoolean("paired", false)) { pairing(); return; }
        if (action.equals("apply")) service.putExtra("domains", names);
        else if (!getPreferences(0).contains("home")) { render("empty", false); return; }
        if (connectionPort != null) {
            String value = connectionPort.getText().toString().trim();
            if (!value.isEmpty()) {
                try { service.putExtra("port", WirelessRules.port(value)); }
                catch (IllegalArgumentException e) {
                    display(SERVICE);
                    connectionPort.setError("1024–65535");
                    return;
                }
            }
        }
        try {
            startForegroundService(service);
            render("starting", false);
            if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                    && !getPreferences(0).getBoolean("asked", false)) {
                getPreferences(0).edit().putBoolean("asked", true).apply();
                requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 1);
            }
        } catch (RuntimeException e) {
            render("observe", false);
        }
    }

    @Override public void render(String value, boolean busy) {
        String devZone = TimeZone.getDefault().getID();
        deviceZoneText.setText(devZone);
        setBusyState(busy);
        if (busy) {
            // Keep previous status & clocks visible while checking (NetMode principle).
            paintHero(UiState.Tone.WORKING);
            if (lastVm == null) {
                heroHeadline.setText(tr("Checking…", "Проверяю…"));
                heroSubtitle.setText(tr("Reading local service status", "Читаем состояние локальной службы"));
            }
            return;
        }
        checkReturn = false;
        UiState.ViewModel vm = parseState(value, devZone);
        lastVm = vm;
        currentRunning = vm.running;
        currentFix = vm.fix;

        if (rootMode()) {
            if (vm.rootActiveSync != null) {
                rootRunning = vm.rootActiveSync;
                getPreferences(0).edit().putBoolean("rootActive", vm.rootActiveSync).apply();
            } else if (!vm.running) {
                rootRunning = false;
            }
        } else {
            rootRunning = false;
        }

        paintHero(vm.tone);
        heroHeadline.setText(vm.headline);
        boolean hasProblem = !vm.problemLabel.isEmpty() && vm.fix != UiState.Fix.NONE;
        if (hasProblem) {
            problemChipText.setText(vm.problemLabel);
            problemChip.setVisibility(View.VISIBLE);
            heroSubtitle.setVisibility(View.GONE);
        } else {
            problemChip.setVisibility(View.GONE);
            heroSubtitle.setVisibility(View.VISIBLE);
            heroSubtitle.setText(vm.subtitle);
        }
        powerFrame.setContentDescription(vm.running
                ? tr("Stop SplitTimeZone service", "Остановить службу SplitTimeZone")
                : tr("Start SplitTimeZone service", "Включить службу SplitTimeZone"));

        updateExitClock(vm);
        if (diagTileSub != null) diagTileSub.setText(vm.diagSummary);
        if (metricTabs != null) metricTabs.setText(String.valueOf(vm.activeTabs));
        if (metricScans != null) metricScans.setText(String.valueOf(vm.cycles));
        if (metricExits != null) metricExits.setText(String.valueOf(vm.requests));
        updateRulesBadge();
        updateServiceCards();

        String report = vm.headline + "\n\n" + vm.detailBody;
        if (!report.equals(lastDetailBody)) {
            lastDetailBody = report;
            details.update(report);
        }
    }

    private void updateExitClock(UiState.ViewModel vm) {
        SharedPreferences prefs = getPreferences(0);
        String liveZone = vm.activeZone;
        if (!liveZone.isEmpty()) {
            prefs.edit().putString("lastExitZone", liveZone).apply();
            showClockZone(liveZone, true);
            return;
        }
        String remembered = prefs.getString("lastExitZone", "");
        if (vm.running && UiState.isValidTimeZone(remembered)) {
            showClockZone(remembered, false);
            return;
        }
        lastClock.setVisibility(View.GONE);
        exitBadge.setVisibility(View.VISIBLE);
        if (vm.running) {
            exitZoneText.setText(tr("Verifies when Chrome opens", "Проверится при открытии Chrome"));
            setPill(exitBadge, tr("waiting", "ждёт"), pal.teal, pal.tealBg);
            styleExitIcon(pal.teal, pal.tealBg);
        } else {
            exitZoneText.setText(tr("Not verified yet", "Ещё не проверен"));
            setPill(exitBadge, "—", pal.gray, pal.grayBg);
            styleExitIcon(pal.gray, pal.grayBg);
        }
    }

    private void showClockZone(String zone, boolean live) {
        lastClock.setTimeZone(zone);
        lastClock.setTextColor(live ? pal.teal : pal.muted);
        lastClock.setVisibility(View.VISIBLE);
        exitBadge.setVisibility(View.GONE);
        exitZoneText.setText(live ? zone : tr("Last · ", "Ранее · ") + zone);
        styleExitIcon(live ? pal.teal : pal.gray, live ? pal.tealBg : pal.grayBg);
    }

    private void styleExitIcon(int fg, int bg) {
        if (exitIconBubble != null) exitIconBubble.setBackground(Palette.circle(bg));
        if (exitIconView != null) exitIconView.setImageDrawable(new Mark(Mark.GLOBE, fg, px(20), 1.9f));
    }

    private UiState.ViewModel parseState(String value, String devZone) {
        if (value != null && value.startsWith("{")) {
            try {
                JSONObject s = new JSONObject(value);
                String phase = s.getString("status");
                if (checkReturn && current == HOME && ("running".equals(phase) || "waiting-zone".equals(phase)))
                    top.postDelayed(verifyPause, 3000);
                long now = SystemClock.elapsedRealtime();
                long scan = s.optLong("lastScan"), checked = s.optLong("checked");
                long scanAge = (scan > 0 && scan <= now) ? (now - scan) / 1000 : -1;
                long chkAge = (checked > 0 && checked <= now) ? (now - checked) / 1000 : -1;
                UiState.Snapshot snap = new UiState.Snapshot(
                        phase, s.optString("zone"), s.optInt("active"), s.optInt("cycles"),
                        s.optInt("requests"), s.optInt("retry"), scanAge, chkAge,
                        s.optString("lastState"), s.optInt("lastApplied"),
                        s.optInt("lastWaiting"), s.optString("lastFailure"));
                return UiState.fromSnapshot(snap, rootMode(), ru, devZone);
            } catch (Exception ignored) {
                return UiState.fromCode("unknown", rootMode(), ru, devZone);
            }
        }
        return UiState.fromCode(value, rootMode(), ru, devZone);
    }

    private void setBusyState(boolean busy) {
        for (View v : actions) {
            v.setEnabled(!busy);
            v.setAlpha(busy ? 0.55f : 1f);
        }
        if (domains != null) domains.setEnabled(!busy);
        if (modeCardWifi != null) modeCardWifi.setEnabled(!busy);
        if (modeCardRoot != null) modeCardRoot.setEnabled(!busy);
    }

    private void paintHero(UiState.Tone tone) {
        if (powerFrame == null || !visible || tone == shownTone) return;
        boolean animate = shownTone != null && shownColors != null && ValueAnimator.areAnimatorsEnabled();
        shownTone = tone;
        int[] target = pal.toneColors(tone);
        glow.show(tone, animate);
        if (tintAnim != null) { tintAnim.cancel(); tintAnim = null; }
        if (!animate) { applyTint(target); return; }
        int[] from = shownColors.clone();
        ArgbEvaluator eval = new ArgbEvaluator();
        tintAnim = ValueAnimator.ofFloat(0f, 1f);
        tintAnim.setDuration(380);
        tintAnim.addUpdateListener(a -> {
            float f = a.getAnimatedFraction();
            int[] cur = new int[from.length];
            for (int i = 0; i < cur.length; i++) cur[i] = (int) eval.evaluate(f, from[i], target[i]);
            applyTint(cur);
        });
        tintAnim.start();
    }

    private void applyTint(int[] c) {
        shownColors = c;
        powerFill.setColors(new int[]{c[0], c[1]});
        heroHeadline.setTextColor(c[2]);
        glow.setColors(c[0], c[1]);
    }

    private void bounce(View view) {
        if (!ValueAnimator.areAnimatorsEnabled()) return;
        view.animate().cancel();
        view.animate().scaleX(0.93f).scaleY(0.93f).setDuration(85)
                .setInterpolator(new DecelerateInterpolator())
                .withEndAction(() -> view.animate().scaleX(1f).scaleY(1f).setDuration(200)
                        .setInterpolator(new OvershootInterpolator(2.8f)).start())
                .start();
    }

    private void showTracked(Dialog dialog) {
        openDialogs.add(dialog);
        dialog.setOnDismissListener(d -> openDialogs.remove(dialog));
        if (!isFinishing() && !isDestroyed()) dialog.show();
    }

    private void appearance() {
        String[] values = {tr("System", "Как в системе"), tr("Light", "Светлое"), tr("Dark", "Тёмное")};
        showTracked(new AlertDialog.Builder(this)
                .setTitle(tr("Appearance", "Оформление"))
                .setSingleChoiceItems(values, getPreferences(0).getInt("theme", 0), (dialog, index) -> {
                    dialog.dismiss();
                    getPreferences(0).edit().putInt("theme", index).apply();
                    recreate();
                }).create());
    }

    private String themeName(int t) {
        return t == 1 ? tr("Light", "Светлое") : t == 2 ? tr("Dark", "Тёмное") : tr("System", "Как в системе");
    }

    private String languageName() {
        LocaleManager manager = getSystemService(LocaleManager.class);
        LocaleList locales = manager == null ? LocaleList.getEmptyLocaleList() : manager.getApplicationLocales();
        if (locales.isEmpty()) return tr("System", "Как в системе");
        return ru ? "Русский" : "English";
    }

    private void language() {
        LocaleManager manager = getSystemService(LocaleManager.class);
        if (manager == null) return;
        LocaleList locales = manager.getApplicationLocales();
        String[] values = {tr("System", "Как в системе"), "English", "Русский"};
        showTracked(new AlertDialog.Builder(this)
                .setTitle(tr("Language", "Язык"))
                .setSingleChoiceItems(values, locales.isEmpty() ? 0 : ru ? 2 : 1, (dialog, index) -> {
                    dialog.dismiss();
                    manager.setApplicationLocales(LocaleList.forLanguageTags(index == 0 ? "" : index == 1 ? "en" : "ru"));
                }).create());
    }

    private void configure() {
        final String names;
        try { names = String.join("\n", Domains.parse(domains.getText().toString())); }
        catch (IllegalArgumentException ex) {
            updateRulesBadge();
            if (rulesErrorText != null) {
                rulesErrorText.setText(tr("Enter hostnames only, one per line", "Введите домены без ссылок, по одному на строку"));
                rulesErrorText.setVisibility(View.VISIBLE);
            }
            return;
        }
        showTracked(new AlertDialog.Builder(this)
                .setTitle(tr("Save home Wi-Fi?", "Сохранить домашнюю сеть?"))
                .setMessage(!rootMode()
                        ? tr("Allow local debugging of Chrome tabs on this Wi-Fi? Android keeps its own time zone. Exit checks use cleanip.io, ipinfo.io and ipwho.is.",
                             "Разрешить локальную отладку вкладок Chrome в этой сети? Часовой пояс Android сохранится. Проверки IP через cleanip.io, ipinfo.io и ipwho.is.")
                        : tr("Save the current gateway, enable startup with root and allow local Chrome debugging for time zones?",
                             "Сохранить текущий шлюз, включить автозапуск через root и разрешить локальную отладку Chrome для смены пояса?"))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (d, i) -> { display(HOME); command("apply", names); })
                .create());
    }

    private void pairing() {
        if (WirelessService.started) { render("stop-first", false); return; }
        LinearLayout pane = column();
        pane.setPadding(px(20), px(12), px(20), px(8));
        TextView info = new TextView(this);
        info.setText(tr("Open Developer options → Wireless debugging → Pair device with pairing code. Use trusted Wi-Fi only.",
                "Для разработчиков → Беспроводная отладка → Подключить по коду. Только в доверенной сети."));
        info.setTextSize(14);
        info.setTextColor(pal.muted);
        info.setLineSpacing(0, 1.15f);
        pane.addView(info, wrap());

        EditText pairPort = styledInput(pane, tr("Pairing port (e.g. 37123)", "Порт сопряжения"),
                InputType.TYPE_CLASS_NUMBER, 5);
        pairPort.setSaveEnabled(false);
        ((LinearLayout.LayoutParams) pairPort.getLayoutParams()).topMargin = px(12);

        EditText code = styledInput(pane, tr("Six-digit pairing code", "Код из шести цифр"),
                InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD, 6);
        code.setSaveEnabled(false);
        ((LinearLayout.LayoutParams) code.getLayoutParams()).topMargin = px(8);

        TextView err = inlineError(pane);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(tr("Pair this phone", "Сопряжение по коду"))
                .setView(pane)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(tr("Pair", "Подключить"), null)
                .create();
        if (dialog.getWindow() != null) dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        openDialogs.add(dialog);
        dialog.setOnDismissListener(d -> { code.getText().clear(); openDialogs.remove(dialog); });
        if (!isFinishing() && !isDestroyed()) dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            final int p;
            try { p = WirelessRules.port(pairPort.getText().toString().trim()); }
            catch (IllegalArgumentException ex) {
                err.setText(tr("Pairing port must be 1024–65535", "Порт должен быть от 1024 до 65535"));
                err.setVisibility(View.VISIBLE);
                return;
            }
            String value = code.getText().toString().trim();
            if (!WirelessRules.code(value)) {
                err.setText(tr("Enter the exact six-digit code", "Введите ровно шесть цифр кода"));
                err.setVisibility(View.VISIBLE);
                return;
            }
            dialog.dismiss();
            display(HOME);
            Control.submit(getApplicationContext(), "pair", p + " " + value);
        });
    }

    private void openDeveloperOptions() {
        try { startActivity(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)); }
        catch (ActivityNotFoundException e) {
            try { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
            catch (ActivityNotFoundException ignored) {}
        }
    }

    private void requestOrOpenNotifications() {
        if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, tr("Notifications enabled", "Уведомления уже включены"), Toast.LENGTH_SHORT).show();
            return;
        }
        if (!getPreferences(0).getBoolean("asked", false) || shouldShowRequestPermissionRationale(android.Manifest.permission.POST_NOTIFICATIONS)) {
            getPreferences(0).edit().putBoolean("asked", true).apply();
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 1);
        } else {
            Intent i = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
            try { startActivity(i); } catch (ActivityNotFoundException ignored) {}
        }
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        updateServiceCards();
    }

    private String version() {
        try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionName; }
        catch (PackageManager.NameNotFoundException e) { return ""; }
    }

    private void open(String suffix) {
        try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/krotname/SplitTimeZone" + suffix))); }
        catch (ActivityNotFoundException e) {
            Toast.makeText(this, tr("No browser available", "Браузер недоступен"), Toast.LENGTH_LONG).show();
        }
    }

    // --- Reusable clean UI primitives (NetMode + ADB SSH Tunnel visual language) ---

    private LinearLayout column() {
        LinearLayout group = new LinearLayout(this);
        group.setOrientation(LinearLayout.VERTICAL);
        return group;
    }

    private LinearLayout row(LinearLayout group) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        group.addView(r, wrap());
        return r;
    }

    private LinearLayout card(LinearLayout parent, boolean fill) {
        LinearLayout b = column();
        b.setBackground(Palette.bordered(pal.surface, pal.line, px(1), px(20)));
        b.setPadding(px(16), px(12), px(16), px(12));
        parent.addView(b, fill ? grow() : wrap());
        return b;
    }

    private void addDivider(LinearLayout parent, int startInsetPx) {
        View line = new View(this);
        line.setBackgroundColor(pal.line);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, px(1));
        lp.setMarginStart(startInsetPx);
        parent.addView(line, lp);
    }

    private FrameLayout iconBubble(int sym, int fg, int bg, int boxPx, int iconPx) {
        FrameLayout box = new FrameLayout(this);
        box.setBackground(Palette.circle(bg));
        box.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        ImageView iv = new ImageView(this);
        iv.setImageDrawable(new Mark(sym, fg, iconPx, 1.9f));
        iv.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        box.addView(iv, new FrameLayout.LayoutParams(iconPx, iconPx, Gravity.CENTER));
        return box;
    }

    private FrameLayout iconButton(LinearLayout parent, int sym, int color, String desc, View.OnClickListener click) {
        FrameLayout btn = new FrameLayout(this);
        btn.setClickable(true);
        btn.setFocusable(true);
        btn.setContentDescription(desc);
        btn.setTooltipText(desc);
        btn.setBackground(pal.borderlessRipple(px(22)));
        btn.setOnClickListener(click);
        ImageView iv = new ImageView(this);
        iv.setImageDrawable(new Mark(sym, color, px(21), 1.95f));
        iv.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        btn.addView(iv, new FrameLayout.LayoutParams(px(21), px(21), Gravity.CENTER));
        parent.addView(btn, new LinearLayout.LayoutParams(px(44), px(44)));
        return btn;
    }

    private FrameLayout squareIconBtn(LinearLayout parent, int sym, int color, String desc, View.OnClickListener click) {
        FrameLayout btn = new FrameLayout(this);
        btn.setClickable(true);
        btn.setFocusable(true);
        btn.setContentDescription(desc);
        btn.setTooltipText(desc);
        btn.setBackground(pal.ripple(pal.surface, pal.line, px(1), px(16)));
        btn.setOnClickListener(click);
        ImageView iv = new ImageView(this);
        iv.setImageDrawable(new Mark(sym, color, px(20), 1.95f));
        iv.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        btn.addView(iv, new FrameLayout.LayoutParams(px(20), px(20), Gravity.CENTER));
        parent.addView(btn, new LinearLayout.LayoutParams(px(50), px(50)));
        return btn;
    }

    private LinearLayout ctaButton(LinearLayout parent, int sym, String label, boolean primary, View.OnClickListener click) {
        LinearLayout btn = new LinearLayout(this);
        btn.setOrientation(LinearLayout.HORIZONTAL);
        btn.setGravity(Gravity.CENTER);
        btn.setClickable(true);
        btn.setFocusable(true);
        btn.setPadding(px(14), 0, px(14), 0);
        btn.setContentDescription(label);
        btn.setBackground(primary
                ? pal.ripple(pal.ctaBg, 0, 0, px(18))
                : pal.ripple(pal.surface, pal.line, px(1), px(18)));
        btn.setOnClickListener(click);

        int fg = primary ? pal.ctaInk : pal.ink;
        ImageView iv = new ImageView(this);
        iv.setImageDrawable(new Mark(sym, fg, px(18), 2.1f));
        iv.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        btn.addView(iv, new LinearLayout.LayoutParams(px(18), px(18)));
        btn.addView(new Space(this), new LinearLayout.LayoutParams(px(8), 1));

        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextSize(15);
        tv.setTypeface(boldFont());
        tv.setTextColor(fg);
        tv.setMaxLines(1);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        btn.addView(tv, new LinearLayout.LayoutParams(-2, -2));

        parent.addView(btn, new LinearLayout.LayoutParams(0, px(50), 1));
        return btn;
    }

    private TextView pill(String text, int fg, int bg) {
        TextView p = new TextView(this);
        p.setText(text);
        p.setTextSize(12);
        p.setTypeface(mediumFont());
        p.setTextColor(fg);
        p.setPadding(px(10), px(4), px(10), px(4));
        p.setBackground(Palette.rounded(bg, px(12)));
        p.setMaxLines(1);
        return p;
    }

    private void setPill(TextView p, String text, int fg, int bg) {
        p.setText(text);
        p.setTextColor(fg);
        p.setBackground(Palette.rounded(bg, px(12)));
    }

    private EditText styledInput(LinearLayout parent, String hint, int inputType, int maxLen) {
        EditText field = new EditText(this);
        field.setHint(hint);
        field.setSingleLine(true);
        field.setTextSize(15);
        field.setTextColor(pal.ink);
        field.setHintTextColor(pal.muted);
        field.setInputType(inputType);
        field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(maxLen)});
        field.setBackground(Palette.bordered(pal.surface2, pal.line, px(1), px(14)));
        field.setPadding(px(14), px(11), px(14), px(11));
        field.setMinimumHeight(px(48));
        field.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        parent.addView(field, wrap());
        return field;
    }

    private TextView inlineError(LinearLayout parent) {
        TextView v = new TextView(this);
        v.setTextSize(13);
        v.setTextColor(pal.rose);
        v.setCompoundDrawablesRelativeWithIntrinsicBounds(new Mark(Mark.WARNING, pal.rose, px(16), 2f), null, null, null);
        v.setCompoundDrawablePadding(px(8));
        v.setGravity(Gravity.CENTER_VERTICAL);
        v.setBackground(Palette.rounded(pal.roseBg, px(12)));
        v.setPadding(px(12), px(8), px(12), px(8));
        v.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        v.setVisibility(View.GONE);
        LinearLayout.LayoutParams lp = wrap();
        lp.topMargin = px(8);
        parent.addView(v, lp);
        return v;
    }

    /** Paginated text container: keeps all screens scroll-free; hides pager bar when content fits on 1 page. */
    private final class Pages extends LinearLayout {
        String body = "";
        private final TextView text, count;
        private final LinearLayout bar;
        private final FrameLayout prev, next;
        private final List<Integer> starts = new ArrayList<>();
        private int page;

        Pages(boolean mono) {
            super(MainActivity.this);
            setOrientation(VERTICAL);
            LinearLayout box = card(this, true);
            box.setBackground(Palette.bordered(mono ? pal.surface2 : pal.surface, pal.line, px(1), px(20)));
            box.setPadding(px(14), px(12), px(14), px(12));
            text = new TextView(MainActivity.this);
            text.setTextSize(mono ? 13 : 15);
            text.setTextColor(pal.ink);
            text.setLineSpacing(0, 1.25f);
            if (mono) text.setTypeface(Typeface.MONOSPACE);
            text.setTextIsSelectable(true);
            text.setIncludeFontPadding(false);
            text.setBreakStrategy(Layout.BREAK_STRATEGY_SIMPLE);
            text.setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE);
            text.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            box.addView(text, grow());

            bar = row(this);
            bar.setPadding(0, px(6), 0, 0);
            prev = iconButton(bar, Mark.BACK, pal.ink, tr("Previous page", "Предыдущая страница"), v -> { page--; showPage(); });
            count = new TextView(MainActivity.this);
            count.setTextSize(13);
            count.setTypeface(mediumFont());
            count.setTextColor(pal.muted);
            count.setGravity(Gravity.CENTER);
            count.setFontFeatureSettings("tnum");
            bar.addView(count, new LayoutParams(0, px(40), 1));
            next = iconButton(bar, Mark.NEXT, pal.ink, tr("Next page", "Следующая страница"), v -> { page++; showPage(); });
            bar.setVisibility(View.GONE);
            text.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
                if (r - l != or - ol || b - t != ob - ot) paginate();
            });
        }

        void set(String report) {
            page = 0;
            update(report);
        }

        void update(String report) {
            body = report == null ? "" : report;
            paginate();
        }

        private void paginate() {
            int w = text.getWidth() - text.getCompoundPaddingLeft() - text.getCompoundPaddingRight();
            int h = text.getHeight() - text.getCompoundPaddingTop() - text.getCompoundPaddingBottom();
            if (w < 1 || h < 1) return;
            Layout layout = StaticLayout.Builder.obtain(body, 0, body.length(), text.getPaint(), w)
                    .setLineSpacing(text.getLineSpacingExtra(), text.getLineSpacingMultiplier())
                    .setIncludePad(false)
                    .setBreakStrategy(Layout.BREAK_STRATEGY_SIMPLE)
                    .build();
            starts.clear();
            starts.add(0);
            int origin = 0;
            for (int i = 1; i < layout.getLineCount(); i++) {
                if (layout.getLineBottom(i) - origin > h) {
                    starts.add(layout.getLineStart(i));
                    origin = layout.getLineTop(i);
                }
            }
            showPage();
        }

        private void showPage() {
            if (starts.isEmpty()) return;
            page = Math.max(0, Math.min(page, starts.size() - 1));
            text.setText(body.substring(starts.get(page),
                    page + 1 < starts.size() ? starts.get(page + 1) : body.length()));
            boolean multi = starts.size() > 1;
            bar.setVisibility(multi ? View.VISIBLE : View.GONE);
            if (multi) {
                count.setText((page + 1) + " / " + starts.size());
                prev.setEnabled(page > 0);
                next.setEnabled(page + 1 < starts.size());
                prev.setAlpha(prev.isEnabled() ? 1f : 0.32f);
                next.setAlpha(next.isEnabled() ? 1f : 0.32f);
            }
        }
    }
}

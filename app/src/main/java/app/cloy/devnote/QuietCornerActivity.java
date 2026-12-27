package app.cloy.devnote;

import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import java.util.ArrayList;
import java.util.List;

import app.cloy.data.Prefs;
import app.cloy.ui.CloyTheme;
import app.cloy.ui.CosmicBurstView;

/**
 * Hidden "Quiet Corner" space unlocked by tapping the cursive Cloy wordmark 3 times.
 * 100% offline, self-contained inside app.cloy.devnote, featuring:
 *  - Zen Pond Ripples (featured top card)
 *  - Firefly Drift (twilight moon meadow)
 *  - Bubble Burst (giant bubble-filled shapes, no labels, crisp shockwave burst + pop sound)
 *  - Notebook Tic-Tac-Toe (vs Friendly Bot or With Friend)
 *  - Lazy Hallway Snake (soft wrap-around, swipe + D-pad)
 *  - Did you know? (100 unique college-student truths, Back & Next, zero counters)
 */
public class QuietCornerActivity extends AppCompatActivity {
    private boolean sunset;
    private boolean dark;
    private int textPrimary, textSecondary, cardBg, borderCol, accentCol;

    private TextView tvEyebrow, tvTitle, tvBackIcon, tvNote, btnReturn;
    private ScrollView hubScroll;
    private LinearLayout stageWrap;
    private FrameLayout stageSlot;
    private CosmicBurstView burstOverlay;

    private final NoteDeck pondDeck = new NoteDeck(DidYouKnowData.POND_NOTES);
    private final NoteDeck fireDeck = new NoteDeck(DidYouKnowData.FIRE_NOTES);
    private final NoteDeck bubbleDeck = new NoteDeck(DidYouKnowData.BUBBLE_NOTES);
    private final NoteDeck tttWinDeck = new NoteDeck(DidYouKnowData.TTT_WIN_NOTES);
    private final NoteDeck tttBotWinDeck = new NoteDeck(DidYouKnowData.TTT_BOT_WIN_NOTES);
    private final NoteDeck tttDrawDeck = new NoteDeck(DidYouKnowData.TTT_DRAW_NOTES);
    private final NoteDeck snakeWallDeck = new NoteDeck(DidYouKnowData.SNAKE_WALL_NOTES);
    private final NoteDeck snakeFoodDeck = new NoteDeck(DidYouKnowData.SNAKE_FOOD_NOTES);
    private boolean isFaculty;
    private String[][] dykPool;
    private NoteDeck dykDeck;
    private final List<Integer> dykHistory = new ArrayList<>();
    private int dykPos = -1;
    private boolean inTool = false;
    private LazySnakeView activeSnake = null;

    private static NoteDeck buildDykDeck(String[][] pool) {
        String[] idxs = new String[pool.length];
        for (int i = 0; i < idxs.length; i++) idxs[i] = String.valueOf(i);
        return new NoteDeck(idxs);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        isFaculty = new Prefs(this).isFaculty();
        dykPool = isFaculty ? FacultyDidYouKnowData.DYK_ITEMS : DidYouKnowData.DYK_ITEMS;
        dykDeck = buildDykDeck(dykPool);
        sunset = CloyTheme.isSunset(this);
        dark = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;

        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            getWindow().setStatusBarContrastEnforced(false);
            getWindow().setNavigationBarContrastEnforced(false);
        }
        WindowInsetsControllerCompat ctrl = WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        if (ctrl != null) {
            ctrl.setAppearanceLightStatusBars(!dark);
            ctrl.setAppearanceLightNavigationBars(!dark);
        }

        textPrimary = dark ? Color.parseColor("#F8FAFC") : Color.parseColor("#0F172A");
        textSecondary = dark ? Color.parseColor("#CBD5E1") : Color.parseColor("#475569");
        cardBg = dark ? Color.argb(210, 30, 41, 59) : Color.argb(232, 255, 255, 255);
        borderCol = dark ? Color.argb(30, 255, 255, 255) : Color.argb(22, 15, 23, 42);
        accentCol = Color.parseColor(sunset ? "#DB2777" : "#0284C7");

        FrameLayout outer = new FrameLayout(this);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                dark ? (sunset
                        ? new int[]{Color.parseColor("#14091D"), Color.parseColor("#2A1335"), Color.parseColor("#14091D")}
                        : new int[]{Color.parseColor("#090F1E"), Color.parseColor("#0F2442"), Color.parseColor("#090F1E")})
                        : (sunset
                        ? new int[]{Color.parseColor("#FFF8F6"), Color.parseColor("#FCE7F3"), Color.parseColor("#FFEDD5")}
                        : new int[]{Color.parseColor("#F5F8FD"), Color.parseColor("#E0F2FE"), Color.parseColor("#EEF2FF")}));
        outer.setBackground(bg);

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        outer.addView(content, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Header: Back | Secret Keyhole emblem + title | clickable cursive Cloy
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(16), dp(12), dp(16), dp(10));

        tvBackIcon = new TextView(this);
        tvBackIcon.setText("×");
        tvBackIcon.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f);
        tvBackIcon.setTypeface(null, Typeface.BOLD);
        tvBackIcon.setTextColor(textPrimary);
        tvBackIcon.setGravity(Gravity.CENTER);
        GradientDrawable backBg = new GradientDrawable();
        backBg.setShape(GradientDrawable.OVAL);
        backBg.setColor(cardBg);
        backBg.setStroke(dp(1), borderCol);
        tvBackIcon.setBackground(backBg);
        tvBackIcon.setElevation(dp(3));
        tvBackIcon.setClickable(true);
        tvBackIcon.setFocusable(true);
        tvBackIcon.setOnClickListener(v -> {
            if (inTool) showHub();
            else finishQuiet();
        });
        header.addView(tvBackIcon, new LinearLayout.LayoutParams(dp(42), dp(42)));

        LinearLayout mid = new LinearLayout(this);
        mid.setOrientation(LinearLayout.HORIZONTAL);
        mid.setGravity(Gravity.CENTER);
        mid.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        View emblem = createKeyholeBadge();
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(dp(36), dp(36));
        elp.rightMargin = dp(10);
        mid.addView(emblem, elp);

        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        tvEyebrow = new TextView(this);
        tvEyebrow.setText("QUIET CORNER");
        tvEyebrow.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f);
        tvEyebrow.setTypeface(null, Typeface.BOLD);
        tvEyebrow.setLetterSpacing(0.18f);
        tvEyebrow.setTextColor(textSecondary);
        tvTitle = new TextView(this);
        tvTitle.setText("Hidden Space");
        tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        tvTitle.setTextColor(textPrimary);
        titles.addView(tvEyebrow);
        titles.addView(tvTitle);
        mid.addView(titles);
        header.addView(mid);

        TextView brand = new TextView(this);
        brand.setText("Cloy");
        brand.setTypeface(Typeface.create("cursive", Typeface.BOLD), Typeface.BOLD);
        brand.setTextSize(TypedValue.COMPLEX_UNIT_SP, 23f);
        brand.setTextColor(accentCol);
        brand.setPadding(dp(8), dp(4), dp(4), dp(4));
        brand.setClickable(true);
        brand.setFocusable(true);
        brand.setOnClickListener(v -> {
            if (burstOverlay != null) {
                int[] ol = new int[2], wl = new int[2];
                burstOverlay.getLocationOnScreen(ol);
                v.getLocationOnScreen(wl);
                burstOverlay.burstCosmic(wl[0] - ol[0] + v.getWidth() * 0.5f,
                        wl[1] - ol[1] + v.getHeight() * 0.5f, sunset);
            }
        });
        header.addView(brand);
        content.addView(header);

        // Hub ScrollView
        hubScroll = new ScrollView(this);
        hubScroll.setVerticalScrollBarEnabled(false);
        hubScroll.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        hubScroll.addView(buildHub());
        content.addView(hubScroll);

        // Active tool stage
        stageWrap = new LinearLayout(this);
        stageWrap.setOrientation(LinearLayout.VERTICAL);
        stageWrap.setVisibility(View.GONE);
        stageWrap.setPadding(dp(16), dp(2), dp(16), dp(6));
        stageWrap.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        tvNote = new TextView(this);
        tvNote.setGravity(Gravity.CENTER);
        tvNote.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        tvNote.setTypeface(null, Typeface.BOLD);
        tvNote.setTextColor(textPrimary);
        tvNote.setPadding(dp(14), dp(8), dp(14), dp(8));
        GradientDrawable noteBg = new GradientDrawable();
        noteBg.setCornerRadius(dp(18));
        noteBg.setColor(cardBg);
        noteBg.setStroke(dp(1), borderCol);
        tvNote.setBackground(noteBg);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nlp.bottomMargin = dp(10);
        stageWrap.addView(tvNote, nlp);

        stageSlot = new FrameLayout(this);
        stageSlot.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        stageWrap.addView(stageSlot);
        content.addView(stageWrap);

        // Single clean bottom exit button: ← Return to Timetable (on Hub) / ← Back to Hidden Space (in Game)
        LinearLayout foot = new LinearLayout(this);
        foot.setPadding(dp(16), dp(10), dp(16), dp(16));
        btnReturn = new TextView(this);
        btnReturn.setText("← Return to Timetable");
        btnReturn.setGravity(Gravity.CENTER);
        btnReturn.setTextColor(Color.WHITE);
        btnReturn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        btnReturn.setTypeface(null, Typeface.BOLD);
        btnReturn.setPadding(0, dp(13), 0, dp(13));
        GradientDrawable retBg = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                sunset ? new int[]{Color.parseColor("#EA580C"), Color.parseColor("#DB2777")}
                        : new int[]{Color.parseColor("#0284C7"), Color.parseColor("#4F46E5")});
        retBg.setCornerRadius(dp(999));
        btnReturn.setBackground(retBg);
        btnReturn.setClickable(true);
        btnReturn.setFocusable(true);
        btnReturn.setOnClickListener(v -> {
            if (inTool) showHub();
            else finishQuiet();
        });
        foot.addView(btnReturn, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        content.addView(foot);

        // Global star burst overlay
        burstOverlay = new CosmicBurstView(this);
        outer.addView(burstOverlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        ViewCompat.setOnApplyWindowInsetsListener(outer, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            content.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });

        setContentView(outer);
    }

    private View createKeyholeBadge() {
        return new View(this) {
            private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Path path = new Path();
            private final RectF rf = new RectF();
            @Override
            protected void onDraw(Canvas c) {
                float w = getWidth(), h = getHeight();
                rf.set(0, 0, w, h);
                paint.setShader(new LinearGradient(0, 0, w, h,
                        Color.parseColor("#0F172A"), Color.parseColor("#1E3A8A"), Shader.TileMode.CLAMP));
                c.drawRoundRect(rf, w * 0.32f, h * 0.32f, paint);
                paint.setShader(null);

                // Glowing keyhole silhouette
                paint.setColor(Color.parseColor("#BAE6FD"));
                c.drawCircle(w * 0.5f, h * 0.39f, w * 0.19f, paint);
                path.reset();
                path.moveTo(w * 0.42f, h * 0.48f);
                path.lineTo(w * 0.58f, h * 0.48f);
                path.lineTo(w * 0.64f, h * 0.78f);
                path.lineTo(w * 0.36f, h * 0.78f);
                path.close();
                c.drawPath(path, paint);

                // Tiny inner star spark
                paint.setColor(Color.parseColor("#0F172A"));
                c.drawCircle(w * 0.5f, h * 0.39f, w * 0.065f, paint);
            }
        };
    }

    private LinearLayout buildHub() {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(16), dp(6), dp(16), dp(18));

        // 1. Zen Pond Ripples — Calm Water Hero Card with subtle concentric arcs
        FrameLayout heroWrap = new FrameLayout(this);
        GradientDrawable heroBg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                sunset ? new int[]{Color.parseColor("#F97316"), Color.parseColor("#DB2777"), Color.parseColor("#7C3AED")}
                        : new int[]{Color.parseColor("#0EA5E9"), Color.parseColor("#2563EB"), Color.parseColor("#4F46E5")});
        heroBg.setCornerRadius(dp(24));
        heroWrap.setBackground(heroBg);
        heroWrap.setClipToOutline(true);
        heroWrap.setClickable(true);
        heroWrap.setFocusable(true);
        heroWrap.setOnClickListener(v -> openPond());

        View rippleArt = new View(this) {
            private final Paint rp = new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(Canvas c) {
                rp.setStyle(Paint.Style.STROKE);
                rp.setColor(Color.argb(62, 255, 255, 255));
                float cx = getWidth() * 0.88f, cy = getHeight() * 0.86f;
                rp.setStrokeWidth(dpf(2f)); c.drawCircle(cx, cy, dpf(22f), rp);
                rp.setStrokeWidth(dpf(1.6f)); c.drawCircle(cx, cy, dpf(42f), rp);
                rp.setStrokeWidth(dpf(1.2f)); c.drawCircle(cx, cy, dpf(64f), rp);
            }
        };
        heroWrap.addView(rippleArt, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setPadding(dp(20), dp(18), dp(20), dp(18));

        TextView hBadge = new TextView(this);
        hBadge.setText("CALM WATER");
        hBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
        hBadge.setTypeface(null, Typeface.BOLD);
        hBadge.setLetterSpacing(0.14f);
        hBadge.setTextColor(Color.WHITE);
        hBadge.setPadding(dp(10), dp(4), dp(10), dp(4));
        GradientDrawable hb = new GradientDrawable();
        hb.setCornerRadius(dp(999));
        hb.setColor(Color.argb(56, 255, 255, 255));
        hBadge.setBackground(hb);
        hero.addView(hBadge, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView hTitle = new TextView(this);
        hTitle.setText("Zen Pond Ripples");
        hTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f);
        hTitle.setTypeface(null, Typeface.BOLD);
        hTitle.setTextColor(Color.WHITE);
        LinearLayout.LayoutParams htlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        htlp.topMargin = dp(10);
        hero.addView(hTitle, htlp);

        TextView hSub = new TextView(this);
        hSub.setText("Tap or glide for soft water rings");
        hSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        hSub.setTextColor(Color.argb(230, 255, 255, 255));
        LinearLayout.LayoutParams hslp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hslp.topMargin = dp(3);
        hero.addView(hSub, hslp);

        heroWrap.addView(hero, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams heroLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        heroLp.bottomMargin = dp(12);
        col.addView(heroWrap, heroLp);

        // 2. Firefly Drift — Deep Twilight Moon Garden Card
        FrameLayout fireWrap = new FrameLayout(this);
        GradientDrawable fcBg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                sunset ? new int[]{Color.parseColor("#1D0B33"), Color.parseColor("#6D285E")}
                        : new int[]{Color.parseColor("#09152E"), Color.parseColor("#164E63"), Color.parseColor("#0F766E")});
        fcBg.setCornerRadius(dp(24));
        fireWrap.setBackground(fcBg);
        fireWrap.setClipToOutline(true);
        fireWrap.setClickable(true);
        fireWrap.setFocusable(true);
        fireWrap.setOnClickListener(v -> openFirefly());

        View fireArt = new View(this) {
            private final Paint fp = new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(Canvas c) {
                float w = getWidth(), h = getHeight();
                fp.setColor(Color.argb(55, 254, 240, 138));
                c.drawCircle(w - dp(40), dp(26), dp(22), fp);
                fp.setColor(Color.argb(235, 254, 240, 138));
                c.drawCircle(w - dp(40), dp(26), dp(11), fp);
                fp.setColor(Color.parseColor("#FDE047"));
                c.drawCircle(w - dp(74), h * 0.68f, dpf(3f), fp);
                c.drawCircle(w - dp(22), h * 0.72f, dpf(2.4f), fp);
                fp.setColor(Color.parseColor("#BAE6FD"));
                c.drawCircle(w - dp(58), dp(18), dpf(2.2f), fp);
            }
        };
        fireWrap.addView(fireArt, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout fireCard = new LinearLayout(this);
        fireCard.setOrientation(LinearLayout.VERTICAL);
        fireCard.setPadding(dp(18), dp(16), dp(80), dp(16));

        TextView fBadge = new TextView(this);
        fBadge.setText("NIGHT GARDEN");
        fBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
        fBadge.setTypeface(null, Typeface.BOLD);
        fBadge.setLetterSpacing(0.14f);
        fBadge.setTextColor(Color.parseColor("#FDE68A"));
        fireCard.addView(fBadge);

        TextView fTitle = new TextView(this);
        fTitle.setText("Firefly Drift");
        fTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16.5f);
        fTitle.setTypeface(null, Typeface.BOLD);
        fTitle.setTextColor(Color.WHITE);
        LinearLayout.LayoutParams ftlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ftlp.topMargin = dp(4);
        fireCard.addView(fTitle, ftlp);

        TextView fSub = new TextView(this);
        fSub.setText("Glowing fireflies orbit your touch");
        fSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        fSub.setTextColor(Color.argb(215, 224, 242, 254));
        LinearLayout.LayoutParams fslp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        fslp.topMargin = dp(2);
        fireCard.addView(fSub, fslp);

        fireWrap.addView(fireCard, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams fcLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        fcLp.bottomMargin = dp(12);
        col.addView(fireWrap, fcLp);

        // 2x2 EQUALLY RICH GAMES GRID
        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(2);
        grid.setUseDefaultMargins(false);

        addRichHubTile(grid,
                new int[]{Color.parseColor("#EC4899"), Color.parseColor("#8B5CF6"), Color.parseColor("#38BDF8")},
                "A · 7 · ★", true,
                "Bubble Burst", "Letters, numbers & shapes",
                createBubbleArt(), v -> openBubbles());

        addRichHubTile(grid,
                new int[]{Color.parseColor("#334155"), Color.parseColor("#1E293B"), Color.parseColor("#475569")},
                null, false,
                "Tic-Tac-Toe", "vs Bot or Friend",
                createTttArt(), v -> openTtt());

        addRichHubTile(grid,
                new int[]{Color.parseColor("#059669"), Color.parseColor("#0D9488"), Color.parseColor("#155E75")},
                null, false,
                "Lazy Snake", "Drag & swipe anywhere",
                createSnakeArt(), v -> openSnake());

        addRichHubTile(grid,
                new int[]{Color.parseColor("#6366F1"), Color.parseColor("#7C3AED"), Color.parseColor("#DB2777")},
                "✦  " + dykPool.length, true,
                "Did you know?", isFaculty ? "Faculty stacked cards" : "Fresh stacked cards",
                null, v -> openDyk());

        col.addView(grid);
        return col;
    }

    private void addRichHubTile(GridLayout grid, int[] gradColors, String pillText, boolean showPill,
                                String title, String sub, View miniArt, View.OnClickListener click) {
        FrameLayout wrap = new FrameLayout(this);
        GradientDrawable gd = new GradientDrawable(GradientDrawable.Orientation.TL_BR, gradColors);
        gd.setCornerRadius(dp(24));
        wrap.setBackground(gd);
        wrap.setClipToOutline(true);
        wrap.setClickable(true);
        wrap.setFocusable(true);
        wrap.setOnClickListener(click);

        LinearLayout inner = new LinearLayout(this);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setPadding(dp(15), dp(15), dp(15), dp(15));
        inner.setMinimumHeight(dp(136));

        // Top artwork / pill row
        FrameLayout topSlot = new FrameLayout(this);
        LinearLayout.LayoutParams topLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(38));
        topSlot.setLayoutParams(topLp);
        if (showPill && pillText != null) {
            TextView pill = new TextView(this);
            pill.setText(pillText);
            pill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
            pill.setTypeface(null, Typeface.BOLD);
            pill.setTextColor(Color.WHITE);
            pill.setPadding(dp(9), dp(4), dp(9), dp(4));
            GradientDrawable pb = new GradientDrawable();
            pb.setCornerRadius(dp(999));
            pb.setColor(Color.argb(62, 255, 255, 255));
            pill.setBackground(pb);
            topSlot.addView(pill, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.START | Gravity.CENTER_VERTICAL));
        }
        if (miniArt != null) {
            topSlot.addView(miniArt, new FrameLayout.LayoutParams(
                    dp(showPill ? 24 : 56), dp(showPill ? 24 : 36),
                    (showPill ? Gravity.END : Gravity.START) | Gravity.CENTER_VERTICAL));
        }
        inner.addView(topSlot);

        // Flexible spacer pushes text crisp to bottom edge
        View spacer = new View(this);
        inner.addView(spacer, new LinearLayout.LayoutParams(0, 0, 1f));

        TextView tvT = new TextView(this);
        tvT.setText(title);
        tvT.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        tvT.setTypeface(null, Typeface.BOLD);
        tvT.setTextColor(Color.WHITE);
        inner.addView(tvT);

        TextView tvS = new TextView(this);
        tvS.setText(sub);
        tvS.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        tvS.setTextColor(Color.argb(226, 255, 255, 255));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(2);
        inner.addView(tvS, slp);

        wrap.addView(inner, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        GridLayout.LayoutParams glp = new GridLayout.LayoutParams();
        glp.width = 0;
        glp.height = dp(136);
        glp.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
        glp.setMargins(dp(5), dp(5), dp(5), dp(5));
        grid.addView(wrap, glp);
    }

    private View createBubbleArt() {
        return new View(this) {
            private final Paint bp = new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(Canvas c) {
                float r = Math.min(getWidth(), getHeight()) * 0.44f;
                float cx = getWidth() * 0.5f, cy = getHeight() * 0.5f;
                bp.setShader(new android.graphics.RadialGradient(
                        cx - r * 0.35f, cy - r * 0.35f, r * 1.3f,
                        new int[]{Color.WHITE, Color.argb(95, 255, 255, 255)},
                        null, Shader.TileMode.CLAMP));
                c.drawCircle(cx, cy, r, bp);
                bp.setShader(null);
            }
        };
    }

    private View createTttArt() {
        return new View(this) {
            private final Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(Canvas c) {
                float w = getWidth(), h = getHeight();
                tp.setStyle(Paint.Style.STROKE);
                tp.setStrokeCap(Paint.Cap.ROUND);
                tp.setStrokeWidth(dpf(1.5f));
                tp.setColor(Color.argb(125, 255, 255, 255));
                c.drawLine(w * 0.34f, dp(2), w * 0.34f, h - dp(2), tp);
                c.drawLine(w * 0.66f, dp(2), w * 0.66f, h - dp(2), tp);
                c.drawLine(dp(2), h * 0.34f, w - dp(2), h * 0.34f, tp);
                c.drawLine(dp(2), h * 0.66f, w - dp(2), h * 0.66f, tp);
                tp.setStrokeWidth(dp(2));
                tp.setColor(Color.parseColor("#38BDF8"));
                c.drawLine(dp(5), dp(4), dp(12), dp(11), tp);
                c.drawLine(dp(12), dp(4), dp(5), dp(11), tp);
                tp.setColor(Color.parseColor("#FBBF24"));
                c.drawCircle(w * 0.5f, h * 0.5f, dp(4), tp);
            }
        };
    }

    private View createSnakeArt() {
        return new View(this) {
            private final Paint sp = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Path path = new Path();
            @Override protected void onDraw(Canvas c) {
                float w = getWidth(), h = getHeight();
                path.reset();
                path.moveTo(dp(5), h * 0.78f);
                path.cubicTo(w * 0.30f, h * 0.78f, w * 0.30f, h * 0.22f, w * 0.52f, h * 0.22f);
                path.cubicTo(w * 0.72f, h * 0.22f, w * 0.72f, h * 0.62f, w - dp(7), h * 0.62f);
                sp.setStyle(Paint.Style.STROKE);
                sp.setStrokeCap(Paint.Cap.ROUND);
                sp.setStrokeWidth(dpf(5.5f));
                sp.setColor(Color.parseColor("#A7F3D0"));
                c.drawPath(path, sp);
                sp.setStyle(Paint.Style.FILL);
                sp.setColor(Color.parseColor("#064E3B"));
                c.drawCircle(w - dp(7), h * 0.62f, dpf(1.8f), sp);
            }
        };
    }

    private void showTool(String eyebrow, String title, String note, View content) {
        if (activeSnake != null) {
            activeSnake.pause();
            activeSnake = null;
        }
        inTool = true;
        hubScroll.setVisibility(View.GONE);
        stageWrap.setVisibility(View.VISIBLE);
        tvBackIcon.setText("×");
        tvEyebrow.setText(eyebrow);
        tvTitle.setText(title);
        tvNote.setText(note);
        if (btnReturn != null) btnReturn.setText("← Back to Hidden Space");
        stageSlot.removeAllViews();
        stageSlot.addView(content, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private void showHub() {
        if (activeSnake != null) {
            activeSnake.pause();
            activeSnake = null;
        }
        inTool = false;
        stageSlot.removeAllViews();
        stageWrap.setVisibility(View.GONE);
        hubScroll.setVisibility(View.VISIBLE);
        tvBackIcon.setText("×");
        tvEyebrow.setText("QUIET CORNER");
        tvTitle.setText("Hidden Space");
        if (btnReturn != null) btnReturn.setText("← Return to Timetable");
    }

    private void openPond() {
        ZenPondView pv = new ZenPondView(this, sunset);
        pv.setOnTapNote(() -> tvNote.setText(pondDeck.next()));
        showTool("CALM WATER", "Zen Pond Ripples", pondDeck.next(), pv);
    }

    private void openFirefly() {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);

        FireflyDriftView fv = new FireflyDriftView(this, sunset);
        fv.setOnOrbitListener(
                () -> tvNote.setText(fireDeck.next()),
                () -> {});
        wrap.addView(fv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);
        row.setPadding(0, dp(10), 0, dp(2));
        TextView btnBreeze = makePillButton("Breeze ✦", false);
        btnBreeze.setOnClickListener(v -> {
            fv.scatter();
            tvNote.setText(fireDeck.next());
        });
        row.addView(btnBreeze);
        wrap.addView(row);

        showTool("NIGHT GARDEN", "Firefly Drift", fireDeck.next(), wrap);
    }

    private void openBubbles() {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);

        BubbleBurstView bv = new BubbleBurstView(this, sunset);
        bv.setListeners(
                () -> tvNote.setText(bubbleDeck.next()),
                () -> tvNote.setText("Fresh A–Z / 0–9 ready: " + bv.getCurrentGlyph()));
        bv.setGlyphListener(g -> {
            if (inTool && tvTitle != null) {
                tvTitle.setText("Bubble Burst · " + g);
            }
        });
        wrap.addView(bv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout controls = new LinearLayout(this);
        controls.setOrientation(LinearLayout.HORIZONTAL);
        controls.setGravity(Gravity.CENTER);
        controls.setPadding(0, dp(10), 0, dp(2));

        TextView btnAll = makePillButton("Pop All!", true);
        btnAll.setOnClickListener(v -> bv.popAll());
        TextView btnNext = makePillButton("Random A–Z", false);
        btnNext.setOnClickListener(v -> {
            bv.nextShape();
            tvNote.setText("Now showing: " + bv.getCurrentGlyph());
        });
        TextView btnSnd = makePillButton("Sound: On", false);
        btnSnd.setOnClickListener(v -> {
            boolean on = !bv.isSoundEnabled();
            bv.setSoundEnabled(on);
            btnSnd.setText(on ? "Sound: On" : "Sound: Off");
        });

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(dp(4), 0, dp(4), 0);
        controls.addView(btnAll, lp);
        controls.addView(btnNext, lp);
        controls.addView(btnSnd, lp);
        wrap.addView(controls);

        showTool("LETTERS · NUMBERS · SHAPES", "Bubble Burst · " + bv.getCurrentGlyph(),
                "Pop bubbles or drag across them — hit × anytime to exit.", wrap);
    }

    private void openTtt() {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setGravity(Gravity.CENTER);

        LinearLayout toggle = new LinearLayout(this);
        toggle.setOrientation(LinearLayout.HORIZONTAL);
        toggle.setPadding(dp(4), dp(4), dp(4), dp(4));
        GradientDrawable tbg = new GradientDrawable();
        tbg.setCornerRadius(dp(999));
        tbg.setColor(cardBg);
        tbg.setStroke(dp(1), borderCol);
        toggle.setBackground(tbg);

        TextView bBot = makeModeTab("vs Friendly Bot", true);
        TextView b2p = makeModeTab("With Friend", false);
        toggle.addView(bBot);
        toggle.addView(b2p);
        LinearLayout.LayoutParams tglp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tglp.bottomMargin = dp(16);
        wrap.addView(toggle, tglp);

        NotebookTttView ttt = new NotebookTttView(this, sunset, dark);
        ttt.setListener(new NotebookTttView.Listener() {
            @Override public void onWin() { tvNote.setText(tttWinDeck.next()); }
            @Override public void onBotWin() { tvNote.setText(tttBotWinDeck.next()); }
            @Override public void onDraw() { tvNote.setText(tttDrawDeck.next()); }
            @Override public void onTurn(String msg) { tvNote.setText(msg); }
        });
        wrap.addView(ttt, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        bBot.setOnClickListener(v -> {
            styleModeTab(bBot, true);
            styleModeTab(b2p, false);
            ttt.setVsBot(true);
        });
        b2p.setOnClickListener(v -> {
            styleModeTab(bBot, false);
            styleModeTab(b2p, true);
            ttt.setVsBot(false);
        });

        TextView btnNew = makePillButton("New Page", false);
        btnNew.setOnClickListener(v -> ttt.reset());
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nlp.topMargin = dp(16);
        wrap.addView(btnNew, nlp);

        showTool("NOTEBOOK DOODLE", "Tic-Tac-Toe", "Your doodle (×)", wrap);
    }

    private void openSnake() {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setGravity(Gravity.CENTER_HORIZONTAL);

        LazySnakeView sv = new LazySnakeView(this, sunset, dark);
        activeSnake = sv;
        sv.setListeners(
                () -> tvNote.setText(snakeWallDeck.next()),
                () -> tvNote.setText(snakeFoodDeck.next()));
        LinearLayout.LayoutParams svlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        svlp.bottomMargin = dp(10);
        wrap.addView(sv, svlp);

        TextView btnToggle = makePillButton("Play", true);
        sv.setOnStateChanged(() -> btnToggle.setText(sv.isRunning() ? "Pause" : "Play"));
        btnToggle.setOnClickListener(v -> sv.toggle());

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER);
        bar.setPadding(0, dp(2), 0, dp(2));
        bar.addView(btnToggle);
        wrap.addView(bar);

        TextView hint = new TextView(this);
        hint.setText("Drag anywhere on the board to steer · Walls wrap softly");
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        hint.setTextColor(textSecondary);
        hint.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.topMargin = dp(6);
        wrap.addView(hint, hlp);

        showTool("COZY CLASSIC", "Lazy Snake", "Drag anywhere on the board to glide!", wrap);
    }

    private void openDyk() {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setGravity(Gravity.CENTER);
        wrap.setPadding(dp(8), dp(8), dp(8), dp(8));

        // Elevated layered 3-card stack deck
        FrameLayout deckFrame = new FrameLayout(this);
        deckFrame.setClipChildren(false);
        deckFrame.setClipToPadding(false);

        View backCard = new View(this);
        GradientDrawable backGrad = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                sunset ? new int[]{Color.parseColor("#F97316"), Color.parseColor("#DB2777"), Color.parseColor("#7C3AED")}
                        : new int[]{Color.parseColor("#4F46E5"), Color.parseColor("#0284C7"), Color.parseColor("#0D9488")});
        backGrad.setCornerRadius(dp(30));
        backCard.setBackground(backGrad);
        backCard.setAlpha(0.55f);
        backCard.setRotation(-3.2f);
        FrameLayout.LayoutParams backLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        backLp.setMargins(dp(12), dp(10), dp(12), dp(0));
        deckFrame.addView(backCard, backLp);

        View midCard = new View(this);
        GradientDrawable midBg = new GradientDrawable();
        midBg.setCornerRadius(dp(30));
        midBg.setColor(dark ? Color.parseColor("#1E293B") : Color.WHITE);
        midBg.setStroke(dp(1), borderCol);
        midCard.setBackground(midBg);
        midCard.setAlpha(0.82f);
        midCard.setRotation(1.9f);
        FrameLayout.LayoutParams midLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        midLp.setMargins(dp(6), dp(5), dp(6), dp(4));
        deckFrame.addView(midCard, midLp);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER);
        card.setPadding(dp(24), dp(30), dp(24), dp(30));
        GradientDrawable cg = new GradientDrawable();
        cg.setCornerRadius(dp(30));
        cg.setColor(dark ? Color.parseColor("#141C2E") : Color.WHITE);
        cg.setStroke(dp(1), borderCol);
        card.setBackground(cg);
        card.setElevation(dp(6));
        card.setClickable(true);
        card.setFocusable(true);

        TextView chip = new TextView(this);
        chip.setText("DID YOU KNOW?");
        chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        chip.setTypeface(null, Typeface.BOLD);
        chip.setLetterSpacing(0.14f);
        chip.setTextColor(accentCol);
        chip.setPadding(dp(12), dp(5), dp(12), dp(5));
        GradientDrawable chipBg = new GradientDrawable();
        chipBg.setCornerRadius(dp(999));
        chipBg.setColor(Color.argb(dark ? 45 : 22, Color.red(accentCol), Color.green(accentCol), Color.blue(accentCol)));
        chip.setBackground(chipBg);
        card.addView(chip);

        TextView emoji = new TextView(this);
        emoji.setTextSize(TypedValue.COMPLEX_UNIT_SP, 48f);
        emoji.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        elp.topMargin = dp(20);
        card.addView(emoji, elp);

        TextView body = new TextView(this);
        body.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        body.setTypeface(null, Typeface.BOLD);
        body.setTextColor(textPrimary);
        body.setGravity(Gravity.CENTER);
        body.setLineSpacing(dp(5), 1f);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.topMargin = dp(18);
        card.addView(body, blp);

        TextView tag = new TextView(this);
        tag.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        tag.setTypeface(Typeface.create("cursive", Typeface.ITALIC), Typeface.ITALIC);
        tag.setTextColor(textSecondary);
        tag.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = dp(16);
        card.addView(tag, tlp);

        FrameLayout.LayoutParams frontLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        frontLp.setMargins(0, 0, 0, dp(10));
        deckFrame.addView(card, frontLp);

        LinearLayout.LayoutParams dfLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(310));
        wrap.addView(deckFrame, dfLp);

        LinearLayout nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        nav.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams navLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        navLp.topMargin = dp(24);

        TextView btnBack = makePillButton("← Back", false);
        TextView btnNext = makePillButton("Next →", true);
        LinearLayout.LayoutParams bl1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        bl1.rightMargin = dp(6);
        LinearLayout.LayoutParams bl2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        bl2.leftMargin = dp(6);
        nav.addView(btnBack, bl1);
        nav.addView(btnNext, bl2);
        wrap.addView(nav, navLp);

        Runnable render = () -> {
            if (dykPos < 0 || dykPos >= dykHistory.size()) return;
            String[] item = dykPool[dykHistory.get(dykPos)];
            card.animate().cancel();
            card.setScaleX(0.93f);
            card.setScaleY(0.93f);
            card.setAlpha(0.75f);
            card.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(220L).start();
            emoji.setText(item[0]);
            body.setText(item[1]);
            tag.setText("— " + item[2]);
            btnBack.setEnabled(dykPos > 0);
            btnBack.setAlpha(dykPos > 0 ? 1f : 0.4f);
        };

        Runnable goNext = () -> {
            if (dykPos < dykHistory.size() - 1) {
                dykPos++;
            } else {
                dykHistory.add(Integer.parseInt(dykDeck.next()));
                dykPos = dykHistory.size() - 1;
            }
            render.run();
        };

        card.setOnClickListener(v -> goNext.run());
        btnNext.setOnClickListener(v -> goNext.run());
        btnBack.setOnClickListener(v -> {
            if (dykPos > 0) {
                dykPos--;
                render.run();
            }
        });

        if (dykHistory.isEmpty()) {
            dykHistory.add(Integer.parseInt(dykDeck.next()));
            dykPos = 0;
        }
        showTool(isFaculty ? "FACULTY LORE" : "STUDENT LORE", "Did you know?", "Tap the card or Next for another laugh.", wrap);
        render.run();
    }

    private TextView makePillButton(String text, boolean primary) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setGravity(Gravity.CENTER);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        tv.setTypeface(null, Typeface.BOLD);
        tv.setPadding(dp(18), dp(10), dp(18), dp(10));
        GradientDrawable gd = new GradientDrawable();
        gd.setCornerRadius(dp(999));
        if (primary) {
            gd.setColor(accentCol);
            tv.setTextColor(Color.WHITE);
        } else {
            gd.setColor(cardBg);
            gd.setStroke(dp(1), borderCol);
            tv.setTextColor(textPrimary);
        }
        tv.setBackground(gd);
        tv.setClickable(true);
        tv.setFocusable(true);
        return tv;
    }

    private TextView makeModeTab(String text, boolean active) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        tv.setTypeface(null, Typeface.BOLD);
        tv.setPadding(dp(16), dp(8), dp(16), dp(8));
        tv.setClickable(true);
        tv.setFocusable(true);
        styleModeTab(tv, active);
        return tv;
    }

    private void styleModeTab(TextView tv, boolean active) {
        if (active) {
            GradientDrawable gd = new GradientDrawable();
            gd.setCornerRadius(dp(999));
            gd.setColor(textPrimary);
            tv.setBackground(gd);
            tv.setTextColor(dark ? Color.parseColor("#0F172A") : Color.WHITE);
        } else {
            tv.setBackground(null);
            tv.setTextColor(textSecondary);
        }
    }

    private TextView makePadBtn(String label, boolean primary) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setGravity(Gravity.CENTER);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, primary ? 11f : 16f);
        tv.setTypeface(null, Typeface.BOLD);
        GradientDrawable gd = new GradientDrawable();
        gd.setCornerRadius(dp(12));
        if (primary) {
            gd.setColor(accentCol);
            tv.setTextColor(Color.WHITE);
        } else {
            gd.setColor(cardBg);
            gd.setStroke(dp(1), borderCol);
            tv.setTextColor(textPrimary);
        }
        tv.setBackground(gd);
        tv.setClickable(true);
        tv.setFocusable(true);
        return tv;
    }

    private TextView makeArrowBtn(String arrow, Runnable action) {
        TextView tv = makePadBtn(arrow, false);
        tv.setOnClickListener(v -> action.run());
        return tv;
    }

    private void addPadCell(GridLayout pad, View v) {
        GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
        lp.width = dp(56);
        lp.height = dp(44);
        lp.setMargins(dp(4), dp(4), dp(4), dp(4));
        if (v == null) {
            pad.addView(new View(this), lp);
        } else {
            pad.addView(v, lp);
        }
    }

    private void finishQuiet() {
        if (activeSnake != null) {
            activeSnake.pause();
            activeSnake = null;
        }
        finish();
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
    }

    @Override
    public void onBackPressed() {
        if (inTool) showHub();
        else finishQuiet();
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private float dpf(float v) {
        return v * getResources().getDisplayMetrics().density;
    }
}

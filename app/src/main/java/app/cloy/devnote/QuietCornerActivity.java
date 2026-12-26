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

    private TextView tvEyebrow, tvTitle, tvBackIcon, tvNote;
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
        tvBackIcon.setTextColor(textPrimary);
        tvBackIcon.setGravity(Gravity.CENTER);
        GradientDrawable backBg = new GradientDrawable();
        backBg.setShape(GradientDrawable.OVAL);
        backBg.setColor(dark ? Color.argb(32, 255, 255, 255) : Color.argb(18, 15, 23, 42));
        tvBackIcon.setBackground(backBg);
        tvBackIcon.setClickable(true);
        tvBackIcon.setFocusable(true);
        tvBackIcon.setOnClickListener(v -> {
            if (inTool) showHub();
            else finishQuiet();
        });
        header.addView(tvBackIcon, new LinearLayout.LayoutParams(dp(40), dp(40)));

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

        // Single clean bottom return button: ← Return to Timetable
        LinearLayout foot = new LinearLayout(this);
        foot.setPadding(dp(16), dp(10), dp(16), dp(16));
        TextView btnReturn = new TextView(this);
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
        btnReturn.setOnClickListener(v -> finishQuiet());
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

        // Hero featured card: Zen Pond Ripples
        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setPadding(dp(20), dp(20), dp(20), dp(20));
        GradientDrawable heroBg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                sunset ? new int[]{Color.parseColor("#F97316"), Color.parseColor("#DB2777"), Color.parseColor("#7C3AED")}
                        : new int[]{Color.parseColor("#0EA5E9"), Color.parseColor("#2563EB"), Color.parseColor("#4F46E5")});
        heroBg.setCornerRadius(dp(24));
        hero.setBackground(heroBg);
        hero.setClickable(true);
        hero.setFocusable(true);
        hero.setOnClickListener(v -> openPond());

        TextView hBadge = new TextView(this);
        hBadge.setText("MOST CALMING");
        hBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
        hBadge.setTypeface(null, Typeface.BOLD);
        hBadge.setLetterSpacing(0.14f);
        hBadge.setTextColor(Color.WHITE);
        hBadge.setPadding(dp(10), dp(4), dp(10), dp(4));
        GradientDrawable hb = new GradientDrawable();
        hb.setCornerRadius(dp(999));
        hb.setColor(Color.argb(56, 255, 255, 255));
        hBadge.setBackground(hb);
        LinearLayout.LayoutParams hblp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hero.addView(hBadge, hblp);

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
        hSub.setText("Tap or glide slowly to send soft concentric rings across calm water.");
        hSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        hSub.setTextColor(Color.argb(225, 255, 255, 255));
        LinearLayout.LayoutParams hslp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hslp.topMargin = dp(4);
        hero.addView(hSub, hslp);

        LinearLayout.LayoutParams heroLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        heroLp.bottomMargin = dp(12);
        col.addView(hero, heroLp);

        // Full-width Twilight Garden card: Firefly Drift
        LinearLayout fireCard = new LinearLayout(this);
        fireCard.setOrientation(LinearLayout.HORIZONTAL);
        fireCard.setGravity(Gravity.CENTER_VERTICAL);
        fireCard.setPadding(dp(16), dp(16), dp(16), dp(16));
        GradientDrawable fcBg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                sunset ? new int[]{Color.parseColor("#1D0B33"), Color.parseColor("#6D285E")}
                        : new int[]{Color.parseColor("#09152E"), Color.parseColor("#164E63")});
        fcBg.setCornerRadius(dp(22));
        fireCard.setBackground(fcBg);
        fireCard.setClickable(true);
        fireCard.setFocusable(true);
        fireCard.setOnClickListener(v -> openFirefly());

        TextView moonIcon = new TextView(this);
        moonIcon.setText("☾");
        moonIcon.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f);
        moonIcon.setTextColor(Color.parseColor("#FEF08A"));
        moonIcon.setGravity(Gravity.CENTER);
        GradientDrawable miBg = new GradientDrawable();
        miBg.setCornerRadius(dp(14));
        miBg.setColor(Color.argb(38, 255, 255, 255));
        moonIcon.setBackground(miBg);
        LinearLayout.LayoutParams milp = new LinearLayout.LayoutParams(dp(46), dp(46));
        milp.rightMargin = dp(14);
        fireCard.addView(moonIcon, milp);

        LinearLayout fTexts = new LinearLayout(this);
        fTexts.setOrientation(LinearLayout.VERTICAL);
        fTexts.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView fTitle = new TextView(this);
        fTitle.setText("Firefly Drift");
        fTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        fTitle.setTypeface(null, Typeface.BOLD);
        fTitle.setTextColor(Color.WHITE);
        TextView fSub = new TextView(this);
        fSub.setText("Twilight moon garden · glowing fireflies orbit your touch.");
        fSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        fSub.setTextColor(Color.argb(205, 224, 242, 254));
        fTexts.addView(fTitle);
        fTexts.addView(fSub);
        fireCard.addView(fTexts);

        TextView fChev = new TextView(this);
        fChev.setText("›");
        fChev.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f);
        fChev.setTextColor(Color.argb(170, 255, 255, 255));
        fireCard.addView(fChev);

        LinearLayout.LayoutParams fcLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        fcLp.bottomMargin = dp(12);
        col.addView(fireCard, fcLp);

        // 2x2 Tactile Grid
        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(2);
        grid.setUseDefaultMargins(false);

        addHubTile(grid, "●", "Bubble Burst", "Shockwave shatter pop!", v -> openBubbles());
        addHubTile(grid, "×/○", "Tic-Tac-Toe", "vs Bot or with friend", v -> openTtt());
        addHubTile(grid, "∿", "Lazy Snake", "Soft wrap · zero stress", v -> openSnake());
        addHubTile(grid, "✦", "Did you know?",
                isFaculty ? "Funny faculty truths" : "Funny student truths", v -> openDyk());

        col.addView(grid);
        return col;
    }

    private void addHubTile(GridLayout grid, String glyph, String title, String sub, View.OnClickListener click) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(16), dp(16), dp(16));
        GradientDrawable gd = new GradientDrawable();
        gd.setCornerRadius(dp(22));
        gd.setColor(cardBg);
        gd.setStroke(dp(1), borderCol);
        card.setBackground(gd);
        card.setClickable(true);
        card.setFocusable(true);
        card.setOnClickListener(click);

        TextView icon = new TextView(this);
        icon.setText(glyph);
        icon.setTextSize(TypedValue.COMPLEX_UNIT_SP, glyph.length() > 1 ? 14f : 19f);
        icon.setTypeface(null, Typeface.BOLD);
        icon.setTextColor(accentCol);
        icon.setGravity(Gravity.CENTER);
        GradientDrawable ib = new GradientDrawable();
        ib.setCornerRadius(dp(12));
        ib.setColor(Color.argb(dark ? 45 : 24, Color.red(accentCol), Color.green(accentCol), Color.blue(accentCol)));
        icon.setBackground(ib);
        card.addView(icon, new LinearLayout.LayoutParams(dp(40), dp(40)));

        TextView tvT = new TextView(this);
        tvT.setText(title);
        tvT.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        tvT.setTypeface(null, Typeface.BOLD);
        tvT.setTextColor(textPrimary);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = dp(10);
        card.addView(tvT, tlp);

        TextView tvS = new TextView(this);
        tvS.setText(sub);
        tvS.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        tvS.setTextColor(textSecondary);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(2);
        card.addView(tvS, slp);

        GridLayout.LayoutParams glp = new GridLayout.LayoutParams();
        glp.width = 0;
        glp.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
        glp.setMargins(dp(5), dp(5), dp(5), dp(5));
        grid.addView(card, glp);
    }

    private void showTool(String eyebrow, String title, String note, View content) {
        if (activeSnake != null) {
            activeSnake.pause();
            activeSnake = null;
        }
        inTool = true;
        hubScroll.setVisibility(View.GONE);
        stageWrap.setVisibility(View.VISIBLE);
        tvBackIcon.setText("‹");
        tvEyebrow.setText(eyebrow);
        tvTitle.setText(title);
        tvNote.setText(note);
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
                () -> tvNote.setText("Fresh burst ready!"));
        wrap.addView(bv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout controls = new LinearLayout(this);
        controls.setOrientation(LinearLayout.HORIZONTAL);
        controls.setGravity(Gravity.CENTER);
        controls.setPadding(0, dp(10), 0, dp(2));

        TextView btnAll = makePillButton("Pop All!", true);
        btnAll.setOnClickListener(v -> bv.popAll());
        TextView btnNext = makePillButton("Next", false);
        btnNext.setOnClickListener(v -> bv.nextShape());
        TextView btnSnd = makePillButton("Sound: On", false);
        btnSnd.setOnClickListener(v -> {
            boolean on = !bv.isSoundEnabled();
            bv.setSoundEnabled(on);
            btnSnd.setText(on ? "Sound: On" : "Sound: Off");
        });

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(dp(5), 0, dp(5), 0);
        controls.addView(btnAll, lp);
        controls.addView(btnNext, lp);
        controls.addView(btnSnd, lp);
        wrap.addView(controls);

        showTool("BUBBLE BURST", "Bubble Burst", "Tap to shatter — or hit Pop All!", wrap);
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
        svlp.bottomMargin = dp(12);
        wrap.addView(sv, svlp);

        // Clean mobile D-pad (also swipeable right on the board!)
        GridLayout pad = new GridLayout(this);
        pad.setColumnCount(3);
        pad.setRowCount(3);

        TextView btnStart = makePadBtn("PLAY", true);
        btnStart.setOnClickListener(v -> {
            sv.toggle();
            btnStart.setText(sv.isRunning() ? "PAUSE" : "PLAY");
        });

        addPadCell(pad, null);
        addPadCell(pad, makeArrowBtn("▲", () -> sv.setDirection(0, -1)));
        addPadCell(pad, null);
        addPadCell(pad, makeArrowBtn("◀", () -> sv.setDirection(-1, 0)));
        addPadCell(pad, btnStart);
        addPadCell(pad, makeArrowBtn("▶", () -> sv.setDirection(1, 0)));
        addPadCell(pad, null);
        addPadCell(pad, makeArrowBtn("▼", () -> sv.setDirection(0, 1)));
        addPadCell(pad, null);

        wrap.addView(pad, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        showTool("COZY CLASSIC", "Lazy Snake", "Swipe the board or tap arrows — walls wrap softly.", wrap);
    }

    private void openDyk() {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setGravity(Gravity.CENTER);
        wrap.setPadding(dp(4), dp(8), dp(4), dp(8));

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER);
        card.setPadding(dp(24), dp(28), dp(24), dp(28));
        GradientDrawable cg = new GradientDrawable();
        cg.setCornerRadius(dp(26));
        cg.setColor(cardBg);
        cg.setStroke(dp(1), borderCol);
        card.setBackground(cg);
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
        emoji.setTextSize(TypedValue.COMPLEX_UNIT_SP, 42f);
        emoji.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        elp.topMargin = dp(18);
        card.addView(emoji, elp);

        TextView body = new TextView(this);
        body.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        body.setTypeface(null, Typeface.BOLD);
        body.setTextColor(textPrimary);
        body.setGravity(Gravity.CENTER);
        body.setLineSpacing(dp(4), 1f);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.topMargin = dp(16);
        card.addView(body, blp);

        TextView tag = new TextView(this);
        tag.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        tag.setTypeface(Typeface.create("cursive", Typeface.ITALIC), Typeface.ITALIC);
        tag.setTextColor(textSecondary);
        tag.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = dp(14);
        card.addView(tag, tlp);

        wrap.addView(card, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        nav.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams navLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        navLp.topMargin = dp(18);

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
            card.setScaleX(0.95f);
            card.setScaleY(0.95f);
            card.animate().scaleX(1f).scaleY(1f).setDuration(140L).start();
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
        showTool(isFaculty ? "FACULTY LORE" : "STUDENT LORE", "Did you know?", "Tap Next anytime for another laugh.", wrap);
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
}

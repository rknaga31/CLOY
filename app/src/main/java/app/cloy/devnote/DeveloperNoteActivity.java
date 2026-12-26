package app.cloy.devnote;

import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import app.cloy.R;
import app.cloy.ui.CloyTheme;

/**
 * Self-contained starry-sky Developer's Note with horizontal peek carousel
 * (no Next/Back buttons — drag or tap peeking side cards) and Gravity Drop signature.
 */
public class DeveloperNoteActivity extends AppCompatActivity {
    private static final String[][] CHAPTERS = new String[][]{
            {
                    "CH. I · THE SPARK",
                    "Why keep it only for me?",
                    "Checking one screenshot for your period and another for your room every morning got tiring fast. I had already automated my own alerts with personal notes — then asked: why not give everyone that same calm?",
                    "1 / 3"
            },
            {
                    "CH. II · THE BELIEF",
                    "Stay hungry. Stay foolish.",
                    "Cloy was crafted quietly — no noise, no accounts, no tracking. Just honest, simple craft built for the little moments that deserve clarity so people can focus on what actually matters.",
                    "2 / 3"
            },
            {
                    "CH. III · CONTRIBUTE",
                    "Build Cloy with me",
                    "Have an idea, spotted a bug, or want to contribute code or design? Reach out anytime — every thoughtful suggestion helps make Cloy better for everyone.",
                    "3 / 3"
            }
    };
    private static final String CONTACT_EMAIL = "nagaabisheik.r@gmail.com";
    private static final String GITHUB_URL = "https://github.com/rknaga31/CLOY";

    private StarSkyView skyView;
    private View[] cards = new View[CHAPTERS.length];
    private View[] dots = new View[CHAPTERS.length];
    private int currentIdx = 1; // Opens on Ch. II so Ch. I peeks left and Ch. III peeks right!
    private float dragOffsetPx = 0f;
    private int carouselW = 1;
    private int cardW = 1;
    private int accentColor;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            getWindow().setStatusBarContrastEnforced(false);
            getWindow().setNavigationBarContrastEnforced(false);
        }
        WindowInsetsControllerCompat ctrl = WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        if (ctrl != null) {
            ctrl.setAppearanceLightStatusBars(false);
            ctrl.setAppearanceLightNavigationBars(false);
        }

        boolean sunset = CloyTheme.isSunset(this);
        accentColor = Color.parseColor(sunset ? "#F472B6" : "#38BDF8");

        FrameLayout root = new FrameLayout(this);
        skyView = new StarSkyView(this);
        root.addView(skyView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setClipChildren(false);
        content.setClipToPadding(false);
        root.addView(content, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Top bar: Back | DEVELOPER'S NOTE | cursive Cloy
        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(dp(18), dp(12), dp(18), dp(8));

        ImageView btnBack = new ImageView(this);
        btnBack.setImageResource(R.drawable.ic_back);
        btnBack.setColorFilter(Color.argb(215, 255, 255, 255));
        int bs = dp(38);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(bs, bs);
        btnBack.setLayoutParams(blp);
        btnBack.setPadding(dp(8), dp(8), dp(8), dp(8));
        GradientDrawable backBg = new GradientDrawable();
        backBg.setShape(GradientDrawable.OVAL);
        backBg.setColor(Color.argb(30, 255, 255, 255));
        backBg.setStroke(dp(1), Color.argb(45, 255, 255, 255));
        btnBack.setBackground(backBg);
        btnBack.setOnClickListener(v -> finish());

        TextView headerTitle = new TextView(this);
        headerTitle.setText("DEVELOPER'S NOTE");
        headerTitle.setTextColor(Color.argb(170, 255, 255, 255));
        headerTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        headerTitle.setTypeface(null, Typeface.BOLD);
        headerTitle.setLetterSpacing(0.20f);
        headerTitle.setGravity(Gravity.CENTER);
        headerTitle.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView brand = new TextView(this);
        brand.setText("Cloy");
        brand.setTypeface(Typeface.create("cursive", Typeface.BOLD), Typeface.BOLD);
        brand.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f);
        brand.setTextColor(accentColor);
        brand.setPadding(dp(4), 0, dp(4), 0);

        topBar.addView(btnBack);
        topBar.addView(headerTitle);
        topBar.addView(brand);
        content.addView(topBar);
        CloyWordmarkEasterEgg.attach(this, brand, skyView);

        // Center Horizontal Peek Carousel (NO Next / Back buttons!)
        FrameLayout centerWrap = new FrameLayout(this);
        centerWrap.setClipChildren(false);
        centerWrap.setClipToPadding(false);
        centerWrap.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout carouselHolder = new LinearLayout(this);
        carouselHolder.setOrientation(LinearLayout.VERTICAL);
        carouselHolder.setGravity(Gravity.CENTER);
        carouselHolder.setClipChildren(false);
        carouselHolder.setClipToPadding(false);
        centerWrap.addView(carouselHolder, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));

        PeekCarouselLayout peekStage = new PeekCarouselLayout();
        SwipeDeckLayout deck = peekStage.buildDeck(sunset);
        carouselHolder.addView(deck);

        // Constellation dots
        LinearLayout dotRow = new LinearLayout(this);
        dotRow.setOrientation(LinearLayout.HORIZONTAL);
        dotRow.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams drp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        drp.topMargin = dp(18);
        dotRow.setLayoutParams(drp);
        for (int i = 0; i < CHAPTERS.length; i++) {
            final int idx = i;
            View dot = new View(this);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dp(6), dp(6));
            dlp.setMargins(dp(4), 0, dp(4), 0);
            dot.setLayoutParams(dlp);
            dot.setOnClickListener(v -> {
                currentIdx = idx;
                animateCarouselTo(0f);
                skyView.spawnComet(skyView.getWidth() * 0.25f, skyView.getHeight() * 0.22f);
            });
            dots[i] = dot;
            dotRow.addView(dot);
        }
        carouselHolder.addView(dotRow);

        TextView hint = new TextView(this);
        hint.setText("Swipe or tap a peeking card  ·  Tap sky for stars");
        hint.setTextColor(Color.argb(120, 255, 255, 255));
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        hint.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.topMargin = dp(8);
        hint.setLayoutParams(hlp);
        carouselHolder.addView(hint);

        content.addView(centerWrap);

        // Bottom Gravity Drop & Bounce signature (dark sky mode!)
        GravitySignatureView sig = new GravitySignatureView(this);
        sig.setDarkSkyMode(true);
        sig.setNameSizeSp(26f);
        sig.setOnDropListener(() -> skyView.burstAt(skyView.getWidth() * 0.5f, skyView.getHeight() * 0.78f));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.bottomMargin = dp(52);
        slp.topMargin = dp(8);
        sig.setLayoutParams(slp);
        content.addView(sig);

        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            content.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });

        setContentView(root);
        deck.post(() -> {
            carouselW = Math.max(1, deck.getWidth());
            cardW = Math.round(carouselW * 0.74f);
            for (View card : cards) {
                FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) card.getLayoutParams();
                lp.width = cardW - dp(12);
                card.setLayoutParams(lp);
            }
            applyCarouselTransforms(0f, false);
        });
    }

    private void animateCarouselTo(float targetDrag) {
        dragOffsetPx = targetDrag;
        applyCarouselTransforms(targetDrag, true);
    }

    private void applyCarouselTransforms(float dx, boolean animate) {
        float centerX = (carouselW - cardW) * 0.5f;
        for (int i = 0; i < cards.length; i++) {
            View card = cards[i];
            float targetX = centerX + (i - currentIdx) * cardW + dx + dp(6);
            float dist = (i - currentIdx) - (dx / Math.max(1f, cardW));
            float abs = Math.min(1.5f, Math.abs(dist));
            float scale = 1f - abs * 0.11f;
            float alpha = Math.max(0.32f, 1f - abs * 0.45f);
            float rot = Math.max(-5f, Math.min(5f, dist * 3.8f));
            float z = dp(Math.max(0, Math.round(10f - abs * 6f)));

            if (animate) {
                card.animate().cancel();
                card.setTranslationZ(z);
                card.animate()
                        .x(targetX)
                        .scaleX(scale)
                        .scaleY(scale)
                        .rotation(rot)
                        .alpha(alpha)
                        .setDuration(340L)
                        .setInterpolator(new DecelerateInterpolator(1.6f))
                        .start();
            } else {
                card.animate().cancel();
                card.setTranslationZ(z);
                card.setX(targetX);
                card.setScaleX(scale);
                card.setScaleY(scale);
                card.setRotation(rot);
                card.setAlpha(alpha);
            }
        }
        for (int i = 0; i < dots.length; i++) {
            boolean on = (i == currentIdx);
            ViewGroup.LayoutParams lp = dots[i].getLayoutParams();
            lp.width = dp(on ? 20 : 6);
            dots[i].setLayoutParams(lp);
            GradientDrawable gd = new GradientDrawable();
            gd.setCornerRadius(dp(99));
            gd.setColor(on ? accentColor : Color.argb(72, 255, 255, 255));
            dots[i].setBackground(gd);
        }
    }

    private final class SwipeDeckLayout extends FrameLayout {
        private final int touchSlop;
        private float downX = 0f;
        private float downY = 0f;
        private float lastDx = 0f;
        private boolean dragging = false;
        private VelocityTracker vt;

        SwipeDeckLayout() {
            super(DeveloperNoteActivity.this);
            setClipChildren(false);
            setClipToPadding(false);
            touchSlop = ViewConfiguration.get(getContext()).getScaledTouchSlop();
        }

        @Override
        public boolean onInterceptTouchEvent(MotionEvent ev) {
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX = ev.getX();
                    downY = ev.getY();
                    lastDx = 0f;
                    dragging = false;
                    if (vt == null) vt = VelocityTracker.obtain();
                    else vt.clear();
                    vt.addMovement(ev);
                    return false;
                case MotionEvent.ACTION_MOVE:
                    if (vt != null) vt.addMovement(ev);
                    float dx = ev.getX() - downX;
                    float dy = ev.getY() - downY;
                    if (Math.abs(dx) > touchSlop && Math.abs(dx) > Math.abs(dy)) {
                        dragging = true;
                        lastDx = dx;
                        if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                        return true;
                    }
                    return false;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    dragging = false;
                    recycleVelocity();
                    return false;
            }
            return false;
        }

        @Override
        public boolean onTouchEvent(MotionEvent ev) {
            if (vt == null) vt = VelocityTracker.obtain();
            vt.addMovement(ev);
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX = ev.getX();
                    downY = ev.getY();
                    lastDx = 0f;
                    dragging = false;
                    return true;
                case MotionEvent.ACTION_MOVE:
                    float dx = ev.getX() - downX;
                    float dy = ev.getY() - downY;
                    if (!dragging && Math.abs(dx) > touchSlop && Math.abs(dx) > Math.abs(dy)) {
                        dragging = true;
                        if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                    }
                    if (dragging) {
                        lastDx = dx;
                        applyCarouselTransforms(dx, false);
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    if (dragging) {
                        vt.computeCurrentVelocity(1000);
                        float vx = vt.getXVelocity();
                        int thresh = Math.max(dp(44), Math.round(cardW * 0.2f));
                        if ((lastDx < -thresh || vx < -450f) && currentIdx < CHAPTERS.length - 1) {
                            currentIdx++;
                            skyView.spawnComet(skyView.getWidth() * 0.25f, skyView.getHeight() * 0.22f);
                        } else if ((lastDx > thresh || vx > 450f) && currentIdx > 0) {
                            currentIdx--;
                            skyView.spawnComet(skyView.getWidth() * 0.25f, skyView.getHeight() * 0.22f);
                        }
                        animateCarouselTo(0f);
                    }
                    dragging = false;
                    recycleVelocity();
                    return true;
            }
            return super.onTouchEvent(ev);
        }

        private void recycleVelocity() {
            if (vt != null) {
                vt.recycle();
                vt = null;
            }
        }

        @Override
        protected void onDetachedFromWindow() {
            recycleVelocity();
            super.onDetachedFromWindow();
        }
    }

    private final class PeekCarouselLayout {
        SwipeDeckLayout buildDeck(boolean sunset) {
            SwipeDeckLayout deck = new SwipeDeckLayout();
            deck.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(296)));

            int cardStart = sunset ? Color.argb(190, 48, 22, 56) : Color.argb(192, 20, 36, 68);
            int cardEnd = sunset ? Color.argb(218, 24, 14, 38) : Color.argb(218, 10, 20, 38);
            int borderCol = sunset ? Color.argb(75, 244, 114, 182) : Color.argb(70, 125, 211, 252);

            for (int i = 0; i < CHAPTERS.length; i++) {
                final int idx = i;
                String[] ch = CHAPTERS[i];

                LinearLayout card = new LinearLayout(DeveloperNoteActivity.this);
                card.setOrientation(LinearLayout.VERTICAL);
                card.setPadding(dp(22), dp(22), dp(22), dp(18));
                GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{cardStart, cardEnd});
                bg.setCornerRadius(dp(26));
                bg.setStroke(dp(1), borderCol);
                card.setBackground(bg);
                card.setElevation(dp(8));

                TextView eyebrow = new TextView(DeveloperNoteActivity.this);
                eyebrow.setText(ch[0]);
                eyebrow.setTextColor(accentColor);
                eyebrow.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
                eyebrow.setTypeface(null, Typeface.BOLD);
                eyebrow.setLetterSpacing(0.18f);

                TextView title = new TextView(DeveloperNoteActivity.this);
                title.setText(ch[1]);
                title.setTextColor(Color.WHITE);
                title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19.5f);
                title.setTypeface(null, Typeface.BOLD);
                LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                tlp.topMargin = dp(10);
                title.setLayoutParams(tlp);

                TextView body = new TextView(DeveloperNoteActivity.this);
                body.setText(ch[2]);
                body.setTextColor(Color.argb(232, 226, 232, 240));
                body.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
                body.setLineSpacing(dp(4), 1f);
                LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
                blp.topMargin = dp(12);
                body.setLayoutParams(blp);

                LinearLayout foot = new LinearLayout(DeveloperNoteActivity.this);
                foot.setOrientation(LinearLayout.HORIZONTAL);
                foot.setGravity(Gravity.CENTER_VERTICAL);
                TextView leftLbl = new TextView(DeveloperNoteActivity.this);
                leftLbl.setText(i == 0 ? "start" : "← peek");
                leftLbl.setTextColor(Color.argb(110, 255, 255, 255));
                leftLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
                TextView midLbl = new TextView(DeveloperNoteActivity.this);
                midLbl.setText(ch[3]);
                midLbl.setTextColor(Color.argb(145, 255, 255, 255));
                midLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
                midLbl.setGravity(Gravity.CENTER);
                midLbl.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                TextView rightLbl = new TextView(DeveloperNoteActivity.this);
                rightLbl.setText(i == CHAPTERS.length - 1 ? "end ✦" : "peek →");
                rightLbl.setTextColor(Color.argb(110, 255, 255, 255));
                rightLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
                foot.addView(leftLbl);
                foot.addView(midLbl);
                foot.addView(rightLbl);

                card.addView(eyebrow);
                card.addView(title);
                card.addView(body);

                // Chapter 3: Email & GitHub buttons for feedback / contributors
                if (i == CHAPTERS.length - 1) {
                    LinearLayout actionRow = new LinearLayout(DeveloperNoteActivity.this);
                    actionRow.setOrientation(LinearLayout.HORIZONTAL);
                    actionRow.setGravity(Gravity.CENTER);
                    LinearLayout.LayoutParams arp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    arp.bottomMargin = dp(12);
                    actionRow.setLayoutParams(arp);

                    TextView btnMail = makeChapterBtn("Email", true);
                    btnMail.setOnClickListener(v -> openEmail());
                    TextView btnGh = makeChapterBtn("GitHub", false);
                    btnGh.setOnClickListener(v -> openGitHub());

                    LinearLayout.LayoutParams ml = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                    ml.rightMargin = dp(6);
                    LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                    gl.leftMargin = dp(6);
                    actionRow.addView(btnMail, ml);
                    actionRow.addView(btnGh, gl);
                    card.addView(actionRow);
                }

                card.addView(foot);

                card.setOnClickListener(v -> {
                    if (idx != currentIdx) {
                        currentIdx = idx;
                        animateCarouselTo(0f);
                        skyView.spawnComet(skyView.getWidth() * 0.2f, skyView.getHeight() * 0.22f);
                    }
                });

                FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(
                        dp(260), dp(276), Gravity.CENTER_VERTICAL | Gravity.START);
                cards[i] = card;
                deck.addView(card, clp);
            }

            return deck;
        }
    }

    private TextView makeChapterBtn(String label, boolean primary) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setGravity(Gravity.CENTER);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        tv.setTypeface(null, Typeface.BOLD);
        tv.setPadding(dp(12), dp(9), dp(12), dp(9));
        GradientDrawable gd = new GradientDrawable();
        gd.setCornerRadius(dp(999));
        if (primary) {
            gd.setColor(accentColor);
            tv.setTextColor(Color.parseColor("#06101F"));
        } else {
            gd.setColor(Color.argb(38, 255, 255, 255));
            gd.setStroke(dp(1), Color.argb(85, 255, 255, 255));
            tv.setTextColor(Color.WHITE);
        }
        tv.setBackground(gd);
        tv.setClickable(true);
        tv.setFocusable(true);
        return tv;
    }

    private void openEmail() {
        try {
            Intent mail = new Intent(Intent.ACTION_SENDTO);
            mail.setData(Uri.parse("mailto:" + CONTACT_EMAIL));
            mail.putExtra(Intent.EXTRA_SUBJECT, "CLOY Feedback / Contribute");
            startActivity(Intent.createChooser(mail, "Email developer"));
        } catch (Exception e) {
            Toast.makeText(this, "Mail: " + CONTACT_EMAIL, Toast.LENGTH_LONG).show();
        }
    }

    private void openGitHub() {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(GITHUB_URL)));
        } catch (Exception e) {
            Toast.makeText(this, GITHUB_URL, Toast.LENGTH_LONG).show();
        }
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}

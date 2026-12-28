package app.cloy.ui;

import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import app.cloy.R;
import app.cloy.data.Prefs;

public class IntroActivity extends AppCompatActivity {
    public static final String FEEDBACK_EMAIL = "nagaabisheik.r@gmail.com";

    private static final String[][] CAPTIONS = new String[][]{
            {"Still asking “what Day Order?” at 8:55 AM?", "30 seconds once beats 120 confused mornings."},
            {"You’ll zoom into that screenshot 300 times this semester.", "Or drop it here once and never squint again."},
            {"You spent 4 hours scrolling reels yesterday.", "Give CLOY 30 seconds. It saves you the whole semester."},
            {"Too lazy to upload? Make one friend do it.", "One person sets it up. Everyone else scans their QR in 2 seconds."},
            {"30 seconds of setup. 4 months of peace.", "Yes, even with zero signal inside the lift."}
    };

    private int captionIdx = 0;
    private TextView tvHeadline, tvSub;
    private LinearLayout captionBlock, dotsRow;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable autoRotate = new Runnable() {
        @Override
        public void run() {
            captionIdx = (captionIdx + 1) % CAPTIONS.length;
            showCaption(true);
            handler.postDelayed(this, 3800L);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_intro);
        CloyTheme.applyWindowBackground(this, findViewById(android.R.id.content));
        CloyTheme.startWordmarkShine(this, findViewById(R.id.tvIntroLogo));

        View heroCard = findViewById(R.id.introHeroCard);
        if (heroCard != null) {
            heroCard.setBackground(CloyTheme.makeAccentGradientButton(this, 22f));
        }

        View btnContinue = findViewById(R.id.btnIntroContinue);
        btnContinue.setBackground(CloyTheme.makeAccentGradientButton(this, 26f));

        tvHeadline = findViewById(R.id.tvIntroHeadline);
        tvSub = findViewById(R.id.tvIntroSub);
        captionBlock = findViewById(R.id.introCaptionBlock);
        dotsRow = findViewById(R.id.introDotsRow);

        captionBlock.setOnClickListener(v -> {
            captionIdx = (captionIdx + 1) % CAPTIONS.length;
            showCaption(true);
            restartAuto();
        });

        btnContinue.setOnClickListener(v -> {
            new Prefs(this).setIntroSeen(true);
            startActivity(new Intent(this, WelcomeActivity.class));
            finish();
        });

        showCaption(false);
    }

    @Override
    protected void onResume() {
        super.onResume();
        restartAuto();
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(autoRotate);
    }

    private void restartAuto() {
        handler.removeCallbacks(autoRotate);
        handler.postDelayed(autoRotate, 3800L);
    }

    private void showCaption(boolean animate) {
        if (tvHeadline == null || tvSub == null) return;
        String head = CAPTIONS[captionIdx][0];
        String sub = CAPTIONS[captionIdx][1];
        if (animate && captionBlock != null) {
            captionBlock.animate().cancel();
            captionBlock.animate().alpha(0f).translationY(UiDialogs.dp(this, 5)).setDuration(140L)
                    .withEndAction(() -> {
                        tvHeadline.setText(head);
                        tvSub.setText(sub);
                        captionBlock.setTranslationY(-UiDialogs.dp(this, 4));
                        captionBlock.animate().alpha(1f).translationY(0f).setDuration(220L).start();
                    }).start();
        } else {
            tvHeadline.setText(head);
            tvSub.setText(sub);
        }
        renderDots();
    }

    private void renderDots() {
        if (dotsRow == null) return;
        dotsRow.removeAllViews();
        int h = UiDialogs.dp(this, 6);
        int gap = UiDialogs.dp(this, 4);
        int inactiveCol = ContextCompat.getColor(this, R.color.cloy_border_strong);
        for (int i = 0; i < CAPTIONS.length; i++) {
            final int idx = i;
            View dot = new View(this);
            boolean active = (i == captionIdx);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    UiDialogs.dp(this, active ? 20 : 6), h);
            lp.setMargins(gap, 0, gap, 0);
            dot.setLayoutParams(lp);
            if (active) {
                dot.setBackground(CloyTheme.makeAccentGradientButton(this, 4f));
            } else {
                GradientDrawable gd = new GradientDrawable();
                gd.setCornerRadius(h / 2f);
                gd.setColor(inactiveCol);
                dot.setBackground(gd);
            }
            dot.setOnClickListener(v -> {
                captionIdx = idx;
                showCaption(true);
                restartAuto();
            });
            dotsRow.addView(dot);
        }
    }
}

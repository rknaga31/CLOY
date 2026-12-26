package app.cloy.devnote;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.GridLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Warm notebook-margin Tic-Tac-Toe supporting both solo (vs Friendly Bot)
 * and pass-and-play (With Friend) on one phone, 100% offline.
 */
final class NotebookTttView extends GridLayout {
    private static final int[][] LINES = {
            {0, 1, 2}, {3, 4, 5}, {6, 7, 8},
            {0, 3, 6}, {1, 4, 7}, {2, 5, 8},
            {0, 4, 8}, {2, 4, 6}
    };

    interface Listener {
        void onWin();
        void onBotWin();
        void onDraw();
        void onTurn(String msg);
    }

    private final TextView[] cells = new TextView[9];
    private final int[] board = new int[9]; // 0=empty, 1=X, 2=O
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Random rng = new Random();
    private final boolean sunset;
    private final boolean dark;
    private final float d;

    private boolean vsBot = true;
    private int turn = 1;
    private boolean over = false;
    private Listener listener;

    NotebookTttView(Context ctx, boolean sunset, boolean dark) {
        super(ctx);
        this.sunset = sunset;
        this.dark = dark;
        this.d = ctx.getResources().getDisplayMetrics().density;
        setColumnCount(3);
        setRowCount(3);
        setUseDefaultMargins(false);
        buildCells();
    }

    void setListener(Listener l) {
        this.listener = l;
    }

    void setVsBot(boolean bot) {
        this.vsBot = bot;
        reset();
    }

    void reset() {
        handler.removeCallbacksAndMessages(null);
        for (int i = 0; i < 9; i++) {
            board[i] = 0;
            cells[i].setText("");
            styleCell(cells[i], false);
        }
        turn = 1;
        over = false;
        if (listener != null) {
            listener.onTurn(vsBot ? "Your doodle (×)" : "Friend 1 (×)");
        }
    }

    private void buildCells() {
        int m = Math.round(5f * d);
        int cellSize = Math.round(78f * d);
        for (int i = 0; i < 9; i++) {
            final int idx = i;
            TextView tv = new TextView(getContext());
            tv.setGravity(Gravity.CENTER);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 32f);
            tv.setTypeface(Typeface.create("cursive", Typeface.BOLD), Typeface.BOLD);
            tv.setClickable(true);
            tv.setFocusable(true);
            styleCell(tv, false);

            LayoutParams lp = new LayoutParams();
            lp.width = cellSize;
            lp.height = cellSize;
            lp.setMargins(m, m, m, m);
            tv.setLayoutParams(lp);
            tv.setOnClickListener(v -> onCellClick(idx));
            cells[i] = tv;
            addView(tv);
        }
    }

    private void styleCell(TextView tv, boolean win) {
        GradientDrawable gd = new GradientDrawable();
        gd.setCornerRadius(16f * d);
        if (win) {
            gd.setColor(Color.argb(56, 16, 185, 129));
            gd.setStroke(Math.round(2f * d), Color.parseColor("#10B981"));
        } else {
            gd.setColor(dark ? Color.argb(180, 30, 41, 59) : Color.argb(185, 255, 255, 255));
            gd.setStroke(Math.round(1.6f * d),
                    dark ? Color.argb(55, 255, 255, 255) : Color.argb(60, 30, 58, 95),
                    6f * d, 4f * d);
        }
        tv.setBackground(gd);
    }

    private void onCellClick(int idx) {
        if (over || board[idx] != 0) return;
        if (vsBot && turn == 2) return;
        place(idx, turn);
        if (!over && vsBot && turn == 2) {
            handler.postDelayed(this::botMove, 280L);
        }
    }

    private void botMove() {
        if (over) return;
        List<Integer> empty = new ArrayList<>();
        for (int i = 0; i < 9; i++) if (board[i] == 0) empty.add(i);
        if (empty.isEmpty()) return;

        // Friendly bot: takes a win if spotted, blocks obvious win ~60%, else picks gently.
        for (int mark : new int[]{2, 1}) {
            if (mark == 1 && rng.nextFloat() > 0.65f) continue;
            for (int i : empty) {
                board[i] = mark;
                int[] w = findWin();
                board[i] = 0;
                if (w != null) {
                    place(i, 2);
                    return;
                }
            }
        }
        place(empty.get(rng.nextInt(empty.size())), 2);
    }

    private void place(int idx, int mark) {
        board[idx] = mark;
        TextView tv = cells[idx];
        tv.setText(mark == 1 ? "×" : "○");
        tv.setTextColor(mark == 1
                ? Color.parseColor(sunset ? "#DB2777" : "#0284C7")
                : Color.parseColor(sunset ? "#EA580C" : "#4F46E5"));
        tv.setScaleX(0.6f);
        tv.setScaleY(0.6f);
        tv.animate().scaleX(1f).scaleY(1f).setDuration(150L).start();

        int[] winLine = findWin();
        if (winLine != null) {
            over = true;
            for (int i : winLine) styleCell(cells[i], true);
            if (listener != null) {
                if (vsBot && mark == 2) listener.onBotWin();
                else listener.onWin();
            }
            return;
        }
        boolean full = true;
        for (int v : board) if (v == 0) full = false;
        if (full) {
            over = true;
            if (listener != null) listener.onDraw();
            return;
        }
        turn = (turn == 1) ? 2 : 1;
        if (listener != null) {
            listener.onTurn(vsBot
                    ? (turn == 1 ? "Your doodle (×)" : "Bot doodling…")
                    : (turn == 1 ? "Friend 1 (×)" : "Friend 2 (○)"));
        }
    }

    private int[] findWin() {
        for (int[] l : LINES) {
            if (board[l[0]] != 0 && board[l[0]] == board[l[1]] && board[l[1]] == board[l[2]]) {
                return l;
            }
        }
        return null;
    }

    @Override
    protected void onDetachedFromWindow() {
        handler.removeCallbacksAndMessages(null);
        super.onDetachedFromWindow();
    }
}

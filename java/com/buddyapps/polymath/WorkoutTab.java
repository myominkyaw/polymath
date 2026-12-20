package com.buddyapps.polymath;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public final class WorkoutTab {
    private final Context ctx;
    private final Storage storage;
    private final ContentLoader content;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private int subTab = 0; // 0 = Progressions, 1 = History
    private long restEndElapsed = 0;
    private boolean restRunning = false;

    private TextView restDisplay;
    private TextView tabProgBtn;
    private TextView tabHistBtn;
    private LinearLayout statsContainer;
    private LinearLayout contentContainer;

    private final Runnable restTicker = new Runnable() {
        @Override
        public void run() {
            if (!restRunning) return;
            long remMs = restEndElapsed - SystemClock.elapsedRealtime();
            if (remMs <= 0) {
                restRunning = false;
                if (restDisplay != null) restDisplay.setText("Rest Done!");
                vibrate();
                Toast.makeText(ctx, "Rest timer finished — next set!", Toast.LENGTH_SHORT).show();
                return;
            }
            if (restDisplay != null) {
                int sec = (int) Math.ceil(remMs / 1000.0);
                restDisplay.setText(String.format(Locale.US, "Rest: %d:%02d", sec / 60, sec % 60));
            }
            handler.postDelayed(this, 250);
        }
    };

    public WorkoutTab(Context ctx, Storage storage, ContentLoader content) {
        this.ctx = ctx;
        this.storage = storage;
        this.content = content;
    }

    public void cleanup() {
        handler.removeCallbacks(restTicker);
    }

    public View buildView() {
        ScrollView sv = new ScrollView(ctx);
        sv.setBackgroundColor(Theme.BG);
        sv.setFillViewport(true);

        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = Theme.dp(ctx, 14);
        root.setPadding(pad, Theme.dp(ctx, 10), pad, Theme.dp(ctx, 16));

        statsContainer = new LinearLayout(ctx);
        statsContainer.setOrientation(LinearLayout.VERTICAL);
        root.addView(statsContainer);

        // Built-in Rest Timer bar
        LinearLayout restCard = Theme.makeCard(ctx);
        LinearLayout restTop = Theme.makeRow(ctx);
        restDisplay = Theme.makeText(ctx, "Rest Timer: Ready", 13, Theme.CORAL, true);
        restDisplay.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        restTop.addView(restDisplay);
        restTop.addView(Theme.makeText(ctx, "ကိုယ်ကာယ", 11, Theme.TEXT_MUTED, false));
        restCard.addView(restTop);

        LinearLayout restBtns = Theme.makeRow(ctx);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = Theme.dp(ctx, 8);
        restBtns.setLayoutParams(rlp);

        int[] secs = {60, 90, 120, 180};
        for (int s : secs) {
            TextView b = Theme.makeSmallButton(ctx, s + "s",
                    Theme.SURFACE_ALT, Theme.TEXT, Theme.BORDER);
            b.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            b.setOnClickListener(v -> startRest(s));
            restBtns.addView(b);
            restBtns.addView(Theme.makeSpacer(ctx, 5));
        }
        TextView stop = Theme.makeSmallButton(ctx, "Stop",
                Theme.alpha(Theme.DANGER, 36), Theme.DANGER, Theme.alpha(Theme.DANGER, 100));
        stop.setOnClickListener(v -> {
            restRunning = false;
            handler.removeCallbacks(restTicker);
            restDisplay.setText("Rest Timer: Ready");
        });
        restBtns.addView(stop);
        restCard.addView(restBtns);
        root.addView(restCard);

        // Segmented toggle
        LinearLayout seg = Theme.makeRow(ctx);
        seg.setBackground(Theme.rounded(ctx, Theme.SURFACE, Theme.BORDER, 12));
        seg.setPadding(Theme.dp(ctx, 4), Theme.dp(ctx, 4), Theme.dp(ctx, 4), Theme.dp(ctx, 4));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.bottomMargin = Theme.dp(ctx, 10);
        seg.setLayoutParams(slp);

        tabProgBtn = new TextView(ctx);
        tabProgBtn.setGravity(Gravity.CENTER);
        tabProgBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        tabProgBtn.setPadding(0, Theme.dp(ctx, 9), 0, Theme.dp(ctx, 9));
        tabProgBtn.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        tabProgBtn.setText("Progressions");
        tabProgBtn.setOnClickListener(v -> {
            subTab = 0;
            renderSegments();
            renderContent();
        });
        seg.addView(tabProgBtn);

        tabHistBtn = new TextView(ctx);
        tabHistBtn.setGravity(Gravity.CENTER);
        tabHistBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        tabHistBtn.setPadding(0, Theme.dp(ctx, 9), 0, Theme.dp(ctx, 9));
        tabHistBtn.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        tabHistBtn.setText("History");
        tabHistBtn.setOnClickListener(v -> {
            subTab = 1;
            renderSegments();
            renderContent();
        });
        seg.addView(tabHistBtn);
        root.addView(seg);

        contentContainer = new LinearLayout(ctx);
        contentContainer.setOrientation(LinearLayout.VERTICAL);
        root.addView(contentContainer);

        renderStats();
        renderSegments();
        renderContent();

        if (restRunning) handler.post(restTicker);

        sv.addView(root);
        return sv;
    }

    private void startRest(int seconds) {
        restEndElapsed = SystemClock.elapsedRealtime() + seconds * 1000L;
        restRunning = true;
        handler.removeCallbacks(restTicker);
        handler.post(restTicker);
    }

    private void vibrate() {
        try {
            Vibrator v = (Vibrator) ctx.getSystemService(Context.VIBRATOR_SERVICE);
            if (v != null && v.hasVibrator()) {
                v.vibrate(VibrationEffect.createOneShot(350, VibrationEffect.DEFAULT_AMPLITUDE));
            }
        } catch (Exception ignored) {
        }
    }

    private void renderStats() {
        statsContainer.removeAllViews();
        LinearLayout card = Theme.makeCard(ctx);
        LinearLayout row = Theme.makeRow(ctx);
        row.addView(stat("STREAK", storage.getWorkoutStreakDays() + "d", Theme.GOLD));
        row.addView(stat("LAST 7D", String.valueOf(storage.getWorkoutsLast7Days()), Theme.EMERALD));
        row.addView(stat("TOTAL LOGS", String.valueOf(storage.getWorkoutLogs().length()), Theme.CORAL));
        card.addView(row);
        statsContainer.addView(card);
    }

    private View stat(String label, String val, int color) {
        LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        col.addView(Theme.makeText(ctx, val, 18, color, true));
        col.addView(Theme.makeText(ctx, label, 10, Theme.TEXT_MUTED, true));
        return col;
    }

    private void renderSegments() {
        boolean prog = subTab == 0;
        tabProgBtn.setTextColor(prog ? Theme.TEXT_DARK : Theme.TEXT_MUTED);
        tabProgBtn.setTypeface(prog ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        tabProgBtn.setBackground(Theme.rounded(ctx, prog ? Theme.CORAL : Color.TRANSPARENT, Color.TRANSPARENT, 9));

        tabHistBtn.setTextColor(!prog ? Theme.TEXT_DARK : Theme.TEXT_MUTED);
        tabHistBtn.setTypeface(!prog ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        tabHistBtn.setBackground(Theme.rounded(ctx, !prog ? Theme.CORAL : Color.TRANSPARENT, Color.TRANSPARENT, 9));
    }

    private void renderContent() {
        contentContainer.removeAllViews();
        if (subTab == 0) renderProgressions();
        else renderHistory();
    }

    private void renderProgressions() {
        if (content.workoutTracks.isEmpty()) {
            LinearLayout empty = Theme.makeCard(ctx);
            empty.addView(Theme.makeText(ctx, "No workout tracks loaded.", 13, Theme.TEXT_MUTED, false));
            contentContainer.addView(empty);
            return;
        }
        for (ContentLoader.WorkoutTrack track : content.workoutTracks) {
            int maxIdx = track.steps.size() - 1;
            int idx = Math.min(maxIdx, Math.max(0, storage.getTrackLevel(track.id)));
            ContentLoader.WorkoutStep step = track.steps.get(idx);

            LinearLayout card = Theme.makeCard(ctx);
            LinearLayout top = Theme.makeRow(ctx);
            TextView name = Theme.makeText(ctx, track.name, 14, Theme.CORAL, true);
            name.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            top.addView(name);
            top.addView(Theme.makePill(ctx, "Step " + (idx + 1) + "/" + track.steps.size(), Theme.GOLD));
            card.addView(top);

            TextView ex = Theme.makeText(ctx, step.name, 17, Theme.TEXT, true);
            LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            elp.topMargin = Theme.dp(ctx, 6);
            ex.setLayoutParams(elp);
            card.addView(ex);

            TextView target = Theme.makeText(ctx, "Target: " + step.target, 12, Theme.TEAL, true);
            card.addView(target);

            if (!step.cue.isEmpty()) {
                TextView cue = Theme.makeText(ctx, "Cue: " + step.cue, 12, Theme.TEXT_MUTED, false);
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                clp.topMargin = Theme.dp(ctx, 3);
                cue.setLayoutParams(clp);
                card.addView(cue);
            }

            LinearLayout actions = Theme.makeRow(ctx);
            LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            alp.topMargin = Theme.dp(ctx, 10);
            actions.setLayoutParams(alp);

            TextView prev = Theme.makeSmallButton(ctx, "◀ Prev",
                    Theme.SURFACE_ALT, idx > 0 ? Theme.TEXT : Theme.TEXT_MUTED, Theme.BORDER);
            prev.setOnClickListener(v -> {
                if (idx > 0) {
                    storage.setTrackLevel(track.id, idx - 1);
                    renderContent();
                }
            });
            actions.addView(prev);
            actions.addView(Theme.makeSpacer(ctx, 6));

            TextView next = Theme.makeSmallButton(ctx, "Next ▶",
                    Theme.SURFACE_ALT, idx < maxIdx ? Theme.TEXT : Theme.TEXT_MUTED, Theme.BORDER);
            next.setOnClickListener(v -> {
                if (idx < maxIdx) {
                    storage.setTrackLevel(track.id, idx + 1);
                    renderContent();
                }
            });
            actions.addView(next);
            actions.addView(Theme.makeSpacer(ctx, 8));

            TextView logBtn = Theme.makeSmallButton(ctx, "Log Workout",
                    Theme.alpha(Theme.CORAL, 50), Theme.CORAL, Theme.alpha(Theme.CORAL, 140));
            logBtn.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            logBtn.setOnClickListener(v -> showLogDialog(track, step));
            actions.addView(logBtn);

            card.addView(actions);
            contentContainer.addView(card);
        }
    }

    private void showLogDialog(ContentLoader.WorkoutTrack track, ContentLoader.WorkoutStep step) {
        LinearLayout form = new LinearLayout(ctx);
        form.setOrientation(LinearLayout.VERTICAL);
        int p = Theme.dp(ctx, 16);
        form.setPadding(p, Theme.dp(ctx, 10), p, Theme.dp(ctx, 4));

        form.addView(Theme.makeText(ctx, step.name + " (" + step.target + ")", 13, Theme.GOLD, true));

        String[] parts = step.target.split("x");
        EditText setsEt = Theme.makeInput(ctx, "Sets (e.g. 3)");
        setsEt.setText(parts.length > 0 ? parts[0].trim() : "3");
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp1.topMargin = Theme.dp(ctx, 8);
        setsEt.setLayoutParams(lp1);
        form.addView(setsEt);

        EditText repsEt = Theme.makeInput(ctx, "Reps or seconds (e.g. 10, 10, 9)");
        repsEt.setText(parts.length > 1 ? parts[1].trim() : "8-12");
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp2.topMargin = Theme.dp(ctx, 8);
        repsEt.setLayoutParams(lp2);
        form.addView(repsEt);

        EditText noteEt = Theme.makeInput(ctx, "Notes (RPE, form, heat…)");
        LinearLayout.LayoutParams lp3 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp3.topMargin = Theme.dp(ctx, 8);
        noteEt.setLayoutParams(lp3);
        form.addView(noteEt);

        new AlertDialog.Builder(ctx)
                .setTitle("Log " + track.name)
                .setView(form)
                .setPositiveButton("Save Log", (d, w) -> {
                    storage.addWorkoutLog(track.id, track.name, step.name,
                            setsEt.getText().toString().trim(),
                            repsEt.getText().toString().trim(),
                            noteEt.getText().toString().trim());
                    renderStats();
                    Toast.makeText(ctx, "Logged! Start rest timer if needed.", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void renderHistory() {
        JSONArray logs = storage.getWorkoutLogs();
        if (logs.length() == 0) {
            LinearLayout empty = Theme.makeCard(ctx);
            empty.addView(Theme.makeText(ctx, "No workouts logged yet. Pick a progression and hit Log Workout!",
                    13, Theme.TEXT_MUTED, false));
            contentContainer.addView(empty);
            return;
        }
        SimpleDateFormat fmt = new SimpleDateFormat("MMM d · HH:mm", Locale.US);
        for (int i = 0; i < logs.length(); i++) {
            JSONObject e = logs.optJSONObject(i);
            if (e == null) continue;
            LinearLayout card = Theme.makeCard(ctx);
            LinearLayout top = Theme.makeRow(ctx);
            TextView title = Theme.makeText(ctx, e.optString("stepName"), 14, Theme.TEXT, true);
            title.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            top.addView(title);
            top.addView(Theme.makeText(ctx, fmt.format(new Date(e.optLong("ts"))),
                    11, Theme.TEXT_MUTED, false));
            card.addView(top);

            String detail = e.optString("trackName") + " · " + e.optString("sets")
                    + " × " + e.optString("reps");
            card.addView(Theme.makeText(ctx, detail, 12, Theme.CORAL, true));
            String note = e.optString("note");
            if (!note.isEmpty()) {
                card.addView(Theme.makeText(ctx, note, 12, Theme.TEXT_MUTED, false));
            }
            TextView del = Theme.makeSmallButton(ctx, "Delete",
                    Theme.SURFACE_ALT, Theme.DANGER, Theme.alpha(Theme.DANGER, 90));
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dlp.topMargin = Theme.dp(ctx, 6);
            del.setLayoutParams(dlp);
            String id = e.optString("id");
            del.setOnClickListener(v -> {
                storage.deleteWorkoutLog(id);
                renderStats();
                renderContent();
            });
            card.addView(del);
            contentContainer.addView(card);
        }
    }
}

package com.buddyapps.polymath;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;

public class MainActivity extends Activity {
    public final class FocusController {
        private long totalMs = 25 * 60 * 1000L;
        private long remainingMs = 25 * 60 * 1000L;
        private long endElapsed = 0;
        private boolean running = false;
        private String taskLabel = "";
        private int sessionMinutes = 25;

        public boolean isRunning() {
            return running;
        }

        public boolean hasRemainingPaused() {
            return !running && remainingMs > 0 && remainingMs < totalMs;
        }

        public String getTaskLabel() {
            return taskLabel;
        }

        public void setTaskLabel(String task) {
            this.taskLabel = task == null ? "" : task;
        }

        public void setDurationMinutes(int minutes) {
            running = false;
            sessionMinutes = minutes;
            totalMs = minutes * 60 * 1000L;
            remainingMs = totalMs;
            updateMiniBanner();
        }

        public void start() {
            if (remainingMs <= 0) remainingMs = totalMs;
            endElapsed = SystemClock.elapsedRealtime() + remainingMs;
            running = true;
            handler.removeCallbacks(focusTicker);
            handler.post(focusTicker);
            updateMiniBanner();
        }

        public void pause() {
            if (!running) return;
            remainingMs = Math.max(0, endElapsed - SystemClock.elapsedRealtime());
            running = false;
            handler.removeCallbacks(focusTicker);
            updateMiniBanner();
        }

        public void reset() {
            running = false;
            remainingMs = totalMs;
            handler.removeCallbacks(focusTicker);
            updateMiniBanner();
        }

        public void addMinutes(int mins) {
            long add = mins * 60 * 1000L;
            if (running) {
                endElapsed += add;
                remainingMs = Math.max(0, endElapsed - SystemClock.elapsedRealtime());
            } else {
                remainingMs += add;
                totalMs = Math.max(totalMs, remainingMs);
            }
            sessionMinutes += mins;
            updateMiniBanner();
        }

        public String formatRemaining() {
            long ms = running ? Math.max(0, endElapsed - SystemClock.elapsedRealtime()) : remainingMs;
            int totalSec = (int) Math.ceil(ms / 1000.0);
            int m = totalSec / 60;
            int s = totalSec % 60;
            return String.format(Locale.US, "%02d:%02d", m, s);
        }

        void tick() {
            if (!running) return;
            long ms = endElapsed - SystemClock.elapsedRealtime();
            if (ms <= 0) {
                running = false;
                remainingMs = 0;
                storage.addFocusSession(Math.max(1, sessionMinutes), taskLabel);
                vibrateDone();
                Toast.makeText(MainActivity.this, "Focus sprint done! Nice work.", Toast.LENGTH_LONG).show();
                updateMiniBanner();
                if (brainTab != null) brainTab.refresh();
                return;
            }
            remainingMs = ms;
            updateMiniBanner();
            if (brainTab != null) brainTab.updateTimerDisplay();
            handler.postDelayed(focusTicker, 250);
        }
    }

    private Storage storage;
    private ContentLoader content;
    private OnlineService online;
    private FocusController focusController;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable focusTicker = () -> focusController.tick();

    private ExploreTab exploreTab;
    private BrainTab brainTab;
    private QuizTab quizTab;
    private WorkoutTab workoutTab;
    private PerfumeTab perfumeTab;
    private RulesTab rulesTab;

    private int activeTab = 0;
    private FrameLayout contentHost;
    private LinearLayout miniTimerBanner;
    private TextView miniTimerText;
    private TextView[] navItems;
    private TextView headerSubtitle;

    private static final String[] NAV_LABELS = {"Explore", "Brain", "Quiz", "Fit", "Scents", "80/20"};
    private static final String[] NAV_ICONS = {"✦", "◎", "❖", "▲", "◈", "◉"};

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        Window win = getWindow();
        if (win != null) {
            win.setStatusBarColor(Theme.SURFACE);
            win.setNavigationBarColor(Theme.SURFACE);
            if (Build.VERSION.SDK_INT >= 30) {
                win.setDecorFitsSystemWindows(false);
            }
        }

        storage = new Storage(this);
        content = new ContentLoader(this);
        online = new OnlineService(storage);
        focusController = new FocusController();

        exploreTab = new ExploreTab(this, storage, content, online, (text, tag, bucket) -> {
            storage.addCapture(text, tag, "Quick", bucket);
            if (brainTab != null && activeTab == 1) brainTab.refresh();
        });
        brainTab = new BrainTab(this, storage, new BrainTab.Host() {
            @Override
            public void openDetailedCapture() {
                showQuickCaptureDialog();
            }

            @Override
            public void startFocusWithTask(String taskLabel) {
                jumpToFocus(taskLabel);
            }

            @Override
            public FocusController focus() {
                return focusController;
            }
        });
        quizTab = new QuizTab(this, storage, content, online);
        workoutTab = new WorkoutTab(this, storage, content);
        perfumeTab = new PerfumeTab(this, storage, content, online);
        rulesTab = new RulesTab(this, online);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Theme.BG);
        root.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Edge-to-edge WindowInsets handling (safe on targetSdk 36 / Android 15-16)
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int top, bottom, left, right;
            if (Build.VERSION.SDK_INT >= 30) {
                Insets ins = insets.getInsets(
                        WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                top = ins.top;
                bottom = ins.bottom;
                left = ins.left;
                right = ins.right;
            } else {
                top = insets.getSystemWindowInsetTop();
                bottom = insets.getSystemWindowInsetBottom();
                left = insets.getSystemWindowInsetLeft();
                right = insets.getSystemWindowInsetRight();
            }
            v.setPadding(left, top, right, bottom);
            return insets;
        });

        // Persistent top bar
        LinearLayout topBar = Theme.makeRow(this);
        topBar.setBackgroundColor(Theme.SURFACE);
        topBar.setPadding(Theme.dp(this, 14), Theme.dp(this, 10), Theme.dp(this, 14), Theme.dp(this, 10));

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        titleCol.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        titleCol.addView(Theme.makeText(this, "Polymath · ဗဟုသုတ", 17, Theme.TEXT, true));
        headerSubtitle = Theme.makeText(this, subtitleForTab(0), 11, Theme.TEXT_MUTED, false);
        titleCol.addView(headerSubtitle);
        topBar.addView(titleCol);

        TextView quickAdd = Theme.makeSmallButton(this, "+ Capture",
                Theme.alpha(Theme.TEAL, 45), Theme.TEAL, Theme.alpha(Theme.TEAL, 130));
        quickAdd.setOnClickListener(v -> showQuickCaptureDialog());
        topBar.addView(quickAdd);
        root.addView(topBar);

        View topLine = new View(this);
        topLine.setBackgroundColor(Theme.BORDER);
        topLine.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, Theme.dp(this, 1))));
        root.addView(topLine);

        // Mini focus banner (visible when timer runs on another tab)
        miniTimerBanner = Theme.makeRow(this);
        miniTimerBanner.setBackgroundColor(Theme.alpha(Theme.TEAL, 40));
        miniTimerBanner.setPadding(Theme.dp(this, 14), Theme.dp(this, 6), Theme.dp(this, 14), Theme.dp(this, 6));
        miniTimerBanner.setVisibility(View.GONE);
        miniTimerText = Theme.makeText(this, "", 12, Theme.TEAL, true);
        miniTimerText.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        miniTimerBanner.addView(miniTimerText);
        miniTimerBanner.addView(Theme.makeText(this, "Open Timer →", 11, Theme.TEXT, true));
        miniTimerBanner.setOnClickListener(v -> {
            switchTab(1);
            brainTab.showFocusSubTab();
        });
        root.addView(miniTimerBanner);

        // Content container
        contentHost = new FrameLayout(this);
        contentHost.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        root.addView(contentHost);

        // Bottom navigation bar
        View botLine = new View(this);
        botLine.setBackgroundColor(Theme.BORDER);
        botLine.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, Theme.dp(this, 1))));
        root.addView(botLine);

        LinearLayout navBar = Theme.makeRow(this);
        navBar.setBackgroundColor(Theme.SURFACE);
        navBar.setPadding(Theme.dp(this, 4), Theme.dp(this, 6), Theme.dp(this, 4), Theme.dp(this, 6));
        navItems = new TextView[NAV_LABELS.length];
        for (int i = 0; i < NAV_LABELS.length; i++) {
            final int idx = i;
            TextView tv = new TextView(this);
            tv.setText(NAV_ICONS[i] + "\n" + NAV_LABELS[i]);
            tv.setGravity(Gravity.CENTER);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            tv.setPadding(0, Theme.dp(this, 4), 0, Theme.dp(this, 4));
            tv.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            tv.setOnClickListener(v -> switchTab(idx));
            navItems[i] = tv;
            navBar.addView(tv);
        }
        root.addView(navBar);

        setContentView(root);
        switchTab(0);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        handler.removeCallbacks(focusTicker);
        if (workoutTab != null) workoutTab.cleanup();
        if (online != null) online.shutdown();
    }

    private String subtitleForTab(int idx) {
        switch (idx) {
            case 0:
                return content.exploreCards.size() + " offline cards · 7 topics";
            case 1:
                return "Inbox, reading queue & focus timer";
            case 2:
                return content.getAllQuizCards(storage).size() + " spaced-repetition flashcards";
            case 3:
                return content.workoutTracks.size() + " bodyweight progressions";
            case 4:
                return content.perfumeNotes.size() + " aroma notes & shelf log";
            case 5:
                return "80/20 rules across fields · translate EN→MY";
            default:
                return "";
        }
    }

    private int accentForTab(int idx) {
        switch (idx) {
            case 0:
                return Theme.TEAL;
            case 1:
                return Theme.GOLD;
            case 2:
                return Theme.INDIGO;
            case 3:
                return Theme.CORAL;
            case 4:
                return Theme.ROSE;
            case 5:
                return Theme.GOLD;
            default:
                return Theme.TEAL;
        }
    }

    private void switchTab(int idx) {
        activeTab = idx;
        headerSubtitle.setText(subtitleForTab(idx));
        contentHost.removeAllViews();
        View v;
        switch (idx) {
            case 0:
                v = exploreTab.buildView();
                break;
            case 1:
                v = brainTab.buildView();
                break;
            case 2:
                v = quizTab.buildView();
                break;
            case 3:
                v = workoutTab.buildView();
                break;
            case 4:
                v = perfumeTab.buildView();
                break;
            case 5:
            default:
                v = rulesTab.buildView();
                break;
        }
        contentHost.addView(v, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        for (int i = 0; i < navItems.length; i++) {
            boolean active = i == idx;
            int acc = accentForTab(i);
            navItems[i].setTextColor(active ? acc : Theme.TEXT_MUTED);
            navItems[i].setTypeface(active ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            navItems[i].setBackground(active
                    ? Theme.rounded(this, Theme.alpha(acc, 28), Color.TRANSPARENT, 10)
                    : null);
        }
        updateMiniBanner();
    }

    private void updateMiniBanner() {
        if (miniTimerBanner == null || focusController == null) return;
        if (focusController.isRunning() && activeTab != 1) {
            miniTimerBanner.setVisibility(View.VISIBLE);
            String label = focusController.getTaskLabel();
            miniTimerText.setText("● Focus " + focusController.formatRemaining()
                    + (label.isEmpty() ? "" : " — " + label));
        } else {
            miniTimerBanner.setVisibility(View.GONE);
        }
    }

    public void jumpToFocus(String taskLabel) {
        focusController.setTaskLabel(taskLabel);
        switchTab(1);
        brainTab.showFocusSubTab();
        brainTab.updateTimerDisplay();
    }

    public void showQuickCaptureDialog() {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        int p = Theme.dp(this, 16);
        form.setPadding(p, Theme.dp(this, 10), p, Theme.dp(this, 4));

        EditText textEt = Theme.makeInput(this, "Capture an idea, link, sutta ref, scent, or task…");
        textEt.setMinLines(2);
        form.addView(textEt);

        LinearLayout row = Theme.makeRow(this);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = Theme.dp(this, 8);
        row.setLayoutParams(rlp);

        Spinner tagSp = new Spinner(this);
        tagSp.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, BrainTab.TAGS));
        tagSp.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(tagSp);

        Spinner energySp = new Spinner(this);
        energySp.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, BrainTab.ENERGIES));
        energySp.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(energySp);
        form.addView(row);

        String[] bucketLabels = {"Inbox", "Reading Queue", "Ideas"};
        Spinner bucketSp = new Spinner(this);
        bucketSp.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, bucketLabels));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.topMargin = Theme.dp(this, 6);
        bucketSp.setLayoutParams(blp);
        form.addView(bucketSp);

        new AlertDialog.Builder(this)
                .setTitle("Quick Capture")
                .setView(form)
                .setPositiveButton("Save", (d, w) -> {
                    String txt = textEt.getText().toString().trim();
                    if (txt.isEmpty()) return;
                    String tag = BrainTab.TAGS[tagSp.getSelectedItemPosition()];
                    String energy = BrainTab.ENERGIES[energySp.getSelectedItemPosition()];
                    String bucket = BrainTab.BUCKETS[bucketSp.getSelectedItemPosition()];
                    storage.addCapture(txt, tag, energy, bucket);
                    Toast.makeText(this, "Saved to " + bucketLabels[bucketSp.getSelectedItemPosition()],
                            Toast.LENGTH_SHORT).show();
                    if (activeTab == 1 && brainTab != null) brainTab.refresh();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void vibrateDone() {
        try {
            Vibrator v = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
            if (v != null && v.hasVibrator()) {
                v.vibrate(VibrationEffect.createOneShot(450, VibrationEffect.DEFAULT_AMPLITUDE));
            }
        } catch (Exception ignored) {
        }
    }
}

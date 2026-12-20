package com.buddyapps.polymath;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Random;

public final class BrainTab {
    public interface Host {
        void openDetailedCapture();
        void startFocusWithTask(String taskLabel);
        MainActivity.FocusController focus();
    }

    public static final String[] TAGS = {"Idea", "Read", "Sutta", "Med", "Scent", "Task", "Rabbit Hole"};
    public static final String[] ENERGIES = {"Quick", "Deep", "Someday"};
    public static final String[] BUCKETS = {"inbox", "reading", "ideas"};

    private final Context ctx;
    private final Storage storage;
    private final Host host;

    private int subTab = 0; // 0 = Inbox & Queue, 1 = Focus Timer
    private String filterBucket = "active"; // active, inbox, reading, ideas, pinned, done

    private LinearLayout contentContainer;
    private TextView tabInboxBtn;
    private TextView tabFocusBtn;
    private TextView timerDisplay;
    private TextView timerTaskLabel;
    private TextView timerStartBtn;
    private LinearLayout focusLogContainer;

    public BrainTab(Context ctx, Storage storage, Host host) {
        this.ctx = ctx;
        this.storage = storage;
        this.host = host;
    }

    public void showFocusSubTab() {
        subTab = 1;
        if (contentContainer != null) {
            renderSegmentButtons();
            renderContent();
        }
    }

    public void refresh() {
        if (contentContainer != null) {
            renderContent();
        }
    }

    public void updateTimerDisplay() {
        if (subTab != 1 || timerDisplay == null) return;
        MainActivity.FocusController fc = host.focus();
        timerDisplay.setText(fc.formatRemaining());
        if (timerStartBtn != null) {
            timerStartBtn.setText(fc.isRunning() ? "Pause" : (fc.hasRemainingPaused() ? "Resume" : "Start Focus"));
            timerStartBtn.setBackground(Theme.rounded(ctx,
                    fc.isRunning() ? Theme.AMBER : Theme.TEAL,
                    fc.isRunning() ? Theme.AMBER : Theme.TEAL, 10));
        }
        if (timerTaskLabel != null) {
            String t = fc.getTaskLabel();
            timerTaskLabel.setText(t.isEmpty() ? "No linked task (tap Pick Task)" : "Focusing on: " + t);
        }
    }

    public View buildView() {
        ScrollView sv = new ScrollView(ctx);
        sv.setBackgroundColor(Theme.BG);
        sv.setFillViewport(true);

        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = Theme.dp(ctx, 14);
        root.setPadding(pad, Theme.dp(ctx, 10), pad, Theme.dp(ctx, 16));

        // Segmented toggle
        LinearLayout seg = Theme.makeRow(ctx);
        seg.setBackground(Theme.rounded(ctx, Theme.SURFACE, Theme.BORDER, 12));
        seg.setPadding(Theme.dp(ctx, 4), Theme.dp(ctx, 4), Theme.dp(ctx, 4), Theme.dp(ctx, 4));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.bottomMargin = Theme.dp(ctx, 12);
        seg.setLayoutParams(slp);

        tabInboxBtn = new TextView(ctx);
        tabInboxBtn.setGravity(Gravity.CENTER);
        tabInboxBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        tabInboxBtn.setPadding(0, Theme.dp(ctx, 9), 0, Theme.dp(ctx, 9));
        tabInboxBtn.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        tabInboxBtn.setText("Inbox & Queue");
        tabInboxBtn.setOnClickListener(v -> {
            subTab = 0;
            renderSegmentButtons();
            renderContent();
        });
        seg.addView(tabInboxBtn);

        tabFocusBtn = new TextView(ctx);
        tabFocusBtn.setGravity(Gravity.CENTER);
        tabFocusBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        tabFocusBtn.setPadding(0, Theme.dp(ctx, 9), 0, Theme.dp(ctx, 9));
        tabFocusBtn.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        tabFocusBtn.setText("Focus Timer");
        tabFocusBtn.setOnClickListener(v -> {
            subTab = 1;
            renderSegmentButtons();
            renderContent();
        });
        seg.addView(tabFocusBtn);
        root.addView(seg);

        contentContainer = new LinearLayout(ctx);
        contentContainer.setOrientation(LinearLayout.VERTICAL);
        root.addView(contentContainer);

        renderSegmentButtons();
        renderContent();

        sv.addView(root);
        return sv;
    }

    private void renderSegmentButtons() {
        boolean inbox = subTab == 0;
        tabInboxBtn.setTextColor(inbox ? Theme.TEXT_DARK : Theme.TEXT_MUTED);
        tabInboxBtn.setTypeface(inbox ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        tabInboxBtn.setBackground(Theme.rounded(ctx, inbox ? Theme.TEAL : Color.TRANSPARENT, Color.TRANSPARENT, 9));

        tabFocusBtn.setTextColor(!inbox ? Theme.TEXT_DARK : Theme.TEXT_MUTED);
        tabFocusBtn.setTypeface(!inbox ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        tabFocusBtn.setBackground(Theme.rounded(ctx, !inbox ? Theme.TEAL : Color.TRANSPARENT, Color.TRANSPARENT, 9));
    }

    private void renderContent() {
        contentContainer.removeAllViews();
        if (subTab == 0) {
            renderInbox();
        } else {
            renderFocusTimer();
        }
    }

    private void renderInbox() {
        // Quick inline capture card
        LinearLayout capCard = Theme.makeCard(ctx);
        capCard.addView(Theme.makeText(ctx, "Quick Capture · Dump thoughts fast", 12, Theme.TEAL, true));
        LinearLayout row = Theme.makeRow(ctx);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = Theme.dp(ctx, 6);
        row.setLayoutParams(rlp);

        EditText input = Theme.makeInput(ctx, "Type an idea, sutta ref, scent, or task…");
        input.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        input.setSingleLine(true);
        row.addView(input);
        row.addView(Theme.makeSpacer(ctx, 6));

        TextView addBtn = Theme.makeButton(ctx, "Add", Theme.TEAL, Theme.TEXT_DARK);
        addBtn.setOnClickListener(v -> {
            String txt = input.getText().toString().trim();
            if (txt.isEmpty()) {
                host.openDetailedCapture();
                return;
            }
            storage.addCapture(txt, "Idea", "Quick", "inbox");
            input.setText("");
            renderContent();
            Toast.makeText(ctx, "Captured", Toast.LENGTH_SHORT).show();
        });
        row.addView(addBtn);
        capCard.addView(row);

        LinearLayout actionRow = Theme.makeRow(ctx);
        LinearLayout.LayoutParams arp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        arp.topMargin = Theme.dp(ctx, 8);
        actionRow.setLayoutParams(arp);

        TextView detailBtn = Theme.makeSmallButton(ctx, "+ Tag / Energy",
                Theme.SURFACE_ALT, Theme.TEXT, Theme.BORDER);
        detailBtn.setOnClickListener(v -> host.openDetailedCapture());
        actionRow.addView(detailBtn);
        actionRow.addView(Theme.makeSpacer(ctx, 6));

        TextView pickBtn = Theme.makeSmallButton(ctx, "🎯 Pick One For Me",
                Theme.alpha(Theme.GOLD, 42), Theme.GOLD, Theme.alpha(Theme.GOLD, 130));
        pickBtn.setOnClickListener(v -> pickOneForMe());
        actionRow.addView(pickBtn);
        capCard.addView(actionRow);
        contentContainer.addView(capCard);

        // Filter chips
        HorizontalScrollView hsv = new HorizontalScrollView(ctx);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.bottomMargin = Theme.dp(ctx, 10);
        hsv.setLayoutParams(hlp);
        LinearLayout chips = Theme.makeRow(ctx);
        String[][] modes = {
                {"active", "Active"},
                {"inbox", "Inbox"},
                {"reading", "Reading"},
                {"ideas", "Ideas"},
                {"pinned", "Pinned ★"},
                {"done", "Done"}
        };
        for (String[] m : modes) {
            TextView c = Theme.makeChip(ctx, m[1], m[0].equals(filterBucket),
                    "pinned".equals(m[0]) ? Theme.GOLD : Theme.TEAL);
            c.setOnClickListener(v -> {
                filterBucket = m[0];
                renderContent();
            });
            chips.addView(c);
        }
        hsv.addView(chips);
        contentContainer.addView(hsv);

        // Items
        JSONArray all = storage.getCaptures();
        List<JSONObject> shown = new ArrayList<>();
        for (int i = 0; i < all.length(); i++) {
            JSONObject o = all.optJSONObject(i);
            if (o == null) continue;
            String bucket = o.optString("bucket", "inbox");
            boolean pinned = o.optBoolean("pinned", false);
            if ("active".equals(filterBucket) && !"done".equals(bucket)) shown.add(o);
            else if ("pinned".equals(filterBucket) && pinned && !"done".equals(bucket)) shown.add(o);
            else if (filterBucket.equals(bucket)) shown.add(o);
        }
        // Sort pinned first
        shown.sort((a, b) -> Boolean.compare(b.optBoolean("pinned", false), a.optBoolean("pinned", false)));

        if (shown.isEmpty()) {
            LinearLayout empty = Theme.makeCard(ctx);
            empty.addView(Theme.makeText(ctx,
                    "Nothing here yet. Brain-dump anything above so it stops occupying working memory.",
                    13, Theme.TEXT_MUTED, false));
            contentContainer.addView(empty);
            return;
        }

        for (JSONObject item : shown) {
            contentContainer.addView(buildCaptureCard(item));
        }
    }

    private View buildCaptureCard(JSONObject item) {
        String id = item.optString("id");
        String text = item.optString("text");
        String tag = item.optString("tag", "Idea");
        String energy = item.optString("energy", "Quick");
        String bucket = item.optString("bucket", "inbox");
        boolean pinned = item.optBoolean("pinned", false);

        LinearLayout card = Theme.makeCard(ctx);
        LinearLayout top = Theme.makeRow(ctx);
        int tagColor = "Sutta".equals(tag) ? Theme.AMBER
                : "Read".equals(tag) || "Rabbit Hole".equals(tag) ? Theme.INDIGO
                : "Med".equals(tag) ? Theme.EMERALD
                : "Scent".equals(tag) ? Theme.ROSE
                : "Task".equals(tag) ? Theme.CORAL : Theme.TEAL;
        top.addView(Theme.makePill(ctx, tag, tagColor));
        top.addView(Theme.makeSpacer(ctx, 6));
        top.addView(Theme.makePill(ctx, energy, Theme.TEXT_MUTED));
        top.addView(Theme.makeSpacer(ctx, 6));
        top.addView(Theme.makeText(ctx, bucket.toUpperCase(Locale.US), 10, Theme.TEXT_MUTED, true));
        View gap = new View(ctx);
        gap.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));
        top.addView(gap);
        TextView star = Theme.makeText(ctx, pinned ? "★" : "☆", 18,
                pinned ? Theme.GOLD : Theme.TEXT_MUTED, true);
        star.setPadding(Theme.dp(ctx, 6), 0, Theme.dp(ctx, 2), 0);
        star.setOnClickListener(v -> {
            try {
                item.put("pinned", !pinned);
                storage.updateCapture(id, item);
                renderContent();
            } catch (Exception ignored) {
            }
        });
        top.addView(star);
        card.addView(top);

        TextView body = Theme.makeText(ctx, text, 14,
                "done".equals(bucket) ? Theme.TEXT_MUTED : Theme.TEXT, false);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.topMargin = Theme.dp(ctx, 7);
        blp.bottomMargin = Theme.dp(ctx, 8);
        body.setLayoutParams(blp);
        body.setLineSpacing(0f, 1.25f);
        card.addView(body);

        LinearLayout actions = Theme.makeRow(ctx);
        if (!"done".equals(bucket)) {
            TextView foc = Theme.makeSmallButton(ctx, "Focus ▶",
                    Theme.alpha(Theme.TEAL, 40), Theme.TEAL, Theme.alpha(Theme.TEAL, 120));
            foc.setOnClickListener(v -> host.startFocusWithTask(text));
            actions.addView(foc);
            actions.addView(Theme.makeSpacer(ctx, 6));

            TextView move = Theme.makeSmallButton(ctx, "Move",
                    Theme.SURFACE_ALT, Theme.TEXT, Theme.BORDER);
            move.setOnClickListener(v -> {
                String[] opts = {"Inbox", "Reading Queue", "Ideas"};
                String[] vals = {"inbox", "reading", "ideas"};
                new AlertDialog.Builder(ctx)
                        .setTitle("Move to bucket")
                        .setItems(opts, (d, which) -> {
                            try {
                                item.put("bucket", vals[which]);
                                storage.updateCapture(id, item);
                                renderContent();
                            } catch (Exception ignored) {
                            }
                        }).show();
            });
            actions.addView(move);
            actions.addView(Theme.makeSpacer(ctx, 6));
        }

        TextView doneBtn = Theme.makeSmallButton(ctx, "done".equals(bucket) ? "Reopen" : "Done ✓",
                "done".equals(bucket) ? Theme.SURFACE_ALT : Theme.alpha(Theme.EMERALD, 38),
                "done".equals(bucket) ? Theme.TEXT : Theme.EMERALD,
                "done".equals(bucket) ? Theme.BORDER : Theme.alpha(Theme.EMERALD, 120));
        doneBtn.setOnClickListener(v -> {
            try {
                item.put("bucket", "done".equals(bucket) ? "inbox" : "done");
                storage.updateCapture(id, item);
                renderContent();
            } catch (Exception ignored) {
            }
        });
        actions.addView(doneBtn);
        actions.addView(Theme.makeSpacer(ctx, 6));

        TextView delBtn = Theme.makeSmallButton(ctx, "Delete",
                Theme.SURFACE_ALT, Theme.DANGER, Theme.alpha(Theme.DANGER, 100));
        delBtn.setOnClickListener(v -> {
            storage.deleteCapture(id);
            renderContent();
        });
        actions.addView(delBtn);

        card.addView(actions);
        return card;
    }

    private void pickOneForMe() {
        JSONArray all = storage.getCaptures();
        List<JSONObject> active = new ArrayList<>();
        List<JSONObject> quick = new ArrayList<>();
        for (int i = 0; i < all.length(); i++) {
            JSONObject o = all.optJSONObject(i);
            if (o != null && !"done".equals(o.optString("bucket"))) {
                active.add(o);
                if ("Quick".equals(o.optString("energy"))) quick.add(o);
            }
        }
        if (active.isEmpty()) {
            Toast.makeText(ctx, "Queue is empty! Add an item first.", Toast.LENGTH_SHORT).show();
            return;
        }
        List<JSONObject> pool = !quick.isEmpty() ? quick : active;
        JSONObject pick = pool.get(new Random().nextInt(pool.size()));
        String text = pick.optString("text");
        new AlertDialog.Builder(ctx)
                .setTitle("🎯 Just do this one")
                .setMessage(text + "\n\n[" + pick.optString("tag") + " · " + pick.optString("energy") + "]")
                .setPositiveButton("Start Focus ▶", (d, w) -> host.startFocusWithTask(text))
                .setNeutralButton("Pick Another", (d, w) -> pickOneForMe())
                .setNegativeButton("Later", null)
                .show();
    }

    private void renderFocusTimer() {
        MainActivity.FocusController fc = host.focus();

        LinearLayout card = Theme.makeCard(ctx);
        card.setGravity(Gravity.CENTER_HORIZONTAL);

        card.addView(Theme.makeText(ctx, "ADHD-Friendly Focus Sprint", 12, Theme.TEAL, true));

        timerDisplay = Theme.makeText(ctx, fc.formatRemaining(), 54, Theme.TEXT, true);
        timerDisplay.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        timerDisplay.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = Theme.dp(ctx, 10);
        tlp.bottomMargin = Theme.dp(ctx, 4);
        timerDisplay.setLayoutParams(tlp);
        card.addView(timerDisplay);

        timerTaskLabel = Theme.makeText(ctx,
                fc.getTaskLabel().isEmpty() ? "No linked task (tap Pick Task)" : "Focusing on: " + fc.getTaskLabel(),
                12, Theme.TEXT_MUTED, false);
        timerTaskLabel.setGravity(Gravity.CENTER);
        timerTaskLabel.setPadding(0, 0, 0, Theme.dp(ctx, 10));
        timerTaskLabel.setOnClickListener(v -> showPickTaskDialog());
        card.addView(timerTaskLabel);

        // Preset buttons
        LinearLayout presets = Theme.makeRow(ctx);
        presets.setGravity(Gravity.CENTER);
        int[] mins = {5, 15, 25, 45};
        for (int m : mins) {
            TextView p = Theme.makeSmallButton(ctx, m + "m",
                    Theme.SURFACE_ALT, Theme.TEXT, Theme.BORDER);
            p.setOnClickListener(v -> {
                fc.setDurationMinutes(m);
                updateTimerDisplay();
            });
            presets.addView(p);
            presets.addView(Theme.makeSpacer(ctx, 6));
        }
        TextView custom = Theme.makeSmallButton(ctx, "Custom",
                Theme.SURFACE_ALT, Theme.GOLD, Theme.alpha(Theme.GOLD, 110));
        custom.setOnClickListener(v -> {
            EditText et = Theme.makeInput(ctx, "Minutes (1-180)");
            et.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
            new AlertDialog.Builder(ctx)
                    .setTitle("Custom focus length")
                    .setView(et)
                    .setPositiveButton("Set", (d, w) -> {
                        try {
                            int val = Integer.parseInt(et.getText().toString().trim());
                            if (val >= 1 && val <= 180) {
                                fc.setDurationMinutes(val);
                                updateTimerDisplay();
                            }
                        } catch (Exception ignored) {
                        }
                    })
                    .setNegativeButton("Cancel", null)
                    .show();
        });
        presets.addView(custom);
        card.addView(presets);

        // Primary controls
        LinearLayout ctrl = Theme.makeRow(ctx);
        ctrl.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.topMargin = Theme.dp(ctx, 14);
        ctrl.setLayoutParams(clp);

        timerStartBtn = Theme.makeButton(ctx, fc.isRunning() ? "Pause" : "Start Focus",
                fc.isRunning() ? Theme.AMBER : Theme.TEAL, Theme.TEXT_DARK);
        timerStartBtn.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.4f));
        timerStartBtn.setOnClickListener(v -> {
            if (fc.isRunning()) fc.pause();
            else fc.start();
            updateTimerDisplay();
        });
        ctrl.addView(timerStartBtn);
        ctrl.addView(Theme.makeSpacer(ctx, 8));

        TextView plus5 = Theme.makeButton(ctx, "+5m", Theme.SURFACE_ALT, Theme.TEXT);
        plus5.setOnClickListener(v -> {
            fc.addMinutes(5);
            updateTimerDisplay();
        });
        ctrl.addView(plus5);
        ctrl.addView(Theme.makeSpacer(ctx, 8));

        TextView resetBtn = Theme.makeButton(ctx, "Reset", Theme.SURFACE_ALT, Theme.TEXT_MUTED);
        resetBtn.setOnClickListener(v -> {
            fc.reset();
            updateTimerDisplay();
        });
        ctrl.addView(resetBtn);
        card.addView(ctrl);

        // Distraction parking + Pick task
        LinearLayout extra = Theme.makeRow(ctx);
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        elp.topMargin = Theme.dp(ctx, 12);
        extra.setLayoutParams(elp);

        TextView parkBtn = Theme.makeButton(ctx, "Park Distraction",
                Theme.alpha(Theme.INDIGO, 40), Theme.INDIGO);
        parkBtn.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        parkBtn.setOnClickListener(v -> {
            EditText et = Theme.makeInput(ctx, "Drop intrusive thought here & keep going…");
            new AlertDialog.Builder(ctx)
                    .setTitle("Park Distraction (Timer keeps running)")
                    .setView(et)
                    .setPositiveButton("Park", (d, w) -> {
                        String t = et.getText().toString().trim();
                        if (!t.isEmpty()) {
                            storage.addCapture(t, "Idea", "Quick", "inbox");
                            Toast.makeText(ctx, "Parked in Inbox!", Toast.LENGTH_SHORT).show();
                        }
                    })
                    .setNegativeButton("Cancel", null)
                    .show();
        });
        extra.addView(parkBtn);
        extra.addView(Theme.makeSpacer(ctx, 8));

        TextView pickTask = Theme.makeButton(ctx, "Pick Task", Theme.SURFACE_ALT, Theme.GOLD);
        pickTask.setOnClickListener(v -> showPickTaskDialog());
        extra.addView(pickTask);
        card.addView(extra);

        contentContainer.addView(card);

        // Today summary + log
        LinearLayout logCard = Theme.makeCard(ctx);
        int todayMin = storage.getTodayFocusMinutes();
        logCard.addView(Theme.makeText(ctx, "Today: " + todayMin + " min focused", 14, Theme.GOLD, true));
        focusLogContainer = new LinearLayout(ctx);
        focusLogContainer.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        flp.topMargin = Theme.dp(ctx, 8);
        focusLogContainer.setLayoutParams(flp);
        JSONArray logs = storage.getFocusLog();
        if (logs.length() == 0) {
            focusLogContainer.addView(Theme.makeText(ctx,
                    "Completed sessions are logged here automatically.", 12, Theme.TEXT_MUTED, false));
        } else {
            SimpleDateFormat fmt = new SimpleDateFormat("MMM d HH:mm", Locale.US);
            for (int i = 0; i < Math.min(logs.length(), 15); i++) {
                JSONObject o = logs.optJSONObject(i);
                if (o == null) continue;
                String line = fmt.format(new Date(o.optLong("ts"))) + "  ·  "
                        + o.optInt("minutes") + "m"
                        + (o.optString("task").isEmpty() ? "" : "  —  " + o.optString("task"));
                TextView tv = Theme.makeText(ctx, line, 12, Theme.TEXT_MUTED, false);
                tv.setPadding(0, Theme.dp(ctx, 3), 0, Theme.dp(ctx, 3));
                focusLogContainer.addView(tv);
            }
        }
        logCard.addView(focusLogContainer);
        contentContainer.addView(logCard);

        updateTimerDisplay();
    }

    private void showPickTaskDialog() {
        JSONArray all = storage.getCaptures();
        List<String> labels = new ArrayList<>();
        for (int i = 0; i < all.length(); i++) {
            JSONObject o = all.optJSONObject(i);
            if (o != null && !"done".equals(o.optString("bucket"))) {
                labels.add(o.optString("text"));
            }
        }
        if (labels.isEmpty()) {
            EditText et = Theme.makeInput(ctx, "Type a short focus intention…");
            new AlertDialog.Builder(ctx)
                    .setTitle("Focus Task")
                    .setView(et)
                    .setPositiveButton("Set", (d, w) -> {
                        host.focus().setTaskLabel(et.getText().toString().trim());
                        updateTimerDisplay();
                    })
                    .setNegativeButton("Cancel", null)
                    .show();
            return;
        }
        String[] arr = labels.toArray(new String[0]);
        new AlertDialog.Builder(ctx)
                .setTitle("Link a task from your queue")
                .setItems(arr, (d, which) -> {
                    host.focus().setTaskLabel(arr[which]);
                    updateTimerDisplay();
                })
                .setNegativeButton("Clear", (d, w) -> {
                    host.focus().setTaskLabel("");
                    updateTimerDisplay();
                })
                .show();
    }
}

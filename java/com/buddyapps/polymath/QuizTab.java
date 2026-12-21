package com.buddyapps.polymath;

import android.app.AlertDialog;
import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

public final class QuizTab {
    private final Context ctx;
    private final Storage storage;
    private final ContentLoader content;
    private final OnlineService online;

    private String mode = "due"; // due, mix, custom, or topic id
    private ContentLoader.QuizCard currentCard = null;
    private boolean revealed = false;

    private LinearLayout statsContainer;
    private LinearLayout chipsRow;
    private LinearLayout cardContainer;
    private LinearLayout masteryContainer;

    public QuizTab(Context ctx, Storage storage, ContentLoader content, OnlineService online) {
        this.ctx = ctx;
        this.storage = storage;
        this.content = content;
        this.online = online;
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

        HorizontalScrollView hsv = new HorizontalScrollView(ctx);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.bottomMargin = Theme.dp(ctx, 10);
        hsv.setLayoutParams(hlp);
        chipsRow = Theme.makeRow(ctx);
        hsv.addView(chipsRow);
        root.addView(hsv);

        cardContainer = new LinearLayout(ctx);
        cardContainer.setOrientation(LinearLayout.VERTICAL);
        root.addView(cardContainer);

        masteryContainer = new LinearLayout(ctx);
        masteryContainer.setOrientation(LinearLayout.VERTICAL);
        root.addView(masteryContainer);

        pickNextCard();
        renderAll();

        sv.addView(root);
        return sv;
    }

    private void renderAll() {
        renderStats();
        renderChips();
        renderCard();
        renderMastery();
    }

    private void renderStats() {
        statsContainer.removeAllViews();
        List<ContentLoader.QuizCard> all = content.getAllQuizCards(storage);
        List<String> ids = new ArrayList<>();
        for (ContentLoader.QuizCard c : all) ids.add(c.id);
        int due = storage.countDueQuiz(ids);
        int mastered = storage.countMasteredQuiz(ids);

        LinearLayout card = Theme.makeCard(ctx);
        LinearLayout row = Theme.makeRow(ctx);
        row.addView(statBox("DUE", String.valueOf(due), Theme.CORAL));
        row.addView(statBox("MASTERED", String.valueOf(mastered), Theme.EMERALD));
        row.addView(statBox("TOTAL", String.valueOf(all.size()), Theme.INDIGO));

        TextView addBtn = Theme.makeSmallButton(ctx, "+ Add Card",
                Theme.alpha(Theme.TEAL, 40), Theme.TEAL, Theme.alpha(Theme.TEAL, 120));
        addBtn.setOnClickListener(v -> showAddCardDialog());
        row.addView(addBtn);
        card.addView(row);
        statsContainer.addView(card);
    }

    private View statBox(String label, String val, int color) {
        LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        col.addView(Theme.makeText(ctx, val, 18, color, true));
        col.addView(Theme.makeText(ctx, label, 10, Theme.TEXT_MUTED, true));
        return col;
    }

    private void renderChips() {
        chipsRow.removeAllViews();
        addChip("due", "Due Review", Theme.CORAL);
        addChip("mix", "Polymath Mix", Theme.TEAL);
        for (Theme.TopicInfo t : Theme.TOPICS) {
            addChip(t.id, t.en, t.color);
        }
        addChip("custom", "Custom", Theme.GOLD);
    }

    private void addChip(String m, String label, int accent) {
        TextView chip = Theme.makeChip(ctx, label, m.equals(mode), accent);
        chip.setOnClickListener(v -> {
            mode = m;
            revealed = false;
            pickNextCard();
            renderAll();
        });
        chipsRow.addView(chip);
    }

    private List<ContentLoader.QuizCard> getPool() {
        List<ContentLoader.QuizCard> all = content.getAllQuizCards(storage);
        if ("mix".equals(mode)) return all;
        if ("custom".equals(mode)) {
            List<ContentLoader.QuizCard> out = new ArrayList<>();
            for (ContentLoader.QuizCard c : all) if (c.custom) out.add(c);
            return out;
        }
        if ("due".equals(mode)) {
            JSONObject srs = storage.getQuizSrs();
            long today = AstronomyMath.todayEpochDay();
            List<ContentLoader.QuizCard> out = new ArrayList<>();
            for (ContentLoader.QuizCard c : all) {
                JSONObject st = srs.optJSONObject(c.id);
                if (st == null || st.optLong("dueDay", 0) <= today) out.add(c);
            }
            return out;
        }
        List<ContentLoader.QuizCard> out = new ArrayList<>();
        for (ContentLoader.QuizCard c : all) if (mode.equals(c.topic)) out.add(c);
        return out;
    }

    private void pickNextCard() {
        List<ContentLoader.QuizCard> pool = getPool();
        revealed = false;
        if (pool.isEmpty()) {
            currentCard = null;
            return;
        }
        // Prefer unseen or due cards first
        JSONObject srs = storage.getQuizSrs();
        long today = AstronomyMath.todayEpochDay();
        List<ContentLoader.QuizCard> due = new ArrayList<>();
        for (ContentLoader.QuizCard c : pool) {
            JSONObject st = srs.optJSONObject(c.id);
            if (st == null || st.optLong("dueDay", 0) <= today) due.add(c);
        }
        List<ContentLoader.QuizCard> pickFrom = !due.isEmpty() ? due : pool;
        Collections.shuffle(pickFrom, new Random(System.nanoTime()));
        if (pickFrom.size() > 1 && currentCard != null && currentCard.id.equals(pickFrom.get(0).id)) {
            currentCard = pickFrom.get(1);
        } else {
            currentCard = pickFrom.get(0);
        }
    }

    private void renderCard() {
        cardContainer.removeAllViews();
        LinearLayout card = Theme.makeCard(ctx);
        if (currentCard == null) {
            String msg = "custom".equals(mode)
                    ? "No custom flashcards yet. Tap + Add Card above."
                    : "due".equals(mode)
                    ? "All due cards reviewed for today! Switch to Polymath Mix or any topic to keep studying."
                    : "No quiz cards loaded for this topic.";
            card.addView(Theme.makeText(ctx, msg, 14, Theme.TEXT_MUTED, false));
            cardContainer.addView(card);
            return;
        }

        Theme.TopicInfo info = Theme.topic(currentCard.topic);
        LinearLayout header = Theme.makeRow(ctx);
        header.addView(Theme.makePill(ctx,
                info.my.isEmpty() ? info.en : info.en + " · " + info.my, info.color));
        View gap = new View(ctx);
        gap.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));
        header.addView(gap);

        JSONObject st = storage.getQuizSrs().optJSONObject(currentCard.id);
        int interval = st == null ? 0 : st.optInt("interval", 0);
        header.addView(Theme.makeText(ctx,
                interval == 0 ? "New / Learning" : "Interval: " + interval + "d",
                11, Theme.TEXT_MUTED, false));
        card.addView(header);

        TextView q = Theme.makeText(ctx, currentCard.q, 18, Theme.TEXT, true);
        LinearLayout.LayoutParams qlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        qlp.topMargin = Theme.dp(ctx, 14);
        qlp.bottomMargin = Theme.dp(ctx, 16);
        q.setLayoutParams(qlp);
        q.setLineSpacing(0f, 1.25f);
        card.addView(q);

        if (!revealed) {
            LinearLayout row = Theme.makeRow(ctx);
            TextView showBtn = Theme.makeButton(ctx, "Show Answer", Theme.TEAL, Theme.TEXT_DARK);
            showBtn.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            showBtn.setOnClickListener(v -> {
                revealed = true;
                renderCard();
            });
            row.addView(showBtn);
            row.addView(Theme.makeSpacer(ctx, 8));
            TextView skipBtn = Theme.makeButton(ctx, "Skip", Theme.SURFACE_ALT, Theme.TEXT_MUTED);
            skipBtn.setOnClickListener(v -> {
                pickNextCard();
                renderCard();
            });
            row.addView(skipBtn);
            card.addView(row);
        } else {
            LinearLayout ansBox = Theme.makeSubCard(ctx, info.color);
            ansBox.addView(Theme.makeText(ctx, "ANSWER", 10, info.color, true));
            TextView a = Theme.makeText(ctx, currentCard.a, 16, Theme.TEXT, true);
            LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            alp.topMargin = Theme.dp(ctx, 4);
            a.setLayoutParams(alp);
            ansBox.addView(a);
            if (!currentCard.why.isEmpty()) {
                TextView why = Theme.makeText(ctx, "Why: " + currentCard.why, 13, 0xFFCED6E0, false);
                LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                wlp.topMargin = Theme.dp(ctx, 8);
                why.setLayoutParams(wlp);
                why.setLineSpacing(0f, 1.25f);
                ansBox.addView(why);
            }
            // Translate answer/why
            TextView ansTr = Theme.makeText(ctx, "", 13, Theme.GOLD, false);
            ansTr.setLineSpacing(0f, 1.25f);
            ansTr.setVisibility(View.GONE);
            LinearLayout.LayoutParams atrlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            atrlp.topMargin = Theme.dp(ctx, 4);
            ansTr.setLayoutParams(atrlp);
            ansBox.addView(ansTr);

            TextView trBtn = Theme.makeSmallButton(ctx, "Translate → MY", Theme.SURFACE_ALT, Theme.GOLD, Theme.alpha(Theme.GOLD, 120));
            LinearLayout.LayoutParams trblp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            trblp.topMargin = Theme.dp(ctx, 8);
            trBtn.setLayoutParams(trblp);
            final String toTranslate = "Q: " + currentCard.q + "\nA: " + currentCard.a
                    + (currentCard.why.isEmpty() ? "" : "\nWhy: " + currentCard.why);
            trBtn.setOnClickListener(v -> {
                if (ansTr.getVisibility() == View.VISIBLE) {
                    ansTr.setVisibility(View.GONE);
                    trBtn.setText("Translate → MY");
                    return;
                }
                if (ansTr.getText().length() > 0) {
                    ansTr.setVisibility(View.VISIBLE);
                    trBtn.setText("Hide MY");
                    return;
                }
                trBtn.setText("...");
                trBtn.setEnabled(false);
                online.translateEnToMy(toTranslate, (translated, err) -> {
                    trBtn.setEnabled(true);
                    if (translated != null && !translated.isEmpty()) {
                        ansTr.setText(translated);
                        ansTr.setVisibility(View.VISIBLE);
                        trBtn.setText("Hide MY");
                    } else {
                        trBtn.setText("Translate → MY");
                        android.widget.Toast.makeText(ctx, err == null ? "Translation failed" : err, android.widget.Toast.LENGTH_SHORT).show();
                    }
                });
            });
            ansBox.addView(trBtn);

            card.addView(ansBox);

            TextView rateHint = Theme.makeText(ctx, "How well did you recall it?", 11, Theme.TEXT_MUTED, false);
            rateHint.setGravity(Gravity.CENTER);
            rateHint.setPadding(0, Theme.dp(ctx, 8), 0, Theme.dp(ctx, 6));
            card.addView(rateHint);

            LinearLayout rateRow = Theme.makeRow(ctx);
            TextView againBtn = Theme.makeButton(ctx, "Again\nToday", Theme.alpha(Theme.DANGER, 45), Theme.DANGER);
            againBtn.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            againBtn.setOnClickListener(v -> rate(0));
            rateRow.addView(againBtn);
            rateRow.addView(Theme.makeSpacer(ctx, 8));

            TextView goodBtn = Theme.makeButton(ctx, "Good\n+1-3d", Theme.alpha(Theme.TEAL, 45), Theme.TEAL);
            goodBtn.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            goodBtn.setOnClickListener(v -> rate(1));
            rateRow.addView(goodBtn);
            rateRow.addView(Theme.makeSpacer(ctx, 8));

            TextView easyBtn = Theme.makeButton(ctx, "Easy\n+4d+", Theme.alpha(Theme.EMERALD, 45), Theme.EMERALD);
            easyBtn.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            easyBtn.setOnClickListener(v -> rate(2));
            rateRow.addView(easyBtn);
            card.addView(rateRow);
        }

        cardContainer.addView(card);
    }

    private void rate(int quality) {
        if (currentCard == null) return;
        storage.rateQuizCard(currentCard.id, quality);
        pickNextCard();
        renderAll();
    }

    private void renderMastery() {
        masteryContainer.removeAllViews();
        LinearLayout card = Theme.makeCard(ctx);
        card.addView(Theme.makeText(ctx, "Mastery by Topic", 13, Theme.TEXT, true));
        JSONObject srs = storage.getQuizSrs();
        List<ContentLoader.QuizCard> all = content.getAllQuizCards(storage);

        for (Theme.TopicInfo t : Theme.TOPICS) {
            int total = 0, mastered = 0, reviewed = 0;
            for (ContentLoader.QuizCard c : all) {
                if (!t.id.equals(c.topic)) continue;
                total++;
                JSONObject st = srs.optJSONObject(c.id);
                if (st != null) {
                    reviewed++;
                    if (st.optInt("interval", 0) >= 6) mastered++;
                }
            }
            if (total == 0) continue;
            LinearLayout row = Theme.makeRow(ctx);
            row.setPadding(0, Theme.dp(ctx, 5), 0, Theme.dp(ctx, 5));
            TextView name = Theme.makeText(ctx, t.en, 12, t.color, true);
            name.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(name);
            row.addView(Theme.makeText(ctx,
                    reviewed + " seen · " + mastered + "/" + total + " mastered",
                    11, Theme.TEXT_MUTED, false));
            row.setOnClickListener(v -> {
                mode = t.id;
                pickNextCard();
                renderAll();
            });
            card.addView(row);
        }
        masteryContainer.addView(card);
    }

    private void showAddCardDialog() {
        LinearLayout form = new LinearLayout(ctx);
        form.setOrientation(LinearLayout.VERTICAL);
        int p = Theme.dp(ctx, 16);
        form.setPadding(p, Theme.dp(ctx, 10), p, Theme.dp(ctx, 4));

        Spinner topicSpinner = new Spinner(ctx);
        String[] topicNames = new String[Theme.TOPICS.length];
        for (int i = 0; i < Theme.TOPICS.length; i++) topicNames[i] = Theme.TOPICS[i].en;
        ArrayAdapter<String> ad = new ArrayAdapter<>(ctx, android.R.layout.simple_spinner_dropdown_item, topicNames);
        topicSpinner.setAdapter(ad);
        form.addView(topicSpinner);

        EditText qEt = Theme.makeInput(ctx, "Question");
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Theme.dp(ctx, 8);
        qEt.setLayoutParams(lp);
        form.addView(qEt);

        EditText aEt = Theme.makeInput(ctx, "Short Answer");
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp2.topMargin = Theme.dp(ctx, 8);
        aEt.setLayoutParams(lp2);
        form.addView(aEt);

        EditText whyEt = Theme.makeInput(ctx, "One-sentence explanation (optional)");
        LinearLayout.LayoutParams lp3 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp3.topMargin = Theme.dp(ctx, 8);
        whyEt.setLayoutParams(lp3);
        form.addView(whyEt);

        new AlertDialog.Builder(ctx)
                .setTitle("New Flashcard")
                .setView(form)
                .setPositiveButton("Save", (d, w) -> {
                    String q = qEt.getText().toString().trim();
                    String a = aEt.getText().toString().trim();
                    if (q.isEmpty() || a.isEmpty()) {
                        Toast.makeText(ctx, "Question and answer required", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    String topicId = Theme.TOPICS[topicSpinner.getSelectedItemPosition()].id;
                    storage.addCustomQuizCard(topicId, q, a, whyEt.getText().toString().trim());
                    Toast.makeText(ctx, "Card added!", Toast.LENGTH_SHORT).show();
                    renderAll();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }
}

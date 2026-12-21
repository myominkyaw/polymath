package com.buddyapps.polymath;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public final class RulesTab {
    public static final class RuleSection {
        public final String id;
        public final String name;
        public final String my;
        public final List<String> rules = new ArrayList<>();
        public RuleSection(String id, String name, String my) {
            this.id = id; this.name = name; this.my = my;
        }
    }

    private final Context ctx;
    private final OnlineService online;
    private final List<RuleSection> sections = new ArrayList<>();
    private String filter = "all";
    private final Handler main = new Handler(Looper.getMainLooper());

    private LinearLayout rootLayout;
    private LinearLayout chipsRow;
    private LinearLayout cardsContainer;

    public RulesTab(Context ctx, OnlineService online) {
        this.ctx = ctx;
        this.online = online;
        load();
    }

    private void load() {
        try {
            InputStream is = ctx.getAssets().open("rules_8020.json");
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = is.read(buf)) >= 0) bos.write(buf, 0, n);
            is.close();
            JSONObject root = new JSONObject(bos.toString(StandardCharsets.UTF_8.name()));
            JSONArray arr = root.optJSONArray("sections");
            if (arr == null) return;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                RuleSection s = new RuleSection(o.optString("id"), o.optString("name"), o.optString("my"));
                JSONArray rs = o.optJSONArray("rules");
                if (rs != null) {
                    for (int j = 0; j < rs.length(); j++) {
                        String r = rs.optString(j, "").trim();
                        if (!r.isEmpty()) s.rules.add(r);
                    }
                }
                if (!s.rules.isEmpty()) sections.add(s);
            }
        } catch (Exception ignored) {
        }
    }

    public View buildView() {
        ScrollView sv = new ScrollView(ctx);
        sv.setBackgroundColor(Theme.BG);
        sv.setFillViewport(true);

        rootLayout = new LinearLayout(ctx);
        rootLayout.setOrientation(LinearLayout.VERTICAL);
        int pad = Theme.dp(ctx, 14);
        rootLayout.setPadding(pad, Theme.dp(ctx, 10), pad, Theme.dp(ctx, 16));

        LinearLayout intro = Theme.makeCard(ctx);
        intro.addView(Theme.makeText(ctx, "80/20 Rules · အရေးကြီးဆုံး ၂၀%", 17, Theme.GOLD, true));
        TextView sub = Theme.makeText(ctx,
                "The vital few ideas that give most leverage in each field. A compass for a polymath, not a cage. Tap Translate to see any rule in Burmese.",
                12, Theme.TEXT_MUTED, false);
        sub.setLineSpacing(0f, 1.25f);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = Theme.dp(ctx, 4);
        sub.setLayoutParams(slp);
        intro.addView(sub);
        rootLayout.addView(intro);

        HorizontalScrollView hsv = new HorizontalScrollView(ctx);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.bottomMargin = Theme.dp(ctx, 10);
        hsv.setLayoutParams(hlp);
        chipsRow = Theme.makeRow(ctx);
        hsv.addView(chipsRow);
        rootLayout.addView(hsv);

        cardsContainer = new LinearLayout(ctx);
        cardsContainer.setOrientation(LinearLayout.VERTICAL);
        rootLayout.addView(cardsContainer);

        renderChips();
        renderCards();

        sv.addView(rootLayout);
        return sv;
    }

    private int colorFor(String id) {
        // use topic color if known, else hash
        try {
            Theme.TopicInfo t = Theme.topic(id);
            // Theme.topic returns a fallback with TEAL for unknown; detect known ones
            for (Theme.TopicInfo known : Theme.TOPICS) {
                if (known.id.equals(id)) return known.color;
            }
        } catch (Exception ignored) {}
        // stable color for extra sections
        String[] palette = {"#5BC0EB", "#7DD87D", "#C9A0DC", "#4DD0E1", "#F4A261", "#90BE6D", "#F28482"};
        int idx = Math.abs(id.hashCode()) % palette.length;
        return android.graphics.Color.parseColor(palette[idx]);
    }

    private void renderChips() {
        chipsRow.removeAllViews();
        addChip("all", "All (" + sections.size() + ")", Theme.TEAL);
        for (RuleSection s : sections) {
            String label = s.name.length() > 14 ? s.name.substring(0, 13) + "…" : s.name;
            addChip(s.id, label, colorFor(s.id));
        }
    }

    private void addChip(String id, String label, int accent) {
        TextView chip = Theme.makeChip(ctx, label, id.equals(filter), accent);
        chip.setOnClickListener(v -> {
            filter = id;
            renderChips();
            renderCards();
        });
        chipsRow.addView(chip);
    }

    private void renderCards() {
        cardsContainer.removeAllViews();
        for (RuleSection s : sections) {
            if (!"all".equals(filter) && !s.id.equals(filter)) continue;
            int accent = colorFor(s.id);
            LinearLayout card = Theme.makeCard(ctx);

            LinearLayout header = Theme.makeRow(ctx);
            String pill = s.my.isEmpty() ? s.name : s.name + " · " + s.my;
            header.addView(Theme.makePill(ctx, pill, accent));
            View gap = new View(ctx);
            gap.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));
            header.addView(gap);
            header.addView(Theme.makeText(ctx, s.rules.size() + " rules", 11, Theme.TEXT_MUTED, false));
            card.addView(header);

            LinearLayout rulesBox = new LinearLayout(ctx);
            rulesBox.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.topMargin = Theme.dp(ctx, 8);
            rulesBox.setLayoutParams(rlp);

            for (int i = 0; i < s.rules.size(); i++) {
                final String ruleText = s.rules.get(i);
                LinearLayout row = new LinearLayout(ctx);
                row.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rowLp.bottomMargin = Theme.dp(ctx, 8);
                row.setLayoutParams(rowLp);

                TextView num = Theme.makeText(ctx, (i + 1) + ".", 12, accent, true);
                num.setPadding(0, Theme.dp(ctx, 2), Theme.dp(ctx, 8), 0);
                row.addView(num);

                LinearLayout col = new LinearLayout(ctx);
                col.setOrientation(LinearLayout.VERTICAL);
                col.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                TextView tv = Theme.makeText(ctx, ruleText, 13, 0xFFE2E8F0, false);
                tv.setLineSpacing(0f, 1.25f);
                col.addView(tv);

                TextView tr = Theme.makeText(ctx, "", 12, Theme.GOLD, false);
                tr.setLineSpacing(0f, 1.25f);
                tr.setVisibility(View.GONE);
                LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                tlp.topMargin = Theme.dp(ctx, 4);
                tr.setLayoutParams(tlp);
                col.addView(tr);

                TextView btn = Theme.makeSmallButton(ctx, "Translate → MY",
                        Theme.SURFACE_ALT, Theme.TEAL, Theme.alpha(Theme.TEAL, 100));
                LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                blp.topMargin = Theme.dp(ctx, 4);
                btn.setLayoutParams(blp);
                btn.setOnClickListener(v -> doTranslate(ruleText, tr, btn));
                col.addView(btn);

                row.addView(col);
                rulesBox.addView(row);
            }
            card.addView(rulesBox);

            // section-level translate all
            TextView allBtn = Theme.makeSmallButton(ctx, "Translate all " + s.name + " → MY",
                    Theme.alpha(Theme.TEAL, 30), Theme.TEAL, Theme.alpha(Theme.TEAL, 120));
            allBtn.setOnClickListener(v -> translateSection(s, rulesBox, allBtn));
            card.addView(allBtn);

            cardsContainer.addView(card);
        }

        if (sections.isEmpty()) {
            LinearLayout empty = Theme.makeCard(ctx);
            empty.addView(Theme.makeText(ctx, "No rules loaded.", 13, Theme.TEXT_MUTED, false));
            cardsContainer.addView(empty);
        }
    }

    private void doTranslate(String text, TextView target, TextView btn) {
        btn.setText("...");
        btn.setEnabled(false);
        online.translateEnToMy(text, (translated, err) -> {
            btn.setEnabled(true);
            if (translated != null && !translated.isEmpty()) {
                target.setText("MY: " + translated);
                target.setVisibility(View.VISIBLE);
                btn.setText("Translated ✓");
            } else {
                btn.setText("Translate → MY");
                Toast.makeText(ctx, err == null ? "Translation failed" : err, Toast.LENGTH_SHORT).show();
                // fallback: open browser translate
                openBrowserTranslate(text);
            }
        });
    }

    private void translateSection(RuleSection s, LinearLayout rulesBox, TextView allBtn) {
        allBtn.setText("Translating...");
        allBtn.setEnabled(false);
        // collect texts in order
        List<TextView> targets = new ArrayList<>();
        List<TextView> btns = new ArrayList<>();
        List<String> texts = new ArrayList<>();
        for (int i = 0; i < rulesBox.getChildCount(); i++) {
            View row = rulesBox.getChildAt(i);
            if (!(row instanceof LinearLayout)) continue;
            LinearLayout rowL = (LinearLayout) row;
            // col is second child
            if (rowL.getChildCount() < 2) continue;
            View colV = rowL.getChildAt(1);
            if (!(colV instanceof LinearLayout)) continue;
            LinearLayout col = (LinearLayout) colV;
            TextView tv = null, tr = null, b = null;
            for (int k = 0; k < col.getChildCount(); k++) {
                View c = col.getChildAt(k);
                if (!(c instanceof TextView)) continue;
                TextView t = (TextView) c;
                if (k == 0) tv = t;
                else if (t.getVisibility() == View.GONE || (t.getText().toString().startsWith("MY:") || t.getText().toString().isEmpty())) {
                    // heuristic: the hidden/translation one is the second TextView
                }
            }
            // more explicit: 0=text,1=translation,2=button
            if (col.getChildCount() >= 3 && col.getChildAt(0) instanceof TextView
                    && col.getChildAt(1) instanceof TextView && col.getChildAt(2) instanceof TextView) {
                tv = (TextView) col.getChildAt(0);
                tr = (TextView) col.getChildAt(1);
                b = (TextView) col.getChildAt(2);
            }
            if (tv != null && tr != null && b != null) {
                texts.add(tv.getText().toString());
                targets.add(tr);
                btns.add(b);
            }
        }
        translateSequential(texts, targets, btns, 0, allBtn, s.name);
    }

    private void translateSequential(List<String> texts, List<TextView> targets, List<TextView> btns,
                                     int idx, TextView allBtn, String name) {
        if (idx >= texts.size()) {
            allBtn.setText("Translated ✓");
            allBtn.setEnabled(true);
            return;
        }
        final String text = texts.get(idx);
        final TextView target = targets.get(idx);
        final TextView btn = btns.get(idx);
        btn.setText("...");
        online.translateEnToMy(text, (translated, err) -> {
            if (translated != null && !translated.isEmpty()) {
                target.setText("MY: " + translated);
                target.setVisibility(View.VISIBLE);
                btn.setText("Translated ✓");
            } else {
                btn.setText("Translate → MY");
            }
            // small delay to be gentle
            main.postDelayed(() -> translateSequential(texts, targets, btns, idx + 1, allBtn, name), 250);
        });
    }

    private void openBrowserTranslate(String text) {
        try {
            String url = "https://translate.google.com/?sl=en&tl=my&text=" + Uri.encode(text) + "&op=translate";
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            ctx.startActivity(i);
        } catch (Exception ignored) {
        }
    }
}

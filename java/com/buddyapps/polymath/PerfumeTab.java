package com.buddyapps.polymath;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.TypedValue;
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

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public final class PerfumeTab {
    private final Context ctx;
    private final Storage storage;
    private final ContentLoader content;
    private final OnlineService online;

    private int subTab = 0; // 0 = My Shelf, 1 = Wear Log, 2 = Note Guide
    private String shelfFilter = "Owned"; // Owned, Sample, Wishlist, All
    private String guideFamily = "All";
    private String guideSearch = "";

    private TextView tabShelfBtn;
    private TextView tabWearBtn;
    private TextView tabGuideBtn;
    private LinearLayout contentContainer;

    public PerfumeTab(Context ctx, Storage storage, ContentLoader content, OnlineService online) {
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

        // Header
        LinearLayout hdr = Theme.makeRow(ctx);
        hdr.setPadding(0, 0, 0, Theme.dp(ctx, 8));
        TextView title = Theme.makeText(ctx, "Fragrance Journal · ရေမွှေး", 15, Theme.ROSE, true);
        title.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        hdr.addView(title);
        TextView onlineBtn = Theme.makeSmallButton(ctx, "+ Online",
                Theme.alpha(Theme.TEAL, 45), Theme.TEAL, Theme.alpha(Theme.TEAL, 130));
        onlineBtn.setOnClickListener(v -> showOnlineLookupDialog());
        hdr.addView(onlineBtn);
        hdr.addView(Theme.makeSpacer(ctx, 5));
        TextView addBtn = Theme.makeSmallButton(ctx, "+ Add",
                Theme.alpha(Theme.ROSE, 45), Theme.ROSE, Theme.alpha(Theme.ROSE, 130));
        addBtn.setOnClickListener(v -> showBottleDialog(null));
        hdr.addView(addBtn);
        root.addView(hdr);

        // Segmented bar
        LinearLayout seg = Theme.makeRow(ctx);
        seg.setBackground(Theme.rounded(ctx, Theme.SURFACE, Theme.BORDER, 12));
        seg.setPadding(Theme.dp(ctx, 4), Theme.dp(ctx, 4), Theme.dp(ctx, 4), Theme.dp(ctx, 4));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.bottomMargin = Theme.dp(ctx, 10);
        seg.setLayoutParams(slp);

        tabShelfBtn = segBtn("My Shelf", 0);
        tabWearBtn = segBtn("Wear Log", 1);
        tabGuideBtn = segBtn("Note Guide", 2);
        seg.addView(tabShelfBtn);
        seg.addView(tabWearBtn);
        seg.addView(tabGuideBtn);
        root.addView(seg);

        contentContainer = new LinearLayout(ctx);
        contentContainer.setOrientation(LinearLayout.VERTICAL);
        root.addView(contentContainer);

        renderSegments();
        renderContent();

        sv.addView(root);
        return sv;
    }

    private TextView segBtn(String label, int index) {
        TextView tv = new TextView(ctx);
        tv.setText(label);
        tv.setGravity(Gravity.CENTER);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        tv.setPadding(0, Theme.dp(ctx, 9), 0, Theme.dp(ctx, 9));
        tv.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        tv.setOnClickListener(v -> {
            subTab = index;
            renderSegments();
            renderContent();
        });
        return tv;
    }

    private void renderSegments() {
        TextView[] arr = {tabShelfBtn, tabWearBtn, tabGuideBtn};
        for (int i = 0; i < arr.length; i++) {
            boolean active = i == subTab;
            arr[i].setTextColor(active ? Theme.TEXT_DARK : Theme.TEXT_MUTED);
            arr[i].setTypeface(active ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            arr[i].setBackground(Theme.rounded(ctx, active ? Theme.ROSE : Color.TRANSPARENT, Color.TRANSPARENT, 9));
        }
    }

    private void renderContent() {
        contentContainer.removeAllViews();
        if (subTab == 0) renderShelf();
        else if (subTab == 1) renderWearLog();
        else renderNoteGuide();
    }

    private void renderShelf() {
        // Filter chips
        LinearLayout chips = Theme.makeRow(ctx);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.bottomMargin = Theme.dp(ctx, 10);
        chips.setLayoutParams(clp);
        for (String f : new String[]{"Owned", "Sample", "Wishlist", "All"}) {
            TextView c = Theme.makeChip(ctx, f, f.equals(shelfFilter), Theme.ROSE);
            c.setOnClickListener(v -> {
                shelfFilter = f;
                renderContent();
            });
            chips.addView(c);
        }
        contentContainer.addView(chips);

        JSONArray all = storage.getBottles();
        if (all.length() == 0) {
            LinearLayout empty = Theme.makeCard(ctx);
            empty.addView(Theme.makeText(ctx,
                    "Your fragrance shelf is empty. Add bottles/samples you own or want to try — notes you log are highlighted in the Note Guide.",
                    13, Theme.TEXT_MUTED, false));
            TextView seed = Theme.makeButton(ctx, "Load 3 Sample Classics",
                    Theme.alpha(Theme.ROSE, 42), Theme.ROSE);
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            slp.topMargin = Theme.dp(ctx, 10);
            seed.setLayoutParams(slp);
            seed.setOnClickListener(v -> loadSampleBottles());
            empty.addView(seed);
            contentContainer.addView(empty);
            return;
        }

        int shown = 0;
        for (int i = 0; i < all.length(); i++) {
            JSONObject b = all.optJSONObject(i);
            if (b == null) continue;
            String status = b.optString("status", "Owned");
            if (!"All".equals(shelfFilter) && !shelfFilter.equalsIgnoreCase(status)) continue;
            shown++;
            contentContainer.addView(buildBottleCard(b));
        }
        if (shown == 0) {
            LinearLayout empty = Theme.makeCard(ctx);
            empty.addView(Theme.makeText(ctx, "No items in " + shelfFilter + ".", 13, Theme.TEXT_MUTED, false));
            contentContainer.addView(empty);
        }
    }

    private void loadSampleBottles() {
        try {
            JSONObject b1 = new JSONObject();
            b1.put("name", "Terre d'Hermès");
            b1.put("house", "Hermès");
            b1.put("conc", "EDT");
            b1.put("family", "Woody Spicy");
            b1.put("notes", "orange, grapefruit, flint, pepper, vetiver, cedar, Iso E Super");
            b1.put("rating", 5);
            b1.put("status", "Owned");
            b1.put("weather", "Warm / Office");
            b1.put("comment", "Crisp mineral citrus over dry vetiver and cedar.");
            storage.saveBottle(b1);

            JSONObject b2 = new JSONObject();
            b2.put("name", "Bleu de Chanel");
            b2.put("house", "Chanel");
            b2.put("conc", "EDP");
            b2.put("family", "Woody Aromatic");
            b2.put("notes", "grapefruit, lemon, ginger, incense, sandalwood, amber, cedar");
            b2.put("rating", 4);
            b2.put("status", "Sample");
            b2.put("weather", "All-season / Humid OK");
            b2.put("comment", "Easy daily driver with clean woods and subtle incense.");
            storage.saveBottle(b2);

            JSONObject b3 = new JSONObject();
            b3.put("name", "Oud Wood");
            b3.put("house", "Tom Ford");
            b3.put("conc", "EDP");
            b3.put("family", "Woody Amber");
            b3.put("notes", "oud, rosewood, cardamom, sandalwood, vetiver, tonka bean, vanilla");
            b3.put("rating", 5);
            b3.put("status", "Wishlist");
            b3.put("weather", "Cool / AC Evening");
            b3.put("comment", "Smooth, approachable Western take on agarwood and spices.");
            storage.saveBottle(b3);
        } catch (Exception ignored) {
        }
        shelfFilter = "All";
        renderContent();
        Toast.makeText(ctx, "Loaded 3 classics (edit or delete anytime)", Toast.LENGTH_SHORT).show();
    }

    private View buildBottleCard(JSONObject b) {
        String id = b.optString("id");
        String name = b.optString("name");
        String house = b.optString("house");
        String conc = b.optString("conc", "EDP");
        String family = b.optString("family", "");
        String notes = b.optString("notes", "");
        String status = b.optString("status", "Owned");
        String weather = b.optString("weather", "");
        String comment = b.optString("comment", "");
        int rating = b.optInt("rating", 0);
        int wears = storage.countWearsForBottle(id);

        LinearLayout card = Theme.makeCard(ctx);
        LinearLayout top = Theme.makeRow(ctx);
        TextView title = Theme.makeText(ctx, name, 16, Theme.TEXT, true);
        title.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        top.addView(title);
        top.addView(Theme.makePill(ctx, conc + " · " + status, Theme.ROSE));
        card.addView(top);

        String meta = house + (family.isEmpty() ? "" : " · " + family)
                + (rating > 0 ? " · " + stars(rating) : "");
        card.addView(Theme.makeText(ctx, meta, 12, Theme.GOLD, false));

        if (!notes.isEmpty()) {
            TextView nv = Theme.makeText(ctx, "Notes: " + notes, 12, 0xFFCED6E0, false);
            LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            nlp.topMargin = Theme.dp(ctx, 5);
            nv.setLayoutParams(nlp);
            card.addView(nv);
        }
        if (!weather.isEmpty() || wears > 0) {
            card.addView(Theme.makeText(ctx,
                    (weather.isEmpty() ? "" : "Best: " + weather + " · ") + "Worn " + wears + "×",
                    11, Theme.TEAL, false));
        }
        if (!comment.isEmpty()) {
            TextView cv = Theme.makeText(ctx, comment, 12, Theme.TEXT_MUTED, false);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            clp.topMargin = Theme.dp(ctx, 3);
            cv.setLayoutParams(clp);
            card.addView(cv);
        }

        LinearLayout actions = Theme.makeRow(ctx);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        alp.topMargin = Theme.dp(ctx, 9);
        actions.setLayoutParams(alp);

        TextView wearBtn = Theme.makeSmallButton(ctx, "Wore Today",
                Theme.alpha(Theme.ROSE, 45), Theme.ROSE, Theme.alpha(Theme.ROSE, 130));
        wearBtn.setOnClickListener(v -> showWearDialog(id, name));
        actions.addView(wearBtn);
        actions.addView(Theme.makeSpacer(ctx, 6));

        TextView editBtn = Theme.makeSmallButton(ctx, "Edit",
                Theme.SURFACE_ALT, Theme.TEXT, Theme.BORDER);
        editBtn.setOnClickListener(v -> showBottleDialog(b));
        actions.addView(editBtn);
        actions.addView(Theme.makeSpacer(ctx, 6));

        TextView delBtn = Theme.makeSmallButton(ctx, "Delete",
                Theme.SURFACE_ALT, Theme.DANGER, Theme.alpha(Theme.DANGER, 90));
        delBtn.setOnClickListener(v -> {
            storage.deleteBottle(id);
            renderContent();
        });
        actions.addView(delBtn);

        card.addView(actions);
        return card;
    }

    private String stars(int n) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < Math.min(5, Math.max(0, n)); i++) sb.append("★");
        return sb.toString();
    }

    /** Fetch a perfume's details online, then hand them to the editable preview form. */
    private void showOnlineLookupDialog() {
        if (online == null) {
            Toast.makeText(ctx, "Online service unavailable", Toast.LENGTH_SHORT).show();
            return;
        }
        LinearLayout form = new LinearLayout(ctx);
        form.setOrientation(LinearLayout.VERTICAL);
        int p = Theme.dp(ctx, 16);
        form.setPadding(p, Theme.dp(ctx, 10), p, Theme.dp(ctx, 4));

        EditText nameEt = addFormField(form, "Perfume name (e.g. Bleu de Chanel)", "");
        nameEt.setSingleLine(true);
        form.addView(Theme.makeText(ctx,
                "Looks up house, family, notes, perfumer and year from Wikipedia. "
                        + "You can edit every field before saving.",
                11, Theme.TEXT_MUTED, false));

        ScrollView sv = new ScrollView(ctx);
        sv.addView(form);

        AlertDialog dlg = new AlertDialog.Builder(ctx)
                .setTitle("Add Perfume · Online Lookup")
                .setView(sv)
                .setPositiveButton("Fetch info", null)
                .setNegativeButton("Cancel", null)
                .create();
        dlg.show();

        android.widget.Button fetchBtn = dlg.getButton(AlertDialog.BUTTON_POSITIVE);
        fetchBtn.setOnClickListener(v -> {
            final String q = nameEt.getText().toString().trim();
            if (q.isEmpty()) {
                Toast.makeText(ctx, "Enter a perfume name", Toast.LENGTH_SHORT).show();
                return;
            }
            fetchBtn.setEnabled(false);
            fetchBtn.setText("Fetching…");
            online.lookupPerfume(q, info -> {
                if (info.error != null && !info.error.isEmpty()) {
                    Toast.makeText(ctx, info.error, Toast.LENGTH_LONG).show();
                    fetchBtn.setEnabled(true);
                    fetchBtn.setText("Fetch info");
                    return;
                }
                dlg.dismiss();
                try {
                    JSONObject o = new JSONObject();
                    o.put("name", info.name);
                    o.put("house", info.house);
                    o.put("family", info.family);
                    o.put("conc", concFromInfo(info.concentration));
                    o.put("notes", info.notes);
                    o.put("rating", 4);
                    o.put("status", "Wishlist");
                    StringBuilder memo = new StringBuilder("Online lookup");
                    if (!info.perfumer.isEmpty()) memo.append(" · Perfumer: ").append(info.perfumer);
                    if (!info.year.isEmpty()) memo.append(" · Released ").append(info.year);
                    if (!info.source.isEmpty()) memo.append(" · ").append(info.source);
                    if (!info.sourceTitle.isEmpty()) memo.append(": ").append(info.sourceTitle);
                    if (!info.description.isEmpty()) memo.append("\n").append(info.description);
                    o.put("comment", memo.toString());
                    o.put("sourceUrl", info.sourceUrl);
                    o.put("online", true);
                    showBottleDialog(o);
                } catch (Exception e) {
                    Toast.makeText(ctx, "Could not prepare preview", Toast.LENGTH_SHORT).show();
                }
            });
        });
    }

    private String concFromInfo(String c) {
        String s = c == null ? "" : c.toUpperCase(Locale.US);
        if (s.contains("EAU DE PARFUM") || s.contains("EDP")) return "EDP";
        if (s.contains("EXTRAIT")) return "Extrait";
        if (s.contains("EAU DE TOILETTE") || s.contains("EDT")) return "EDT";
        if (s.contains("PARFUM")) return "Parfum";
        if (s.contains("EAU DE COLOGNE") || s.contains("EDC")) return "EDC";
        return "EDP";
    }

    private void showBottleDialog(JSONObject existing) {
        LinearLayout form = new LinearLayout(ctx);
        form.setOrientation(LinearLayout.VERTICAL);
        int p = Theme.dp(ctx, 16);
        form.setPadding(p, Theme.dp(ctx, 10), p, Theme.dp(ctx, 4));

        EditText nameEt = addFormField(form, "Perfume name", existing == null ? "" : existing.optString("name"));
        EditText houseEt = addFormField(form, "House / Brand", existing == null ? "" : existing.optString("house"));

        String[] concs = {"EDP", "EDT", "Extrait", "Parfum", "EDC", "Attar / Oil"};
        Spinner concSp = new Spinner(ctx);
        concSp.setAdapter(new ArrayAdapter<>(ctx, android.R.layout.simple_spinner_dropdown_item, concs));
        if (existing != null) selectSpinner(concSp, concs, existing.optString("conc"));
        form.addView(concSp);

        EditText famEt = addFormField(form, "Family (e.g. Woody Spicy, Citrus)", existing == null ? "" : existing.optString("family"));
        EditText notesEt = addFormField(form, "Notes (comma-separated)", existing == null ? "" : existing.optString("notes"));
        EditText weatherEt = addFormField(form, "Best weather / occasion", existing == null ? "" : existing.optString("weather"));

        String[] statuses = {"Owned", "Sample", "Wishlist"};
        Spinner statusSp = new Spinner(ctx);
        statusSp.setAdapter(new ArrayAdapter<>(ctx, android.R.layout.simple_spinner_dropdown_item, statuses));
        if (existing != null) selectSpinner(statusSp, statuses, existing.optString("status"));
        LinearLayout.LayoutParams spLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        spLp.topMargin = Theme.dp(ctx, 6);
        statusSp.setLayoutParams(spLp);
        form.addView(statusSp);

        EditText ratingEt = addFormField(form, "Rating (1-5)", existing == null ? "4" : String.valueOf(existing.optInt("rating", 4)));
        ratingEt.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        EditText commentEt = addFormField(form, "Personal impression", existing == null ? "" : existing.optString("comment"));

        ScrollView sv = new ScrollView(ctx);
        sv.addView(form);

        boolean fromOnline = existing != null && existing.optBoolean("online", false);
        new AlertDialog.Builder(ctx)
                .setTitle(existing == null ? "Add Perfume"
                        : (fromOnline ? "Review online info" : "Edit Perfume"))
                .setView(sv)
                .setPositiveButton("Save", (d, w) -> {
                    String nm = nameEt.getText().toString().trim();
                    if (nm.isEmpty()) {
                        Toast.makeText(ctx, "Name required", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    try {
                        JSONObject o = existing == null ? new JSONObject() : new JSONObject(existing.toString());
                        o.put("name", nm);
                        o.put("house", houseEt.getText().toString().trim());
                        o.put("conc", concs[concSp.getSelectedItemPosition()]);
                        o.put("family", famEt.getText().toString().trim());
                        o.put("notes", notesEt.getText().toString().trim());
                        o.put("weather", weatherEt.getText().toString().trim());
                        o.put("status", statuses[statusSp.getSelectedItemPosition()]);
                        int r = 4;
                        try {
                            r = Integer.parseInt(ratingEt.getText().toString().trim());
                        } catch (Exception ignored) {
                        }
                        o.put("rating", Math.max(1, Math.min(5, r)));
                        o.put("comment", commentEt.getText().toString().trim());
                        o.remove("online");
                        storage.saveBottle(o);
                        subTab = 0;
                        renderSegments();
                        renderContent();
                    } catch (Exception ignored) {
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showWearDialog(String bottleId, String bottleName) {
        LinearLayout form = new LinearLayout(ctx);
        form.setOrientation(LinearLayout.VERTICAL);
        int p = Theme.dp(ctx, 16);
        form.setPadding(p, Theme.dp(ctx, 10), p, Theme.dp(ctx, 4));
        EditText sprays = addFormField(form, "Sprays (e.g. 3)", "3");
        EditText weather = addFormField(form, "Weather (e.g. Hot Humid / AC)", "Warm Humid");
        EditText longevity = addFormField(form, "Longevity (e.g. 6h skin / 10h shirt)", "");
        EditText note = addFormField(form, "Quick note", "");
        new AlertDialog.Builder(ctx)
                .setTitle("Log wear: " + bottleName)
                .setView(form)
                .setPositiveButton("Log", (d, w) -> {
                    storage.addWearLog(bottleId, bottleName,
                            sprays.getText().toString().trim(),
                            weather.getText().toString().trim(),
                            longevity.getText().toString().trim(),
                            note.getText().toString().trim());
                    renderContent();
                    Toast.makeText(ctx, "Wear logged!", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private EditText addFormField(LinearLayout parent, String hint, String value) {
        EditText et = Theme.makeInput(ctx, hint);
        et.setText(value);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Theme.dp(ctx, 6);
        et.setLayoutParams(lp);
        parent.addView(et);
        return et;
    }

    private void selectSpinner(Spinner sp, String[] items, String value) {
        for (int i = 0; i < items.length; i++) {
            if (items[i].equalsIgnoreCase(value)) {
                sp.setSelection(i);
                return;
            }
        }
    }

    private void renderWearLog() {
        JSONArray wears = storage.getWearLogs();
        if (wears.length() == 0) {
            LinearLayout empty = Theme.makeCard(ctx);
            empty.addView(Theme.makeText(ctx, "No wear logs yet. Tap Wore Today on any bottle in My Shelf.",
                    13, Theme.TEXT_MUTED, false));
            contentContainer.addView(empty);
            return;
        }

        Map<String, Integer> counts = new HashMap<>();
        String mostWorn = "";
        int maxCount = 0;
        for (int i = 0; i < wears.length(); i++) {
            JSONObject w = wears.optJSONObject(i);
            if (w == null) continue;
            String nm = w.optString("bottleName");
            int c = counts.getOrDefault(nm, 0) + 1;
            counts.put(nm, c);
            if (c > maxCount) {
                maxCount = c;
                mostWorn = nm;
            }
        }

        LinearLayout stats = Theme.makeCard(ctx);
        stats.addView(Theme.makeText(ctx, "Total wears: " + wears.length()
                + (mostWorn.isEmpty() ? "" : " · Most worn: " + mostWorn + " (" + maxCount + "×)"),
                13, Theme.ROSE, true));
        contentContainer.addView(stats);

        for (int i = 0; i < wears.length(); i++) {
            JSONObject w = wears.optJSONObject(i);
            if (w == null) continue;
            LinearLayout card = Theme.makeCard(ctx);
            LinearLayout top = Theme.makeRow(ctx);
            TextView title = Theme.makeText(ctx, w.optString("bottleName"), 14, Theme.TEXT, true);
            title.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            top.addView(title);
            top.addView(Theme.makeText(ctx, w.optString("date"), 11, Theme.TEXT_MUTED, false));
            card.addView(top);

            String meta = w.optString("sprays") + " sprays · " + w.optString("weather")
                    + (w.optString("longevity").isEmpty() ? "" : " · " + w.optString("longevity"));
            card.addView(Theme.makeText(ctx, meta, 12, Theme.TEAL, false));
            if (!w.optString("note").isEmpty()) {
                card.addView(Theme.makeText(ctx, w.optString("note"), 12, Theme.TEXT_MUTED, false));
            }
            TextView del = Theme.makeSmallButton(ctx, "Delete",
                    Theme.SURFACE_ALT, Theme.DANGER, Theme.alpha(Theme.DANGER, 90));
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dlp.topMargin = Theme.dp(ctx, 6);
            del.setLayoutParams(dlp);
            String id = w.optString("id");
            del.setOnClickListener(v -> {
                storage.deleteWearLog(id);
                renderContent();
            });
            card.addView(del);
            contentContainer.addView(card);
        }
    }

    private void renderNoteGuide() {
        EditText search = Theme.makeInput(ctx, "Search notes or aroma molecules…");
        search.setText(guideSearch);
        search.setSelection(guideSearch.length());
        search.setSingleLine(true);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.bottomMargin = Theme.dp(ctx, 8);
        search.setLayoutParams(slp);

        LinearLayout listHolder = new LinearLayout(ctx);
        listHolder.setOrientation(LinearLayout.VERTICAL);

        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                guideSearch = s.toString().trim().toLowerCase(Locale.US);
                populateGuideList(listHolder);
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
        contentContainer.addView(search);

        HorizontalScrollView hsv = new HorizontalScrollView(ctx);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.bottomMargin = Theme.dp(ctx, 8);
        hsv.setLayoutParams(hlp);
        LinearLayout chips = Theme.makeRow(ctx);
        TextView allChip = Theme.makeChip(ctx, "All (" + content.perfumeNotes.size() + ")",
                "All".equals(guideFamily), Theme.ROSE);
        allChip.setOnClickListener(v -> {
            guideFamily = "All";
            renderContent();
        });
        chips.addView(allChip);
        for (ContentLoader.PerfumeFamily fam : content.perfumeFamilies) {
            TextView c = Theme.makeChip(ctx, fam.name, fam.name.equalsIgnoreCase(guideFamily), Theme.ROSE);
            c.setOnClickListener(v -> {
                guideFamily = fam.name;
                renderContent();
            });
            chips.addView(c);
        }
        hsv.addView(chips);
        contentContainer.addView(hsv);

        if (!"All".equals(guideFamily)) {
            for (ContentLoader.PerfumeFamily fam : content.perfumeFamilies) {
                if (fam.name.equalsIgnoreCase(guideFamily)) {
                    LinearLayout banner = Theme.makeSubCard(ctx, Theme.ROSE);
                    banner.addView(Theme.makeText(ctx, fam.name + " Family", 13, Theme.ROSE, true));
                    banner.addView(Theme.makeText(ctx, fam.desc, 12, 0xFFCED6E0, false));
                    contentContainer.addView(banner);
                    break;
                }
            }
        }

        contentContainer.addView(listHolder);
        populateGuideList(listHolder);
    }

    private void populateGuideList(LinearLayout holder) {
        holder.removeAllViews();
        String shelfBlob = storage.getShelfNotesBlob();
        int shown = 0;
        for (ContentLoader.PerfumeNote n : content.perfumeNotes) {
            if (!"All".equals(guideFamily) && !n.family.equalsIgnoreCase(guideFamily)) continue;
            if (!guideSearch.isEmpty()) {
                boolean match = n.name.toLowerCase(Locale.US).contains(guideSearch)
                        || n.family.toLowerCase(Locale.US).contains(guideSearch)
                        || n.desc.toLowerCase(Locale.US).contains(guideSearch);
                if (!match) continue;
            }
            shown++;
            boolean inShelf = !shelfBlob.trim().isEmpty()
                    && shelfBlob.contains(n.name.toLowerCase(Locale.US));
            LinearLayout card = Theme.makeCard(ctx);
            LinearLayout top = Theme.makeRow(ctx);
            TextView nm = Theme.makeText(ctx, n.name, 14, inShelf ? Theme.GOLD : Theme.TEXT, true);
            nm.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            top.addView(nm);
            if (inShelf) {
                top.addView(Theme.makePill(ctx, "In Shelf ★", Theme.GOLD));
                top.addView(Theme.makeSpacer(ctx, 5));
            }
            top.addView(Theme.makePill(ctx, n.family, Theme.ROSE));
            card.addView(top);
            if (!n.desc.isEmpty()) {
                TextView d = Theme.makeText(ctx, n.desc, 12, Theme.TEXT_MUTED, false);
                LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                dlp.topMargin = Theme.dp(ctx, 4);
                d.setLayoutParams(dlp);
                card.addView(d);
            }
            holder.addView(card);
        }
        if (shown == 0) {
            LinearLayout empty = Theme.makeCard(ctx);
            empty.addView(Theme.makeText(ctx, "No matching notes.", 13, Theme.TEXT_MUTED, false));
            holder.addView(empty);
        }
    }
}

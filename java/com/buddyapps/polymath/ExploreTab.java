package com.buddyapps.polymath;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.text.Editable;
import android.text.TextWatcher;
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

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;

public final class ExploreTab {
    public interface Host {
        void onParkIdea(String text, String tag, String bucket);
    }

    private final Context ctx;
    private final Storage storage;
    private final ContentLoader content;
    private final OnlineService online;
    private final Host host;

    private String filterMode = "today"; // today, all, saved, or topic id
    private String searchQuery = "";
    private long dayOffset = 0;
    private List<ContentLoader.ExploreCard> shuffledList = null;
    private OnlineService.LiveBrief currentBrief;
    private boolean loadingBrief = false;

    private LinearLayout rootLayout;
    private LinearLayout briefContainer;
    private LinearLayout chipsRow;
    private LinearLayout cardsContainer;
    private TextView cityBtn;
    private TextView refreshBtn;

    public ExploreTab(Context ctx, Storage storage, ContentLoader content,
                      OnlineService online, Host host) {
        this.ctx = ctx;
        this.storage = storage;
        this.content = content;
        this.online = online;
        this.host = host;
        this.currentBrief = online.loadCachedBrief(storage.getCity());
    }

    public View buildView() {
        ScrollView sv = new ScrollView(ctx);
        sv.setBackgroundColor(Theme.BG);
        sv.setFillViewport(true);

        rootLayout = new LinearLayout(ctx);
        rootLayout.setOrientation(LinearLayout.VERTICAL);
        int pad = Theme.dp(ctx, 14);
        rootLayout.setPadding(pad, Theme.dp(ctx, 10), pad, Theme.dp(ctx, 16));

        // Greeting + Moon phase badge
        AstronomyMath.MoonInfo moon = AstronomyMath.moonPhase(System.currentTimeMillis());
        LinearLayout topRow = Theme.makeRow(ctx);
        LinearLayout greetCol = new LinearLayout(ctx);
        greetCol.setOrientation(LinearLayout.VERTICAL);
        greetCol.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        greetCol.addView(Theme.makeText(ctx, AstronomyMath.greetingMy(), 13, Theme.GOLD, true));
        greetCol.addView(Theme.makeText(ctx, AstronomyMath.greetingEn() + " · " + AstronomyMath.todayDateStr(),
                11, Theme.TEXT_MUTED, false));
        topRow.addView(greetCol);

        TextView moonPill = Theme.makePill(ctx,
                moon.icon + " " + moon.phaseEn + " " + moon.illuminationPct + "% · " + moon.burmeseLabel,
                Theme.INDIGO);
        topRow.addView(moonPill);
        rootLayout.addView(topRow);

        // Spacing
        View sp = new View(ctx);
        sp.setLayoutParams(new LinearLayout.LayoutParams(1, Theme.dp(ctx, 10)));
        rootLayout.addView(sp);

        // Live brief card
        LinearLayout briefCard = Theme.makeCard(ctx);
        LinearLayout briefHeader = Theme.makeRow(ctx);
        TextView briefTitle = Theme.makeText(ctx, "Live Brief · " + storage.getCity(), 13, Theme.TEAL, true);
        briefTitle.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        briefHeader.addView(briefTitle);

        cityBtn = Theme.makeSmallButton(ctx, "⇄ " + (storage.getCity().equals("Yangon") ? "MDY" : "YGN"),
                Theme.SURFACE_ALT, Theme.TEXT, Theme.BORDER);
        cityBtn.setOnClickListener(v -> {
            String next = "Yangon".equals(storage.getCity()) ? "Mandalay" : "Yangon";
            storage.setCity(next);
            briefTitle.setText("Live Brief · " + next);
            cityBtn.setText("⇄ " + (next.equals("Yangon") ? "MDY" : "YGN"));
            currentBrief = online.loadCachedBrief(next);
            renderBrief();
            triggerBriefFetch(false, briefTitle);
        });
        briefHeader.addView(cityBtn);
        briefHeader.addView(Theme.makeSpacer(ctx, 6));

        refreshBtn = Theme.makeSmallButton(ctx, "↻ Refresh", Theme.alpha(Theme.TEAL, 40), Theme.TEAL,
                Theme.alpha(Theme.TEAL, 120));
        refreshBtn.setOnClickListener(v -> triggerBriefFetch(true, briefTitle));
        briefHeader.addView(refreshBtn);
        briefCard.addView(briefHeader);

        briefContainer = new LinearLayout(ctx);
        briefContainer.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams bcp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bcp.topMargin = Theme.dp(ctx, 6);
        briefContainer.setLayoutParams(bcp);
        briefCard.addView(briefContainer);

        // Action row inside Live Brief: Random Rabbit Hole
        LinearLayout briefActions = Theme.makeRow(ctx);
        LinearLayout.LayoutParams bap = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bap.topMargin = Theme.dp(ctx, 8);
        briefActions.setLayoutParams(bap);

        TextView rabbitBtn = Theme.makeSmallButton(ctx, "🎲 Random Rabbit Hole (Wiki)",
                Theme.alpha(Theme.INDIGO, 38), Theme.INDIGO, Theme.alpha(Theme.INDIGO, 110));
        rabbitBtn.setOnClickListener(v -> openRabbitHole());
        briefActions.addView(rabbitBtn);
        briefActions.addView(Theme.makeSpacer(ctx, 8));

        TextView shuffleBtn = Theme.makeSmallButton(ctx, "Shuffle Cards",
                Theme.SURFACE_ALT, Theme.TEXT, Theme.BORDER);
        shuffleBtn.setOnClickListener(v -> {
            if ("today".equals(filterMode)) {
                dayOffset += 1;
            } else {
                shuffledList = new ArrayList<>(getFilteredCards());
                Collections.shuffle(shuffledList, new Random(System.nanoTime()));
            }
            renderCards();
        });
        briefActions.addView(shuffleBtn);
        briefCard.addView(briefActions);
        rootLayout.addView(briefCard);

        // Search box
        EditText search = Theme.makeInput(ctx, "Search cards, suttas, molecules, cities…");
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.bottomMargin = Theme.dp(ctx, 8);
        search.setLayoutParams(slp);
        search.setSingleLine(true);
        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                searchQuery = s.toString().trim().toLowerCase(Locale.US);
                shuffledList = null;
                if (!searchQuery.isEmpty() && "today".equals(filterMode)) {
                    filterMode = "all";
                    renderChips();
                }
                renderCards();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
        rootLayout.addView(search);

        // Horizontal filter chips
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

        renderBrief();
        renderChips();
        renderCards();

        // Silently load cached/live brief if never fetched today
        if (!currentBrief.loadedAny) {
            triggerBriefFetch(false, briefTitle);
        }

        sv.addView(rootLayout);
        return sv;
    }

    private void triggerBriefFetch(boolean force, TextView titleView) {
        if (loadingBrief) return;
        loadingBrief = true;
        refreshBtn.setText("...");
        String city = storage.getCity();
        online.fetchBrief(city, force, brief -> {
            loadingBrief = false;
            refreshBtn.setText("↻ Refresh");
            if (city.equals(storage.getCity())) {
                titleView.setText("Live Brief · " + city);
                if (brief.loadedAny) {
                    currentBrief = brief;
                } else if (force) {
                    Toast.makeText(ctx, "Offline — showing cached/offline data", Toast.LENGTH_SHORT).show();
                }
                renderBrief();
            }
        });
    }

    private void renderBrief() {
        briefContainer.removeAllViews();
        if (currentBrief == null || !currentBrief.loadedAny) {
            briefContainer.addView(Theme.makeText(ctx,
                    loadingBrief ? "Fetching weather, ISS, NASA APOD & On This Day…"
                            : "Offline mode ready. Tap Refresh when online for sky cover, ISS distance, NASA APOD & On This Day.",
                    12, Theme.TEXT_MUTED, false));
            return;
        }
        if (!currentBrief.weatherLine.isEmpty()) {
            briefContainer.addView(Theme.makeText(ctx, "Sky: " + currentBrief.weatherLine, 12, Theme.TEXT, true));
            if (!currentBrief.skyTip.isEmpty()) {
                briefContainer.addView(Theme.makeText(ctx, currentBrief.skyTip, 11, Theme.TEXT_MUTED, false));
            }
        }
        if (!currentBrief.sunLine.isEmpty()) {
            briefContainer.addView(Theme.makeText(ctx, currentBrief.sunLine, 11, Theme.GOLD, false));
        }
        if (!currentBrief.issLine.isEmpty()) {
            TextView tv = Theme.makeText(ctx, currentBrief.issLine, 11, Theme.INDIGO, false);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = Theme.dp(ctx, 3);
            tv.setLayoutParams(lp);
            briefContainer.addView(tv);
        }
        if (!currentBrief.apodTitle.isEmpty()) {
            LinearLayout apodBox = Theme.makeSubCard(ctx, Theme.INDIGO);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = Theme.dp(ctx, 6);
            lp.bottomMargin = Theme.dp(ctx, 4);
            apodBox.setLayoutParams(lp);
            apodBox.addView(Theme.makeText(ctx, "NASA APOD: " + currentBrief.apodTitle, 12, Theme.TEXT, true));
            if (!currentBrief.apodText.isEmpty()) {
                TextView exp = Theme.makeText(ctx, currentBrief.apodText, 11, Theme.TEXT_MUTED, false);
                exp.setLineSpacing(0f, 1.2f);
                apodBox.addView(exp);
            }
            if (!currentBrief.apodUrl.isEmpty()) {
                TextView link = Theme.makeText(ctx, "Open Photo / Link ↗", 11, Theme.TEAL, true);
                LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                llp.topMargin = Theme.dp(ctx, 4);
                link.setLayoutParams(llp);
                final String url = currentBrief.apodUrl;
                link.setOnClickListener(v -> openUrl(url));
                apodBox.addView(link);
            }
            briefContainer.addView(apodBox);
        }
        if (!currentBrief.onThisDay.isEmpty()) {
            briefContainer.addView(Theme.makeText(ctx, "On This Day", 11, Theme.GOLD, true));
            for (String ev : currentBrief.onThisDay) {
                TextView tv = Theme.makeText(ctx, "• " + ev, 11, Theme.TEXT_MUTED, false);
                tv.setLineSpacing(0f, 1.15f);
                briefContainer.addView(tv);
            }
        }
        if (!currentBrief.updatedAt.isEmpty()) {
            TextView upd = Theme.makeText(ctx, "Updated " + currentBrief.updatedAt + " (cached daily)",
                    10, Theme.TEXT_MUTED, false);
            upd.setGravity(Gravity.END);
            briefContainer.addView(upd);
        }
    }

    private void openRabbitHole() {
        Toast.makeText(ctx, "Picking a random Wikipedia article…", Toast.LENGTH_SHORT).show();
        online.fetchRandomRabbitHole((hole, error) -> {
            if (hole == null) {
                Toast.makeText(ctx, error == null ? "Offline" : error, Toast.LENGTH_SHORT).show();
                return;
            }
            AlertDialog.Builder b = new AlertDialog.Builder(ctx);
            b.setTitle("🐇 " + hole.title);
            b.setMessage(hole.extract.isEmpty() ? "(No summary available)" : hole.extract);
            b.setPositiveButton("Save to Reading Queue", (d, w) -> {
                String text = hole.title + (hole.url.isEmpty() ? "" : " — " + hole.url);
                host.onParkIdea(text, "Rabbit Hole", "reading");
                Toast.makeText(ctx, "Saved to Reading Queue", Toast.LENGTH_SHORT).show();
            });
            if (!hole.url.isEmpty()) {
                b.setNeutralButton("Open", (d, w) -> openUrl(hole.url));
            }
            b.setNegativeButton("Close", null);
            b.show();
        });
    }

    private void openUrl(String url) {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            ctx.startActivity(i);
        } catch (Exception e) {
            Toast.makeText(ctx, "Could not open link", Toast.LENGTH_SHORT).show();
        }
    }

    private void renderChips() {
        chipsRow.removeAllViews();
        addChip("today", "Today", Theme.TEAL);
        addChip("all", "All (" + content.exploreCards.size() + ")", Theme.TEAL);
        int savedCount = storage.getSavedExplore().size();
        addChip("saved", "Saved ★" + (savedCount > 0 ? " (" + savedCount + ")" : ""), Theme.GOLD);
        for (Theme.TopicInfo t : Theme.TOPICS) {
            List<ContentLoader.ExploreCard> list = content.exploreByTopic.get(t.id);
            int n = list == null ? 0 : list.size();
            addChip(t.id, t.en + " · " + t.my + " (" + n + ")", t.color);
        }
    }

    private void addChip(String mode, String label, int accent) {
        TextView chip = Theme.makeChip(ctx, label, mode.equals(filterMode), accent);
        chip.setOnClickListener(v -> {
            filterMode = mode;
            shuffledList = null;
            renderChips();
            renderCards();
        });
        chipsRow.addView(chip);
    }

    private List<ContentLoader.ExploreCard> getFilteredCards() {
        List<ContentLoader.ExploreCard> base;
        if ("today".equals(filterMode) && searchQuery.isEmpty()) {
            base = content.getTodayPicks(AstronomyMath.todayEpochDay() + dayOffset);
        } else if ("saved".equals(filterMode)) {
            Set<String> saved = storage.getSavedExplore();
            base = new ArrayList<>();
            for (ContentLoader.ExploreCard c : content.exploreCards) {
                if (saved.contains(c.id)) base.add(c);
            }
        } else if ("all".equals(filterMode)) {
            base = content.exploreCards;
        } else {
            base = content.exploreByTopic.get(filterMode);
            if (base == null) base = new ArrayList<>();
        }
        if (searchQuery.isEmpty()) return base;
        List<ContentLoader.ExploreCard> filtered = new ArrayList<>();
        for (ContentLoader.ExploreCard c : base) {
            if (c.title.toLowerCase(Locale.US).contains(searchQuery)
                    || c.body.toLowerCase(Locale.US).contains(searchQuery)
                    || c.ref.toLowerCase(Locale.US).contains(searchQuery)
                    || c.topic.toLowerCase(Locale.US).contains(searchQuery)) {
                filtered.add(c);
            }
        }
        return filtered;
    }

    private void renderCards() {
        cardsContainer.removeAllViews();
        List<ContentLoader.ExploreCard> list = shuffledList != null ? shuffledList : getFilteredCards();
        if (list.isEmpty()) {
            LinearLayout empty = Theme.makeCard(ctx);
            String msg = "saved".equals(filterMode)
                    ? "No saved cards yet. Tap Save ★ on any card to keep it here."
                    : content.exploreCards.isEmpty()
                    ? "No offline cards loaded yet."
                    : "No cards match your filter.";
            empty.addView(Theme.makeText(ctx, msg, 13, Theme.TEXT_MUTED, false));
            cardsContainer.addView(empty);
            return;
        }

        Set<String> saved = storage.getSavedExplore();
        Set<String> read = storage.getReadExplore();
        int maxShow = Math.min(list.size(), 60);

        for (int i = 0; i < maxShow; i++) {
            ContentLoader.ExploreCard c = list.get(i);
            Theme.TopicInfo info = Theme.topic(c.topic);
            LinearLayout card = Theme.makeCard(ctx);

            LinearLayout header = Theme.makeRow(ctx);
            String pillLabel = info.my.isEmpty() ? info.en : info.en + " · " + info.my;
            header.addView(Theme.makePill(ctx, pillLabel, info.color));
            View gap = new View(ctx);
            gap.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));
            header.addView(gap);
            if (read.contains(c.id)) {
                header.addView(Theme.makeText(ctx, "Read ✓", 11, Theme.EMERALD, true));
            }
            card.addView(header);

            TextView title = Theme.makeText(ctx, c.title, 16, Theme.TEXT, true);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            tlp.topMargin = Theme.dp(ctx, 8);
            tlp.bottomMargin = Theme.dp(ctx, 5);
            title.setLayoutParams(tlp);
            card.addView(title);

            TextView body = Theme.makeText(ctx, c.body, 13, 0xFFCED6E0, false);
            body.setLineSpacing(0f, 1.32f);
            card.addView(body);

            if (!c.ref.isEmpty()) {
                TextView ref = Theme.makeText(ctx, "Source: " + c.ref, 11, Theme.TEXT_MUTED, false);
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rlp.topMargin = Theme.dp(ctx, 6);
                ref.setLayoutParams(rlp);
                card.addView(ref);
            }

            // Translate toggle (EN -> MY)
            TextView translatedTv = Theme.makeText(ctx, "", 13, Theme.GOLD, false);
            translatedTv.setLineSpacing(0f, 1.3f);
            translatedTv.setVisibility(View.GONE);
            LinearLayout.LayoutParams trlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            trlp.topMargin = Theme.dp(ctx, 8);
            translatedTv.setLayoutParams(trlp);
            card.addView(translatedTv);

            final String cardBody = c.body;
            final boolean[] translatedState = {false};
            final boolean[] loadingState = {false};

            LinearLayout actions = Theme.makeRow(ctx);
            LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            alp.topMargin = Theme.dp(ctx, 10);
            actions.setLayoutParams(alp);

            boolean isSaved = saved.contains(c.id);
            TextView saveBtn = Theme.makeSmallButton(ctx, isSaved ? "Saved ★" : "Save ☆",
                    isSaved ? Theme.alpha(Theme.GOLD, 45) : Theme.SURFACE_ALT,
                    isSaved ? Theme.GOLD : Theme.TEXT,
                    isSaved ? Theme.alpha(Theme.GOLD, 140) : Theme.BORDER);
            saveBtn.setOnClickListener(v -> {
                storage.toggleSavedExplore(c.id);
                renderChips();
                renderCards();
            });
            actions.addView(saveBtn);
            actions.addView(Theme.makeSpacer(ctx, 6));

            boolean isRead = read.contains(c.id);
            TextView readBtn = Theme.makeSmallButton(ctx, isRead ? "Read ✓" : "Mark Read",
                    isRead ? Theme.alpha(Theme.EMERALD, 40) : Theme.SURFACE_ALT,
                    isRead ? Theme.EMERALD : Theme.TEXT,
                    isRead ? Theme.alpha(Theme.EMERALD, 130) : Theme.BORDER);
            readBtn.setOnClickListener(v -> {
                storage.toggleReadExplore(c.id);
                renderCards();
            });
            actions.addView(readBtn);
            actions.addView(Theme.makeSpacer(ctx, 6));

            TextView parkBtn = Theme.makeSmallButton(ctx, "+ Park Idea",
                    Theme.SURFACE_ALT, Theme.TEAL, Theme.alpha(Theme.TEAL, 100));
            parkBtn.setOnClickListener(v -> {
                String tag = "buddhism".equals(c.topic) ? "Sutta"
                        : "perfume".equals(c.topic) ? "Scent" : "Read";
                host.onParkIdea("Follow up: " + c.title + (c.ref.isEmpty() ? "" : " (" + c.ref + ")"),
                        tag, "reading");
                Toast.makeText(ctx, "Parked in Reading Queue", Toast.LENGTH_SHORT).show();
            });
            actions.addView(parkBtn);
            actions.addView(Theme.makeSpacer(ctx, 6));

            TextView trBtn = Theme.makeSmallButton(ctx, "MY",
                    Theme.SURFACE_ALT, Theme.GOLD, Theme.alpha(Theme.GOLD, 120));
            trBtn.setOnClickListener(v -> {
                if (translatedState[0]) {
                    translatedTv.setVisibility(View.GONE);
                    trBtn.setText("MY");
                    translatedState[0] = false;
                    return;
                }
                // if already loaded once, just show
                CharSequence existing = translatedTv.getText();
                if (existing != null && existing.length() > 0) {
                    translatedTv.setVisibility(View.VISIBLE);
                    trBtn.setText("EN");
                    translatedState[0] = true;
                    return;
                }
                if (loadingState[0]) return;
                loadingState[0] = true;
                trBtn.setText("...");
                online.translateEnToMy(cardBody, (translated, err) -> {
                    loadingState[0] = false;
                    if (translated != null && !translated.isEmpty()) {
                        translatedTv.setText(translated);
                        translatedTv.setVisibility(View.VISIBLE);
                        trBtn.setText("EN");
                        translatedState[0] = true;
                    } else {
                        trBtn.setText("MY");
                        Toast.makeText(ctx, err == null ? "Translation failed" : err, Toast.LENGTH_SHORT).show();
                    }
                });
            });
            actions.addView(trBtn);

            card.addView(actions);
            cardsContainer.addView(card);
        }

        if (list.size() > maxShow) {
            TextView more = Theme.makeText(ctx,
                    "Showing " + maxShow + " of " + list.size() + " cards. Use Search or Shuffle to explore more.",
                    12, Theme.TEXT_MUTED, false);
            more.setGravity(Gravity.CENTER);
            more.setPadding(0, Theme.dp(ctx, 6), 0, Theme.dp(ctx, 8));
            cardsContainer.addView(more);
        }
    }
}

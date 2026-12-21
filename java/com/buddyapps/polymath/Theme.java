package com.buddyapps.polymath;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.LinkedHashMap;
import java.util.Map;

public final class Theme {
    public static final int BG = 0xFF0E1117;
    public static final int SURFACE = 0xFF161B22;
    public static final int SURFACE_ALT = 0xFF1E2530;
    public static final int BORDER = 0xFF2B3340;
    public static final int TEXT = 0xFFE6EDF3;
    public static final int TEXT_MUTED = 0xFF8B949E;
    public static final int TEXT_DARK = 0xFF0E1117;

    public static final int TEAL = 0xFF3FB9B0;
    public static final int GOLD = 0xFFE3B341;
    public static final int INDIGO = 0xFF7C8CFF;
    public static final int EMERALD = 0xFF56D364;
    public static final int CORAL = 0xFFF0883E;
    public static final int ROSE = 0xFFD285B6;
    public static final int AMBER = 0xFFF0A854;
    public static final int DANGER = 0xFFE5534B;

    public static final class TopicInfo {
        public final String id;
        public final String en;
        public final String my;
        public final int color;

        public TopicInfo(String id, String en, String my, int color) {
            this.id = id;
            this.en = en;
            this.my = my;
            this.color = color;
        }
    }

    public static final TopicInfo[] TOPICS = new TopicInfo[]{
            new TopicInfo("astronomy", "Astronomy", "နက္ခတ္တဗေဒ", INDIGO),
            new TopicInfo("geography", "Geography", "ပထဝီဝင်", TEAL),
            new TopicInfo("history", "History", "သမိုင်း", GOLD),
            new TopicInfo("buddhism", "Buddhism", "ဗုဒ္ဓဘာသာ", AMBER),
            new TopicInfo("mind", "Mind & Sci", "စိတ်နှင့်သိပ္ပံ", EMERALD),
            new TopicInfo("perfume", "Perfume", "ရေမွှေး", ROSE),
            new TopicInfo("fitness", "Fitness", "ကိုယ်ကာယ", CORAL),
            new TopicInfo("math", "Math & Logic", "သင်္ချာနှင့်ယုတ္တိ", 0xFF5BC0EB),
            new TopicInfo("economics", "Economics", "စီးပွားရေး", 0xFF7DD87D),
            new TopicInfo("philosophy", "Philosophy", "ဒဿနိကဗေဒ", 0xFFC9A0DC),
            new TopicInfo("systems", "Systems & Tech", "စနစ်နှင့်နည်းပညာ", 0xFF4DD0E1),
    };

    private static final Map<String, TopicInfo> TOPIC_MAP = new LinkedHashMap<>();

    static {
        for (TopicInfo t : TOPICS) {
            TOPIC_MAP.put(t.id, t);
        }
    }

    private Theme() {
    }

    public static TopicInfo topic(String id) {
        if (id == null) return TOPICS[0];
        TopicInfo t = TOPIC_MAP.get(id.toLowerCase());
        if (t != null) return t;
        return new TopicInfo(id, capitalize(id), "", TEAL);
    }

    public static String capitalize(String s) {
        if (s == null || s.isEmpty()) return "";
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    public static int dp(Context ctx, int value) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, ctx.getResources().getDisplayMetrics()));
    }

    public static int alpha(int color, int alpha0to255) {
        return Color.argb(alpha0to255, Color.red(color), Color.green(color), Color.blue(color));
    }

    public static GradientDrawable rounded(Context ctx, int fill, int stroke, int radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setCornerRadius(dp(ctx, radiusDp));
        if (stroke != Color.TRANSPARENT) {
            d.setStroke(Math.max(1, dp(ctx, 1)), stroke);
        }
        return d;
    }

    public static LinearLayout makeCard(Context ctx) {
        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(rounded(ctx, SURFACE, BORDER, 14));
        int p = dp(ctx, 14);
        card.setPadding(p, p, p, p);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(ctx, 10);
        card.setLayoutParams(lp);
        return card;
    }

    public static LinearLayout makeSubCard(Context ctx, int accent) {
        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(rounded(ctx, SURFACE_ALT, alpha(accent, 90), 12));
        int p = dp(ctx, 12);
        card.setPadding(p, p, p, p);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(ctx, 8);
        card.setLayoutParams(lp);
        return card;
    }

    public static TextView makeText(Context ctx, String text, int sizeSp, int color, boolean bold) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp);
        tv.setTextColor(color);
        if (bold) tv.setTypeface(Typeface.DEFAULT_BOLD);
        return tv;
    }

    public static TextView makePill(Context ctx, String text, int accent) {
        TextView tv = makeText(ctx, text, 11, accent, true);
        tv.setBackground(rounded(ctx, alpha(accent, 34), alpha(accent, 110), 99));
        tv.setPadding(dp(ctx, 9), dp(ctx, 3), dp(ctx, 9), dp(ctx, 3));
        tv.setSingleLine(true);
        return tv;
    }

    public static TextView makeChip(Context ctx, String text, boolean active, int accent) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        tv.setSingleLine(true);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(ctx, 12), dp(ctx, 7), dp(ctx, 12), dp(ctx, 7));
        if (active) {
            tv.setTextColor(TEXT_DARK);
            tv.setTypeface(Typeface.DEFAULT_BOLD);
            tv.setBackground(rounded(ctx, accent, accent, 99));
        } else {
            tv.setTextColor(TEXT);
            tv.setBackground(rounded(ctx, SURFACE_ALT, BORDER, 99));
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = dp(ctx, 6);
        tv.setLayoutParams(lp);
        return tv;
    }

    public static TextView makeButton(Context ctx, String text, int bg, int fg) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        tv.setTextColor(fg);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(ctx, 12), dp(ctx, 8), dp(ctx, 12), dp(ctx, 8));
        tv.setBackground(rounded(ctx, bg, bg == SURFACE_ALT ? BORDER : bg, 10));
        return tv;
    }

    public static TextView makeSmallButton(Context ctx, String text, int bg, int fg, int stroke) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        tv.setTextColor(fg);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(ctx, 10), dp(ctx, 6), dp(ctx, 10), dp(ctx, 6));
        tv.setBackground(rounded(ctx, bg, stroke, 8));
        tv.setSingleLine(true);
        return tv;
    }

    public static EditText makeInput(Context ctx, String hint) {
        EditText et = new EditText(ctx);
        et.setHint(hint);
        et.setHintTextColor(TEXT_MUTED);
        et.setTextColor(TEXT);
        et.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        et.setBackground(rounded(ctx, SURFACE_ALT, BORDER, 10));
        int h = dp(ctx, 12);
        int v = dp(ctx, 10);
        et.setPadding(h, v, h, v);
        return et;
    }

    public static View makeDivider(Context ctx) {
        View v = new View(ctx);
        v.setBackgroundColor(BORDER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(ctx, 1)));
        lp.topMargin = dp(ctx, 8);
        lp.bottomMargin = dp(ctx, 8);
        v.setLayoutParams(lp);
        return v;
    }

    public static LinearLayout makeRow(Context ctx) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        return row;
    }

    public static View makeSpacer(Context ctx, int widthDp) {
        View v = new View(ctx);
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(ctx, widthDp), 1));
        return v;
    }
}

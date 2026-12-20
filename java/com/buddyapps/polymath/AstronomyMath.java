package com.buddyapps.polymath;

import java.util.Calendar;
import java.util.TimeZone;

public final class AstronomyMath {
    // Reference new moon: 2000-01-06 18:14:00 UTC
    private static final long REF_NEW_MOON_MS = 947182440000L;
    private static final double SYNODIC_MONTH_DAYS = 29.53058867;
    private static final double MS_PER_DAY = 86400000.0;

    public static final double YANGON_LAT = 16.8661;
    public static final double YANGON_LON = 96.1951;
    public static final double MANDALAY_LAT = 21.9588;
    public static final double MANDALAY_LON = 96.0891;

    public static final class MoonInfo {
        public final String phaseEn;
        public final String burmeseLabel;
        public final int illuminationPct;
        public final int lunarDay;
        public final double ageDays;
        public final String icon;

        public MoonInfo(String phaseEn, String burmeseLabel, int illuminationPct,
                        int lunarDay, double ageDays, String icon) {
            this.phaseEn = phaseEn;
            this.burmeseLabel = burmeseLabel;
            this.illuminationPct = illuminationPct;
            this.lunarDay = lunarDay;
            this.ageDays = ageDays;
            this.icon = icon;
        }
    }

    private AstronomyMath() {
    }

    public static MoonInfo moonPhase(long epochMs) {
        double daysSince = (epochMs - REF_NEW_MOON_MS) / MS_PER_DAY;
        double age = daysSince % SYNODIC_MONTH_DAYS;
        if (age < 0) age += SYNODIC_MONTH_DAYS;

        double phase = age / SYNODIC_MONTH_DAYS; // 0..1
        double illum = 0.5 * (1.0 - Math.cos(2.0 * Math.PI * phase));
        int illumPct = (int) Math.round(illum * 100.0);
        int lunarDay = (int) Math.floor(age) + 1;
        if (lunarDay > 30) lunarDay = 30;

        String phaseEn;
        String icon;
        if (age < 1.84566 || age >= 27.68493) {
            phaseEn = "New Moon";
            icon = "●";
        } else if (age < 5.53699) {
            phaseEn = "Waxing Crescent";
            icon = "◔";
        } else if (age < 9.22831) {
            phaseEn = "First Quarter";
            icon = "◑";
        } else if (age < 12.91963) {
            phaseEn = "Waxing Gibbous";
            icon = "◕";
        } else if (age < 16.61096) {
            phaseEn = "Full Moon";
            icon = "○";
        } else if (age < 20.30228) {
            phaseEn = "Waning Gibbous";
            icon = "◕";
        } else if (age < 23.99361) {
            phaseEn = "Last Quarter";
            icon = "◐";
        } else {
            phaseEn = "Waning Crescent";
            icon = "◔";
        }

        String burmese;
        if (age < 1.2 || age >= 28.4) {
            burmese = "လကွယ်";
        } else if (age >= 13.8 && age <= 15.8) {
            burmese = "လပြည့်";
        } else if (age < 14.765) {
            int waxing = Math.max(1, Math.min(14, (int) Math.round(age)));
            burmese = "လဆန်း " + waxing + " ရက်";
        } else {
            int waning = Math.max(1, Math.min(14, (int) Math.round(age - 14.765)));
            burmese = "လဆုတ် " + waning + " ရက်";
        }

        return new MoonInfo(phaseEn, burmese, illumPct, lunarDay, age, icon);
    }

    public static String greetingMy() {
        Calendar cal = Calendar.getInstance(TimeZone.getDefault());
        int hour = cal.get(Calendar.HOUR_OF_DAY);
        if (hour < 12) return "မင်္ဂလာနံနက်ခင်းပါ";
        if (hour < 17) return "မင်္ဂလာနေ့လယ်ခင်းပါ";
        return "မင်္ဂလာညနေခင်းပါ";
    }

    public static String greetingEn() {
        Calendar cal = Calendar.getInstance(TimeZone.getDefault());
        int hour = cal.get(Calendar.HOUR_OF_DAY);
        if (hour < 12) return "Good morning";
        if (hour < 17) return "Good afternoon";
        return "Good evening";
    }

    public static double haversineKm(double lat1, double lon1, double lat2, double lon2) {
        final double R = 6371.0;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return R * c;
    }

    public static long todayEpochDay() {
        Calendar cal = Calendar.getInstance();
        int y = cal.get(Calendar.YEAR);
        int m = cal.get(Calendar.MONTH);
        int d = cal.get(Calendar.DAY_OF_MONTH);
        Calendar utc = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        utc.clear();
        utc.set(y, m, d, 0, 0, 0);
        return utc.getTimeInMillis() / 86400000L;
    }

    public static String todayDateStr() {
        Calendar cal = Calendar.getInstance();
        return String.format(java.util.Locale.US, "%04d-%02d-%02d",
                cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH));
    }

    public static String dateStrForEpochDay(long epochDay) {
        Calendar cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        cal.setTimeInMillis(epochDay * 86400000L);
        return String.format(java.util.Locale.US, "%04d-%02d-%02d",
                cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH));
    }
}

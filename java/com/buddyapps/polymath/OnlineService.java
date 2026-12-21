package com.buddyapps.polymath;

import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class OnlineService {
    public static final class LiveBrief {
        public String city = "Yangon";
        public String weatherLine = "";
        public String skyTip = "";
        public String sunLine = "";
        public String issLine = "";
        public String apodTitle = "";
        public String apodText = "";
        public String apodUrl = "";
        public List<String> onThisDay = new ArrayList<>();
        public String updatedAt = "";
        public boolean loadedAny = false;
    }

    public static final class RabbitHole {
        public final String title;
        public final String extract;
        public final String url;

        public RabbitHole(String title, String extract, String url) {
            this.title = title;
            this.extract = extract;
            this.url = url;
        }
    }

    public interface BriefCallback {
        void onResult(LiveBrief brief);
    }

    public interface RabbitCallback {
        void onResult(RabbitHole hole, String error);
    }

    public interface TranslateCallback {
        void onResult(String translated, String error);
    }

    private final Storage storage;
    private final ExecutorService executor = Executors.newCachedThreadPool();
    private final Handler main = new Handler(Looper.getMainLooper());

    public OnlineService(Storage storage) {
        this.storage = storage;
    }

    public void shutdown() {
        executor.shutdownNow();
    }

    public LiveBrief loadCachedBrief(String city) {
        String date = AstronomyMath.todayDateStr();
        String raw = storage.getCached("brief_" + date + "_" + city);
        if (raw == null) {
            LiveBrief empty = new LiveBrief();
            empty.city = city;
            return empty;
        }
        return parseBriefJson(raw, city);
    }

    public void fetchBrief(String city, boolean forceRefresh, BriefCallback cb) {
        String date = AstronomyMath.todayDateStr();
        String cacheKey = "brief_" + date + "_" + city;
        if (!forceRefresh) {
            String cached = storage.getCached(cacheKey);
            if (cached != null) {
                LiveBrief b = parseBriefJson(cached, city);
                if (b.loadedAny) {
                    cb.onResult(b);
                    return;
                }
            }
        }

        executor.execute(() -> {
            LiveBrief brief = new LiveBrief();
            brief.city = city;
            double lat = "Mandalay".equalsIgnoreCase(city)
                    ? AstronomyMath.MANDALAY_LAT : AstronomyMath.YANGON_LAT;
            double lon = "Mandalay".equalsIgnoreCase(city)
                    ? AstronomyMath.MANDALAY_LON : AstronomyMath.YANGON_LON;

            // 1. Open-Meteo weather & sky cover
            try {
                String url = String.format(Locale.US,
                        "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f"
                                + "&current=temperature_2m,relative_humidity_2m,cloud_cover"
                                + "&daily=sunrise,sunset&timezone=Asia%%2FYangon&forecast_days=1",
                        lat, lon);
                String resp = httpGet(url);
                if (resp != null) {
                    JSONObject j = new JSONObject(resp);
                    JSONObject cur = j.optJSONObject("current");
                    if (cur != null) {
                        double temp = cur.optDouble("temperature_2m", Double.NaN);
                        int hum = cur.optInt("relative_humidity_2m", -1);
                        int cloud = cur.optInt("cloud_cover", -1);
                        if (!Double.isNaN(temp)) {
                            brief.weatherLine = String.format(Locale.US,
                                    "%.1f°C · %d%% RH · %d%% clouds", temp, hum, cloud);
                            String sky;
                            if (cloud <= 20) sky = "Clear skies (good stargazing)";
                            else if (cloud <= 50) sky = "Partly cloudy";
                            else sky = "Cloudy for telescope/stars";
                            String scent = temp >= 30 || hum >= 75
                                    ? "Go light on heavy oud/vanilla today."
                                    : "Comfortable for richer woods or amber.";
                            brief.skyTip = sky + " · " + scent;
                            brief.loadedAny = true;
                        }
                    }
                    JSONObject daily = j.optJSONObject("daily");
                    if (daily != null) {
                        JSONArray sr = daily.optJSONArray("sunrise");
                        JSONArray ss = daily.optJSONArray("sunset");
                        if (sr != null && sr.length() > 0 && ss != null && ss.length() > 0) {
                            brief.sunLine = "Sunrise " + shortTime(sr.optString(0))
                                    + " · Sunset " + shortTime(ss.optString(0));
                        }
                    }
                }
            } catch (Exception ignored) {
            }

            // 2. ISS Live Position
            try {
                String resp = httpGet("https://api.wheretheiss.at/v1/satellites/25544");
                if (resp != null) {
                    JSONObject j = new JSONObject(resp);
                    double iLat = j.optDouble("latitude", Double.NaN);
                    double iLon = j.optDouble("longitude", Double.NaN);
                    double alt = j.optDouble("altitude", 0);
                    double vel = j.optDouble("velocity", 0);
                    if (!Double.isNaN(iLat) && !Double.isNaN(iLon)) {
                        double dist = AstronomyMath.haversineKm(lat, lon, iLat, iLon);
                        brief.issLine = String.format(Locale.US,
                                "ISS: %,d km from %s (alt %.0f km, %,.0f km/h)",
                                Math.round(dist), city, alt, vel);
                        brief.loadedAny = true;
                    }
                }
            } catch (Exception ignored) {
            }

            // 3. Wikipedia On This Day
            try {
                Calendar cal = Calendar.getInstance();
                int mm = cal.get(Calendar.MONTH) + 1;
                int dd = cal.get(Calendar.DAY_OF_MONTH);
                String url = String.format(Locale.US,
                        "https://en.wikipedia.org/api/rest_v1/feed/onthisday/selected/%02d/%02d",
                        mm, dd);
                String resp = httpGet(url);
                if (resp != null) {
                    JSONObject j = new JSONObject(resp);
                    JSONArray selected = j.optJSONArray("selected");
                    if (selected != null) {
                        for (int i = 0; i < Math.min(3, selected.length()); i++) {
                            JSONObject ev = selected.optJSONObject(i);
                            if (ev == null) continue;
                            int yr = ev.optInt("year", 0);
                            String text = ev.optString("text", "").trim();
                            if (!text.isEmpty()) {
                                brief.onThisDay.add(yr + ": " + text);
                            }
                        }
                        if (!brief.onThisDay.isEmpty()) brief.loadedAny = true;
                    }
                }
            } catch (Exception ignored) {
            }

            // 4. NASA APOD
            try {
                String resp = httpGet("https://api.nasa.gov/planetary/apod?api_key=DEMO_KEY");
                if (resp != null) {
                    JSONObject j = new JSONObject(resp);
                    String title = j.optString("title", "").trim();
                    if (!title.isEmpty()) {
                        brief.apodTitle = title;
                        String exp = j.optString("explanation", "").trim();
                        if (exp.length() > 260) exp = exp.substring(0, 257).trim() + "...";
                        brief.apodText = exp;
                        String hd = j.optString("hdurl", "");
                        String u = j.optString("url", "");
                        brief.apodUrl = !u.isEmpty() ? u : hd;
                        brief.loadedAny = true;
                    }
                }
            } catch (Exception ignored) {
            }

            if (brief.loadedAny) {
                Calendar now = Calendar.getInstance();
                brief.updatedAt = String.format(Locale.US, "%02d:%02d",
                        now.get(Calendar.HOUR_OF_DAY), now.get(Calendar.MINUTE));
                storage.putCached(cacheKey, serializeBrief(brief));
            }
            main.post(() -> cb.onResult(brief));
        });
    }

    public void fetchRandomRabbitHole(RabbitCallback cb) {
        executor.execute(() -> {
            try {
                String resp = httpGet("https://en.wikipedia.org/api/rest_v1/page/random/summary");
                if (resp == null) {
                    main.post(() -> cb.onResult(null, "Offline or Wikipedia unreachable."));
                    return;
                }
                JSONObject j = new JSONObject(resp);
                String title = j.optString("title", "Random Topic");
                String extract = j.optString("extract", "").trim();
                String url = "";
                JSONObject cu = j.optJSONObject("content_urls");
                if (cu != null) {
                    JSONObject mobile = cu.optJSONObject("mobile");
                    if (mobile != null) url = mobile.optString("page", "");
                    if (url.isEmpty()) {
                        JSONObject desktop = cu.optJSONObject("desktop");
                        if (desktop != null) url = desktop.optString("page", "");
                    }
                }
                RabbitHole hole = new RabbitHole(title, extract, url);
                main.post(() -> cb.onResult(hole, null));
            } catch (Exception e) {
                main.post(() -> cb.onResult(null, "Could not fetch Wikipedia summary."));
            }
        });
    }

    public void translateEnToMy(String text, TranslateCallback cb) {
        if (text == null || text.trim().isEmpty()) {
            cb.onResult("", "Nothing to translate.");
            return;
        }
        final String q = text.trim();
        executor.execute(() -> {
            try {
                String url = "https://api.mymemory.translated.net/get?q="
                        + java.net.URLEncoder.encode(q, "UTF-8")
                        + "&langpair=en|my";
                String resp = httpGet(url);
                if (resp == null) {
                    main.post(() -> cb.onResult(null, "Offline or translator unreachable."));
                    return;
                }
                JSONObject j = new JSONObject(resp);
                JSONObject rd = j.optJSONObject("responseData");
                String translated = rd != null ? rd.optString("translatedText", "").trim() : "";
                // MyMemory sometimes returns the same text or error markers on failure
                if (translated.isEmpty() || translated.equalsIgnoreCase(q)
                        || translated.toUpperCase(Locale.US).contains("MYMEMORY WARNING")
                        || translated.toUpperCase(Locale.US).contains("QUERY LENGTH LIMIT")) {
                    // fallback: try to pick best match
                    JSONArray matches = j.optJSONArray("matches");
                    String best = "";
                    double bestScore = -1;
                    if (matches != null) {
                        for (int i = 0; i < matches.length(); i++) {
                            JSONObject m = matches.optJSONObject(i);
                            if (m == null) continue;
                            String seg = m.optString("translation", "").trim();
                            double score = m.optDouble("match", 0);
                            if (!seg.isEmpty() && !seg.equalsIgnoreCase(q) && score > bestScore) {
                                best = seg;
                                bestScore = score;
                            }
                        }
                    }
                    if (!best.isEmpty()) translated = best;
                }
                if (translated.isEmpty() || translated.equalsIgnoreCase(q)) {
                    main.post(() -> cb.onResult(null, "No translation returned."));
                } else {
                    final String out = translated;
                    main.post(() -> cb.onResult(out, null));
                }
            } catch (Exception e) {
                main.post(() -> cb.onResult(null, "Could not translate."));
            }
        });
    }

    private String httpGet(String urlStr) {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(urlStr);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(10000);
            conn.setRequestProperty("User-Agent", "PolymathApp/1.0 (Android)");
            conn.setRequestProperty("Accept", "application/json");
            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) return null;
            try (InputStream is = conn.getInputStream();
                 ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
                byte[] buf = new byte[4096];
                int n;
                while ((n = is.read(buf)) >= 0) bos.write(buf, 0, n);
                return bos.toString(StandardCharsets.UTF_8.name());
            }
        } catch (Exception e) {
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static String shortTime(String iso) {
        if (iso == null) return "";
        int t = iso.indexOf('T');
        if (t >= 0 && t + 6 <= iso.length()) return iso.substring(t + 1, t + 6);
        return iso;
    }

    private static String serializeBrief(LiveBrief b) {
        JSONObject j = new JSONObject();
        try {
            j.put("city", b.city);
            j.put("weatherLine", b.weatherLine);
            j.put("skyTip", b.skyTip);
            j.put("sunLine", b.sunLine);
            j.put("issLine", b.issLine);
            j.put("apodTitle", b.apodTitle);
            j.put("apodText", b.apodText);
            j.put("apodUrl", b.apodUrl);
            j.put("updatedAt", b.updatedAt);
            JSONArray otd = new JSONArray();
            for (String s : b.onThisDay) otd.put(s);
            j.put("onThisDay", otd);
        } catch (Exception ignored) {
        }
        return j.toString();
    }

    private static LiveBrief parseBriefJson(String raw, String city) {
        LiveBrief b = new LiveBrief();
        b.city = city;
        try {
            JSONObject j = new JSONObject(raw);
            b.weatherLine = j.optString("weatherLine", "");
            b.skyTip = j.optString("skyTip", "");
            b.sunLine = j.optString("sunLine", "");
            b.issLine = j.optString("issLine", "");
            b.apodTitle = j.optString("apodTitle", "");
            b.apodText = j.optString("apodText", "");
            b.apodUrl = j.optString("apodUrl", "");
            b.updatedAt = j.optString("updatedAt", "");
            JSONArray otd = j.optJSONArray("onThisDay");
            if (otd != null) {
                for (int i = 0; i < otd.length(); i++) {
                    String s = otd.optString(i, "");
                    if (!s.isEmpty()) b.onThisDay.add(s);
                }
            }
            b.loadedAny = !b.weatherLine.isEmpty() || !b.issLine.isEmpty()
                    || !b.apodTitle.isEmpty() || !b.onThisDay.isEmpty();
        } catch (Exception ignored) {
        }
        return b;
    }
}

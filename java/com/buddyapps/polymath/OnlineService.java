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

    public interface PerfumeCallback {
        void onResult(PerfumeInfo info);
    }

    /** Structured result of an online perfume lookup (Wikipedia, no API key). */
    public static final class PerfumeInfo {
        public String name = "";
        public String house = "";
        public String family = "";
        public String perfumer = "";
        public String year = "";
        public String concentration = "";
        public String topNotes = "";
        public String heartNotes = "";
        public String baseNotes = "";
        public String notes = "";
        public String description = "";
        public String sourceTitle = "";
        public String sourceUrl = "";
        public String source = ""; // "Fragrantica" or "Wikipedia"
        public String error = "";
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

    /**
     * Look up a perfume online. Fragrantica is the primary source (it is where most
     * perfumes are cited); Wikipedia is the fallback. Results are cached locally so
     * repeat lookups don't hammer either site. Callback is delivered on main thread.
     */
    public void lookupPerfume(String query, PerfumeCallback cb) {
        final String q = query == null ? "" : query.trim();
        if (q.isEmpty()) {
            PerfumeInfo empty = new PerfumeInfo();
            empty.error = "Enter a perfume name first.";
            final PerfumeInfo out = empty;
            main.post(() -> cb.onResult(out));
            return;
        }
        executor.execute(() -> {
            String cacheKey = "perfume_lookup_" + q.toLowerCase(Locale.US)
                    .replaceAll("\\s+", "_");
            String cached = storage.getCached(cacheKey);
            if (cached != null) {
                PerfumeInfo hit = perfumeFromJson(cached);
                if (hit != null && !hit.name.isEmpty()) {
                    deliverPerfume(cb, hit);
                    return;
                }
            }
            PerfumeInfo out = null;
            try {
                out = fetchFragranticaPerfume(q);
                if (out == null || out.name.isEmpty()) out = fetchWikipediaPerfume(q);
            } catch (Exception e) {
                out = null;
            }
            if (out == null || out.name == null || out.name.isEmpty()) {
                out = new PerfumeInfo();
                out.error = "No perfume details found. Try the exact name.";
            } else {
                if (out.source.isEmpty()) out.source = "Wikipedia";
                storage.putCached(cacheKey, perfumeToJson(out));
            }
            deliverPerfume(cb, out);
        });
    }

    private static final String BROWSER_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) "
            + "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36";

    /** Search Fragrantica, pick the best matching fragrance page, parse its details. */
    private PerfumeInfo fetchFragranticaPerfume(String q) throws Exception {
        String searchUrl = "https://www.fragrantica.com/search/?q="
                + java.net.URLEncoder.encode(q, "UTF-8");
        String searchHtml = httpGet(searchUrl, BROWSER_UA, "text/html");
        if (searchHtml == null || searchHtml.isEmpty()
                || searchHtml.toLowerCase(Locale.US).contains("just a moment")) return null;

        java.util.List<String> qWords = queryWords(q);
        String bestUrl = "";
        int bestScore = 0;
        java.util.regex.Matcher links = java.util.regex.Pattern
                .compile("<a\\s+href=\"((?:https://www\\.fragrantica\\.com)?/perfume/[^\"]+)\"([^>]*)>(.*?)</a>",
                        java.util.regex.Pattern.CASE_INSENSITIVE | java.util.regex.Pattern.DOTALL)
                .matcher(searchHtml);
        while (links.find()) {
            String href = links.group(1);
            String attrs = links.group(2);
            String label = stripHtml(links.group(3));
            for (String attr : new String[]{"aria-label", "title"}) {
                java.util.regex.Matcher am = java.util.regex.Pattern
                        .compile(attr + "=\"([^\"]+)\"", java.util.regex.Pattern.CASE_INSENSITIVE)
                        .matcher(attrs);
                if (am.find()) {
                    String candidate = stripHtml(am.group(1));
                    if (candidate.length() > label.length()) label = candidate;
                }
            }
            int score = scoreWords(label, qWords);
            if (score > bestScore) {
                bestScore = score;
                bestUrl = href.startsWith("http") ? href : "https://www.fragrantica.com" + href;
            }
        }
        if (bestUrl.isEmpty()) return null;

        String page = httpGet(bestUrl, BROWSER_UA, "text/html");
        if (page == null || page.isEmpty()
                || page.toLowerCase(Locale.US).contains("just a moment")) return null;

        PerfumeInfo f = new PerfumeInfo();
        f.source = "Fragrantica";
        f.sourceUrl = bestUrl;
        f.sourceTitle = bestUrl.substring(bestUrl.lastIndexOf('/') + 1)
                .replace(".html", "").replace('-', ' ').trim();

        String summaryRest = "";
        java.util.regex.Matcher pm = java.util.regex.Pattern
                .compile("<p>\\s*<b>([^<]+)</b>\\s*by\\s*<b>([^<]+)</b>\\s*is a\\s+([^<]+?)\\s+fragrance for\\s+([^.]+?)\\.(.*?)</p>",
                        java.util.regex.Pattern.CASE_INSENSITIVE | java.util.regex.Pattern.DOTALL)
                .matcher(page);
        if (pm.find()) {
            f.name = stripHtml(pm.group(1));
            f.house = stripHtml(pm.group(2));
            f.family = stripHtml(pm.group(3));
            String gender = stripHtml(pm.group(4));
            if (!gender.isEmpty()) f.family = f.family + " · " + gender;
            summaryRest = stripHtml(pm.group(5));
            java.util.regex.Matcher ym = java.util.regex.Pattern
                    .compile("launched in\\s+(\\d{4})", java.util.regex.Pattern.CASE_INSENSITIVE)
                    .matcher(summaryRest);
            if (ym.find()) f.year = ym.group(1);
            java.util.regex.Matcher nm = java.util.regex.Pattern
                    .compile("nose behind this fragrance is\\s+([^.;]+)", java.util.regex.Pattern.CASE_INSENSITIVE)
                    .matcher(summaryRest);
            if (nm.find()) f.perfumer = nm.group(1).trim();
        }
        if (f.name.isEmpty()) return null;

        f.topNotes = pyramidNotes(page, "top");
        f.heartNotes = pyramidNotes(page, "middle");
        f.baseNotes = pyramidNotes(page, "base");
        if (f.topNotes.isEmpty() && f.heartNotes.isEmpty() && f.baseNotes.isEmpty()) {
            for (String seg : summaryRest.split(";")) {
                String low = seg.toLowerCase(Locale.US);
                if (low.contains("top notes")) f.topNotes = notesFromSentence(seg);
                else if (low.contains("middle notes") || low.contains("heart notes")) f.heartNotes = notesFromSentence(seg);
                else if (low.contains("base notes")) f.baseNotes = notesFromSentence(seg);
            }
        }
        java.util.LinkedHashSet<String> all = new java.util.LinkedHashSet<>();
        addNotes(all, f.topNotes);
        addNotes(all, f.heartNotes);
        addNotes(all, f.baseNotes);
        f.notes = joinNotes(all);

        String nl = f.name.toLowerCase(Locale.US);
        if (nl.contains("eau de parfum") || nl.contains("edp")) f.concentration = "EDP";
        else if (nl.contains("extrait")) f.concentration = "Extrait";
        else if (nl.contains("eau de toilette") || nl.contains("edt")) f.concentration = "EDT";
        else if (nl.contains("eau de cologne") || nl.contains("edc")) f.concentration = "EDC";
        else if (nl.contains("parfum")) f.concentration = "Parfum";

        java.util.regex.Matcher dm = java.util.regex.Pattern
                .compile("fragrantica-blockquote[^>]*>\\s*<p>(.*?)</p>",
                        java.util.regex.Pattern.CASE_INSENSITIVE | java.util.regex.Pattern.DOTALL)
                .matcher(page);
        if (dm.find()) {
            String d = stripHtml(dm.group(1)).replaceAll("\\s+", " ").trim();
            if (d.length() > 300) d = d.substring(0, 297).trim() + "...";
            f.description = d;
        }
        return f;
    }

    /** Wikipedia fallback: same infobox parsing as before. */
    private PerfumeInfo fetchWikipediaPerfume(String q) throws Exception {
        PerfumeInfo out = new PerfumeInfo();
        String sUrl = "https://en.wikipedia.org/w/api.php?action=query&list=search&srsearch="
                + java.net.URLEncoder.encode(q, "UTF-8") + "&srlimit=5&format=json";
        String sResp = httpGet(sUrl);
        if (sResp == null) return null;
        JSONObject sj = new JSONObject(sResp);
        JSONObject sq = sj.optJSONObject("query");
        JSONArray results = sq != null ? sq.optJSONArray("search") : null;
        java.util.LinkedHashSet<String> titles = new java.util.LinkedHashSet<>();
        if (results != null) {
            for (int i = 0; i < results.length(); i++) {
                JSONObject r = results.optJSONObject(i);
                if (r == null) continue;
                String t = r.optString("title", "").trim();
                if (!t.isEmpty()) titles.add(t);
            }
        }
        java.util.List<String> ordered = new java.util.ArrayList<>();
        String exact = null;
        for (String t : titles) {
            if (t.equalsIgnoreCase(q)) exact = t;
            else ordered.add(t);
        }
        if (exact != null) ordered.add(0, exact);
        for (String title : ordered) {
            String pUrl = "https://en.wikipedia.org/w/api.php?action=parse&page="
                    + java.net.URLEncoder.encode(title, "UTF-8")
                    + "&prop=wikitext&format=json&formatversion=2&redirects=1";
            String pResp = httpGet(pUrl);
            if (pResp == null) continue;
            JSONObject pj = new JSONObject(pResp);
            JSONObject parse = pj.optJSONObject("parse");
            if (parse == null) continue;
            String finalTitle = title;
            JSONArray redirects = parse.optJSONArray("redirects");
            if (redirects != null && redirects.length() > 0) {
                JSONObject rd = redirects.optJSONObject(redirects.length() - 1);
                if (rd != null) {
                    String to = rd.optString("to", "").trim();
                    if (!to.isEmpty()) finalTitle = to;
                }
            }
            PerfumeInfo cand = parsePerfumeInfobox(parse.optString("wikitext", ""));
            if (cand != null && !cand.name.isEmpty()) {
                cand.source = "Wikipedia";
                cand.sourceTitle = finalTitle;
                cand.sourceUrl = "https://en.wikipedia.org/wiki/" + finalTitle.replace(" ", "_");
                try {
                    String dUrl = "https://en.wikipedia.org/w/api.php?action=query&prop=extracts"
                            + "&exintro=1&explaintext=1&redirects=1&titles="
                            + java.net.URLEncoder.encode(finalTitle, "UTF-8") + "&format=json";
                    String dResp = httpGet(dUrl);
                    if (dResp != null) {
                        JSONObject dj = new JSONObject(dResp);
                        JSONObject qj = dj.optJSONObject("query");
                        JSONObject pages = qj != null ? qj.optJSONObject("pages") : null;
                        if (pages != null) {
                            java.util.Iterator<String> keys = pages.keys();
                            while (keys.hasNext()) {
                                JSONObject pg = pages.optJSONObject(keys.next());
                                if (pg == null) continue;
                                String ex = pg.optString("extract", "").trim();
                                if (!ex.isEmpty()) {
                                    ex = ex.replaceAll("\\s+", " ");
                                    cand.description = ex.length() > 300
                                            ? ex.substring(0, 297).trim() + "..." : ex;
                                    break;
                                }
                            }
                        }
                    }
                } catch (Exception ignored) {
                }
                return cand;
            }
        }
        return null;
    }

    private static java.util.List<String> queryWords(String q) {
        java.util.List<String> out = new java.util.ArrayList<>();
        String norm = java.text.Normalizer.normalize(q.toLowerCase(Locale.US),
                java.text.Normalizer.Form.NFD).replaceAll("\\p{InCombiningDiacriticalMarks}+", "");
        for (String w : norm.replaceAll("[^\\p{L}\\p{N} ]", " ").split("\\s+")) {
            if (w.length() > 2) out.add(w);
        }
        return out;
    }

    private static int scoreWords(String label, java.util.List<String> qWords) {
        if (label == null) return 0;
        String l = java.text.Normalizer.normalize(label.toLowerCase(Locale.US),
                java.text.Normalizer.Form.NFD).replaceAll("\\p{InCombiningDiacriticalMarks}+", "");
        int score = 0;
        for (String w : qWords) if (l.contains(w)) score++;
        return score;
    }

    private static String stripHtml(String s) {
        if (s == null) return "";
        String v = s.replaceAll("<[^>]+>", " ")
                .replace("&nbsp;", " ").replace("&amp;", "&").replace("&quot;", "\"")
                .replace("&#39;", "'").replace("&apos;", "'")
                .replace("&lt;", "<").replace("&gt;", ">")
                .replace("&eacute;", "é").replace("&egrave;", "è")
                .replace("&aacute;", "á").replace("&ouml;", "ö")
                .replace("&uuml;", "ü").replace("&ccedil;", "ç")
                .replace("&icirc;", "î").replace("&ocirc;", "ô")
                .replace("&agrave;", "à");
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("&#(x[0-9a-fA-F]+|[0-9]+);").matcher(v);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            try {
                String g = m.group(1);
                int cp = g.toLowerCase(Locale.US).startsWith("x")
                        ? Integer.parseInt(g.substring(1), 16) : Integer.parseInt(g);
                m.appendReplacement(sb, java.util.regex.Matcher.quoteReplacement(
                        new String(Character.toChars(cp))));
            } catch (Exception ignored) {
                m.appendReplacement(sb, " ");
            }
        }
        m.appendTail(sb);
        return sb.toString().replaceAll("\\s+", " ").trim();
    }

    private static String pyramidNotes(String page, String level) {
        java.util.regex.Matcher block = java.util.regex.Pattern
                .compile("<pyramid-level-new\\s+notes=\"" + level + "\">(.*?)</pyramid-level-new>",
                        java.util.regex.Pattern.CASE_INSENSITIVE | java.util.regex.Pattern.DOTALL)
                .matcher(page);
        if (!block.find()) return "";
        java.util.regex.Matcher notes = java.util.regex.Pattern
                .compile("class=\"pyramid-note-label[^\"]*\"[^>]*>([^<]+)<",
                        java.util.regex.Pattern.CASE_INSENSITIVE)
                .matcher(block.group(1));
        StringBuilder b = new StringBuilder();
        while (notes.find()) {
            String t = stripHtml(notes.group(1));
            if (t.isEmpty()) continue;
            if (b.length() > 0) b.append(", ");
            b.append(t);
        }
        return b.toString();
    }

    private static String notesFromSentence(String s) {
        int i = s.indexOf("are ");
        String v = i >= 0 ? s.substring(i + 4) : s;
        return v.replace(" and ", ", ").replaceAll("[.]$", "").trim();
    }

    private static void addNotes(java.util.Set<String> set, String csv) {
        if (csv == null) return;
        for (String p : csv.split(",")) {
            String t = p.trim();
            if (!t.isEmpty()) set.add(t);
        }
    }

    private static String joinNotes(java.util.Set<String> set) {
        StringBuilder b = new StringBuilder();
        for (String s : set) {
            if (b.length() > 0) b.append(", ");
            b.append(s);
        }
        return b.toString();
    }

    private static String perfumeToJson(PerfumeInfo f) {
        try {
            JSONObject j = new JSONObject();
            j.put("name", f.name).put("house", f.house).put("family", f.family)
                    .put("perfumer", f.perfumer).put("year", f.year)
                    .put("concentration", f.concentration).put("notes", f.notes)
                    .put("topNotes", f.topNotes).put("heartNotes", f.heartNotes)
                    .put("baseNotes", f.baseNotes).put("description", f.description)
                    .put("sourceTitle", f.sourceTitle).put("sourceUrl", f.sourceUrl)
                    .put("source", f.source);
            return j.toString();
        } catch (Exception e) {
            return "";
        }
    }

    private static PerfumeInfo perfumeFromJson(String raw) {
        try {
            JSONObject j = new JSONObject(raw);
            PerfumeInfo f = new PerfumeInfo();
            f.name = j.optString("name", "");
            f.house = j.optString("house", "");
            f.family = j.optString("family", "");
            f.perfumer = j.optString("perfumer", "");
            f.year = j.optString("year", "");
            f.concentration = j.optString("concentration", "");
            f.notes = j.optString("notes", "");
            f.topNotes = j.optString("topNotes", "");
            f.heartNotes = j.optString("heartNotes", "");
            f.baseNotes = j.optString("baseNotes", "");
            f.description = j.optString("description", "");
            f.sourceTitle = j.optString("sourceTitle", "");
            f.sourceUrl = j.optString("sourceUrl", "");
            f.source = j.optString("source", "");
            return f;
        } catch (Exception e) {
            return null;
        }
    }

    private void deliverPerfume(PerfumeCallback cb, PerfumeInfo info) {
        final PerfumeInfo out = info;
        main.post(() -> cb.onResult(out));
    }

    private static PerfumeInfo parsePerfumeInfobox(String wt) {
        if (wt == null || wt.isEmpty()) return null;
        java.util.regex.Matcher startM = java.util.regex.Pattern
                .compile("\\{\\{\\s*Infobox fragrance", java.util.regex.Pattern.CASE_INSENSITIVE)
                .matcher(wt);
        if (!startM.find()) return null;
        int start = startM.start();
        int depth = 0, end = -1;
        for (int i = start; i < wt.length() - 1; i++) {
            char c = wt.charAt(i), n = wt.charAt(i + 1);
            if (c == '{' && n == '{') {
                depth++;
                i++;
            } else if (c == '}' && n == '}') {
                depth--;
                i++;
                if (depth == 0) {
                    end = i + 1;
                    break;
                }
            }
        }
        String box = wt.substring(start, end < 0 ? wt.length() : end);
        String[] lines = box.split("\\n");
        PerfumeInfo f = new PerfumeInfo();
        f.name = cleanWiki(fieldOf(lines, "name"));
        if (f.name.isEmpty()) return null;
        f.house = cleanWiki(fieldOf(lines, "label"));
        if (f.house.isEmpty()) f.house = cleanWiki(fieldOf(lines, "endorsed_by"));
        f.family = cleanWiki(fieldOf(lines, "category"));
        if (f.family.isEmpty()) f.family = cleanWiki(fieldOf(lines, "type"));
        f.perfumer = cleanWiki(fieldOf(lines, "perfumer"));
        String released = cleanWiki(fieldOf(lines, "released"));
        java.util.regex.Matcher ym = java.util.regex.Pattern.compile("\\d{4}").matcher(released);
        f.year = ym.find() ? ym.group() : "";
        f.concentration = cleanWiki(fieldOf(lines, "concentration")).replaceAll("\\s+", " ").trim();
        f.topNotes = noteListOf(fieldOf(lines, "top_note"));
        f.heartNotes = noteListOf(fieldOf(lines, "heart_note"));
        f.baseNotes = noteListOf(fieldOf(lines, "base_note"));
        java.util.LinkedHashSet<String> all = new java.util.LinkedHashSet<>();
        for (String s : new String[]{f.topNotes, f.heartNotes, f.baseNotes}) {
            if (s == null || s.isEmpty()) continue;
            for (String part : s.split(",")) {
                String t = part.trim();
                if (!t.isEmpty()) all.add(t);
            }
        }
        StringBuilder nb = new StringBuilder();
        for (String s : all) {
            if (nb.length() > 0) nb.append(", ");
            nb.append(s);
        }
        f.notes = nb.toString();
        return f;
    }

    private static String fieldOf(String[] lines, String key) {
        String want = key.toLowerCase(Locale.US).replaceAll("[\\s_]+", "");
        java.util.regex.Pattern re = java.util.regex.Pattern.compile("^\\s*\\|\\s*([^=]+?)\\s*=(.*)$");
        for (int i = 0; i < lines.length; i++) {
            java.util.regex.Matcher m = re.matcher(lines[i]);
            if (!m.matches()) continue;
            String got = m.group(1).toLowerCase(Locale.US).replaceAll("[\\s_]+", "");
            if (!got.equals(want)) continue;
            StringBuilder val = new StringBuilder(m.group(2));
            for (int j = i + 1; j < lines.length; j++) {
                if (re.matcher(lines[j]).matches()) break;
                if (lines[j].trim().startsWith("}}")) break;
                val.append('\n').append(lines[j]);
            }
            return val.toString().trim();
        }
        return "";
    }

    private static String cleanWiki(String s) {
        if (s == null) return "";
        String v = s.replaceAll("<ref[^>]*>[\\s\\S]*?</ref>", "")
                .replaceAll("<ref[^>]*/>", "")
                .replaceAll("<[^>]+>", "")
                .replaceAll("'{2,5}", "");
        String prev;
        do {
            prev = v;
            v = stripWikiTemplates(v);
        } while (!v.equals(prev));
        v = v.replaceAll("\\[\\[([^\\]|]+)\\|([^\\]]+)\\]\\]", "$2")
                .replaceAll("\\[\\[([^\\]]+)\\]\\]", "$1");
        return v.trim();
    }

    private static String stripWikiTemplates(String s) {
        StringBuilder out = new StringBuilder();
        int depth = 0, start = 0;
        for (int i = 0; i < s.length(); ) {
            if (i + 1 < s.length() && s.charAt(i) == '{' && s.charAt(i + 1) == '{') {
                if (depth == 0) start = i;
                depth++;
                i += 2;
                continue;
            }
            if (i + 1 < s.length() && s.charAt(i) == '}' && s.charAt(i + 1) == '}') {
                depth--;
                if (depth == 0) {
                    out.append(wikiTemplateValue(s.substring(start + 2, i)));
                    i += 2;
                    continue;
                }
                i += 2;
                continue;
            }
            if (depth == 0) out.append(s.charAt(i));
            i++;
        }
        if (depth > 0) out.append(s.substring(start));
        return out.toString();
    }

    private static String wikiTemplateValue(String body) {
        java.util.List<String> parts = splitWikiArgs(body);
        String name = parts.isEmpty() ? "" : parts.get(0).trim().toLowerCase(Locale.US);
        if (name.startsWith("flat list")) {
            StringBuilder b = new StringBuilder();
            for (int i = 1; i < parts.size(); i++) {
                if (b.length() > 0) b.append(' ');
                b.append(parts.get(i));
            }
            return b.toString();
        }
        if (name.startsWith("start date")) {
            for (int i = 1; i < parts.size(); i++) {
                String p = parts.get(i).trim();
                if (p.matches("\\d{4}")) return p;
            }
            return "";
        }
        return "";
    }

    private static java.util.List<String> splitWikiArgs(String s) {
        java.util.List<String> parts = new java.util.ArrayList<>();
        int depth = 0;
        StringBuilder cur = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '{') depth++;
            else if (c == '}') depth--;
            else if (c == '|' && depth == 0) {
                parts.add(cur.toString());
                cur.setLength(0);
                continue;
            }
            cur.append(c);
        }
        parts.add(cur.toString());
        return parts;
    }

    private static String noteListOf(String raw) {
        if (raw == null || raw.isEmpty()) return "";
        java.util.List<String> notes = new java.util.ArrayList<>();
        java.util.regex.Matcher bm = java.util.regex.Pattern
                .compile("^\\s*\\*\\s*(.+)$", java.util.regex.Pattern.MULTILINE)
                .matcher(raw);
        while (bm.find()) {
            String t = cleanWiki(bm.group(1));
            if (!t.isEmpty()) notes.add(t);
        }
        if (notes.isEmpty()) {
            String flat = cleanWiki(raw).replaceAll("\\s+", " ");
            for (String p : flat.split("<br\\s*/?>|[,;]")) {
                String t = p.trim();
                if (!t.isEmpty()) notes.add(t);
            }
        }
        StringBuilder b = new StringBuilder();
        for (String t : notes) {
            if (b.length() > 0) b.append(", ");
            b.append(t);
        }
        return b.toString();
    }

    private String httpGet(String urlStr) {
        return httpGet(urlStr, "PolymathApp/1.0 (Android)", "application/json");
    }

    private String httpGet(String urlStr, String userAgent, String accept) {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(urlStr);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(10000);
            conn.setRequestProperty("User-Agent", userAgent);
            conn.setRequestProperty("Accept", accept);
            conn.setRequestProperty("Accept-Language", "en-US,en;q=0.9");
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

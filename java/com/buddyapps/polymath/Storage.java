package com.buddyapps.polymath;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public final class Storage {
    private static final String PREFS_NAME = "polymath_prefs";
    private final Context ctx;
    private final SharedPreferences prefs;

    public Storage(Context ctx) {
        this.ctx = ctx.getApplicationContext();
        this.prefs = this.ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public SharedPreferences prefs() {
        return prefs;
    }

    public String getCity() {
        return prefs.getString("city", "Yangon");
    }

    public void setCity(String city) {
        prefs.edit().putString("city", city).apply();
    }

    public String getCached(String key) {
        return prefs.getString(key, null);
    }

    public void putCached(String key, String value) {
        prefs.edit().putString(key, value).apply();
    }

    private File file(String name) {
        return new File(ctx.getFilesDir(), name);
    }

    private String readRaw(String name) {
        File f = file(name);
        if (!f.exists()) return null;
        try (FileInputStream fis = new FileInputStream(f);
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = fis.read(buf)) >= 0) {
                bos.write(buf, 0, n);
            }
            return bos.toString(StandardCharsets.UTF_8.name());
        } catch (Exception e) {
            return null;
        }
    }

    private void writeRaw(String name, String content) {
        File target = file(name);
        File tmp = new File(ctx.getFilesDir(), name + ".tmp");
        try {
            try (FileOutputStream fos = new FileOutputStream(tmp)) {
                fos.write(content.getBytes(StandardCharsets.UTF_8));
                fos.getFD().sync();
            }
            if (!tmp.renameTo(target)) {
                try (FileOutputStream fos = new FileOutputStream(target)) {
                    fos.write(content.getBytes(StandardCharsets.UTF_8));
                }
                //noinspection ResultOfMethodCallIgnored
                tmp.delete();
            }
        } catch (Exception ignored) {
        }
    }

    private JSONObject readObj(String name) {
        String raw = readRaw(name);
        if (raw == null || raw.trim().isEmpty()) return new JSONObject();
        try {
            return new JSONObject(raw);
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    private JSONArray readArr(String name) {
        String raw = readRaw(name);
        if (raw == null || raw.trim().isEmpty()) return new JSONArray();
        try {
            return new JSONArray(raw);
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    // ---- Explore state (bookmarked & read) ----
    public Set<String> getSavedExplore() {
        return jsonArrayToSet(readObj("explore_state.json").optJSONArray("saved"));
    }

    public Set<String> getReadExplore() {
        return jsonArrayToSet(readObj("explore_state.json").optJSONArray("read"));
    }

    public boolean toggleSavedExplore(String id) {
        JSONObject obj = readObj("explore_state.json");
        Set<String> set = jsonArrayToSet(obj.optJSONArray("saved"));
        boolean nowSaved;
        if (set.contains(id)) {
            set.remove(id);
            nowSaved = false;
        } else {
            set.add(id);
            nowSaved = true;
        }
        try {
            obj.put("saved", setToJsonArray(set));
        } catch (Exception ignored) {
        }
        writeRaw("explore_state.json", obj.toString());
        return nowSaved;
    }

    public boolean toggleReadExplore(String id) {
        JSONObject obj = readObj("explore_state.json");
        Set<String> set = jsonArrayToSet(obj.optJSONArray("read"));
        boolean nowRead;
        if (set.contains(id)) {
            set.remove(id);
            nowRead = false;
        } else {
            set.add(id);
            nowRead = true;
        }
        try {
            obj.put("read", setToJsonArray(set));
        } catch (Exception ignored) {
        }
        writeRaw("explore_state.json", obj.toString());
        return nowRead;
    }

    // ---- Captures / Inbox ----
    public JSONArray getCaptures() {
        return readArr("captures.json");
    }

    public void saveCaptures(JSONArray arr) {
        writeRaw("captures.json", arr.toString());
    }

    public JSONObject addCapture(String text, String tag, String energy, String bucket) {
        JSONArray arr = getCaptures();
        JSONObject item = new JSONObject();
        try {
            item.put("id", UUID.randomUUID().toString().substring(0, 8));
            item.put("text", text.trim());
            item.put("tag", tag == null || tag.isEmpty() ? "Idea" : tag);
            item.put("energy", energy == null || energy.isEmpty() ? "Quick" : energy);
            item.put("bucket", bucket == null || bucket.isEmpty() ? "inbox" : bucket);
            item.put("pinned", false);
            item.put("createdAt", System.currentTimeMillis());
            JSONArray next = new JSONArray();
            next.put(item);
            for (int i = 0; i < arr.length(); i++) next.put(arr.optJSONObject(i));
            saveCaptures(next);
        } catch (Exception ignored) {
        }
        return item;
    }

    public void updateCapture(String id, JSONObject updated) {
        JSONArray arr = getCaptures();
        JSONArray next = new JSONArray();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject obj = arr.optJSONObject(i);
            if (obj == null) continue;
            if (id.equals(obj.optString("id"))) {
                next.put(updated);
            } else {
                next.put(obj);
            }
        }
        saveCaptures(next);
    }

    public void deleteCapture(String id) {
        JSONArray arr = getCaptures();
        JSONArray next = new JSONArray();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject obj = arr.optJSONObject(i);
            if (obj != null && !id.equals(obj.optString("id"))) {
                next.put(obj);
            }
        }
        saveCaptures(next);
    }

    // ---- Focus log ----
    public JSONArray getFocusLog() {
        return readArr("focus_log.json");
    }

    public void addFocusSession(int minutes, String task) {
        JSONArray arr = getFocusLog();
        JSONArray next = new JSONArray();
        try {
            JSONObject obj = new JSONObject();
            obj.put("ts", System.currentTimeMillis());
            obj.put("date", AstronomyMath.todayDateStr());
            obj.put("minutes", minutes);
            obj.put("task", task == null ? "" : task.trim());
            next.put(obj);
            for (int i = 0; i < Math.min(arr.length(), 199); i++) {
                JSONObject prev = arr.optJSONObject(i);
                if (prev != null) next.put(prev);
            }
        } catch (Exception ignored) {
        }
        writeRaw("focus_log.json", next.toString());
    }

    public int getTodayFocusMinutes() {
        String today = AstronomyMath.todayDateStr();
        int sum = 0;
        JSONArray arr = getFocusLog();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o != null && today.equals(o.optString("date"))) {
                sum += o.optInt("minutes", 0);
            }
        }
        return sum;
    }

    // ---- Quiz SRS & custom cards ----
    public JSONObject getQuizSrs() {
        return readObj("quiz_srs.json");
    }

    public void rateQuizCard(String cardId, int quality) {
        // quality: 0 = Again, 1 = Good, 2 = Easy
        JSONObject all = getQuizSrs();
        JSONObject st = all.optJSONObject(cardId);
        if (st == null) st = new JSONObject();
        int reps = st.optInt("reps", 0);
        int interval = st.optInt("interval", 0);
        int lapses = st.optInt("lapses", 0);
        double ease = st.optDouble("ease", 2.5);
        long today = AstronomyMath.todayEpochDay();

        if (quality == 0) {
            reps = 0;
            interval = 0;
            lapses += 1;
            ease = Math.max(1.3, ease - 0.2);
        } else if (quality == 1) {
            if (reps == 0) interval = 1;
            else if (reps == 1) interval = 3;
            else interval = Math.max(2, (int) Math.round(interval * ease));
            reps += 1;
        } else {
            if (reps == 0) interval = 4;
            else if (reps == 1) interval = 7;
            else interval = Math.max(4, (int) Math.round(interval * ease * 1.3));
            reps += 1;
            ease = Math.min(3.2, ease + 0.15);
        }
        try {
            st.put("reps", reps);
            st.put("interval", interval);
            st.put("ease", ease);
            st.put("lapses", lapses);
            st.put("dueDay", today + interval);
            st.put("lastTs", System.currentTimeMillis());
            all.put(cardId, st);
        } catch (Exception ignored) {
        }
        writeRaw("quiz_srs.json", all.toString());
    }

    public JSONArray getCustomQuizCards() {
        return readArr("custom_quiz.json");
    }

    public void addCustomQuizCard(String topic, String q, String a, String why) {
        JSONArray arr = getCustomQuizCards();
        try {
            JSONObject o = new JSONObject();
            o.put("id", "custom_" + UUID.randomUUID().toString().substring(0, 8));
            o.put("topic", topic == null || topic.isEmpty() ? "mind" : topic);
            o.put("q", q.trim());
            o.put("a", a.trim());
            o.put("why", why == null ? "" : why.trim());
            arr.put(o);
        } catch (Exception ignored) {
        }
        writeRaw("custom_quiz.json", arr.toString());
    }

    // ---- Workouts ----
    private JSONObject getWorkoutsObj() {
        return readObj("workouts.json");
    }

    private void saveWorkoutsObj(JSONObject obj) {
        writeRaw("workouts.json", obj.toString());
    }

    public int getTrackLevel(String trackId) {
        JSONObject levels = getWorkoutsObj().optJSONObject("levels");
        if (levels == null) return 0;
        return Math.max(0, levels.optInt(trackId, 0));
    }

    public void setTrackLevel(String trackId, int stepIndex) {
        JSONObject obj = getWorkoutsObj();
        try {
            JSONObject levels = obj.optJSONObject("levels");
            if (levels == null) levels = new JSONObject();
            levels.put(trackId, Math.max(0, stepIndex));
            obj.put("levels", levels);
        } catch (Exception ignored) {
        }
        saveWorkoutsObj(obj);
    }

    public JSONArray getWorkoutLogs() {
        JSONArray logs = getWorkoutsObj().optJSONArray("logs");
        return logs == null ? new JSONArray() : logs;
    }

    public void addWorkoutLog(String trackId, String trackName, String stepName,
                              String sets, String reps, String note) {
        JSONObject obj = getWorkoutsObj();
        try {
            JSONArray logs = obj.optJSONArray("logs");
            if (logs == null) logs = new JSONArray();
            JSONObject entry = new JSONObject();
            entry.put("id", UUID.randomUUID().toString().substring(0, 8));
            entry.put("ts", System.currentTimeMillis());
            entry.put("date", AstronomyMath.todayDateStr());
            entry.put("trackId", trackId);
            entry.put("trackName", trackName);
            entry.put("stepName", stepName);
            entry.put("sets", sets);
            entry.put("reps", reps);
            entry.put("note", note == null ? "" : note.trim());

            JSONArray next = new JSONArray();
            next.put(entry);
            for (int i = 0; i < Math.min(logs.length(), 499); i++) {
                JSONObject prev = logs.optJSONObject(i);
                if (prev != null) next.put(prev);
            }
            obj.put("logs", next);
        } catch (Exception ignored) {
        }
        saveWorkoutsObj(obj);
    }

    public void deleteWorkoutLog(String id) {
        JSONObject obj = getWorkoutsObj();
        JSONArray logs = obj.optJSONArray("logs");
        if (logs == null) return;
        JSONArray next = new JSONArray();
        for (int i = 0; i < logs.length(); i++) {
            JSONObject e = logs.optJSONObject(i);
            if (e != null && !id.equals(e.optString("id"))) next.put(e);
        }
        try {
            obj.put("logs", next);
        } catch (Exception ignored) {
        }
        saveWorkoutsObj(obj);
    }

    public int getWorkoutStreakDays() {
        JSONArray logs = getWorkoutLogs();
        Set<String> dates = new HashSet<>();
        for (int i = 0; i < logs.length(); i++) {
            JSONObject o = logs.optJSONObject(i);
            if (o != null) dates.add(o.optString("date"));
        }
        if (dates.isEmpty()) return 0;
        long day = AstronomyMath.todayEpochDay();
        if (!dates.contains(AstronomyMath.dateStrForEpochDay(day))) {
            day -= 1;
        }
        int streak = 0;
        while (dates.contains(AstronomyMath.dateStrForEpochDay(day))) {
            streak++;
            day--;
        }
        return streak;
    }

    public int getWorkoutsLast7Days() {
        JSONArray logs = getWorkoutLogs();
        long cutoff = System.currentTimeMillis() - 7L * 86400000L;
        int count = 0;
        for (int i = 0; i < logs.length(); i++) {
            JSONObject o = logs.optJSONObject(i);
            if (o != null && o.optLong("ts", 0) >= cutoff) count++;
        }
        return count;
    }

    // ---- Perfumes ----
    private JSONObject getPerfumesObj() {
        return readObj("perfumes.json");
    }

    private void savePerfumesObj(JSONObject obj) {
        writeRaw("perfumes.json", obj.toString());
    }

    public JSONArray getBottles() {
        JSONArray arr = getPerfumesObj().optJSONArray("bottles");
        return arr == null ? new JSONArray() : arr;
    }

    public void saveBottle(JSONObject bottle) {
        JSONObject obj = getPerfumesObj();
        try {
            JSONArray arr = obj.optJSONArray("bottles");
            if (arr == null) arr = new JSONArray();
            String id = bottle.optString("id");
            if (id.isEmpty()) {
                id = UUID.randomUUID().toString().substring(0, 8);
                bottle.put("id", id);
            }
            boolean replaced = false;
            JSONArray next = new JSONArray();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject b = arr.optJSONObject(i);
                if (b == null) continue;
                if (id.equals(b.optString("id"))) {
                    next.put(bottle);
                    replaced = true;
                } else {
                    next.put(b);
                }
            }
            if (!replaced) {
                JSONArray prepended = new JSONArray();
                prepended.put(bottle);
                for (int i = 0; i < next.length(); i++) prepended.put(next.optJSONObject(i));
                next = prepended;
            }
            obj.put("bottles", next);
        } catch (Exception ignored) {
        }
        savePerfumesObj(obj);
    }

    public void deleteBottle(String id) {
        JSONObject obj = getPerfumesObj();
        JSONArray arr = obj.optJSONArray("bottles");
        if (arr == null) return;
        JSONArray next = new JSONArray();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject b = arr.optJSONObject(i);
            if (b != null && !id.equals(b.optString("id"))) next.put(b);
        }
        try {
            obj.put("bottles", next);
        } catch (Exception ignored) {
        }
        savePerfumesObj(obj);
    }

    public JSONArray getWearLogs() {
        JSONArray arr = getPerfumesObj().optJSONArray("wears");
        return arr == null ? new JSONArray() : arr;
    }

    public void addWearLog(String bottleId, String bottleName, String sprays,
                           String weather, String longevity, String note) {
        JSONObject obj = getPerfumesObj();
        try {
            JSONArray wears = obj.optJSONArray("wears");
            if (wears == null) wears = new JSONArray();
            JSONObject entry = new JSONObject();
            entry.put("id", UUID.randomUUID().toString().substring(0, 8));
            entry.put("ts", System.currentTimeMillis());
            entry.put("date", AstronomyMath.todayDateStr());
            entry.put("bottleId", bottleId);
            entry.put("bottleName", bottleName);
            entry.put("sprays", sprays);
            entry.put("weather", weather);
            entry.put("longevity", longevity);
            entry.put("note", note == null ? "" : note.trim());

            JSONArray next = new JSONArray();
            next.put(entry);
            for (int i = 0; i < Math.min(wears.length(), 499); i++) {
                JSONObject prev = wears.optJSONObject(i);
                if (prev != null) next.put(prev);
            }
            obj.put("wears", next);
        } catch (Exception ignored) {
        }
        savePerfumesObj(obj);
    }

    public void deleteWearLog(String id) {
        JSONObject obj = getPerfumesObj();
        JSONArray wears = obj.optJSONArray("wears");
        if (wears == null) return;
        JSONArray next = new JSONArray();
        for (int i = 0; i < wears.length(); i++) {
            JSONObject w = wears.optJSONObject(i);
            if (w != null && !id.equals(w.optString("id"))) next.put(w);
        }
        try {
            obj.put("wears", next);
        } catch (Exception ignored) {
        }
        savePerfumesObj(obj);
    }

    public int countWearsForBottle(String bottleId) {
        JSONArray wears = getWearLogs();
        int c = 0;
        for (int i = 0; i < wears.length(); i++) {
            JSONObject w = wears.optJSONObject(i);
            if (w != null && bottleId.equals(w.optString("bottleId"))) c++;
        }
        return c;
    }

    public String getShelfNotesBlob() {
        StringBuilder sb = new StringBuilder();
        JSONArray bottles = getBottles();
        for (int i = 0; i < bottles.length(); i++) {
            JSONObject b = bottles.optJSONObject(i);
            if (b != null) sb.append(" ").append(b.optString("notes", "").toLowerCase());
        }
        return sb.toString();
    }

    public int countDueQuiz(List<String> allIds) {
        JSONObject srs = getQuizSrs();
        long today = AstronomyMath.todayEpochDay();
        int due = 0;
        for (String id : allIds) {
            JSONObject st = srs.optJSONObject(id);
            if (st == null || st.optLong("dueDay", 0) <= today) {
                due++;
            }
        }
        return due;
    }

    public int countMasteredQuiz(List<String> allIds) {
        JSONObject srs = getQuizSrs();
        int mastered = 0;
        for (String id : allIds) {
            JSONObject st = srs.optJSONObject(id);
            if (st != null && st.optInt("interval", 0) >= 6) {
                mastered++;
            }
        }
        return mastered;
    }

    public List<String> getJsonKeys(JSONObject o) {
        List<String> keys = new ArrayList<>();
        Iterator<String> it = o.keys();
        while (it.hasNext()) keys.add(it.next());
        return keys;
    }

    private static Set<String> jsonArrayToSet(JSONArray arr) {
        Set<String> set = new HashSet<>();
        if (arr == null) return set;
        for (int i = 0; i < arr.length(); i++) {
            String s = arr.optString(i, null);
            if (s != null) set.add(s);
        }
        return set;
    }

    private static JSONArray setToJsonArray(Set<String> set) {
        JSONArray arr = new JSONArray();
        for (String s : set) arr.put(s);
        return arr;
    }
}

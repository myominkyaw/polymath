package com.buddyapps.polymath;

import android.content.Context;
import android.content.res.AssetManager;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class ContentLoader {
    public static final class ExploreCard {
        public final String id;
        public final String topic;
        public final String title;
        public final String body;
        public final String ref;

        public ExploreCard(String id, String topic, String title, String body, String ref) {
            this.id = id;
            this.topic = topic;
            this.title = title;
            this.body = body;
            this.ref = ref;
        }
    }

    public static final class QuizCard {
        public final String id;
        public final String topic;
        public final String q;
        public final String a;
        public final String why;
        public final boolean custom;

        public QuizCard(String id, String topic, String q, String a, String why, boolean custom) {
            this.id = id;
            this.topic = topic;
            this.q = q;
            this.a = a;
            this.why = why;
            this.custom = custom;
        }
    }

    public static final class WorkoutStep {
        public final String name;
        public final String target;
        public final String cue;

        public WorkoutStep(String name, String target, String cue) {
            this.name = name;
            this.target = target;
            this.cue = cue;
        }
    }

    public static final class WorkoutTrack {
        public final String id;
        public final String name;
        public final List<WorkoutStep> steps;

        public WorkoutTrack(String id, String name, List<WorkoutStep> steps) {
            this.id = id;
            this.name = name;
            this.steps = steps;
        }
    }

    public static final class PerfumeFamily {
        public final String name;
        public final String desc;

        public PerfumeFamily(String name, String desc) {
            this.name = name;
            this.desc = desc;
        }
    }

    public static final class PerfumeNote {
        public final String name;
        public final String family;
        public final String desc;

        public PerfumeNote(String name, String family, String desc) {
            this.name = name;
            this.family = family;
            this.desc = desc;
        }
    }

    public final List<ExploreCard> exploreCards = new ArrayList<>();
    public final Map<String, List<ExploreCard>> exploreByTopic = new LinkedHashMap<>();
    public final List<QuizCard> quizCards = new ArrayList<>();
    public final Map<String, List<QuizCard>> quizByTopic = new LinkedHashMap<>();
    public final List<WorkoutTrack> workoutTracks = new ArrayList<>();
    public final List<PerfumeFamily> perfumeFamilies = new ArrayList<>();
    public final List<PerfumeNote> perfumeNotes = new ArrayList<>();

    private final Context ctx;

    public ContentLoader(Context ctx) {
        this.ctx = ctx.getApplicationContext();
        loadAll();
    }

    private String readAsset(String filename) {
        AssetManager am = ctx.getAssets();
        try (InputStream is = am.open(filename);
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = is.read(buf)) >= 0) bos.write(buf, 0, n);
            return bos.toString(StandardCharsets.UTF_8.name());
        } catch (Exception e) {
            return null;
        }
    }

    private void loadAll() {
        for (Theme.TopicInfo t : Theme.TOPICS) {
            loadExplore(t.id);
            loadQuiz(t.id);
        }
        loadWorkouts();
        loadPerfumeGuide();
    }

    private void loadExplore(String topic) {
        List<ExploreCard> list = new ArrayList<>();
        exploreByTopic.put(topic, list);
        String raw = readAsset("explore_" + topic + ".json");
        if (raw == null) return;
        try {
            JSONObject root = new JSONObject(raw);
            JSONArray arr = root.optJSONArray("cards");
            if (arr == null) return;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                String title = o.optString("title", "").trim();
                String body = o.optString("body", "").trim();
                String ref = o.optString("ref", "").trim();
                if (title.isEmpty() || body.isEmpty()) continue;
                ExploreCard c = new ExploreCard("ex_" + topic + "_" + i, topic, title, body, ref);
                list.add(c);
                exploreCards.add(c);
            }
        } catch (Exception ignored) {
        }
    }

    private void loadQuiz(String topic) {
        List<QuizCard> list = new ArrayList<>();
        quizByTopic.put(topic, list);
        String raw = readAsset("quiz_" + topic + ".json");
        if (raw == null) return;
        try {
            JSONObject root = new JSONObject(raw);
            JSONArray arr = root.optJSONArray("cards");
            if (arr == null) return;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                String q = o.optString("q", "").trim();
                String a = o.optString("a", "").trim();
                String why = o.optString("why", "").trim();
                if (q.isEmpty() || a.isEmpty()) continue;
                QuizCard c = new QuizCard("qz_" + topic + "_" + i, topic, q, a, why, false);
                list.add(c);
                quizCards.add(c);
            }
        } catch (Exception ignored) {
        }
    }

    private void loadWorkouts() {
        String raw = readAsset("workout.json");
        if (raw == null) return;
        try {
            JSONObject root = new JSONObject(raw);
            JSONArray tracks = root.optJSONArray("tracks");
            if (tracks == null) return;
            for (int i = 0; i < tracks.length(); i++) {
                JSONObject t = tracks.optJSONObject(i);
                if (t == null) continue;
                String id = t.optString("id", "track_" + i);
                String name = t.optString("name", Theme.capitalize(id));
                JSONArray stepsArr = t.optJSONArray("steps");
                List<WorkoutStep> steps = new ArrayList<>();
                if (stepsArr != null) {
                    for (int j = 0; j < stepsArr.length(); j++) {
                        JSONObject s = stepsArr.optJSONObject(j);
                        if (s == null) continue;
                        steps.add(new WorkoutStep(
                                s.optString("name", "Step " + (j + 1)),
                                s.optString("target", "3x8-12"),
                                s.optString("cue", "")
                        ));
                    }
                }
                if (!steps.isEmpty()) {
                    workoutTracks.add(new WorkoutTrack(id, name, steps));
                }
            }
        } catch (Exception ignored) {
        }
    }

    private void loadPerfumeGuide() {
        String raw = readAsset("perfume_guide.json");
        if (raw == null) return;
        try {
            JSONObject root = new JSONObject(raw);
            JSONArray fams = root.optJSONArray("families");
            if (fams != null) {
                for (int i = 0; i < fams.length(); i++) {
                    JSONObject f = fams.optJSONObject(i);
                    if (f == null) continue;
                    perfumeFamilies.add(new PerfumeFamily(
                            f.optString("name", ""),
                            f.optString("desc", "")
                    ));
                }
            }
            JSONArray notes = root.optJSONArray("notes");
            if (notes != null) {
                for (int i = 0; i < notes.length(); i++) {
                    JSONObject n = notes.optJSONObject(i);
                    if (n == null) continue;
                    perfumeNotes.add(new PerfumeNote(
                            n.optString("name", ""),
                            n.optString("family", "Other"),
                            n.optString("desc", "")
                    ));
                }
            }
        } catch (Exception ignored) {
        }
    }

    public List<ExploreCard> getTodayPicks(long daySeed) {
        List<ExploreCard> picks = new ArrayList<>();
        for (int i = 0; i < Theme.TOPICS.length; i++) {
            Theme.TopicInfo t = Theme.TOPICS[i];
            List<ExploreCard> list = exploreByTopic.get(t.id);
            if (list == null || list.isEmpty()) continue;
            long hash = Math.abs(daySeed * 31L + i * 17L);
            int idx = (int) (hash % list.size());
            picks.add(list.get(idx));
        }
        return picks;
    }

    public List<QuizCard> getAllQuizCards(Storage storage) {
        List<QuizCard> all = new ArrayList<>(quizCards);
        JSONArray custom = storage.getCustomQuizCards();
        for (int i = 0; i < custom.length(); i++) {
            JSONObject o = custom.optJSONObject(i);
            if (o == null) continue;
            all.add(new QuizCard(
                    o.optString("id", "custom_" + i),
                    o.optString("topic", "mind"),
                    o.optString("q", ""),
                    o.optString("a", ""),
                    o.optString("why", ""),
                    true
            ));
        }
        return all;
    }
}

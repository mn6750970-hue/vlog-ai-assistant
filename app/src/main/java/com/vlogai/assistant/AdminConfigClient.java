package com.vlogai.assistant;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class AdminConfigClient {

    private static final String PREFS_NAME = "vlog_ai_admin_cache";
    private static final String KEY_CONFIG_JSON = "cached_config_json";
    private static final String KEY_SAMPLES_JSON = "cached_samples_json";

    public static class TrainingSample {
        public final String profile;
        public final String prompt;
        public final String response;

        public TrainingSample(String profile, String prompt, String response) {
            this.profile = (profile == null || profile.trim().isEmpty()) ? "default" : profile.trim();
            this.prompt = prompt == null ? "" : prompt;
            this.response = response == null ? "" : response;
        }

        public JSONObject toJson() {
            JSONObject obj = new JSONObject();
            try {
                obj.put("profile", profile);
                obj.put("prompt", prompt);
                obj.put("response", response);
            } catch (JSONException ignored) {
            }
            return obj;
        }

        public String toJsonl() {
            return toJson().toString();
        }
    }

    public static class Config {
        public final String proxyUrl;
        public final boolean ttsEnabled;
        public final String activeProfile;
        public final String trainingUrl;
        public final String trainingPrompt;
        public final List<TrainingSample> trainingSamples;

        public Config(
                String proxyUrl,
                boolean ttsEnabled,
                String activeProfile,
                String trainingUrl,
                String trainingPrompt,
                List<TrainingSample> trainingSamples
        ) {
            this.proxyUrl = proxyUrl == null ? "" : proxyUrl;
            this.ttsEnabled = ttsEnabled;
            this.activeProfile = (activeProfile == null || activeProfile.isEmpty()) ? "default" : activeProfile;
            this.trainingUrl = trainingUrl == null ? "" : trainingUrl;
            this.trainingPrompt = trainingPrompt == null ? "" : trainingPrompt;
            this.trainingSamples = trainingSamples == null
                    ? Collections.emptyList()
                    : Collections.unmodifiableList(trainingSamples);
        }

        public String toJsonString() {
            JSONObject obj = new JSONObject();
            try {
                obj.put("proxyUrl", proxyUrl);
                obj.put("ttsEnabled", ttsEnabled);
                obj.put("activeProfile", activeProfile);
                obj.put("trainingUrl", trainingUrl);
                obj.put("trainingPrompt", trainingPrompt);
                JSONArray arr = new JSONArray();
                for (TrainingSample s : trainingSamples) {
                    arr.put(s.toJson());
                }
                obj.put("trainingSamples", arr);
            } catch (JSONException ignored) {
            }
            return obj.toString();
        }
    }

    public interface ConfigCallback {
        void onLoaded(Config config);
        void onError(String error);
    }

    public interface DatasetCallback {
        void onLoaded(List<TrainingSample> samples, String jsonlOutput);
        void onError(String error);
    }

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final List<TrainingSample> sessionSamples = new ArrayList<>();

    public void fetchConfig(String configUrl, ConfigCallback callback) {
        fetchConfig(configUrl, null, callback);
    }

    public void fetchConfig(String configUrl, String bearerToken, ConfigCallback callback) {
        executor.execute(() -> {
            try {
                String body = httpGetWithRetry(configUrl, bearerToken, 2);
                Config parsed = parseConfigJson(body);
                callback.onLoaded(parsed);
            } catch (Exception e) {
                callback.onError(safeError(e));
            }
        });
    }

    public void fetchTrainingDataset(String datasetUrl, DatasetCallback callback) {
        fetchTrainingDataset(datasetUrl, null, callback);
    }

    public void fetchTrainingDataset(String datasetUrl, String bearerToken, DatasetCallback callback) {
        executor.execute(() -> {
            try {
                String body = httpGetWithRetry(datasetUrl, bearerToken, 2);
                List<TrainingSample> samples = new ArrayList<>();

                String trimmed = body.trim();
                if (trimmed.startsWith("[")) {
                    samples.addAll(parseSamples(new JSONArray(trimmed), "default"));
                } else if (trimmed.startsWith("{")) {
                    JSONObject obj = new JSONObject(trimmed);
                    String profile = obj.optString("activeProfile", "default");
                    samples.addAll(parseSamples(obj.optJSONArray("samples"), profile));
                } else {
                    String[] lines = trimmed.split("\\r?\\n");
                    for (String line : lines) {
                        String l = line.trim();
                        if (l.isEmpty()) continue;
                        JSONObject item = new JSONObject(l);
                        samples.add(new TrainingSample(
                                item.optString("profile", "default"),
                                item.optString("prompt", ""),
                                item.optString("response", item.optString("completion", ""))
                        ));
                    }
                }

                synchronized (sessionSamples) {
                    sessionSamples.clear();
                    sessionSamples.addAll(samples);
                }
                callback.onLoaded(getTrainingSamples(), exportJsonl(samples));
            } catch (Exception e) {
                callback.onError(safeError(e));
            }
        });
    }

    public void addTrainingSample(String profile, String prompt, String response) {
        if ((prompt == null || prompt.trim().isEmpty()) && (response == null || response.trim().isEmpty())) {
            return;
        }
        synchronized (sessionSamples) {
            sessionSamples.add(new TrainingSample(profile, prompt, response));
        }
    }

    public List<TrainingSample> getTrainingSamples() {
        synchronized (sessionSamples) {
            return Collections.unmodifiableList(new ArrayList<>(sessionSamples));
        }
    }

    public void clearTrainingSamples() {
        synchronized (sessionSamples) {
            sessionSamples.clear();
        }
    }

    public void saveLocalConfig(Context context, Config config) {
        if (context == null || config == null) return;
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        JSONArray arr = new JSONArray();
        for (TrainingSample s : getTrainingSamples()) {
            arr.put(s.toJson());
        }
        prefs.edit()
                .putString(KEY_CONFIG_JSON, config.toJsonString())
                .putString(KEY_SAMPLES_JSON, arr.toString())
                .apply();
    }

    public Config loadLocalConfig(Context context) {
        if (context == null) return null;
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String rawConfig = prefs.getString(KEY_CONFIG_JSON, "");
        String rawSamples = prefs.getString(KEY_SAMPLES_JSON, "");
        if (rawConfig == null || rawConfig.isEmpty()) return null;

        try {
            Config cfg = parseConfigJson(rawConfig);
            if (rawSamples != null && !rawSamples.isEmpty()) {
                List<TrainingSample> saved = parseSamples(new JSONArray(rawSamples), cfg.activeProfile);
                synchronized (sessionSamples) {
                    sessionSamples.clear();
                    sessionSamples.addAll(saved);
                }
            }
            return cfg;
        } catch (Exception ignored) {
            return null;
        }
    }

    public String exportJsonl(List<TrainingSample> samples) {
        if (samples == null || samples.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (TrainingSample sample : samples) {
            if (sample == null) continue;
            String line = sample.toJsonl();
            if (!line.isEmpty()) {
                sb.append(line).append('\n');
            }
        }
        return sb.toString().trim();
    }

    private Config parseConfigJson(String body) throws JSONException {
        JSONObject json = new JSONObject(body);
        String proxyUrl = json.optString("proxyUrl", "");
        boolean ttsEnabled = json.optBoolean("ttsEnabled", true);
        String activeProfile = json.optString("activeProfile", "default");
        String trainingUrl = json.optString("trainingUrl", "");
        String trainingPrompt = json.optString("trainingPrompt", "");

        List<TrainingSample> samples = parseSamples(json.optJSONArray("trainingSamples"), activeProfile);
        if (!samples.isEmpty()) {
            synchronized (sessionSamples) {
                sessionSamples.clear();
                sessionSamples.addAll(samples);
            }
        }
        return new Config(proxyUrl, ttsEnabled, activeProfile, trainingUrl, trainingPrompt, samples);
    }

    private List<TrainingSample> parseSamples(JSONArray array, String defaultProfile) {
        List<TrainingSample> list = new ArrayList<>();
        if (array == null) {
            return list;
        }
        for (int i = 0; i < array.length(); i++) {
            JSONObject item = array.optJSONObject(i);
            if (item == null) continue;
            String profile = item.optString("profile", defaultProfile);
            String prompt = item.optString("prompt", "");
            String response = item.optString("response", item.optString("completion", ""));
            if (!prompt.isEmpty() || !response.isEmpty()) {
                list.add(new TrainingSample(profile, prompt, response));
            }
        }
        return list;
    }

    private String httpGetWithRetry(String targetUrl, String bearerToken, int maxRetries) throws Exception {
        Exception lastError = null;
        for (int attempt = 0; attempt <= maxRetries; attempt++) {
            try {
                return httpGet(targetUrl, bearerToken);
            } catch (Exception e) {
                lastError = e;
                if (attempt < maxRetries) {
                    try {
                        Thread.sleep(400L * (attempt + 1));
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
            }
        }
        throw lastError != null ? lastError : new RuntimeException("Request failed");
    }

    private String httpGet(String targetUrl, String bearerToken) throws Exception {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(targetUrl);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(10000);
            conn.setRequestProperty("Accept", "application/json, text/plain");
            if (bearerToken != null && !bearerToken.trim().isEmpty()) {
                conn.setRequestProperty("Authorization", "Bearer " + bearerToken.trim());
            }

            int code = conn.getResponseCode();
            BufferedReader reader = new BufferedReader(
                    new InputStreamReader(
                            code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream(),
                            StandardCharsets.UTF_8
                    )
            );
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line);
            }
            reader.close();

            if (code < 200 || code >= 300) {
                throw new RuntimeException("HTTP " + code + ": " + sb);
            }
            return sb.toString();
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    private String safeError(Exception e) {
        String msg = e.getMessage();
        return (msg == null || msg.trim().isEmpty()) ? e.getClass().getSimpleName() : msg;
    }

    public void shutdown() {
        executor.shutdownNow();
    }
}

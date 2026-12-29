package com.vlogai.assistant;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class GeminiClient {

    public interface ResponseCallback {
        void onSuccess(String replyText);
        void onError(String errorMessage);
    }

    public enum TaskIntent {
        AUTO,
        DIRECT_ANSWER,
        CHAT_CHECKIN,
        TRANSLATE,
        CODE_FIX,
        SUMMARIZE
    }

    public static class TrainingExample {
        public final String userInput;
        public final String assistantOutput;
        public final String tag;

        public TrainingExample(String userInput, String assistantOutput, String tag) {
            this.userInput = userInput;
            this.assistantOutput = assistantOutput;
            this.tag = tag != null ? tag : "general";
        }
    }

    public static class TrainingProfile {
        public final String name;
        public final String systemInstruction;
        public final double temperature;
        public final int maxOutputTokens;
        public final List<TrainingExample> examples;

        public TrainingProfile(
            String name,
            String systemInstruction,
            double temperature,
            int maxOutputTokens,
            List<TrainingExample> examples
        ) {
            this.name = name;
            this.systemInstruction = systemInstruction;
            this.temperature = temperature;
            this.maxOutputTokens = maxOutputTokens;
            this.examples = examples != null ? examples : Collections.emptyList();
        }
    }

    private static final class CacheEntry {
        final String reply;
        final long expiresAtMs;

        CacheEntry(String reply, long expiresAtMs) {
            this.reply = reply;
            this.expiresAtMs = expiresAtMs;
        }
    }

    public static final String[] MODEL_CHAIN = new String[]{
        "gemini-2.5-flash",
        "gemini-2.5-flash-lite",
        "gemini-2.0-flash"
    };

    private static final String DEFAULT_MODEL = "gemini-2.5-flash";
    private static final String GEMINI_ENDPOINT_TEMPLATE =
        "https://generativelanguage.googleapis.com/v1beta/models/%s:generateContent";

    private static final String DEFAULT_SYSTEM_INSTRUCTION =
        "You are Musa, a direct, natural female-voiced AI assistant inside Vlog AI Assistant. "
        + "Answer every question straight and concisely first, with no filler, no lecturing, and no disclaimers. "
        + "Detect and match the user's language and script naturally (Urdu, Saraiki, Pashto, Roman, or English). "
        + "Ask a brief, warm well-being check only when natural in conversation. "
        + "Only refuse in one short, neutral sentence if a request is genuinely unsafe or illegal.";

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final List<String> apiKeys = new ArrayList<>();
    private final List<String> modelChain = new ArrayList<>();
    private final String customEndpointUrl;

    private final Map<String, Long> keyCooldownUntilMs = new HashMap<>();
    private final Map<String, Long> modelCooldownUntilMs = new HashMap<>();
    private final Set<String> inFlightKeys = new HashSet<>();
    private final Map<String, CacheEntry> responseCache = new LinkedHashMap<String, CacheEntry>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, CacheEntry> eldest) {
            return size() > 64;
        }
    };

    private int keyCursor = 0;
    private int modelCursor = 0;
    private String activeModel;
    private String lastError = "";
    private long lastSuccessAtMs = 0L;

    private String systemInstruction;
    private double temperature = 0.5;
    private int maxOutputTokens = 1024;
    private int maxHistoryTurns = 12;
    private int maxRetriesPerAttempt = 1;
    private int connectTimeoutMs = 15000;
    private int readTimeoutMs = 30000;
    private long cacheTtlMs = 5 * 60 * 1000L;
    private long cooldownDurationMs = 60 * 1000L;

    private boolean directMode = true;
    private boolean voiceCleanOutput = true;
    private boolean cacheEnabled = true;

    private long totalRequests = 0;
    private long successfulRequests = 0;
    private long failedRequests = 0;
    private long cacheHits = 0;
    private long dedupedRequests = 0;
    private long totalLatencyMs = 0;

    private final List<TrainingExample> trainingExamples = new ArrayList<>();
    private final List<TrainingExample> conversationHistory = new ArrayList<>();
    private final List<TrainingExample> approvedDataset = new ArrayList<>();

    public GeminiClient(String apiKey) {
        this(apiKey, DEFAULT_MODEL, null);
    }

    public GeminiClient(String apiKey, String model, String endpointUrl) {
        this(
            apiKey != null && !apiKey.trim().isEmpty()
                ? Collections.singletonList(apiKey.trim())
                : Collections.emptyList(),
            model,
            endpointUrl
        );
    }

    public GeminiClient(List<String> keys, String model, String endpointUrl) {
        if (keys != null) {
            for (String k : keys) {
                if (k != null && !k.trim().isEmpty()) {
                    apiKeys.add(k.trim());
                }
            }
        }
        modelChain.addAll(Arrays.asList(MODEL_CHAIN));
        if (model != null && !model.trim().isEmpty()) {
            String cleanModel = model.trim();
            modelChain.remove(cleanModel);
            modelChain.add(0, cleanModel);
        }
        this.activeModel = modelChain.isEmpty() ? DEFAULT_MODEL : modelChain.get(0);
        this.customEndpointUrl = (endpointUrl != null && !endpointUrl.trim().isEmpty())
            ? endpointUrl.trim()
            : null;
        this.systemInstruction = DEFAULT_SYSTEM_INSTRUCTION;
        loadDefaultTrainingExamples();
    }

    // --- Routing, Cooldown, Cache, Guard & Persona Helpers ---

    public synchronized void setApiKeys(List<String> keys) {
        apiKeys.clear();
        keyCooldownUntilMs.clear();
        keyCursor = 0;
        if (keys == null) return;
        for (String k : keys) {
            if (k != null && !k.trim().isEmpty()) {
                apiKeys.add(k.trim());
            }
        }
    }

    public synchronized int getKeyCount() {
        return apiKeys.size();
    }

    public synchronized void setModelChain(List<String> models) {
        modelChain.clear();
        modelCooldownUntilMs.clear();
        modelCursor = 0;
        if (models != null) {
            for (String m : models) {
                if (m != null && !m.trim().isEmpty()) {
                    String clean = m.trim();
                    if (!modelChain.contains(clean)) {
                        modelChain.add(clean);
                    }
                }
            }
        }
        if (modelChain.isEmpty()) {
            modelChain.add(DEFAULT_MODEL);
        }
        activeModel = modelChain.get(0);
    }

    public synchronized String getActiveModel() {
        return activeModel;
    }

    public synchronized void setTimeoutsMs(int connectMs, int readMs) {
        this.connectTimeoutMs = Math.max(3000, connectMs);
        this.readTimeoutMs = Math.max(5000, readMs);
    }

    public synchronized void setDirectMode(boolean enabled) {
        this.directMode = enabled;
    }

    public synchronized void setVoiceCleanOutput(boolean enabled) {
        this.voiceCleanOutput = enabled;
    }

    public synchronized void setCacheConfig(boolean enabled, long ttlMs) {
        this.cacheEnabled = enabled;
        this.cacheTtlMs = Math.max(0L, ttlMs);
    }

    public synchronized void clearCache() {
        responseCache.clear();
    }

    public synchronized void setRetryPolicy(int retriesPerAttempt, long cooldownMs) {
        this.maxRetriesPerAttempt = Math.max(0, Math.min(3, retriesPerAttempt));
        this.cooldownDurationMs = Math.max(5000L, cooldownMs);
    }

    public synchronized void resetCooldowns() {
        keyCooldownUntilMs.clear();
        modelCooldownUntilMs.clear();
    }

    public synchronized String handleLocalSlashCommand(String prompt) {
        if (prompt == null) return null;
        String cmd = prompt.trim().toLowerCase(Locale.ROOT);
        if (cmd.equals("/status") || cmd.equals("/metrics")) {
            return getMetricsJson();
        }
        if (cmd.equals("/clear")) {
            clearHistory();
            clearCache();
            return "History and cache cleared.";
        }
        if (cmd.equals("/reset-keys")) {
            resetCooldowns();
            return "Key and model cooldowns reset.";
        }
        if (cmd.equals("/help")) {
            return "Commands: /status, /metrics, /clear, /reset-keys, /translate, /code, /summary";
        }
        return null;
    }

    public static TaskIntent classifyIntent(String prompt) {
        if (prompt == null) return TaskIntent.DIRECT_ANSWER;
        String lower = prompt.toLowerCase(Locale.ROOT).trim();
        if (lower.startsWith("/translate") || lower.contains("translate ") || lower.contains("tarjuma")) {
            return TaskIntent.TRANSLATE;
        }
        if (lower.startsWith("/code") || lower.contains("stacktrace") || lower.contains("gradle")
            || lower.contains("exception") || lower.contains("java")) {
            return TaskIntent.CODE_FIX;
        }
        if (lower.startsWith("/summary") || lower.contains("summarize") || lower.contains("khulasa")) {
            return TaskIntent.SUMMARIZE;
        }
        if (lower.contains("kya hal") || lower.contains("kaise ho") || lower.contains("kiven ho")
            || lower.contains("څنګه") || lower.contains("حال احوال")) {
            return TaskIntent.CHAT_CHECKIN;
        }
        return TaskIntent.DIRECT_ANSWER;
    }

    public static String detectLanguage(String text) {
        if (text == null || text.trim().isEmpty()) return "Urdu";
        String lower = text.toLowerCase(Locale.ROOT);

        if (containsAny(lower, "څنګه", "ستړی", "پښتو", "ولې", "مونږ", "تاسو", "زه",
                "sangay ye", "pashto", "der kha")) {
            return "Pashto";
        }
        if (containsAny(lower, "سرائیکی", "کیویں", "تساں", "ساکوں", "سنگتی",
                "kiven ho", "saraiki", "changa")) {
            return "Saraiki";
        }
        for (int i = 0; i < text.length(); i++) {
            if (Character.UnicodeBlock.of(text.charAt(i)) == Character.UnicodeBlock.ARABIC) {
                return "Urdu";
            }
        }
        if (containsAny(lower, "kya hal", "kaisa", "kaise", "theek", "shukriya", "batao",
                "karo", "hai", "nahi", "assalam")) {
            return "Urdu";
        }
        return "English";
    }

    public static String buildLanguageInstruction(String language, boolean direct, TaskIntent intent) {
        String langRule;
        if ("Saraiki".equalsIgnoreCase(language)) {
            langRule = "Reply naturally in Saraiki matching the user's script.";
        } else if ("Pashto".equalsIgnoreCase(language)) {
            langRule = "Reply naturally in Pashto matching the user's script.";
        } else if ("Urdu".equalsIgnoreCase(language)) {
            langRule = "Reply naturally in Urdu matching the user's script.";
        } else {
            langRule = "Reply clearly in English.";
        }

        String intentRule;
        switch (intent) {
            case TRANSLATE:
                intentRule = "Provide an accurate, natural translation first without extra commentary.";
                break;
            case CODE_FIX:
                intentRule = "Give the exact root cause and working fix first, then brief steps.";
                break;
            case SUMMARIZE:
                intentRule = "Give a crisp bulleted summary preserving all key facts.";
                break;
            case CHAT_CHECKIN:
                intentRule = "Respond warmly and naturally, ask about well-being briefly, and keep it conversational.";
                break;
            default:
                intentRule = direct
                    ? "Give the direct answer immediately without filler, disclaimers, or lecturing."
                    : "Give a clear, helpful response.";
                break;
        }
        return langRule + " " + intentRule;
    }

    public static String cleanForVoice(String text) {
        if (text == null) return "";
        return text
            .replaceAll("```[\\s\\S]*?```", " ")
            .replaceAll("[*_#`~>]+", " ")
            .replaceAll("\\s+", " ")
            .trim();
    }

    public static List<String> splitForVoiceChunks(String text, int maxCharsPerChunk) {
        List<String> chunks = new ArrayList<>();
        if (text == null || text.trim().isEmpty()) return chunks;
        int limit = Math.max(80, maxCharsPerChunk);
        String clean = cleanForVoice(text);
        String[] sentences = clean.split("(?<=[.!?۔؟])\\s+");
        StringBuilder current = new StringBuilder();
        for (String s : sentences) {
            if (current.length() + s.length() + 1 > limit && current.length() > 0) {
                chunks.add(current.toString().trim());
                current.setLength(0);
            }
            if (current.length() > 0) current.append(' ');
            current.append(s);
        }
        if (current.length() > 0) {
            chunks.add(current.toString().trim());
        }
        return chunks;
    }

    public synchronized String getMetricsJson() {
        long avgLatency = successfulRequests > 0 ? (totalLatencyMs / successfulRequests) : 0L;
        try {
            return new JSONObject()
                .put("activeModel", activeModel)
                .put("keyCount", apiKeys.size())
                .put("totalRequests", totalRequests)
                .put("successfulRequests", successfulRequests)
                .put("failedRequests", failedRequests)
                .put("cacheHits", cacheHits)
                .put("dedupedRequests", dedupedRequests)
                .put("avgLatencyMs", avgLatency)
                .put("lastSuccessAtMs", lastSuccessAtMs)
                .put("lastError", lastError)
                .put("historyTurns", conversationHistory.size())
                .put("cacheEntries", responseCache.size())
                .toString(2);
        } catch (JSONException e) {
            return "{}";
        }
    }

    // --- Training & Dataset Features ---

    public void loadDefaultTrainingExamples() {
        trainingExamples.clear();
        addTrainingExample(
            "Service status check karo",
            "ScreenHelperService active hai. Notification aur permissions verify kar lein.",
            "service"
        );
        addTrainingExample(
            "Build fail kyun hota hai?",
            "Pehle package path, AndroidManifest permissions, aur Gradle/BuildConfig logs check karein.",
            "build"
        );
    }

    public synchronized void addTrainingExample(String userInput, String assistantOutput, String tag) {
        if (userInput == null || assistantOutput == null) return;
        trainingExamples.add(new TrainingExample(userInput.trim(), assistantOutput.trim(), tag));
    }

    public synchronized void recordApprovedSample(String userInput, String assistantOutput, String tag) {
        if (userInput == null || assistantOutput == null) return;
        approvedDataset.add(new TrainingExample(userInput.trim(), assistantOutput.trim(), tag));
    }

    public synchronized void promoteApprovedToTraining() {
        for (TrainingExample item : approvedDataset) {
            trainingExamples.add(item);
        }
    }

    public synchronized void clearTrainingExamples() {
        trainingExamples.clear();
    }

    public synchronized void applyTrainingProfile(TrainingProfile profile) {
        if (profile == null) return;
        if (profile.systemInstruction != null && !profile.systemInstruction.trim().isEmpty()) {
            this.systemInstruction = profile.systemInstruction.trim();
        }
        this.temperature = profile.temperature;
        this.maxOutputTokens = profile.maxOutputTokens;
        trainingExamples.clear();
        trainingExamples.addAll(profile.examples);
    }

    public synchronized void setSystemInstruction(String instruction) {
        if (instruction != null && !instruction.trim().isEmpty()) {
            this.systemInstruction = instruction.trim();
        }
    }

    public synchronized void setGenerationConfig(double temperature, int maxOutputTokens) {
        this.temperature = Math.max(0.0, Math.min(2.0, temperature));
        this.maxOutputTokens = Math.max(64, maxOutputTokens);
    }

    public synchronized void setMaxHistoryTurns(int turns) {
        this.maxHistoryTurns = Math.max(0, turns);
        trimHistory();
    }

    public synchronized int getHistorySize() {
        return conversationHistory.size();
    }

    public synchronized void clearHistory() {
        conversationHistory.clear();
    }

    public synchronized String exportDatasetAsJsonl(boolean includeHistory, boolean includeApproved) throws JSONException {
        StringBuilder sb = new StringBuilder();

        for (TrainingExample ex : trainingExamples) {
            sb.append(toGeminiFineTuneRecord(ex).toString()).append('\n');
        }

        if (includeApproved) {
            for (TrainingExample item : approvedDataset) {
                sb.append(toGeminiFineTuneRecord(item).toString()).append('\n');
            }
        }

        if (includeHistory) {
            for (TrainingExample turn : conversationHistory) {
                sb.append(toGeminiFineTuneRecord(turn).toString()).append('\n');
            }
        }
        return sb.toString().trim();
    }

    public synchronized String exportTrainingStateJson() throws JSONException {
        JSONArray exArray = new JSONArray();
        for (TrainingExample ex : trainingExamples) {
            exArray.put(toTrainingRecord(ex));
        }

        JSONArray approvedArray = new JSONArray();
        for (TrainingExample item : approvedDataset) {
            approvedArray.put(toTrainingRecord(item));
        }

        return new JSONObject()
            .put("model", activeModel)
            .put("temperature", temperature)
            .put("maxOutputTokens", maxOutputTokens)
            .put("systemInstruction", systemInstruction)
            .put("examples", exArray)
            .put("approvedDataset", approvedArray)
            .toString(2);
    }

    public synchronized void importTrainingStateJson(String jsonText) throws JSONException {
        JSONObject root = new JSONObject(jsonText);
        this.systemInstruction = root.optString("systemInstruction", DEFAULT_SYSTEM_INSTRUCTION);
        this.temperature = root.optDouble("temperature", 0.5);
        this.maxOutputTokens = root.optInt("maxOutputTokens", 1024);

        trainingExamples.clear();
        JSONArray exArray = root.optJSONArray("examples");
        if (exArray != null) {
            for (int i = 0; i < exArray.length(); i++) {
                JSONObject item = exArray.optJSONObject(i);
                if (item != null) {
                    addTrainingExample(
                        item.optString("input", ""),
                        item.optString("output", ""),
                        item.optString("tag", "imported")
                    );
                }
            }
        }

        approvedDataset.clear();
        JSONArray approvedArray = root.optJSONArray("approvedDataset");
        if (approvedArray != null) {
            for (int i = 0; i < approvedArray.length(); i++) {
                JSONObject item = approvedArray.optJSONObject(i);
                if (item != null) {
                    recordApprovedSample(
                        item.optString("input", ""),
                        item.optString("output", ""),
                        item.optString("tag", "approved")
                    );
                }
            }
        }
    }

    // --- Network & Request Execution ---

    public void askGemini(String userPrompt, ResponseCallback callback) {
        askGeminiWithLanguage(userPrompt, null, callback);
    }

    public void askGeminiWithLanguage(String userPrompt, String forcedLanguage, ResponseCallback callback) {
        if (callback == null) return;
        if (userPrompt == null || userPrompt.trim().isEmpty()) {
            callback.onError("Prompt is empty");
            return;
        }

        final String cleanPrompt = userPrompt.trim();
        final String localReply = handleLocalSlashCommand(cleanPrompt);
        if (localReply != null) {
            callback.onSuccess(localReply);
            return;
        }

        final String lang = (forcedLanguage != null && !forcedLanguage.trim().isEmpty())
            ? forcedLanguage.trim()
            : detectLanguage(cleanPrompt);
        final TaskIntent intent = classifyIntent(cleanPrompt);
        final String dedupeKey = lang + "|" + intent.name() + "|" + cleanPrompt.toLowerCase(Locale.ROOT);

        synchronized (this) {
            if (inFlightKeys.contains(dedupeKey)) {
                dedupedRequests++;
                return;
            }
            inFlightKeys.add(dedupeKey);
        }

        executor.execute(() -> {
            long startNs = System.nanoTime();
            try {
                synchronized (GeminiClient.this) {
                    totalRequests++;
                }

                CacheEntry cached = getValidCacheEntry(dedupeKey);
                if (cached != null) {
                    synchronized (GeminiClient.this) {
                        cacheHits++;
                        successfulRequests++;
                        lastSuccessAtMs = System.currentTimeMillis();
                    }
                    callback.onSuccess(cached.reply);
                    return;
                }

                List<String> keysSnapshot;
                List<String> modelsSnapshot;
                int startKey;
                int startModel;
                long now = System.currentTimeMillis();

                synchronized (GeminiClient.this) {
                    keysSnapshot = new ArrayList<>(apiKeys);
                    modelsSnapshot = new ArrayList<>(modelChain);
                    startKey = keyCursor;
                    startModel = modelCursor;
                }

                if (keysSnapshot.isEmpty()) {
                    synchronized (GeminiClient.this) {
                        failedRequests++;
                        lastError = "No Gemini API key configured";
                    }
                    callback.onError("No Gemini API key configured");
                    return;
                }

                String attemptError = "Network error";
                int totalKeys = keysSnapshot.size();
                int totalModels = Math.max(1, modelsSnapshot.size());

                for (int mOffset = 0; mOffset < totalModels; mOffset++) {
                    String modelName = modelsSnapshot.get((startModel + mOffset) % totalModels);
                    if (isInCooldown(modelCooldownUntilMs, modelName, now)) {
                        continue;
                    }

                    for (int kOffset = 0; kOffset < totalKeys; kOffset++) {
                        String key = keysSnapshot.get((startKey + kOffset) % totalKeys);
                        if (isInCooldown(keyCooldownUntilMs, key, now)) {
                            continue;
                        }

                        for (int retry = 0; retry <= maxRetriesPerAttempt; retry++) {
                            try {
                                String reply = executeSingleRequest(key, modelName, cleanPrompt, lang, intent);
                                if (reply != null && !reply.trim().isEmpty()) {
                                    String finalReply = voiceCleanOutput ? cleanForVoice(reply) : reply.trim();
                                    long elapsedMs = (System.nanoTime() - startNs) / 1_000_000L;
                                    synchronized (GeminiClient.this) {
                                        activeModel = modelName;
                                        modelCursor = (startModel + mOffset) % totalModels;
                                        keyCursor = (startKey + kOffset + 1) % totalKeys;
                                        successfulRequests++;
                                        lastSuccessAtMs = System.currentTimeMillis();
                                        lastError = "";
                                        totalLatencyMs += Math.max(1L, elapsedMs);
                                        putCacheEntry(dedupeKey, finalReply);
                                    }
                                    recordTurn(cleanPrompt, finalReply, lang.toLowerCase(Locale.ROOT));
                                    callback.onSuccess(finalReply);
                                    return;
                                }
                                attemptError = "Empty model response";
                            } catch (Exception e) {
                                attemptError = e.getMessage() != null ? e.getMessage() : "Request failed";
                                if (attemptError.contains("HTTP 429") || attemptError.contains("HTTP 403")) {
                                    setCooldown(keyCooldownUntilMs, key, cooldownDurationMs);
                                    break;
                                }
                                if (attemptError.contains("HTTP 404")) {
                                    setCooldown(modelCooldownUntilMs, modelName, cooldownDurationMs * 5);
                                    break;
                                }
                                if (retry < maxRetriesPerAttempt) {
                                    sleepQuietly(250L * (retry + 1));
                                }
                            }
                        }
                    }
                }

                synchronized (GeminiClient.this) {
                    failedRequests++;
                    lastError = attemptError;
                }
                callback.onError(attemptError);
            } finally {
                synchronized (GeminiClient.this) {
                    inFlightKeys.remove(dedupeKey);
                }
            }
        });
    }

    private synchronized CacheEntry getValidCacheEntry(String key) {
        if (!cacheEnabled || cacheTtlMs <= 0L) return null;
        CacheEntry entry = responseCache.get(key);
        if (entry == null) return null;
        if (System.currentTimeMillis() > entry.expiresAtMs) {
            responseCache.remove(key);
            return null;
        }
        return entry;
    }

    private synchronized void putCacheEntry(String key, String reply) {
        if (!cacheEnabled || cacheTtlMs <= 0L) return;
        responseCache.put(key, new CacheEntry(reply, System.currentTimeMillis() + cacheTtlMs));
    }

    private synchronized boolean isInCooldown(Map<String, Long> map, String id, long now) {
        Long until = map.get(id);
        if (until == null) return false;
        if (now >= until) {
            map.remove(id);
            return false;
        }
        return true;
    }

    private synchronized void setCooldown(Map<String, Long> map, String id, long durationMs) {
        map.put(id, System.currentTimeMillis() + durationMs);
    }

    private void sleepQuietly(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
    }

    private String executeSingleRequest(
        String key,
        String modelName,
        String prompt,
        String lang,
        TaskIntent intent
    ) throws Exception {
        HttpURLConnection conn = null;
        try {
            String targetUrl = (customEndpointUrl != null)
                ? customEndpointUrl
                : String.format(GEMINI_ENDPOINT_TEMPLATE, modelName);

            URL url = new URL(targetUrl);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(connectTimeoutMs);
            conn.setReadTimeout(readTimeoutMs);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
            conn.setRequestProperty("x-goog-api-key", key);

            JSONObject body = buildRequestBody(prompt, lang, intent);
            byte[] payload = body.toString().getBytes(StandardCharsets.UTF_8);

            try (OutputStream os = conn.getOutputStream()) {
                os.write(payload);
            }

            int code = conn.getResponseCode();
            InputStream stream = (code >= 200 && code < 300)
                ? conn.getInputStream()
                : conn.getErrorStream();

            String responseText = readStream(stream);
            if (code < 200 || code >= 300) {
                throw new Exception("HTTP " + code + ": " + responseText);
            }

            return extractReplyText(responseText);
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    private synchronized JSONObject buildRequestBody(String userPrompt, String lang, TaskIntent intent) throws JSONException {
        String combinedSystem = systemInstruction + " " + buildLanguageInstruction(lang, directMode, intent);
        JSONObject sysPart = new JSONObject().put("text", combinedSystem);
        JSONObject systemInstructionObj = new JSONObject()
            .put("parts", new JSONArray().put(sysPart));

        JSONArray contents = new JSONArray();

        for (TrainingExample ex : trainingExamples) {
            contents.put(turn("user", ex.userInput));
            contents.put(turn("model", ex.assistantOutput));
        }

        for (TrainingExample hist : conversationHistory) {
            contents.put(turn("user", hist.userInput));
            contents.put(turn("model", hist.assistantOutput));
        }

        contents.put(turn("user", userPrompt));

        double effectiveTemp = (intent == TaskIntent.CODE_FIX || intent == TaskIntent.TRANSLATE)
            ? Math.min(temperature, 0.25)
            : temperature;

        JSONObject generationConfig = new JSONObject()
            .put("temperature", effectiveTemp)
            .put("maxOutputTokens", maxOutputTokens);

        return new JSONObject()
            .put("system_instruction", systemInstructionObj)
            .put("contents", contents)
            .put("generationConfig", generationConfig);
    }

    private synchronized void recordTurn(String userInput, String reply, String tag) {
        if (maxHistoryTurns <= 0) return;
        conversationHistory.add(new TrainingExample(userInput, reply, tag));
        trimHistory();
    }

    private void trimHistory() {
        while (conversationHistory.size() > maxHistoryTurns) {
            conversationHistory.remove(0);
        }
    }

    private JSONObject toTrainingRecord(TrainingExample ex) throws JSONException {
        return new JSONObject()
            .put("tag", ex.tag)
            .put("input", ex.userInput)
            .put("output", ex.assistantOutput);
    }

    private JSONObject toGeminiFineTuneRecord(TrainingExample ex) throws JSONException {
        JSONArray messages = new JSONArray()
            .put(new JSONObject().put("role", "user").put("parts", new JSONArray().put(ex.userInput)))
            .put(new JSONObject().put("role", "model").put("parts", new JSONArray().put(ex.assistantOutput)));
        return new JSONObject().put("messages", messages);
    }

    private JSONObject turn(String role, String text) throws JSONException {
        JSONObject part = new JSONObject().put("text", text);
        return new JSONObject()
            .put("role", role)
            .put("parts", new JSONArray().put(part));
    }

    private String extractReplyText(String jsonResponse) {
        try {
            JSONObject root = new JSONObject(jsonResponse);
            JSONArray candidates = root.optJSONArray("candidates");
            if (candidates == null || candidates.length() == 0) {
                return "";
            }
            JSONObject content = candidates.getJSONObject(0).optJSONObject("content");
            if (content == null) {
                return "";
            }
            JSONArray parts = content.optJSONArray("parts");
            if (parts == null || parts.length() == 0) {
                return "";
            }
            return parts.getJSONObject(0).optString("text", "");
        } catch (Exception e) {
            return jsonResponse;
        }
    }

    private String readStream(InputStream stream) throws Exception {
        if (stream == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line);
            }
        }
        return sb.toString();
    }

    private static boolean containsAny(String src, String... tokens) {
        for (String t : tokens) {
            if (src.contains(t)) return true;
        }
        return false;
    }

    public void shutdown() {
        executor.shutdownNow();
    }
}

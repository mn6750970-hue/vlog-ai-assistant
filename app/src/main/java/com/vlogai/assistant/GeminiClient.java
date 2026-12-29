package com.vlogai.assistant;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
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

    public interface StreamCallback {
        void onChunk(String chunkText);
        void onComplete(String fullReply);
        void onError(String errorMessage);
    }

    public interface KeyTestCallback {
        void onResult(boolean ok, String detail);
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
            AdminConfigClient.DEFAULT_MODEL,
            "gemini-2.5-flash",
            "gemini-2.5-flash-lite",
            "gemini-2.0-flash"
    };

    private static final String DEFAULT_MODEL = AdminConfigClient.DEFAULT_MODEL;
    private static final String GEMINI_ENDPOINT_TEMPLATE =
            "https://generativelanguage.googleapis.com/v1beta/models/%s:generateContent";

    private static final String DEFAULT_SYSTEM_INSTRUCTION =
            "You are Musa, a direct, natural AI assistant inside Vlog AI Assistant. "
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
    private final Map<String, String> keyLastError = new HashMap<>();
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
                addUniqueKey(apiKeys, k);
            }
        }
        for (String m : MODEL_CHAIN) {
            if (!TextUtils.isEmpty(m) && !modelChain.contains(m.trim())) {
                modelChain.add(m.trim());
            }
        }
        if (model != null && !model.trim().isEmpty()) {
            String cleanModel = model.trim().replaceFirst("^models/", "");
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

    // --- Direct Entry Points for MainActivity ---

    public static void linkApiKeyNow(Context context, String apiKey, String proxyUrl) {
        if (context == null) return;
        String cleanKey = apiKey != null ? apiKey.trim() : "";
        String cleanProxy = proxyUrl != null ? proxyUrl.trim() : "";

        if (!cleanKey.isEmpty()) {
            AdminConfigClient.setPrimaryApiKey(context, cleanKey);
        }
        if (proxyUrl != null) {
            AdminConfigClient.setProxyUrl(context, cleanProxy);
        }

        SharedPreferences prefs = context.getSharedPreferences(LiveAppEngine.PREFS_NAME, Context.MODE_PRIVATE);
        SharedPreferences.Editor editor = prefs.edit();
        if (!cleanKey.isEmpty()) {
            editor.putString("gemini_api_key", cleanKey);
        }
        if (proxyUrl != null) {
            editor.putString("proxy_url", cleanProxy);
        }
        editor.apply();

        String model = AdminConfigClient.getModelName(context);
        GeminiClient client = new GeminiClient(cleanKey, model, cleanProxy.isEmpty() ? null : cleanProxy);
        client.resetCooldowns();
        client.clearCache();
    }

    public static String ask(Context context, String prompt, String mode, String langHint) {
        if (context == null || prompt == null || prompt.trim().isEmpty()) {
            return "";
        }
        SharedPreferences prefs = context.getSharedPreferences(LiveAppEngine.PREFS_NAME, Context.MODE_PRIVATE);
        List<String> keys = collectKeysFromContextAndPrefs(context, prefs);
        if (keys.isEmpty()) {
            return "";
        }

        String proxyUrl = AdminConfigClient.getProxyUrl(context);
        if (TextUtils.isEmpty(proxyUrl)) {
            proxyUrl = readProxyUrl(prefs);
        }
        String model = AdminConfigClient.getModelName(context);

        GeminiClient client = new GeminiClient(
                keys,
                model,
                proxyUrl.isEmpty() ? null : proxyUrl
        );

        String lang = (!TextUtils.isEmpty(langHint) && !"Auto".equalsIgnoreCase(langHint.trim()))
                ? langHint.trim()
                : detectLanguage(prompt);
        TaskIntent intent = classifyIntent(prompt);
        client.configureForIntent(intent);

        String instruction = buildLanguageInstruction(lang, true, intent);
        if (!TextUtils.isEmpty(mode)) {
            instruction = instruction + " Active mode: " + mode.trim() + ".";
        }
        client.setSystemInstruction(instruction);

        String firstTry = client.askBlocking(prompt, 45000L);
        if (TextUtils.isEmpty(firstTry) || firstTry.startsWith("API Error:")) {
            client.resetCooldowns();
            client.clearCache();
            String retryTry = client.askBlocking(prompt, 45000L);
            if (!TextUtils.isEmpty(retryTry)) {
                return retryTry;
            }
        }
        return firstTry;
    }

    public String askBlocking(String prompt, long timeoutMs) {
        final String[] result = new String[]{""};
        final Object lock = new Object();
        final boolean[] done = new boolean[]{false};

        sendMessage(prompt, new ResponseCallback() {
            @Override
            public void onSuccess(String replyText) {
                synchronized (lock) {
                    result[0] = replyText != null ? replyText : "";
                    done[0] = true;
                    lock.notifyAll();
                }
            }

            @Override
            public void onError(String errorMessage) {
                synchronized (lock) {
                    result[0] = "API Error: " + (errorMessage != null ? errorMessage : "Request failed");
                    done[0] = true;
                    lock.notifyAll();
                }
            }
        });

        synchronized (lock) {
            long deadline = System.currentTimeMillis() + Math.max(5000L, timeoutMs);
            while (!done[0] && System.currentTimeMillis() < deadline) {
                try {
                    lock.wait(400L);
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }
        return result[0];
    }

    private static String readProxyUrl(SharedPreferences prefs) {
        if (prefs == null) return "";
        try {
            Object val = prefs.getAll().get("proxy_url");
            if (val instanceof String) return ((String) val).trim();
        } catch (Throwable ignored) {
        }
        try {
            String val = prefs.getString("KEY_PROXY_URL", "");
            if (!TextUtils.isEmpty(val)) return val.trim();
        } catch (Throwable ignored) {
        }
        return "";
    }

    private static List<String> collectKeysFromContextAndPrefs(Context context, SharedPreferences prefs) {
        List<String> found = new ArrayList<>();
        if (context != null) {
            addUniqueKey(found, AdminConfigClient.getActiveApiKey(context));
            addUniqueKey(found, AdminConfigClient.getPrimaryApiKey(context));
            for (int slot = 2; slot <= 4; slot++) {
                addUniqueKey(found, AdminConfigClient.getBackupKey(context, slot));
            }
        }
        if (prefs != null) {
            try {
                addUniqueKey(found, GoldenControlPanel.resolveActiveApiKey(prefs));
            } catch (Throwable ignored) {
            }
            Map<String, ?> all = prefs.getAll();
            if (all != null) {
                for (Map.Entry<String, ?> entry : all.entrySet()) {
                    String keyName = entry.getKey() != null ? entry.getKey().toLowerCase(Locale.ROOT) : "";
                    Object val = entry.getValue();
                    if (val instanceof String && (keyName.contains("api") || keyName.contains("key") || keyName.contains("gemini"))) {
                        String s = ((String) val).trim();
                        if (s.startsWith("AIza") && s.length() >= 25) {
                            addUniqueKey(found, s);
                        }
                    }
                }
            }
        }
        return found;
    }

    private static void addUniqueKey(List<String> list, String raw) {
        if (raw == null) return;
        String clean = raw.trim();
        if (clean.isEmpty()) return;
        if (!list.contains(clean)) {
            list.add(clean);
        }
    }

    // --- Key Management & Live Test ---

    public synchronized void promoteKeyToPrimary(String key) {
        if (TextUtils.isEmpty(key)) return;
        String clean = key.trim();
        apiKeys.remove(clean);
        apiKeys.add(0, clean);
        keyCooldownUntilMs.remove(clean);
        keyCursor = 0;
    }

    public synchronized String getBestAvailableKey() {
        if (apiKeys.isEmpty()) return "";
        for (int i = 0; i < apiKeys.size(); i++) {
            String k = apiKeys.get((keyCursor + i) % apiKeys.size());
            if (!isCoolingDown(keyCooldownUntilMs, k)) {
                return k;
            }
        }
        return apiKeys.get(0);
    }

    public void testApiKeyLive(String apiKey, KeyTestCallback callback) {
        final String cleanKey = apiKey != null ? apiKey.trim() : "";
        if (cleanKey.isEmpty()) {
            if (callback != null) callback.onResult(false, "API key is empty");
            return;
        }
        executor.execute(() -> {
            try {
                String reply = callGeminiHttp(activeModel, cleanKey, customEndpointUrl, "Reply with OK");
                if (!TextUtils.isEmpty(reply)) {
                    if (callback != null) callback.onResult(true, "Connected (" + activeModel + ")");
                } else {
                    if (callback != null) callback.onResult(false, "Empty response");
                }
            } catch (Exception ex) {
                String msg = ex.getMessage() != null ? ex.getMessage() : ex.getClass().getSimpleName();
                if (callback != null) callback.onResult(false, msg);
            }
        });
    }

    // --- Routing, Cooldown, Cache, Guard & Persona Helpers ---

    public synchronized void syncFromContext(Context context) {
        if (context == null) return;
        List<String> keys = collectKeysFromContextAndPrefs(
                context,
                context.getSharedPreferences(LiveAppEngine.PREFS_NAME, Context.MODE_PRIVATE)
        );
        setApiKeys(keys);
        String model = AdminConfigClient.getModelName(context);
        if (!TextUtils.isEmpty(model)) {
            setModelChain(Arrays.asList(model, DEFAULT_MODEL));
        }
    }

    public synchronized void syncFromPrefs(SharedPreferences prefs) {
        if (prefs == null) return;
        List<String> keys = collectKeysFromContextAndPrefs(null, prefs);
        setApiKeys(keys);
        String proxy = readProxyUrl(prefs);
        if (!TextUtils.isEmpty(proxy)) {
            resetCooldowns();
        }
    }

    public synchronized void configureForIntent(TaskIntent intent) {
        if (intent == null) return;
        switch (intent) {
            case CODE_FIX:
                setGenerationConfig(0.2, 2048);
                break;
            case SUMMARIZE:
                setGenerationConfig(0.3, 768);
                break;
            case TRANSLATE:
                setGenerationConfig(0.3, 1024);
                break;
            case CHAT_CHECKIN:
                setGenerationConfig(0.75, 512);
                break;
            default:
                setGenerationConfig(0.5, 1024);
                break;
        }
    }

    public synchronized void setApiKeys(List<String> keys) {
        apiKeys.clear();
        keyCooldownUntilMs.clear();
        keyLastError.clear();
        keyCursor = 0;
        if (keys == null) return;
        for (String k : keys) {
            addUniqueKey(apiKeys, k);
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
                    String clean = m.trim().replaceFirst("^models/", "");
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
        if (cmd.equals("/keys")) {
            return getKeyHealthReport();
        }
        if (cmd.equals("/diag")) {
            return getDiagnosticsSummary();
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
            return "Commands: /status, /metrics, /keys, /diag, /clear, /reset-keys, /translate, /code, /summary";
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

    private static boolean containsAny(String hay, String... needles) {
        for (String n : needles) {
            if (hay.contains(n)) return true;
        }
        return false;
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
        return splitTextChunks(text, maxCharsPerChunk);
    }

    public synchronized String getKeyHealthReport() {
        long now = System.currentTimeMillis();
        JSONArray arr = new JSONArray();
        for (int i = 0; i < apiKeys.size(); i++) {
            String k = apiKeys.get(i);
            long cd = keyCooldownUntilMs.containsKey(k) ? keyCooldownUntilMs.get(k) : 0L;
            long remSec = Math.max(0L, (cd - now) / 1000L);
            String masked = k.length() <= 8 ? "***" : (k.substring(0, 4) + "..." + k.substring(k.length() - 4));
            String err = keyLastError.containsKey(k) ? keyLastError.get(k) : "";
            try {
                arr.put(new JSONObject()
                        .put("slot", i + 1)
                        .put("key", masked)
                        .put("status", remSec > 0 ? "cooldown" : "ready")
                        .put("cooldownSec", remSec)
                        .put("lastError", err));
            } catch (JSONException ignored) {
            }
        }
        return arr.toString();
    }

    public synchronized String getDiagnosticsSummary() {
        long avgLatency = successfulRequests > 0 ? (totalLatencyMs / successfulRequests) : 0L;
        return "Model=" + activeModel
                + " | Keys=" + apiKeys.size()
                + " | OK=" + successfulRequests + "/" + totalRequests
                + " | AvgMs=" + avgLatency
                + " | CacheHits=" + cacheHits
                + (TextUtils.isEmpty(lastError) ? "" : " | LastErr=" + lastError);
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

    // --- Training, Dataset & History Features ---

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
        trainingExamples.addAll(approvedDataset);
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

    public synchronized String exportDatasetJsonl() {
        StringBuilder sb = new StringBuilder();
        for (TrainingExample ex : trainingExamples) {
            appendJsonlRow(sb, ex);
        }
        for (TrainingExample ex : approvedDataset) {
            appendJsonlRow(sb, ex);
        }
        return sb.toString().trim();
    }

    private void appendJsonlRow(StringBuilder sb, TrainingExample ex) {
        try {
            JSONObject row = new JSONObject()
                    .put("messages", new JSONArray()
                            .put(new JSONObject().put("role", "user").put("content", ex.userInput))
                            .put(new JSONObject().put("role", "assistant").put("content", ex.assistantOutput)))
                    .put("tag", ex.tag);
            sb.append(row.toString()).append('\n');
        } catch (JSONException ignored) {
        }
    }

    public synchronized String exportHistoryJson() {
        JSONArray arr = new JSONArray();
        for (TrainingExample ex : conversationHistory) {
            try {
                arr.put(toTrainingRecord(ex));
            } catch (JSONException ignored) {
            }
        }
        return arr.toString();
    }

    public synchronized void importHistoryJson(String jsonText) {
        if (TextUtils.isEmpty(jsonText)) return;
        try {
            JSONArray arr = new JSONArray(jsonText);
            conversationHistory.clear();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject obj = arr.optJSONObject(i);
                if (obj != null) {
                    String in = obj.optString("input", "");
                    String out = obj.optString("output", "");
                    if (!in.isEmpty() && !out.isEmpty()) {
                        conversationHistory.add(new TrainingExample(in, out, obj.optString("tag", "chat")));
                    }
                }
            }
            trimHistory();
        } catch (JSONException ignored) {
        }
    }

    private void trimHistory() {
        while (conversationHistory.size() > maxHistoryTurns) {
            conversationHistory.remove(0);
        }
    }

    private JSONObject toTrainingRecord(TrainingExample ex) throws JSONException {
        return new JSONObject()
                .put("input", ex.userInput)
                .put("output", ex.assistantOutput)
                .put("tag", ex.tag);
    }

    // --- Sending Requests ---

    public void sendMessageStreaming(String prompt, int chunkChars, StreamCallback callback) {
        sendMessage(prompt, new ResponseCallback() {
            @Override
            public void onSuccess(String replyText) {
                if (callback == null) return;
                List<String> parts = splitTextChunks(replyText, chunkChars);
                for (String part : parts) {
                    callback.onChunk(part);
                }
                callback.onComplete(replyText);
            }

            @Override
            public void onError(String errorMessage) {
                if (callback != null) callback.onError(errorMessage);
            }
        });
    }

    private static List<String> splitTextChunks(String text, int maxChars) {
        List<String> out = new ArrayList<>();
        if (TextUtils.isEmpty(text)) return out;
        int limit = Math.max(80, maxChars);
        String[] sentences = text.split("(?<=[.!?۔؟\\n])\\s+");
        StringBuilder cur = new StringBuilder();
        for (String s : sentences) {
            if (cur.length() + s.length() + 1 > limit && cur.length() > 0) {
                out.add(cur.toString().trim());
                cur.setLength(0);
            }
            if (cur.length() > 0) cur.append(' ');
            cur.append(s);
        }
        if (cur.length() > 0) out.add(cur.toString().trim());
        return out;
    }

    public void sendMessage(String prompt, ResponseCallback callback) {
        if (prompt == null || prompt.trim().isEmpty()) {
            if (callback != null) callback.onError("Empty prompt");
            return;
        }
        String localCmd = handleLocalSlashCommand(prompt);
        if (localCmd != null) {
            if (callback != null) callback.onSuccess(localCmd);
            return;
        }

        executor.execute(() -> {
            long start = System.currentTimeMillis();
            synchronized (GeminiClient.this) {
                totalRequests++;
            }

            List<String> keysSnapshot;
            List<String> modelsSnapshot;
            String endpointOverride;
            synchronized (GeminiClient.this) {
                keysSnapshot = new ArrayList<>(apiKeys);
                modelsSnapshot = new ArrayList<>(modelChain);
                endpointOverride = customEndpointUrl;
            }

            if (keysSnapshot.isEmpty()) {
                synchronized (GeminiClient.this) {
                    failedRequests++;
                    lastError = "No API key configured";
                }
                if (callback != null) callback.onError("No API key configured");
                return;
            }

            String cacheKey = buildCacheKey(prompt);
            if (cacheEnabled) {
                CacheEntry cached;
                synchronized (GeminiClient.this) {
                    cached = responseCache.get(cacheKey);
                    if (cached != null && cached.expiresAtMs < System.currentTimeMillis()) {
                        responseCache.remove(cacheKey);
                        cached = null;
                    }
                    if (cached != null) {
                        cacheHits++;
                    }
                }
                if (cached != null) {
                    if (callback != null) callback.onSuccess(cached.reply);
                    return;
                }
            }

            String lastErr = "Request failed";
            for (int mIdx = 0; mIdx < modelsSnapshot.size(); mIdx++) {
                String model = modelsSnapshot.get((modelCursor + mIdx) % modelsSnapshot.size());
                if (isCoolingDown(modelCooldownUntilMs, model)) continue;

                for (int kIdx = 0; kIdx < keysSnapshot.size(); kIdx++) {
                    String key = keysSnapshot.get((keyCursor + kIdx) % keysSnapshot.size());
                    if (isCoolingDown(keyCooldownUntilMs, key)) continue;

                    synchronized (GeminiClient.this) {
                        if (inFlightKeys.contains(key)) {
                            dedupedRequests++;
                            continue;
                        }
                        inFlightKeys.add(key);
                    }

                    try {
                        for (int attempt = 0; attempt <= maxRetriesPerAttempt; attempt++) {
                            try {
                                String reply = callGeminiHttp(model, key, endpointOverride, prompt);
                                if (!TextUtils.isEmpty(reply)) {
                                    String finalReply = voiceCleanOutput ? reply.trim() : reply;
                                    synchronized (GeminiClient.this) {
                                        activeModel = model;
                                        modelCursor = (modelCursor + mIdx) % Math.max(1, modelsSnapshot.size());
                                        keyCursor = (keyCursor + kIdx + 1) % Math.max(1, keysSnapshot.size());
                                        successfulRequests++;
                                        lastSuccessAtMs = System.currentTimeMillis();
                                        totalLatencyMs += (lastSuccessAtMs - start);
                                        keyLastError.remove(key);
                                        conversationHistory.add(new TrainingExample(prompt, finalReply, "chat"));
                                        trimHistory();
                                        if (cacheEnabled && cacheTtlMs > 0L) {
                                            responseCache.put(cacheKey, new CacheEntry(finalReply, System.currentTimeMillis() + cacheTtlMs));
                                        }
                                    }
                                    if (callback != null) callback.onSuccess(finalReply);
                                    return;
                                }
                            } catch (Exception ex) {
                                lastErr = ex.getMessage() != null ? ex.getMessage() : ex.getClass().getSimpleName();
                                synchronized (GeminiClient.this) {
                                    keyLastError.put(key, lastErr);
                                }
                                if (lastErr.contains("429") || lastErr.toLowerCase(Locale.ROOT).contains("quota")) {
                                    setCooldown(keyCooldownUntilMs, key);
                                    break;
                                }
                                if (lastErr.contains("401") || lastErr.contains("403")) {
                                    setCooldown(keyCooldownUntilMs, key);
                                    break;
                                }
                                if (lastErr.contains("404") || lastErr.contains("503")) {
                                    setCooldown(modelCooldownUntilMs, model);
                                    break;
                                }
                            }
                        }
                    } finally {
                        synchronized (GeminiClient.this) {
                            inFlightKeys.remove(key);
                        }
                    }
                }
            }

            synchronized (GeminiClient.this) {
                failedRequests++;
                lastError = lastErr;
            }
            if (callback != null) callback.onError(lastErr);
        });
    }

    private String buildCacheKey(String prompt) {
        return activeModel + "|" + (directMode ? "1" : "0") + "|" + prompt.trim();
    }

    private synchronized boolean isCoolingDown(Map<String, Long> map, String key) {
        Long until = map.get(key);
        if (until == null) return false;
        if (until <= System.currentTimeMillis()) {
            map.remove(key);
            return false;
        }
        return true;
    }

    private synchronized void setCooldown(Map<String, Long> map, String key) {
        map.put(key, System.currentTimeMillis() + cooldownDurationMs);
    }

    private String callGeminiHttp(String model, String apiKey, String endpointOverride, String prompt) throws Exception {
        String cleanModel = (model == null || model.trim().isEmpty())
                ? DEFAULT_MODEL
                : model.trim().replaceFirst("^models/", "");
        String targetUrl;
        if (!TextUtils.isEmpty(endpointOverride)) {
            targetUrl = endpointOverride.contains("%s")
                    ? String.format(Locale.US, endpointOverride, cleanModel)
                    : endpointOverride;
        } else {
            targetUrl = String.format(Locale.US, GEMINI_ENDPOINT_TEMPLATE, cleanModel)
                    + "?key=" + URLEncoder.encode(apiKey, StandardCharsets.UTF_8.name());
        }

        JSONObject payload = new JSONObject();
        JSONObject sysInst = new JSONObject()
                .put("parts", new JSONArray().put(new JSONObject().put("text", systemInstruction)));
        payload.put("system_instruction", sysInst);

        JSONArray contents = new JSONArray();
        List<TrainingExample> historySnapshot;
        synchronized (this) {
            historySnapshot = new ArrayList<>(conversationHistory);
        }
        for (TrainingExample turn : historySnapshot) {
            contents.put(new JSONObject()
                    .put("role", "user")
                    .put("parts", new JSONArray().put(new JSONObject().put("text", turn.userInput))));
            contents.put(new JSONObject()
                    .put("role", "model")
                    .put("parts", new JSONArray().put(new JSONObject().put("text", turn.assistantOutput))));
        }
        contents.put(new JSONObject()
                .put("role", "user")
                .put("parts", new JSONArray().put(new JSONObject().put("text", prompt))));
        payload.put("contents", contents);

        payload.put("generationConfig", new JSONObject()
                .put("temperature", temperature)
                .put("maxOutputTokens", maxOutputTokens));

        HttpURLConnection conn = null;
        try {
            URL url = new URL(targetUrl);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(connectTimeoutMs);
            conn.setReadTimeout(readTimeoutMs);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
            if (!TextUtils.isEmpty(endpointOverride)) {
                conn.setRequestProperty("x-goog-api-key", apiKey);
            }

            byte[] bodyBytes = payload.toString().getBytes(StandardCharsets.UTF_8);
            try (OutputStream os = conn.getOutputStream()) {
                os.write(bodyBytes);
            }

            int code = conn.getResponseCode();
            InputStream stream = (code >= 200 && code < 300) ? conn.getInputStream() : conn.getErrorStream();
            StringBuilder sb = new StringBuilder();
            if (stream != null) {
                try (BufferedReader br = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = br.readLine()) != null) {
                        sb.append(line);
                    }
                }
            }
            if (code < 200 || code >= 300) {
                throw new Exception("HTTP " + code + ": " + sb);
            }

            JSONObject resp = new JSONObject(sb.toString());
            JSONArray candidates = resp.optJSONArray("candidates");
            if (candidates == null || candidates.length() == 0) {
                throw new Exception("No candidates returned");
            }
            JSONObject first = candidates.optJSONObject(0);
            if (first == null) {
                throw new Exception("Empty candidate");
            }

            String finishReason = first.optString("finishReason", "");
            JSONObject content = first.optJSONObject("content");
            if (content == null) {
                throw new Exception(TextUtils.isEmpty(finishReason) ? "Missing content" : "Finish: " + finishReason);
            }
            JSONArray parts = content.optJSONArray("parts");
            if (parts == null || parts.length() == 0) {
                throw new Exception(TextUtils.isEmpty(finishReason) ? "Missing parts" : "Finish: " + finishReason);
            }
            StringBuilder out = new StringBuilder();
            for (int i = 0; i < parts.length(); i++) {
                JSONObject part = parts.optJSONObject(i);
                String t = part != null ? part.optString("text", "") : "";
                if (!t.isEmpty()) {
                    if (out.length() > 0) out.append('\n');
                    out.append(t);
                }
            }
            return out.toString().trim();
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }
}

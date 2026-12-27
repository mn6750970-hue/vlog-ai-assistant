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
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class GeminiClient {

    public interface ResponseCallback {
        void onSuccess(String replyText);
        void onError(String errorMessage);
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

    private static final String DEFAULT_MODEL = "gemini-2.5-flash";
    private static final String GEMINI_ENDPOINT_TEMPLATE =
        "https://generativelanguage.googleapis.com/v1beta/models/%s:generateContent";

    private static final String DEFAULT_SYSTEM_INSTRUCTION =
        "You are Vlog AI Assistant inside an Android app. "
        + "Be concise, accurate, and practical. Follow the active training profile, "
        + "keep responses grounded, and avoid inventing facts.";

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final String apiKey;
    private final String model;
    private final String endpointUrl;

    private String systemInstruction;
    private double temperature = 0.4;
    private int maxOutputTokens = 512;
    private int maxHistoryTurns = 10;

    private final List<TrainingExample> trainingExamples = new ArrayList<>();
    private final List<TrainingExample> conversationHistory = new ArrayList<>();
    private final List<TrainingExample> approvedDataset = new ArrayList<>();

    public GeminiClient(String apiKey) {
        this(apiKey, DEFAULT_MODEL, null);
    }

    public GeminiClient(String apiKey, String model, String endpointUrl) {
        this.apiKey = apiKey != null ? apiKey.trim() : "";
        this.model = (model != null && !model.trim().isEmpty()) ? model.trim() : DEFAULT_MODEL;
        this.endpointUrl = (endpointUrl != null && !endpointUrl.trim().isEmpty())
            ? endpointUrl.trim()
            : String.format(GEMINI_ENDPOINT_TEMPLATE, this.model);
        this.systemInstruction = DEFAULT_SYSTEM_INSTRUCTION;
        loadDefaultTrainingExamples();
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
            .put("model", model)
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
        this.temperature = root.optDouble("temperature", 0.4);
        this.maxOutputTokens = root.optInt("maxOutputTokens", 512);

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
        if (userPrompt == null || userPrompt.trim().isEmpty()) {
            callback.onError("Prompt is empty");
            return;
        }

        final String cleanPrompt = userPrompt.trim();

        executor.execute(() -> {
            HttpURLConnection conn = null;
            try {
                URL url = new URL(endpointUrl);
                conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("POST");
                conn.setConnectTimeout(15000);
                conn.setReadTimeout(30000);
                conn.setDoOutput(true);
                conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");

                if (!apiKey.isEmpty()) {
                    conn.setRequestProperty("x-goog-api-key", apiKey);
                }

                JSONObject body = buildRequestBody(cleanPrompt);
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
                    callback.onError("HTTP " + code + ": " + responseText);
                    return;
                }

                String reply = extractReplyText(responseText);
                recordTurn(cleanPrompt, reply, "chat");
                callback.onSuccess(reply);
            } catch (Exception e) {
                callback.onError(e.getMessage() != null ? e.getMessage() : "Network error");
            } finally {
                if (conn != null) {
                    conn.disconnect();
                }
            }
        });
    }

    private synchronized JSONObject buildRequestBody(String userPrompt) throws JSONException {
        JSONObject sysPart = new JSONObject().put("text", systemInstruction);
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

        JSONObject generationConfig = new JSONObject()
            .put("temperature", temperature)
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

    public void shutdown() {
        executor.shutdownNow();
    }
}
    

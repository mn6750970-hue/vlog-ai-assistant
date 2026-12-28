package com.vlogai.assistant;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.speech.RecognizerIntent;
import android.text.TextUtils;
import android.widget.LinearLayout;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MusaConversationHelper {

    public static final int REQ_SPEECH_INPUT = 9201;

    public interface ReplyCallback {
        void onReplyReady(String replyText);
        void onReplyError(String errorMessage);
    }

    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    public void startSpeechToText(Activity activity) {
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault());
        intent.putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to App Musa...");
        try {
            activity.startActivityForResult(intent, REQ_SPEECH_INPUT);
        } catch (Exception e) {
            Toast.makeText(activity, "Speech input not available", Toast.LENGTH_SHORT).show();
        }
    }

    public String extractSpokenText(int requestCode, int resultCode, Intent data) {
        if (requestCode != REQ_SPEECH_INPUT || resultCode != Activity.RESULT_OK || data == null) {
            return null;
        }
        ArrayList<String> matches = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
        if (matches == null || matches.isEmpty()) return null;
        return matches.get(0).trim();
    }

    public void askGeminiWithFallback(Activity activity, String userPrompt, ReplyCallback callback) {
        if (TextUtils.isEmpty(userPrompt)) return;

        SharedPreferences prefs = activity.getSharedPreferences(
                TopBarSettingsHelper.PREFS_NAME, Context.MODE_PRIVATE);

        List<String> keys = new ArrayList<>();
        addIfNotEmpty(keys, prefs.getString(TopBarSettingsHelper.KEY_GEMINI_1, ""));
        addIfNotEmpty(keys, prefs.getString(TopBarSettingsHelper.KEY_GEMINI_2, ""));
        addIfNotEmpty(keys, prefs.getString(TopBarSettingsHelper.KEY_GEMINI_3, ""));
        addIfNotEmpty(keys, prefs.getString(TopBarSettingsHelper.KEY_GEMINI_4, ""));

        String proxyUrl = prefs.getString(TopBarSettingsHelper.KEY_PROXY_URL, "").trim();

        if (keys.isEmpty()) {
            callback.onReplyError("Add at least one Gemini API Key in ••• Settings.");
            return;
        }

        executor.execute(() -> {
            String lastError = "Request failed";
            for (String apiKey : keys) {
                try {
                    String endpoint = !TextUtils.isEmpty(proxyUrl)
                            ? proxyUrl
                            : "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.0-flash:generateContent?key=" + apiKey;

                    URL url = new URL(endpoint);
                    HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                    conn.setRequestMethod("POST");
                    conn.setConnectTimeout(15000);
                    conn.setReadTimeout(30000);
                    conn.setDoOutput(true);
                    conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
                    if (!TextUtils.isEmpty(proxyUrl)) {
                        conn.setRequestProperty("x-goog-api-key", apiKey);
                    }

                    JSONObject part = new JSONObject().put("text", userPrompt);
                    JSONObject content = new JSONObject().put("parts", new JSONArray().put(part));
                    JSONObject body = new JSONObject().put("contents", new JSONArray().put(content));

                    byte[] payload = body.toString().getBytes(StandardCharsets.UTF_8);
                    try (OutputStream os = conn.getOutputStream()) {
                        os.write(payload);
                    }

                    int code = conn.getResponseCode();
                    BufferedReader reader = new BufferedReader(new InputStreamReader(
                            code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream(),
                            StandardCharsets.UTF_8));
                    StringBuilder sb = new StringBuilder();
                    String line;
                    while ((line = reader.readLine()) != null) sb.append(line);
                    reader.close();
                    conn.disconnect();

                    if (code >= 200 && code < 300) {
                        String answer = parseGeminiText(sb.toString());
                        activity.runOnUiThread(() -> callback.onReplyReady(answer));
                        return;
                    } else {
                        lastError = "HTTP " + code;
                    }
                } catch (Exception e) {
                    lastError = e.getMessage() != null ? e.getMessage() : "Network error";
                }
            }
            String err = lastError;
            activity.runOnUiThread(() -> callback.onReplyError(err));
        });
    }

    public void appendTurn(Activity activity,
                           LinearLayout chatContainer,
                           MusaVoiceHelper voiceHelper,
                           String userText,
                           String aiText) {
        if (!TextUtils.isEmpty(userText)) {
            chatContainer.addView(voiceHelper.buildMessageCardWithSpeakButton(activity, "You", userText));
        }
        if (!TextUtils.isEmpty(aiText)) {
            chatContainer.addView(voiceHelper.buildMessageCardWithSpeakButton(activity, "App Musa", aiText));
            if (voiceHelper.isTtsEnabled(activity)) {
                voiceHelper.speak(activity, aiText);
            }
        }
    }

    private String parseGeminiText(String rawJson) {
        try {
            JSONObject root = new JSONObject(rawJson);
            JSONArray candidates = root.optJSONArray("candidates");
            if (candidates != null && candidates.length() > 0) {
                JSONObject content = candidates.getJSONObject(0).optJSONObject("content");
                if (content != null) {
                    JSONArray parts = content.optJSONArray("parts");
                    if (parts != null && parts.length() > 0) {
                        return parts.getJSONObject(0).optString("text", "").trim();
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return rawJson;
    }

    private void addIfNotEmpty(List<String> list, String val) {
        if (val != null && !val.trim().isEmpty()) {
            list.add(val.trim());
        }
    }

    public void shutdown() {
        executor.shutdownNow();
    }
}

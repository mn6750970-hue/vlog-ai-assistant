package com.vlogai.assistant;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.bottomsheet.BottomSheetDialog;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class TopBarSettingsHelper {

    public static final String PREFS_NAME = "app_mousa_prefs";
    public static final String KEY_GEMINI_1 = "gemini_key_1";
    public static final String KEY_GEMINI_2 = "gemini_key_2";
    public static final String KEY_GEMINI_3 = "gemini_key_3";
    public static final String KEY_GEMINI_4 = "gemini_key_4";
    public static final String KEY_ACTIVE_KEY_SLOT = "active_key_slot";
    public static final String KEY_MODEL_ID = "gemini_model_id";
    public static final String KEY_PROXY_URL = "proxy_url";
    public static final String KEY_AUTO_LOG = "auto_log_enabled";
    public static final String KEY_TTS_ENABLED = "tts_enabled";
    public static final String KEY_TTS_RATE = "tts_speech_rate";
    public static final String KEY_TTS_PITCH = "tts_speech_pitch";
    public static final String KEY_AUTO_ROTATE = "auto_rotate_on_error";
    public static final String KEY_OVERLAY_AUTO = "overlay_auto_start";
    public static final String KEY_COMPACT_UI = "compact_ui_enabled";
    public static final String KEY_MODE = "active_mode";
    public static final String KEY_SYSTEM_PROMPT = "system_prompt";
    public static final String KEY_LAST_REPLY = "last_service_reply";
    public static final String KEY_OFFLINE_QUEUE = "offline_prompt_queue";
    public static final String KEY_OK_COUNT = "stats_ok_count";
    public static final String KEY_FAIL_COUNT = "stats_fail_count";

    public static final String DEFAULT_MODEL_ID = "gemini-2.5-flash";
    public static final String WELCOME_PILL_TEXT = "Welcome to my app";

    private static final ExecutorService IO_POOL = Executors.newCachedThreadPool();
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());

    private static TextToSpeech ttsEngine;
    private static boolean ttsReady = false;
    private static String pendingSpeech = null;

    public interface TopBarListener {
        void onMenuClicked();
        void onNewChatClicked();
        void onModeChanged(String mode);
        void onSettingsSaved();
        void onOpenSection(String sectionKey);
    }

    public interface DirectReplyCallback {
        void onSuccess(String replyText, int usedKeySlot);
        void onError(String errorMessage);
    }

    private TopBarSettingsHelper() {
    }

    public static LinearLayout buildTopBar(Activity activity,
                                           String titleText,
                                           View extraRightView,
                                           TopBarListener listener) {
        int badgeHeight = dp(activity, 34);

        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(activity, 12), dp(activity, 8), dp(activity, 12), dp(activity, 8));

        TextView menuBtn = makeCircleButton(activity, "=");
        menuBtn.setOnClickListener(v -> {
            if (listener != null) listener.onMenuClicked();
        });
        row.addView(menuBtn);

        SharedPreferences prefs = activity.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);

        View brandBadge = MusaOrbitBadgeHelper.buildBrandOrbitBadge(
                activity,
                WELCOME_PILL_TEXT,
                ""
        );
        brandBadge.setTag("musa_brand_badge");

        LinearLayout.LayoutParams brandLp = new LinearLayout.LayoutParams(
                0, badgeHeight, 1f);
        brandLp.setMargins(dp(activity, 8), 0, dp(activity, 8), 0);
        brandBadge.setLayoutParams(brandLp);

        brandBadge.setOnClickListener(v -> {
            String nextMode = cycleMode(prefs);
            enforceWelcomeTextOnly(brandBadge, WELCOME_PILL_TEXT);
            if (listener != null) listener.onModeChanged(nextMode);
            Toast.makeText(activity, "Mode: " + nextMode, Toast.LENGTH_SHORT).show();
        });
        row.addView(brandBadge);

        LinearLayout rightPill = new LinearLayout(activity);
        rightPill.setOrientation(LinearLayout.HORIZONTAL);
        rightPill.setGravity(Gravity.CENTER_VERTICAL);
        rightPill.setPadding(dp(activity, 4), dp(activity, 3), dp(activity, 4), dp(activity, 3));
        GradientDrawable pillBg = new GradientDrawable();
        pillBg.setCornerRadius(dp(activity, 24));
        pillBg.setColor(Color.parseColor("#FFFFFF"));
        pillBg.setStroke(dp(activity, 1), Color.parseColor("#E2E8F0"));
        rightPill.setBackground(pillBg);

        TextView editBtn = new TextView(activity);
        editBtn.setText("✎");
        editBtn.setTextColor(Color.parseColor("#0F172A"));
        editBtn.setTextSize(17f);
        editBtn.setGravity(Gravity.CENTER);
        editBtn.setLayoutParams(new LinearLayout.LayoutParams(dp(activity, 36), dp(activity, 36)));
        editBtn.setOnClickListener(v -> {
            if (listener != null) listener.onNewChatClicked();
        });
        rightPill.addView(editBtn);

        TextView twoDotsBtn = new TextView(activity);
        twoDotsBtn.setText("••");
        twoDotsBtn.setTextColor(Color.parseColor("#0F172A"));
        twoDotsBtn.setTextSize(14f);
        twoDotsBtn.setTypeface(Typeface.DEFAULT_BOLD);
        twoDotsBtn.setGravity(Gravity.CENTER);
        twoDotsBtn.setLayoutParams(new LinearLayout.LayoutParams(dp(activity, 40), dp(activity, 36)));
        twoDotsBtn.setOnClickListener(v -> openSettingsFromTwoDots(activity, listener));
        rightPill.addView(twoDotsBtn);

        row.addView(rightPill);

        if (extraRightView != null) {
            row.addView(extraRightView);
        }

        return row;
    }

    public static void openSettingsFromTwoDots(Activity activity, TopBarListener listener) {
        if (activity == null || activity.isFinishing()) return;
        showSettingsSheet(activity, listener);
    }

    public static String getSystemPrompt(Context context) {
        if (context == null) return "";
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_SYSTEM_PROMPT, "");
    }

    public static String getModelId(Context context) {
        if (context == null) return DEFAULT_MODEL_ID;
        String m = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_MODEL_ID, DEFAULT_MODEL_ID);
        return TextUtils.isEmpty(m) ? DEFAULT_MODEL_ID : m.trim();
    }

    public static boolean isTtsEnabled(Context context) {
        if (context == null) return false;
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_TTS_ENABLED, true);
    }

    public static void initTts(Context context) {
        if (context == null || ttsEngine != null) return;
        Context appCtx = context.getApplicationContext();
        ttsReady = false;
        ttsEngine = new TextToSpeech(appCtx, status -> {
            ttsReady = (status == TextToSpeech.SUCCESS);
            if (ttsReady && !TextUtils.isEmpty(pendingSpeech)) {
                String msg = pendingSpeech;
                pendingSpeech = null;
                speakReply(appCtx, msg);
            }
        });
    }

    public static void speakReply(Context context, String text) {
        if (context == null || TextUtils.isEmpty(text)) return;
        String clean = text.replace("*", "").replace("#", "").trim();
        if (TextUtils.isEmpty(clean)) return;

        if (ttsEngine == null) {
            pendingSpeech = clean;
            initTts(context);
            return;
        }
        if (!ttsReady) {
            pendingSpeech = clean;
            return;
        }

        SharedPreferences prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        float rate = prefs.getFloat(KEY_TTS_RATE, 1.0f);
        float pitch = prefs.getFloat(KEY_TTS_PITCH, 1.0f);
        ttsEngine.setSpeechRate(rate);
        ttsEngine.setPitch(pitch);

        boolean hasUrdu = false;
        for (int i = 0; i < clean.length(); i++) {
            char c = clean.charAt(i);
            if ((c >= '\u0600' && c <= '\u06FF') || (c >= '\uFB50' && c <= '\uFDFF')) {
                hasUrdu = true;
                break;
            }
        }
        Locale target = hasUrdu ? new Locale("ur", "PK") : Locale.US;
        int res = ttsEngine.setLanguage(target);
        if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
            ttsEngine.setLanguage(Locale.getDefault());
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            ttsEngine.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "musa_reply");
        } else {
            ttsEngine.speak(clean, TextToSpeech.QUEUE_FLUSH, null);
        }
    }

    public static void stopSpeaking() {
        pendingSpeech = null;
        if (ttsEngine != null) {
            ttsEngine.stop();
        }
    }

    public static void releaseTts() {
        stopSpeaking();
        if (ttsEngine != null) {
            ttsEngine.shutdown();
            ttsEngine = null;
            ttsReady = false;
        }
    }

    public static void sendGeminiPromptAndSpeak(Context context,
                                                String userPrompt,
                                                DirectReplyCallback callback) {
        sendGeminiPrompt(context, userPrompt, new DirectReplyCallback() {
            @Override
            public void onSuccess(String replyText, int usedKeySlot) {
                if (isTtsEnabled(context)) {
                    speakReply(context, replyText);
                }
                if (callback != null) callback.onSuccess(replyText, usedKeySlot);
            }

            @Override
            public void onError(String errorMessage) {
                if (isTtsEnabled(context)) {
                    speakReply(context, "معذرت، سرور سے جواب نہیں مل سکا۔");
                }
                if (callback != null) callback.onError(errorMessage);
            }
        });
    }

    public static void flushOfflineQueue(Context context, DirectReplyCallback callback) {
        if (context == null) return;
        SharedPreferences prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String raw = prefs.getString(KEY_OFFLINE_QUEUE, "[]");
        try {
            JSONArray arr = new JSONArray(raw);
            if (arr.length() == 0) {
                Toast.makeText(context, "Queue khali hai", Toast.LENGTH_SHORT).show();
                return;
            }
            String nextPrompt = arr.getString(0);
            JSONArray remaining = new JSONArray();
            for (int i = 1; i < arr.length(); i++) remaining.put(arr.get(i));
            prefs.edit().putString(KEY_OFFLINE_QUEUE, remaining.toString()).apply();
            sendGeminiPromptAndSpeak(context, nextPrompt, callback);
        } catch (Exception e) {
            Toast.makeText(context, "Queue error", Toast.LENGTH_SHORT).show();
            if (callback != null) callback.onError("Queue error");
        }
    }

    private static void enqueueOfflinePrompt(SharedPreferences prefs, String prompt) {
        try {
            JSONArray arr = new JSONArray(prefs.getString(KEY_OFFLINE_QUEUE, "[]"));
            arr.put(prompt);
            prefs.edit().putString(KEY_OFFLINE_QUEUE, arr.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    public static String getActiveGeminiKey(Context context) {
        if (context == null) return "";
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        int start = clampSlot(prefs.getInt(KEY_ACTIVE_KEY_SLOT, 1));
        String[] keys = getOrderedKeys(prefs, start);
        for (String k : keys) {
            if (!TextUtils.isEmpty(k)) return k.trim();
        }
        return "";
    }

    private static int clampSlot(int slot) {
        return Math.max(1, Math.min(4, slot));
    }

    private static String[] getOrderedKeys(SharedPreferences prefs, int startSlot) {
        String[] raw = {
                prefs.getString(KEY_GEMINI_1, "").trim(),
                prefs.getString(KEY_GEMINI_2, "").trim(),
                prefs.getString(KEY_GEMINI_3, "").trim(),
                prefs.getString(KEY_GEMINI_4, "").trim()
        };
        String[] ordered = new String[4];
        int base = clampSlot(startSlot) - 1;
        for (int i = 0; i < 4; i++) {
            ordered[i] = raw[(base + i) % 4];
        }
        return ordered;
    }

    private static List<String> getCandidateModels(String primaryModel) {
        Set<String> models = new LinkedHashSet<>();
        if (!TextUtils.isEmpty(primaryModel)) models.add(primaryModel.trim());
        models.add("gemini-2.5-flash");
        models.add("gemini-2.0-flash");
        models.add("gemini-1.5-flash");
        return new ArrayList<>(models);
    }

    public static void sendGeminiPrompt(Context context,
                                        String userPrompt,
                                        DirectReplyCallback callback) {
        if (context == null) {
            if (callback != null) callback.onError("Context missing");
            return;
        }
        if (TextUtils.isEmpty(userPrompt) || TextUtils.isEmpty(userPrompt.trim())) {
            if (callback != null) callback.onError("Prompt empty");
            return;
        }

        Context appCtx = context.getApplicationContext();
        SharedPreferences prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String primaryModel = getModelId(appCtx);
        String proxyUrl = prefs.getString(KEY_PROXY_URL, "").trim();
        String systemPrompt = prefs.getString(KEY_SYSTEM_PROMPT, "").trim();
        int startSlot = clampSlot(prefs.getInt(KEY_ACTIVE_KEY_SLOT, 1));
        boolean autoRotate = prefs.getBoolean(KEY_AUTO_ROTATE, true);
        String[] keys = getOrderedKeys(prefs, startSlot);
        List<String> models = getCandidateModels(primaryModel);
        String cleanPrompt = userPrompt.trim();

        IO_POOL.execute(() -> {
            String lastError = "کوئی API کی سیٹ نہیں ہے۔ دو ڈاٹ میں کی ڈالیں۔";
            boolean triedFirstNonEmptyKey = false;
            for (String modelId : models) {
                for (int i = 0; i < keys.length; i++) {
                    String apiKey = keys[i];
                    if (TextUtils.isEmpty(apiKey)) continue;
                    if (!autoRotate && triedFirstNonEmptyKey) break;
                    triedFirstNonEmptyKey = true;
                    int actualSlot = ((startSlot - 1 + i) % 4) + 1;
                    try {
                        String reply = postUniversal(modelId, apiKey.trim(), proxyUrl, systemPrompt, cleanPrompt);
                        if (!TextUtils.isEmpty(reply)) {
                            String trimmed = reply.trim();
                            int ok = prefs.getInt(KEY_OK_COUNT, 0) + 1;
                            prefs.edit()
                                    .putInt(KEY_ACTIVE_KEY_SLOT, actualSlot)
                                    .putString(KEY_MODEL_ID, modelId)
                                    .putString(KEY_LAST_REPLY, trimmed)
                                    .putInt(KEY_OK_COUNT, ok)
                                    .apply();
                            final int usedSlot = actualSlot;
                            MAIN_HANDLER.post(() -> {
                                if (callback != null) callback.onSuccess(trimmed, usedSlot);
                            });
                            return;
                        }
                    } catch (Exception e) {
                        lastError = modelId + " / Slot #" + actualSlot + ": " + e.getMessage();
                        if (!autoRotate) break;
                    }
                }
                if (!autoRotate && triedFirstNonEmptyKey) break;
            }
            int fail = prefs.getInt(KEY_FAIL_COUNT, 0) + 1;
            prefs.edit().putInt(KEY_FAIL_COUNT, fail).apply();
            if (prefs.getBoolean(KEY_AUTO_LOG, true)) {
                enqueueOfflinePrompt(prefs, cleanPrompt);
            }
            final String err = lastError;
            MAIN_HANDLER.post(() -> {
                if (callback != null) callback.onError(err);
            });
        });
    }

    private static String postUniversal(String modelId,
                                        String apiKey,
                                        String proxyUrl,
                                        String systemPrompt,
                                        String userPrompt) throws Exception {
        boolean looksLikeBearer = apiKey.startsWith("sk-") || apiKey.startsWith("or-");
        String cleanProxy = TextUtils.isEmpty(proxyUrl)
                ? ""
                : (proxyUrl.endsWith("/") ? proxyUrl.substring(0, proxyUrl.length() - 1) : proxyUrl);

        if (looksLikeBearer && !TextUtils.isEmpty(cleanProxy)) {
            return postOpenAiCompatible(cleanProxy, modelId, apiKey, systemPrompt, userPrompt);
        }

        String endpoint;
        if (!TextUtils.isEmpty(cleanProxy)) {
            if (cleanProxy.contains(":generateContent")) {
                endpoint = cleanProxy;
            } else if (cleanProxy.endsWith("/v1beta")) {
                endpoint = cleanProxy + "/models/" + modelId + ":generateContent";
            } else {
                endpoint = cleanProxy + "/v1beta/models/" + modelId + ":generateContent";
            }
        } else {
            endpoint = "https://generativelanguage.googleapis.com/v1beta/models/"
                    + modelId + ":generateContent?key=" + apiKey;
        }

        JSONObject payload = new JSONObject();
        JSONArray contents = new JSONArray();
        JSONObject userTurn = new JSONObject();
        userTurn.put("role", "user");
        JSONArray parts = new JSONArray();
        parts.put(new JSONObject().put("text", userPrompt));
        userTurn.put("parts", parts);
        contents.put(userTurn);
        payload.put("contents", contents);

        if (!TextUtils.isEmpty(systemPrompt)) {
            JSONObject sysInstr = new JSONObject();
            JSONArray sysParts = new JSONArray();
            sysParts.put(new JSONObject().put("text", systemPrompt));
            sysInstr.put("parts", sysParts);
            payload.put("system_instruction", sysInstr);
        }

        HttpURLConnection conn = (HttpURLConnection) new URL(endpoint).openConnection();
        try {
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(20000);
            conn.setReadTimeout(45000);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
            if (!TextUtils.isEmpty(cleanProxy)) {
                conn.setRequestProperty("x-goog-api-key", apiKey);
            }

            byte[] body = payload.toString().getBytes(StandardCharsets.UTF_8);
            try (OutputStream os = conn.getOutputStream()) {
                os.write(body);
            }

            int code = conn.getResponseCode();
            String rawResp = readResponse(conn, code);

            if (code < 200 || code >= 300) {
                throw new Exception("HTTP " + code + " - " + rawResp);
            }

            JSONObject root = new JSONObject(rawResp);
            JSONArray candidates = root.optJSONArray("candidates");
            if (candidates == null || candidates.length() == 0) {
                throw new Exception("Empty candidates");
            }
            JSONObject content = candidates.getJSONObject(0).optJSONObject("content");
            JSONArray outParts = content != null ? content.optJSONArray("parts") : null;
            if (outParts == null || outParts.length() == 0) {
                throw new Exception("Empty parts");
            }
            return outParts.getJSONObject(0).optString("text", "");
        } finally {
            conn.disconnect();
        }
    }

    private static String postOpenAiCompatible(String cleanProxy,
                                               String modelId,
                                               String apiKey,
                                               String systemPrompt,
                                               String userPrompt) throws Exception {
        String endpoint = cleanProxy.endsWith("/chat/completions")
                ? cleanProxy
                : cleanProxy + "/chat/completions";

        JSONArray messages = new JSONArray();
        if (!TextUtils.isEmpty(systemPrompt)) {
            messages.put(new JSONObject().put("role", "system").put("content", systemPrompt));
        }
        messages.put(new JSONObject().put("role", "user").put("content", userPrompt));

        JSONObject payload = new JSONObject();
        payload.put("model", modelId);
        payload.put("messages", messages);

        HttpURLConnection conn = (HttpURLConnection) new URL(endpoint).openConnection();
        try {
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(20000);
            conn.setReadTimeout(45000);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
            conn.setRequestProperty("Authorization", "Bearer " + apiKey);

            byte[] body = payload.toString().getBytes(StandardCharsets.UTF_8);
            try (OutputStream os = conn.getOutputStream()) {
                os.write(body);
            }

            int code = conn.getResponseCode();
            String rawResp = readResponse(conn, code);

            if (code < 200 || code >= 300) {
                throw new Exception("HTTP " + code + " - " + rawResp);
            }

            JSONObject root = new JSONObject(rawResp);
            JSONArray choices = root.optJSONArray("choices");
            if (choices == null || choices.length() == 0) {
                throw new Exception("Empty choices");
            }
            JSONObject msg = choices.getJSONObject(0).optJSONObject("message");
            return msg != null ? msg.optString("content", "") : "";
        } finally {
            conn.disconnect();
        }
    }

    private static String readResponse(HttpURLConnection conn, int code) throws Exception {
        InputStream stream = (code >= 200 && code < 300) ? conn.getInputStream() : conn.getErrorStream();
        StringBuilder sb = new StringBuilder();
        if (stream != null) {
            try (BufferedReader br = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null) sb.append(line);
            }
        }
        return sb.toString();
    }

    private static String cycleMode(SharedPreferences prefs) {
        String current = prefs.getString(KEY_MODE, "Auto");
        String nextMode = "Auto".equals(current)
                ? "Voice Pro"
                : ("Voice Pro".equals(current) ? "Studio" : "Auto");
        prefs.edit().putString(KEY_MODE, nextMode).apply();
        return nextMode;
    }

    private static void enforceWelcomeTextOnly(View badge, String welcomeText) {
        if (badge == null) return;
        TextView titleTv = findBrandTitleView(badge);
        if (titleTv != null) {
            titleTv.setText(welcomeText);
            titleTv.setSingleLine(true);
            titleTv.setEllipsize(TextUtils.TruncateAt.END);
        }
    }

    private static TextView findBrandTitleView(View root) {
        if (root == null) return null;
        View tagged = root.findViewWithTag("musa_brand_title");
        if (tagged instanceof TextView) {
            return (TextView) tagged;
        }
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView found = findBrandTitleView(group.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }

    private static TextView makeCircleButton(Activity activity, String label) {
        TextView btn = new TextView(activity);
        btn.setText(label);
        btn.setTextColor(Color.parseColor("#0F172A"));
        btn.setTextSize(19f);
        btn.setTypeface(Typeface.DEFAULT_BOLD);
        btn.setGravity(Gravity.CENTER);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(Color.parseColor("#FFFFFF"));
        bg.setStroke(dp(activity, 1), Color.parseColor("#E2E8F0"));
        btn.setBackground(bg);
        btn.setLayoutParams(new LinearLayout.LayoutParams(dp(activity, 42), dp(activity, 42)));
        return btn;
    }

    public static void showSettingsSheet(Activity activity, TopBarListener listener) {
        initTts(activity);
        SharedPreferences prefs = activity.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        BottomSheetDialog dialog = new BottomSheetDialog(activity);

        ScrollView scroll = new ScrollView(activity);
        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(activity, 20), dp(activity, 18), dp(activity, 20), dp(activity, 28));
        box.setBackgroundColor(Color.parseColor("#0F172A"));

        TextView heading = new TextView(activity);
        heading.setText("App Musa Settings");
        heading.setTextColor(Color.parseColor("#FFD54F"));
        heading.setTextSize(20f);
        heading.setTypeface(Typeface.DEFAULT_BOLD);
        box.addView(heading);

        TextView subHeading = new TextView(activity);
        subHeading.setText("Numbered 1-26 • Universal key + TTS + Queue");
        subHeading.setTextColor(Color.parseColor("#94A3B8"));
        subHeading.setTextSize(13f);
        subHeading.setPadding(0, dp(activity, 4), 0, dp(activity, 14));
        box.addView(subHeading);

        LinearLayout statusCard = new LinearLayout(activity);
        statusCard.setOrientation(LinearLayout.VERTICAL);
        statusCard.setPadding(dp(activity, 14), dp(activity, 12), dp(activity, 14), dp(activity, 12));
        GradientDrawable statusBg = new GradientDrawable();
        statusBg.setCornerRadius(dp(activity, 14));
        statusBg.setColor(Color.parseColor("#1E293B"));
        statusBg.setStroke(dp(activity, 1), Color.parseColor("#E8C468"));
        statusCard.setBackground(statusBg);

        TextView liveTitle = new TextView(activity);
        liveTitle.setText("1. Live Engine (Tap to cycle mode)");
        liveTitle.setTextColor(Color.parseColor("#FFD54F"));
        liveTitle.setTextSize(15f);
        liveTitle.setTypeface(Typeface.DEFAULT_BOLD);
        statusCard.addView(liveTitle);

        TextView liveMeta = new TextView(activity);
        liveMeta.setText(buildLiveStatusText(prefs));
        liveMeta.setTextColor(Color.parseColor("#CBD5E1"));
        liveMeta.setTextSize(12f);
        liveMeta.setPadding(0, dp(activity, 4), 0, 0);
        statusCard.addView(liveMeta);

        statusCard.setOnClickListener(v -> {
            String nextMode = cycleMode(prefs);
            liveMeta.setText(buildLiveStatusText(prefs));
            if (listener != null) listener.onModeChanged(nextMode);
            Toast.makeText(activity, "Mode: " + nextMode, Toast.LENGTH_SHORT).show();
        });
        box.addView(statusCard);

        EditText modelInput = addLabeledLine(activity, box,
                "2. Active Model ID", "Any model key/ID (e.g. gemini-2.5-flash)",
                prefs.getString(KEY_MODEL_ID, DEFAULT_MODEL_ID));

        EditText key1 = addLabeledLine(activity, box,
                "3. API Key #1", "Primary model key",
                prefs.getString(KEY_GEMINI_1, ""));
        EditText key2 = addLabeledLine(activity, box,
                "4. API Key #2", "First fallback key",
                prefs.getString(KEY_GEMINI_2, ""));
        EditText key3 = addLabeledLine(activity, box,
                "5. API Key #3", "Secondary backup key",
                prefs.getString(KEY_GEMINI_3, ""));
        EditText key4 = addLabeledLine(activity, box,
                "6. API Key #4", "Reserve key",
                prefs.getString(KEY_GEMINI_4, ""));

        EditText proxyInput = addLabeledLine(activity, box,
                "7. Proxy / Endpoint URL", "Optional gateway or reverse proxy",
                prefs.getString(KEY_PROXY_URL, ""));

        Switch autoLogSwitch = addLabeledSwitchLine(activity, box,
                "8. Auto-Log", "Queue failed prompts & save logs",
                prefs.getBoolean(KEY_AUTO_LOG, true));
        Switch ttsSwitch = addLabeledSwitchLine(activity, box,
                "9. Auto Voice (TTS)", "Speak service replies aloud automatically",
                prefs.getBoolean(KEY_TTS_ENABLED, true));
        Switch autoRotateSwitch = addLabeledSwitchLine(activity, box,
                "10. Auto-Rotate Keys", "Try backup keys & models on error",
                prefs.getBoolean(KEY_AUTO_ROTATE, true));
        Switch overlayAutoSwitch = addLabeledSwitchLine(activity, box,
                "11. Overlay Auto-Start", "Enable floating overlay readiness",
                prefs.getBoolean(KEY_OVERLAY_AUTO, false));
        Switch compactUiSwitch = addLabeledSwitchLine(activity, box,
                "12. Compact Spacing", "Tighter padding for small screens",
                prefs.getBoolean(KEY_COMPACT_UI, false));

        addActionLine(activity, box,
                "13. Test Server & Speak", "Live reply + voice readout test", "Test", () -> {
                    prefs.edit()
                            .putString(KEY_MODEL_ID, modelInput.getText().toString().trim())
                            .putString(KEY_GEMINI_1, key1.getText().toString().trim())
                            .putString(KEY_GEMINI_2, key2.getText().toString().trim())
                            .putString(KEY_GEMINI_3, key3.getText().toString().trim())
                            .putString(KEY_GEMINI_4, key4.getText().toString().trim())
                            .putString(KEY_PROXY_URL, proxyInput.getText().toString().trim())
                            .putBoolean(KEY_TTS_ENABLED, ttsSwitch.isChecked())
                            .putBoolean(KEY_AUTO_ROTATE, autoRotateSwitch.isChecked())
                            .apply();
                    Toast.makeText(activity, "Testing server...", Toast.LENGTH_SHORT).show();
                    sendGeminiPromptAndSpeak(activity, "ایک جملے میں بتائیں کہ سروس آن لائن ہے۔",
                            new DirectReplyCallback() {
                                @Override
                                public void onSuccess(String replyText, int usedKeySlot) {
                                    liveMeta.setText(buildLiveStatusText(prefs));
                                    showInfoDialog(activity, "Connected (Slot #" + usedKeySlot + ")", replyText);
                                }

                                @Override
                                public void onError(String errorMessage) {
                                    liveMeta.setText(buildLiveStatusText(prefs));
                                    showInfoDialog(activity, "Server Error", errorMessage);
                                }
                            });
                });

        addActionLine(activity, box,
                "14. Rotate API Key Slot", "Cycle active fallback slot (1-4)", "Rotate", () -> {
                    int nextSlot = (clampSlot(prefs.getInt(KEY_ACTIVE_KEY_SLOT, 1)) % 4) + 1;
                    prefs.edit().putInt(KEY_ACTIVE_KEY_SLOT, nextSlot).apply();
                    liveMeta.setText(buildLiveStatusText(prefs));
                    Toast.makeText(activity, "Active slot: #" + nextSlot, Toast.LENGTH_SHORT).show();
                });

        addActionLine(activity, box,
                "15. Panel & Controls", "Inspect active state & copy summary", "Copy", () -> {
                    String summary = buildLiveStatusText(prefs);
                    copyToClipboard(activity, "App Musa Status", summary);
                    showPanelDialog(activity, prefs);
                    if (listener != null) listener.onOpenSection("panel");
                });

        addActionLine(activity, box,
                "16. Library & Notebooks", "View saved config snapshot", "Open", () -> {
                    String snapshot = "Prefs Store: " + PREFS_NAME
                            + "\nModel: " + getModelId(activity)
                            + "\nActive Mode: " + prefs.getString(KEY_MODE, "Auto")
                            + "\nSlot: #" + clampSlot(prefs.getInt(KEY_ACTIVE_KEY_SLOT, 1))
                            + "\nTTS Rate: " + prefs.getFloat(KEY_TTS_RATE, 1.0f);
                    showInfoDialog(activity, "Library & Notebooks", snapshot);
                    if (listener != null) listener.onOpenSection("library");
                });

        addActionLine(activity, box,
                "17. Sync & Audit Log", "Check key slots, endpoint & TTS", "Check", () -> {
                    showInfoDialog(activity, "Sync & Audit Log", buildLiveStatusText(prefs));
                    if (listener != null) listener.onOpenSection("audit_log");
                });

        addActionLine(activity, box,
                "18. Profile & Custom Prompt", "Edit saved system prompt", "Edit", () -> {
                    showPromptDialog(activity, prefs);
                    if (listener != null) listener.onOpenSection("profile");
                });

        addActionLine(activity, box,
                "19. Export / Import JSON", "Backup or restore config JSON", "JSON", () ->
                    showJsonDialog(activity, prefs, modelInput, key1, key2, key3, key4, proxyInput,
                            autoLogSwitch, ttsSwitch, autoRotateSwitch, overlayAutoSwitch, compactUiSwitch,
                            liveMeta, listener));

        addActionLine(activity, box,
                "20. Reset Defaults", "Clear keys, proxy & restore defaults", "Reset", () ->
                    new AlertDialog.Builder(activity)
                            .setTitle("Reset Settings")
                            .setMessage("Clear saved keys, proxy & custom prompt?")
                            .setPositiveButton("Reset", (d, w) -> {
                                stopSpeaking();
                                prefs.edit().clear().apply();
                                modelInput.setText(DEFAULT_MODEL_ID);
                                key1.setText("");
                                key2.setText("");
                                key3.setText("");
                                key4.setText("");
                                proxyInput.setText("");
                                autoLogSwitch.setChecked(true);
                                ttsSwitch.setChecked(true);
                                autoRotateSwitch.setChecked(true);
                                overlayAutoSwitch.setChecked(false);
                                compactUiSwitch.setChecked(false);
                                liveMeta.setText(buildLiveStatusText(prefs));
                                Toast.makeText(activity, "Defaults restored", Toast.LENGTH_SHORT).show();
                                if (listener != null) listener.onSettingsSaved();
                            })
                            .setNegativeButton("Cancel", null)
                            .show());

        addActionLine(activity, box,
                "21. TTS Voice Speed", "Cycle 0.8x / 1.0x / 1.25x speech rate", "Speed", () -> {
                    float cur = prefs.getFloat(KEY_TTS_RATE, 1.0f);
                    float next = cur < 0.9f ? 1.0f : (cur < 1.15f ? 1.25f : 0.8f);
                    prefs.edit().putFloat(KEY_TTS_RATE, next).apply();
                    speakReply(activity, "Voice speed " + next + "x");
                    Toast.makeText(activity, "TTS Speed: " + next + "x", Toast.LENGTH_SHORT).show();
                });

        addActionLine(activity, box,
                "22. Replay Last Reply", "Speak & copy last service answer", "Speak", () -> {
                    String last = prefs.getString(KEY_LAST_REPLY, "");
                    if (TextUtils.isEmpty(last)) {
                        Toast.makeText(activity, "Koi reply save nahi", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    copyToClipboard(activity, "Last Reply", last);
                    speakReply(activity, last);
                });

        addActionLine(activity, box,
                "23. Flush Offline Queue", "Send next queued prompt now", "Send", () ->
                    flushOfflineQueue(activity, new DirectReplyCallback() {
                        @Override
                        public void onSuccess(String replyText, int usedKeySlot) {
                            liveMeta.setText(buildLiveStatusText(prefs));
                            showInfoDialog(activity, "Queued Reply (Slot #" + usedKeySlot + ")", replyText);
                        }

                        @Override
                        public void onError(String errorMessage) {
                            liveMeta.setText(buildLiveStatusText(prefs));
                            Toast.makeText(activity, errorMessage, Toast.LENGTH_SHORT).show();
                        }
                    }));

        addActionLine(activity, box,
                "24. Usage & Stats", "View OK / Fail calls & queue count", "Stats", () -> {
                    int queueLen = 0;
                    try {
                        queueLen = new JSONArray(prefs.getString(KEY_OFFLINE_QUEUE, "[]")).length();
                    } catch (Exception ignored) {
                    }
                    String stats = "OK Calls: " + prefs.getInt(KEY_OK_COUNT, 0)
                            + "\nFail Calls: " + prefs.getInt(KEY_FAIL_COUNT, 0)
                            + "\nQueued Prompts: " + queueLen;
                    showInfoDialog(activity, "Usage & Stats", stats);
                });

        addActionLine(activity, box,
                "25. Clear Queue & Reply", "Keep keys; clear queue & cache", "Clear", () -> {
                    stopSpeaking();
                    prefs.edit()
                            .putString(KEY_OFFLINE_QUEUE, "[]")
                            .putString(KEY_LAST_REPLY, "")
                            .apply();
                    liveMeta.setText(buildLiveStatusText(prefs));
                    Toast.makeText(activity, "Queue & cache cleared", Toast.LENGTH_SHORT).show();
                });

        Button saveBtn = new Button(activity);
        saveBtn.setText("26. Save Settings");
        saveBtn.setTextColor(Color.parseColor("#0F172A"));
        saveBtn.setTypeface(Typeface.DEFAULT_BOLD);
        GradientDrawable saveBg = new GradientDrawable();
        saveBg.setCornerRadius(dp(activity, 16));
        saveBg.setColor(Color.parseColor("#FFD54F"));
        saveBtn.setBackground(saveBg);
        LinearLayout.LayoutParams saveLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        saveLp.setMargins(0, dp(activity, 20), 0, 0);
        saveBtn.setLayoutParams(saveLp);

        saveBtn.setOnClickListener(v -> {
            String chosenModel = modelInput.getText().toString().trim();
            if (TextUtils.isEmpty(chosenModel)) chosenModel = DEFAULT_MODEL_ID;
            prefs.edit()
                    .putString(KEY_MODEL_ID, chosenModel)
                    .putString(KEY_GEMINI_1, key1.getText().toString().trim())
                    .putString(KEY_GEMINI_2, key2.getText().toString().trim())
                    .putString(KEY_GEMINI_3, key3.getText().toString().trim())
                    .putString(KEY_GEMINI_4, key4.getText().toString().trim())
                    .putString(KEY_PROXY_URL, proxyInput.getText().toString().trim())
                    .putBoolean(KEY_AUTO_LOG, autoLogSwitch.isChecked())
                    .putBoolean(KEY_TTS_ENABLED, ttsSwitch.isChecked())
                    .putBoolean(KEY_AUTO_ROTATE, autoRotateSwitch.isChecked())
                    .putBoolean(KEY_OVERLAY_AUTO, overlayAutoSwitch.isChecked())
                    .putBoolean(KEY_COMPACT_UI, compactUiSwitch.isChecked())
                    .apply();
            liveMeta.setText(buildLiveStatusText(prefs));
            Toast.makeText(activity, "App Musa settings saved", Toast.LENGTH_SHORT).show();
            if (listener != null) listener.onSettingsSaved();
            dialog.dismiss();
        });
        box.addView(saveBtn);

        scroll.addView(box);
        dialog.setContentView(scroll);
        dialog.show();
    }

    private static void showJsonDialog(Activity activity,
                                       SharedPreferences prefs,
                                       EditText modelInput,
                                       EditText key1, EditText key2, EditText key3, EditText key4,
                                       EditText proxyInput,
                                       Switch autoLogSwitch, Switch ttsSwitch,
                                       Switch autoRotateSwitch,
                                       Switch overlayAutoSwitch, Switch compactUiSwitch,
                                       TextView liveMeta,
                                       TopBarListener listener) {
        JSONObject obj = new JSONObject();
        try {
            obj.put(KEY_MODE, prefs.getString(KEY_MODE, "Auto"));
            obj.put(KEY_ACTIVE_KEY_SLOT, clampSlot(prefs.getInt(KEY_ACTIVE_KEY_SLOT, 1)));
            obj.put(KEY_MODEL_ID, modelInput.getText().toString().trim());
            obj.put(KEY_GEMINI_1, key1.getText().toString().trim());
            obj.put(KEY_GEMINI_2, key2.getText().toString().trim());
            obj.put(KEY_GEMINI_3, key3.getText().toString().trim());
            obj.put(KEY_GEMINI_4, key4.getText().toString().trim());
            obj.put(KEY_PROXY_URL, proxyInput.getText().toString().trim());
            obj.put(KEY_AUTO_LOG, autoLogSwitch.isChecked());
            obj.put(KEY_TTS_ENABLED, ttsSwitch.isChecked());
            obj.put(KEY_AUTO_ROTATE, autoRotateSwitch.isChecked());
            obj.put(KEY_OVERLAY_AUTO, overlayAutoSwitch.isChecked());
            obj.put(KEY_COMPACT_UI, compactUiSwitch.isChecked());
            obj.put(KEY_SYSTEM_PROMPT, prefs.getString(KEY_SYSTEM_PROMPT, ""));
        } catch (Exception ignored) {
        }

        EditText jsonBox = new EditText(activity);
        jsonBox.setText(obj.toString());
        jsonBox.setMinLines(5);
        int pad = dp(activity, 14);
        jsonBox.setPadding(pad, pad, pad, pad);

        new AlertDialog.Builder(activity)
                .setTitle("Export / Import JSON")
                .setView(jsonBox)
                .setPositiveButton("Import", (d, w) -> {
                    try {
                        JSONObject in = new JSONObject(jsonBox.getText().toString().trim());
                        String importedModel = in.optString(KEY_MODEL_ID, DEFAULT_MODEL_ID);
                        if (TextUtils.isEmpty(importedModel)) importedModel = DEFAULT_MODEL_ID;
                        int importedSlot = clampSlot(in.optInt(KEY_ACTIVE_KEY_SLOT, 1));
                        modelInput.setText(importedModel);
                        key1.setText(in.optString(KEY_GEMINI_1, ""));
                        key2.setText(in.optString(KEY_GEMINI_2, ""));
                        key3.setText(in.optString(KEY_GEMINI_3, ""));
                        key4.setText(in.optString(KEY_GEMINI_4, ""));
                        proxyInput.setText(in.optString(KEY_PROXY_URL, ""));
                        autoLogSwitch.setChecked(in.optBoolean(KEY_AUTO_LOG, true));
                        ttsSwitch.setChecked(in.optBoolean(KEY_TTS_ENABLED, true));
                        autoRotateSwitch.setChecked(in.optBoolean(KEY_AUTO_ROTATE, true));
                        overlayAutoSwitch.setChecked(in.optBoolean(KEY_OVERLAY_AUTO, false));
                        compactUiSwitch.setChecked(in.optBoolean(KEY_COMPACT_UI, false));
                        prefs.edit()
                                .putString(KEY_MODE, in.optString(KEY_MODE, "Auto"))
                                .putInt(KEY_ACTIVE_KEY_SLOT, importedSlot)
                                .putString(KEY_MODEL_ID, importedModel)
                                .putString(KEY_GEMINI_1, in.optString(KEY_GEMINI_1, ""))
                                .putString(KEY_GEMINI_2, in.optString(KEY_GEMINI_2, ""))
                                .putString(KEY_GEMINI_3, in.optString(KEY_GEMINI_3, ""))
                                .putString(KEY_GEMINI_4, in.optString(KEY_GEMINI_4, ""))
                                .putString(KEY_PROXY_URL, in.optString(KEY_PROXY_URL, ""))
                                .putBoolean(KEY_AUTO_LOG, in.optBoolean(KEY_AUTO_LOG, true))
                                .putBoolean(KEY_TTS_ENABLED, in.optBoolean(KEY_TTS_ENABLED, true))
                                .putBoolean(KEY_AUTO_ROTATE, in.optBoolean(KEY_AUTO_ROTATE, true))
                                .putBoolean(KEY_OVERLAY_AUTO, in.optBoolean(KEY_OVERLAY_AUTO, false))
                                .putBoolean(KEY_COMPACT_UI, in.optBoolean(KEY_COMPACT_UI, false))
                                .putString(KEY_SYSTEM_PROMPT, in.optString(KEY_SYSTEM_PROMPT, ""))
                                .apply();
                        liveMeta.setText(buildLiveStatusText(prefs));
                        Toast.makeText(activity, "JSON imported", Toast.LENGTH_SHORT).show();
                        if (listener != null) listener.onSettingsSaved();
                    } catch (Exception e) {
                        Toast.makeText(activity, "Invalid JSON", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNeutralButton("Copy", (d, w) -> copyToClipboard(activity, "App Musa JSON", jsonBox.getText().toString()))
                .setNegativeButton("Close", null)
                .show();
    }

    private static String buildLiveStatusText(SharedPreferences prefs) {
        String mode = prefs.getString(KEY_MODE, "Auto");
        String model = prefs.getString(KEY_MODEL_ID, DEFAULT_MODEL_ID);
        if (TextUtils.isEmpty(model)) model = DEFAULT_MODEL_ID;
        int slot = clampSlot(prefs.getInt(KEY_ACTIVE_KEY_SLOT, 1));
        int configuredKeys = 0;
        if (!TextUtils.isEmpty(prefs.getString(KEY_GEMINI_1, ""))) configuredKeys++;
        if (!TextUtils.isEmpty(prefs.getString(KEY_GEMINI_2, ""))) configuredKeys++;
        if (!TextUtils.isEmpty(prefs.getString(KEY_GEMINI_3, ""))) configuredKeys++;
        if (!TextUtils.isEmpty(prefs.getString(KEY_GEMINI_4, ""))) configuredKeys++;
        int queueLen = 0;
        try {
            queueLen = new JSONArray(prefs.getString(KEY_OFFLINE_QUEUE, "[]")).length();
        } catch (Exception ignored) {
        }
        return "Mode: " + mode
                + " | Model: " + model
                + " | Slot: #" + slot
                + " | API: " + (configuredKeys > 0 ? configuredKeys + "/4 Ready" : "Missing")
                + " | Q: " + queueLen;
    }

    private static void copyToClipboard(Activity activity, String label, String text) {
        ClipboardManager cm = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText(label, text));
            Toast.makeText(activity, "Copied to clipboard", Toast.LENGTH_SHORT).show();
        }
    }

    private static void showPanelDialog(Activity activity, SharedPreferences prefs) {
        String summary = buildLiveStatusText(prefs);
        new AlertDialog.Builder(activity)
                .setTitle("Live Engine Panel")
                .setMessage(summary)
                .setPositiveButton("Copy Status", (d, w) -> copyToClipboard(activity, "App Musa Status", summary))
                .setNegativeButton("Close", null)
                .show();
    }

    private static void showPromptDialog(Activity activity, SharedPreferences prefs) {
        EditText input = new EditText(activity);
        input.setText(prefs.getString(KEY_SYSTEM_PROMPT, ""));
        input.setHint("Enter system prompt / persona rules");
        input.setMinLines(3);
        int pad = dp(activity, 14);
        input.setPadding(pad, pad, pad, pad);

        new AlertDialog.Builder(activity)
                .setTitle("Profile & Custom Prompt")
                .setView(input)
                .setPositiveButton("Save", (d, w) -> {
                    prefs.edit().putString(KEY_SYSTEM_PROMPT, input.getText().toString().trim()).apply();
                    Toast.makeText(activity, "Prompt saved", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private static void showInfoDialog(Activity activity, String title, String message) {
        new AlertDialog.Builder(activity)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton("OK", null)
                .show();
    }

    private static EditText addLabeledLine(Activity activity, LinearLayout parent,
                                         String label, String desc, String initial) {
        TextView lbl = new TextView(activity);
        lbl.setText(label);
        lbl.setTextColor(Color.parseColor("#F8FAFC"));
        lbl.setTextSize(14f);
        lbl.setTypeface(Typeface.DEFAULT_BOLD);
        lbl.setPadding(0, dp(activity, 10), 0, dp(activity, 2));
        parent.addView(lbl);

        TextView sub = new TextView(activity);
        sub.setText(desc);
        sub.setTextColor(Color.parseColor("#94A3B8"));
        sub.setTextSize(12f);
        sub.setPadding(0, 0, 0, dp(activity, 4));
        parent.addView(sub);

        EditText input = new EditText(activity);
        input.setText(initial);
        input.setHint(TextUtils.isEmpty(initial) ? "Enter " + label : null);
        input.setHintTextColor(Color.parseColor("#64748B"));
        input.setTextColor(Color.parseColor("#FFFFFF"));
        input.setTextSize(14f);
        input.setSingleLine(true);
        input.setPadding(dp(activity, 14), dp(activity, 11), dp(activity, 14), dp(activity, 11));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(activity, 12));
        bg.setColor(Color.parseColor("#1E293B"));
        bg.setStroke(dp(activity, 1), Color.parseColor("#334155"));
        input.setBackground(bg);
        parent.addView(input);
        return input;
    }

    private static Switch addLabeledSwitchLine(Activity activity, LinearLayout parent,
                                               String label, String desc, boolean checked) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(activity, 12), 0, dp(activity, 4));

        LinearLayout textCol = new LinearLayout(activity);
        textCol.setOrientation(LinearLayout.VERTICAL);
        textCol.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView lbl = new TextView(activity);
        lbl.setText(label);
        lbl.setTextColor(Color.parseColor("#F8FAFC"));
        lbl.setTextSize(14f);
        lbl.setTypeface(Typeface.DEFAULT_BOLD);
        textCol.addView(lbl);

        TextView sub = new TextView(activity);
        sub.setText(desc);
        sub.setTextColor(Color.parseColor("#94A3B8"));
        sub.setTextSize(12f);
        textCol.addView(sub);

        row.addView(textCol);

        Switch sw = new Switch(activity);
        sw.setChecked(checked);
        row.addView(sw);

        parent.addView(row);
        return sw;
    }

    private static void addActionLine(Activity activity, LinearLayout parent,
                                      String title, String desc, String badgeText, Runnable onClick) {
        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(activity, 14), dp(activity, 12), dp(activity, 14), dp(activity, 12));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(activity, 12));
        bg.setColor(Color.parseColor("#1E293B"));
        card.setBackground(bg);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(activity, 10), 0, 0);
        card.setLayoutParams(lp);

        LinearLayout textCol = new LinearLayout(activity);
        textCol.setOrientation(LinearLayout.VERTICAL);
        textCol.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView t = new TextView(activity);
        t.setText(title);
        t.setTextColor(Color.parseColor("#FFD54F"));
        t.setTextSize(15f);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        textCol.addView(t);

        TextView d = new TextView(activity);
        d.setText(desc);
        d.setTextColor(Color.parseColor("#94A3B8"));
        d.setTextSize(12f);
        textCol.addView(d);

        card.addView(textCol);

        TextView actionPill = new TextView(activity);
        actionPill.setText(badgeText);
        actionPill.setTextColor(Color.parseColor("#0F172A"));
        actionPill.setTextSize(12f);
        actionPill.setTypeface(Typeface.DEFAULT_BOLD);
        actionPill.setPadding(dp(activity, 10), dp(activity, 5), dp(activity, 10), dp(activity, 5));
        GradientDrawable pillBg = new GradientDrawable();
        pillBg.setCornerRadius(dp(activity, 10));
        pillBg.setColor(Color.parseColor("#FFD54F"));
        actionPill.setBackground(pillBg);
        card.addView(actionPill);

        card.setOnClickListener(v -> onClick.run());
        parent.addView(card);
    }

    private static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}

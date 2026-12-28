package com.vlogai.assistant;

import android.Manifest;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.speech.RecognizerIntent;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public class MainActivity extends AppCompatActivity implements TopBarSettingsHelper.TopBarListener {

    private static final int REQ_PERM = 101;
    private static final int REQ_SPEECH = 205;
    private static final int REQ_PICK_IMAGE = 301;
    private static final int REQ_PICK_VIDEO = 302;
    private static final int REQ_CAPTURE_IMAGE = 303;
    private static final int REQ_RECORD_AUDIO = 304;

    private static final String DEFAULT_CONFIG_URL = "";
    private static final String DEFAULT_BEARER_TOKEN = "";
    private static final String DEFAULT_MODEL = "gemini-2.5-flash";

    private static final String KEY_SYSTEM_PROMPT = "musa_system_prompt";
    private static final String KEY_DRAFT = "musa_draft_prompt";
    private static final String KEY_SCRATCHPAD = "musa_scratchpad";
    private static final String KEY_TTS_RATE = "musa_tts_rate";
    private static final String KEY_TTS_PITCH = "musa_tts_pitch";
    private static final String KEY_VOICE_PERSONA = "musa_voice_persona";
    private static final String KEY_REPLY_LANG_HINT = "musa_reply_lang_hint";
    private static final String KEY_TRAINING_META = "musa_training_meta_json";

    // Full-screen White + Soft Golden palette (no black)
    private static final int BG_WHITE = Color.parseColor("#FFFFFF");
    private static final int BG_GOLDEN_SOFT = Color.parseColor("#FBF5E6");
    private static final int BG_GOLDEN_CARD = Color.parseColor("#F3E3B3");
    private static final int GOLD_ACCENT = Color.parseColor("#B8860B");
    private static final int GOLD_BORDER = Color.parseColor("#D4AF37");
    private static final int TEXT_DARK = Color.parseColor("#1F1A11");
    private static final int TEXT_MUTED = Color.parseColor("#6E5D3B");

    private ScrollView chatScroll;
    private LinearLayout chatMessages;
    private TextView attachmentChip;
    private EditText promptInput;

    private Uri attachedUri;
    private String attachedType = "";

    private GeminiClient geminiClient;
    private AdminConfigClient adminClient;
    private AdminConfigClient.Config currentConfig;

    private TextToSpeech tts;
    private boolean ttsReady = false;
    private boolean ttsEnabled = true;
    private float ttsRate = 1.0f;
    private float ttsPitch = 1.0f;
    private String voicePersona = "normal"; // normal, girl, boy, elder
    private String replyLanguageHint = "Auto"; // Auto, Urdu, English
    private String lastSpokenLocaleTag = "ur-PK";

    private String activeProfile = "default";
    private String activeMode = "Auto";
    private String systemPrompt = "";
    private String scratchpad = "";
    private String lastRawPrompt = "";
    private String lastPrompt = "";
    private String lastReply = "";

    private final List<String> chatHistory = new ArrayList<>();
    private final List<String> bookmarks = new ArrayList<>();
    private final JSONArray trainingMeta = new JSONArray();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        SharedPreferences prefs = getSharedPreferences(TopBarSettingsHelper.PREFS_NAME, Context.MODE_PRIVATE);
        activeMode = prefs.getString(TopBarSettingsHelper.KEY_MODE, "Auto");
        ttsEnabled = prefs.getBoolean(TopBarSettingsHelper.KEY_TTS_ENABLED, true);
        voicePersona = prefs.getString(KEY_VOICE_PERSONA, "normal");
        replyLanguageHint = prefs.getString(KEY_REPLY_LANG_HINT, "Auto");
        ttsRate = prefs.getFloat(KEY_TTS_RATE, 1.0f);
        ttsPitch = prefs.getFloat(KEY_TTS_PITCH, 1.0f);
        systemPrompt = prefs.getString(KEY_SYSTEM_PROMPT, "");
        scratchpad = prefs.getString(KEY_SCRATCHPAD, "");
        loadTrainingMeta(prefs);

        adminClient = new AdminConfigClient();
        rebuildGeminiClientFromPrefs(null);
        initTts();

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(BG_WHITE);

        LinearLayout mainCol = new LinearLayout(this);
        mainCol.setOrientation(LinearLayout.VERTICAL);
        mainCol.setBackgroundColor(BG_WHITE);
        mainCol.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Top Bar with menu / settings trigger
        View topBar = TopBarSettingsHelper.buildTopBar(this, "App Musa", null, this);
        topBar.setBackgroundColor(BG_GOLDEN_SOFT);
        mainCol.addView(topBar);

        // Full-Screen Chat Flow
        chatScroll = new ScrollView(this);
        chatScroll.setFillViewport(true);
        chatScroll.setBackgroundColor(BG_WHITE);
        chatScroll.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        chatMessages = new LinearLayout(this);
        chatMessages.setOrientation(LinearLayout.VERTICAL);
        chatMessages.setBackgroundColor(BG_WHITE);
        chatMessages.setPadding(dp(14), dp(12), dp(14), dp(116));
        chatScroll.addView(chatMessages);

        mainCol.addView(chatScroll);
        root.addView(mainCol);

        // Floating Bottom Composer Dock (+, Mic, Send, Live)
        LinearLayout composerDock = new LinearLayout(this);
        composerDock.setOrientation(LinearLayout.VERTICAL);
        FrameLayout.LayoutParams dockLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        dockLp.setMargins(dp(12), dp(8), dp(12), dp(14));
        composerDock.setLayoutParams(dockLp);

        attachmentChip = new TextView(this);
        attachmentChip.setVisibility(View.GONE);
        attachmentChip.setTextColor(TEXT_DARK);
        attachmentChip.setTextSize(12f);
        attachmentChip.setPadding(dp(12), dp(6), dp(12), dp(6));
        GradientDrawable chipBg = new GradientDrawable();
        chipBg.setCornerRadius(dp(14));
        chipBg.setColor(BG_GOLDEN_CARD);
        chipBg.setStroke(dp(1), GOLD_BORDER);
        attachmentChip.setBackground(chipBg);
        attachmentChip.setOnClickListener(v -> clearAttachment());
        LinearLayout.LayoutParams chipLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        chipLp.setMargins(dp(4), 0, dp(4), dp(6));
        attachmentChip.setLayoutParams(chipLp);
        composerDock.addView(attachmentChip);

        LinearLayout pill = new LinearLayout(this);
        pill.setOrientation(LinearLayout.HORIZONTAL);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        pill.setPadding(dp(8), dp(6), dp(8), dp(6));
        GradientDrawable pillBg = new GradientDrawable();
        pillBg.setCornerRadius(dp(28));
        pillBg.setColor(BG_GOLDEN_SOFT);
        pillBg.setStroke(dp(1), GOLD_BORDER);
        pill.setBackground(pillBg);

        Button plusBtn = makeRoundBtn("+", BG_GOLDEN_CARD, TEXT_DARK);
        plusBtn.setOnClickListener(v -> showAttachmentDialog());
        pill.addView(plusBtn);

        promptInput = new EditText(this);
        promptInput.setHint("Ask App Musa...");
        promptInput.setTextColor(TEXT_DARK);
        promptInput.setHintTextColor(TEXT_MUTED);
        promptInput.setBackground(null);
        promptInput.setSingleLine(false);
        promptInput.setMaxLines(4);
        promptInput.setPadding(dp(10), dp(8), dp(8), dp(8));
        promptInput.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        String savedDraft = prefs.getString(KEY_DRAFT, "");
        if (!TextUtils.isEmpty(savedDraft)) {
            promptInput.setText(savedDraft);
            promptInput.setSelection(savedDraft.length());
        }
        promptInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override
            public void afterTextChanged(Editable s) {
                getSharedPreferences(TopBarSettingsHelper.PREFS_NAME, Context.MODE_PRIVATE)
                        .edit().putString(KEY_DRAFT, s.toString()).apply();
            }
        });
        pill.addView(promptInput);

        Button micBtn = makeRoundBtn("Mic", BG_GOLDEN_CARD, TEXT_DARK);
        micBtn.setOnClickListener(v -> startVoiceInput());
        pill.addView(micBtn);

        Button sendBtn = makeRoundBtn("Send", GOLD_ACCENT, BG_WHITE);
        sendBtn.setOnClickListener(v -> sendMessageFlow());
        pill.addView(sendBtn);

        Button liveBtn = makeRoundBtn("Live", BG_GOLDEN_CARD, GOLD_ACCENT);
        liveBtn.setOnClickListener(v -> toggleLiveVoice());
        pill.addView(liveBtn);

        composerDock.addView(pill);
        root.addView(composerDock);

        setContentView(root);
        requestBasicPermissions();
        loadCachedConfigOnStart();
    }

    private void showAttachmentDialog() {
        String[] options = {
                "Photo (Gallery)",
                "Video (Gallery)",
                "Camera Photo",
                "Record Audio"
        };
        new AlertDialog.Builder(this)
                .setTitle("Attach Media")
                .setItems(options, (d, which) -> {
                    if (which == 0) {
                        Intent intent = new Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI);
                        intent.setType("image/*");
                        startActivityForResult(Intent.createChooser(intent, "Select Photo"), REQ_PICK_IMAGE);
                    } else if (which == 1) {
                        Intent intent = new Intent(Intent.ACTION_PICK, MediaStore.Video.Media.EXTERNAL_CONTENT_URI);
                        intent.setType("video/*");
                        startActivityForResult(Intent.createChooser(intent, "Select Video"), REQ_PICK_VIDEO);
                    } else if (which == 2) {
                        Intent intent = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
                        try {
                            startActivityForResult(intent, REQ_CAPTURE_IMAGE);
                        } catch (Exception e) {
                            Toast.makeText(this, "Camera unavailable", Toast.LENGTH_SHORT).show();
                        }
                    } else {
                        Intent intent = new Intent(MediaStore.Audio.Media.RECORD_SOUND_ACTION);
                        try {
                            startActivityForResult(intent, REQ_RECORD_AUDIO);
                        } catch (Exception e) {
                            Toast.makeText(this, "Audio recorder unavailable", Toast.LENGTH_SHORT).show();
                        }
                    }
                })
                .show();
    }

    private String describeUri(Uri uri) {
        if (uri == null) return "none";
        String last = uri.getLastPathSegment();
        return TextUtils.isEmpty(last) ? uri.toString() : last;
    }

    private void loadTrainingMeta(SharedPreferences prefs) {
        String raw = prefs.getString(KEY_TRAINING_META, "[]");
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                trainingMeta.put(arr.getJSONObject(i));
            }
        } catch (Exception ignored) {
        }
    }

    private void saveTrainingMeta() {
        getSharedPreferences(TopBarSettingsHelper.PREFS_NAME, Context.MODE_PRIVATE)
                .edit().putString(KEY_TRAINING_META, trainingMeta.toString()).apply();
    }

    private Button makeRoundBtn(String text, int bgColor, int textColor) {
        Button btn = new Button(this);
        btn.setText(text);
        btn.setAllCaps(false);
        btn.setTextSize(12f);
        btn.setTextColor(textColor);
        btn.setMinWidth(0);
        btn.setMinimumWidth(0);
        btn.setMinHeight(0);
        btn.setMinimumHeight(0);
        btn.setPadding(dp(10), dp(8), dp(10), dp(8));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(20));
        bg.setColor(bgColor);
        bg.setStroke(dp(1), GOLD_BORDER);
        btn.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(dp(3), 0, dp(3), 0);
        btn.setLayoutParams(lp);
        return btn;
    }

    private void addBubble(String sender, String text, boolean isUser) {
        String entry = sender + ": " + text;
        chatHistory.add(entry);

        TextView bubble = new TextView(this);
        bubble.setText(entry);
        bubble.setTextColor(TEXT_DARK);
        bubble.setTextSize(14f);
        bubble.setPadding(dp(14), dp(10), dp(14), dp(10));

        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(16));
        bg.setColor(isUser ? BG_GOLDEN_CARD : BG_GOLDEN_SOFT);
        bg.setStroke(dp(1), GOLD_BORDER);
        bubble.setBackground(bg);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.gravity = isUser ? Gravity.END : Gravity.START;
        lp.setMargins(isUser ? dp(48) : 0, dp(5), isUser ? 0 : dp(48), dp(5));
        bubble.setLayoutParams(lp);

        bubble.setOnLongClickListener(v -> {
            showBubbleActions(text);
            return true;
        });

        chatMessages.addView(bubble);
        chatScroll.post(() -> chatScroll.fullScroll(View.FOCUS_DOWN));
    }

    private void showBubbleActions(String text) {
        String[] options = {
                "Copy text", "Speak aloud", "Share text",
                "Bookmark", "Save as Training Reply", "Use as prompt", "Stop voice"
        };
        new AlertDialog.Builder(this)
                .setTitle("Message options")
                .setItems(options, (d, which) -> {
                    if (which == 0) {
                        copyToClipboard(text);
                    } else if (which == 1) {
                        speakTextForLocale(text, detectLocaleFromText(text));
                    } else if (which == 2) {
                        shareText(text);
                    } else if (which == 3) {
                        bookmarks.add(text);
                        Toast.makeText(this, "Bookmarked (" + bookmarks.size() + ")", Toast.LENGTH_SHORT).show();
                    } else if (which == 4) {
                        persistTrainingPair(lastPrompt, text, "chat", 5, false);
                    } else if (which == 5) {
                        promptInput.setText(text);
                        promptInput.setSelection(text.length());
                    } else if (which == 6 && tts != null) {
                        tts.stop();
                    }
                })
                .show();
    }

    private void copyToClipboard(String text) {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("App Musa", text));
            Toast.makeText(this, "Copied", Toast.LENGTH_SHORT).show();
        }
    }

    private void shareText(String text) {
        if (TextUtils.isEmpty(text)) {
            Toast.makeText(this, "Share karne ke liye kuch nahi hai", Toast.LENGTH_SHORT).show();
            return;
        }
        Intent intent = new Intent(Intent.ACTION_SEND);
        intent.setType("text/plain");
        intent.putExtra(Intent.EXTRA_TEXT, text);
        startActivity(Intent.createChooser(intent, "Share via"));
    }

    private void setAttachment(Uri uri, String type) {
        if (uri == null) return;
        attachedUri = uri;
        attachedType = type;
        attachmentChip.setText("Attached [" + type + "] — tap to remove");
        attachmentChip.setVisibility(View.VISIBLE);
    }

    private void clearAttachment() {
        attachedUri = null;
        attachedType = "";
        attachmentChip.setText("");
        attachmentChip.setVisibility(View.GONE);
    }

    private void startVoiceInput() {
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        Locale target = "English".equalsIgnoreCase(replyLanguageHint) ? Locale.US : new Locale("ur", "PK");
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, target);
        intent.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false);
        try {
            startActivityForResult(intent, REQ_SPEECH);
        } catch (Exception e) {
            Toast.makeText(this, "Speech input unavailable", Toast.LENGTH_SHORT).show();
        }
    }

    private void toggleLiveVoice() {
        ttsEnabled = !ttsEnabled;
        SharedPreferences prefs = getSharedPreferences(TopBarSettingsHelper.PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit().putBoolean(TopBarSettingsHelper.KEY_TTS_ENABLED, ttsEnabled).apply();
        String msg = ttsEnabled ? "Voice reply ON" : "Voice reply OFF";
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
        if (ttsEnabled && !TextUtils.isEmpty(lastReply)) {
            speakTextForLocale(lastReply, detectLocaleFromText(lastReply));
        } else if (!ttsEnabled && tts != null) {
            tts.stop();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null) return;

        if (requestCode == REQ_SPEECH) {
            ArrayList<String> matches = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if (matches != null && !matches.isEmpty()) {
                String spoken = matches.get(0);
                lastSpokenLocaleTag = detectLocaleFromText(spoken).toLanguageTag();
                promptInput.setText(spoken);
                sendMessageFlow();
            }
            return;
        }

        Uri uri = data.getData();
        if (requestCode == REQ_PICK_IMAGE) {
            setAttachment(uri, "image");
        } else if (requestCode == REQ_PICK_VIDEO) {
            setAttachment(uri, "video");
        } else if (requestCode == REQ_CAPTURE_IMAGE) {
            setAttachment(uri != null ? uri : Uri.parse("camera://captured"), "camera");
        } else if (requestCode == REQ_RECORD_AUDIO) {
            setAttachment(uri != null ? uri : Uri.parse("audio://recorded"), "audio");
        }
    }

    private void sendMessageFlow() {
        String text = promptInput.getText().toString().trim();
        if (text.isEmpty() && attachedUri == null) {
            Toast.makeText(this, "Pehle prompt ya media attach karein", Toast.LENGTH_SHORT).show();
            return;
        }

        String displayUser = text;
        if (attachedUri != null) {
            displayUser = (TextUtils.isEmpty(text) ? "" : text + "\n")
                    + "[" + attachedType + ": " + describeUri(attachedUri) + "]";
        }
        lastPrompt = displayUser;
        addBubble("You", displayUser, true);
        promptInput.setText("");

        String baseQuery = TextUtils.isEmpty(text)
                ? "Analyze attached " + attachedType + ": " + attachedUri
                : (attachedUri != null ? text + " [Attached " + attachedType + ": " + attachedUri + "]" : text);

        lastRawPrompt = baseQuery;
        clearAttachment();
        dispatchGeminiQuery(baseQuery);
    }

    private void regenerateLastReply() {
        if (TextUtils.isEmpty(lastRawPrompt)) {
            Toast.makeText(this, "Regenerate ke liye koi prompt nahi hai", Toast.LENGTH_SHORT).show();
            return;
        }
        addBubble("System", "Regenerating...", false);
        dispatchGeminiQuery(lastRawPrompt);
    }

    private Locale detectLocaleFromText(String text) {
        if (TextUtils.isEmpty(text)) {
            return !TextUtils.isEmpty(lastSpokenLocaleTag)
                    ? Locale.forLanguageTag(lastSpokenLocaleTag)
                    : new Locale("ur", "PK");
        }
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if ((c >= 0x0600 && c <= 0x06FF) || (c >= 0x0750 && c <= 0x077F)) {
                return new Locale("ur", "PK");
            }
        }
        String lower = " " + text.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9\\s]", " ") + " ";
        String[] romanUrduCues = {
                " kya ", " hai ", " hain ", " kaise ", " kaisi ", " batao ", " karo ",
                " kyun ", " kyu ", " nahi ", " nahin ", " acha ", " achha ", " theek ",
                " shukriya ", " mera ", " meri ", " aap ", " tum ", " main ", " mein "
        };
        for (String cue : romanUrduCues) {
            if (lower.contains(cue)) {
                return new Locale("ur", "PK");
            }
        }
        return Locale.US;
    }

    private String buildLanguageInstruction(Locale targetLocale) {
        if ("English".equalsIgnoreCase(replyLanguageHint)) {
            return "Reply strictly in English.";
        }
        if ("Urdu".equalsIgnoreCase(replyLanguageHint)) {
            return "Reply strictly in Urdu.";
        }
        if (targetLocale != null && "ur".equalsIgnoreCase(targetLocale.getLanguage())) {
            return "Reply in the same language the user spoke (Urdu).";
        }
        return "Reply in the same language the user spoke (English).";
    }

    private void dispatchGeminiQuery(String baseQuery) {
        Locale detected = detectLocaleFromText(baseQuery);
        lastSpokenLocaleTag = detected.toLanguageTag();

        String langRule = buildLanguageInstruction(detected);
        StringBuilder finalQuery = new StringBuilder();
        finalQuery.append("[").append(langRule).append("]\n");
        if (!TextUtils.isEmpty(systemPrompt)) {
            finalQuery.append("[System instruction: ").append(systemPrompt).append("]\n");
        }
        finalQuery.append(baseQuery);

        rebuildGeminiClientFromPrefs(currentConfig != null ? currentConfig.proxyUrl : null);

        geminiClient.askGemini(finalQuery.toString(), new GeminiClient.ResponseCallback() {
            @Override
            public void onSuccess(String replyText) {
                runOnUiThread(() -> {
                    lastReply = replyText;
                    addBubble("Musa", replyText, false);
                    Locale replyLocale = detectLocaleFromText(replyText);
                    speakTextForLocale(replyText, replyLocale);
                });
            }

            @Override
            public void onError(String errorMessage) {
                runOnUiThread(() -> {
                    addBubble("Error", errorMessage, false);
                    speakTextForLocale(errorMessage, detected);
                });
            }
        });
    }

    private void rebuildGeminiClientFromPrefs(String overrideProxy) {
        SharedPreferences prefs = getSharedPreferences(TopBarSettingsHelper.PREFS_NAME, Context.MODE_PRIVATE);
        String apiKey = firstNonEmpty(
                prefs.getString(TopBarSettingsHelper.KEY_GEMINI_1, ""),
                prefs.getString(TopBarSettingsHelper.KEY_GEMINI_2, ""),
                prefs.getString(TopBarSettingsHelper.KEY_GEMINI_3, ""),
                prefs.getString(TopBarSettingsHelper.KEY_GEMINI_4, "")
        );
        String proxyUrl = (overrideProxy != null && !overrideProxy.trim().isEmpty())
                ? overrideProxy.trim()
                : prefs.getString(TopBarSettingsHelper.KEY_PROXY_URL, "").trim();

        if (geminiClient != null) geminiClient.shutdown();
        geminiClient = !proxyUrl.isEmpty()
                ? new GeminiClient(apiKey, DEFAULT_MODEL, proxyUrl)
                : new GeminiClient(apiKey);
    }

    private String firstNonEmpty(String... values) {
        if (values == null) return "";
        for (String v : values) {
            if (v != null && !v.trim().isEmpty()) return v.trim();
        }
        return "";
    }

    private void loadCachedConfigOnStart() {
        AdminConfigClient.Config cached = adminClient.loadLocalConfig(this);
        if (cached != null) {
            applyConfig(cached, false);
        }
        addBubble("Musa", "Ready (" + activeMode + " | voice: " + voicePersona + " | lang: " + replyLanguageHint + ").", false);
    }

    private void applyConfig(AdminConfigClient.Config config, boolean persistLocally) {
        currentConfig = config;
        activeProfile = config.activeProfile.isEmpty() ? "default" : config.activeProfile;
        SharedPreferences prefs = getSharedPreferences(TopBarSettingsHelper.PREFS_NAME, Context.MODE_PRIVATE);
        ttsEnabled = prefs.getBoolean(TopBarSettingsHelper.KEY_TTS_ENABLED, config.ttsEnabled);
        rebuildGeminiClientFromPrefs(config.proxyUrl);
        if (persistLocally) adminClient.saveLocalConfig(this, config);
    }

    private void syncAdminFlow() {
        if (DEFAULT_CONFIG_URL.trim().isEmpty()) {
            Toast.makeText(this, "DEFAULT_CONFIG_URL set nahi hai", Toast.LENGTH_SHORT).show();
            return;
        }
        adminClient.fetchConfig(DEFAULT_CONFIG_URL, DEFAULT_BEARER_TOKEN, new AdminConfigClient.ConfigCallback() {
            @Override
            public void onLoaded(AdminConfigClient.Config config) {
                runOnUiThread(() -> {
                    applyConfig(config, true);
                    addBubble("System", "Admin synced: " + activeProfile, false);
                    speakTextForLocale("Admin synced", Locale.US);
                });
            }

            @Override
            public void onError(String error) {
                runOnUiThread(() -> addBubble("System", "Sync error: " + error, false));
            }
        });
    }

    private void showSaveSampleDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(18), dp(12), dp(18), dp(6));

        EditText qInput = new EditText(this);
        qInput.setHint("Prompt");
        qInput.setText(promptInput.getText().toString().trim().isEmpty()
                ? lastPrompt : promptInput.getText().toString().trim());
        box.addView(qInput);

        EditText rInput = new EditText(this);
        rInput.setHint("Expected response");
        rInput.setText(lastReply);
        box.addView(rInput);

        EditText tagInput = new EditText(this);
        tagInput.setHint("Tag (e.g. urdu, code, faq)");
        tagInput.setText("general");
        box.addView(tagInput);

        EditText ratingInput = new EditText(this);
        ratingInput.setHint("Rating 1-5 (default 5)");
        ratingInput.setText("5");
        box.addView(ratingInput);

        new AlertDialog.Builder(this)
                .setTitle("Save Training Sample")
                .setView(box)
                .setPositiveButton("Save", (d, w) -> {
                    String q = qInput.getText().toString().trim();
                    String r = rInput.getText().toString().trim();
                    String tag = tagInput.getText().toString().trim();
                    if (TextUtils.isEmpty(tag)) tag = "general";
                    int rating = 5;
                    try {
                        rating = Math.max(1, Math.min(5, Integer.parseInt(ratingInput.getText().toString().trim())));
                    } catch (Exception ignored) {
                    }
                    if (q.isEmpty() && r.isEmpty()) {
                        Toast.makeText(this, "Prompt ya jawab zaroori hai", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    persistTrainingPair(q, r, tag, rating, true);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void persistTrainingPair(String q, String r, String tag, int rating, boolean checkDuplicate) {
        if (checkDuplicate && isDuplicatePrompt(q)) {
            new AlertDialog.Builder(this)
                    .setTitle("Duplicate detected")
                    .setMessage("Is prompt ka sample pehle se maujood hai. Phir bhi save karein?")
                    .setPositiveButton("Save anyway", (d, w) -> commitTrainingPair(q, r, tag, rating))
                    .setNegativeButton("Cancel", null)
                    .show();
            return;
        }
        commitTrainingPair(q, r, tag, rating);
    }

    private boolean isDuplicatePrompt(String q) {
        if (TextUtils.isEmpty(q)) return false;
        String norm = q.trim().toLowerCase(Locale.ROOT);
        for (int i = 0; i < trainingMeta.length(); i++) {
            JSONObject obj = trainingMeta.optJSONObject(i);
            if (obj != null && norm.equals(obj.optString("prompt", "").trim().toLowerCase(Locale.ROOT))) {
                return true;
            }
        }
        return false;
    }

    private void commitTrainingPair(String q, String r, String tag, int rating) {
        adminClient.addTrainingSample(activeProfile, q, r);
        AdminConfigClient.Config cfg = currentConfig != null
                ? currentConfig
                : new AdminConfigClient.Config("", ttsEnabled, activeProfile, "", "", adminClient.getTrainingSamples());
        adminClient.saveLocalConfig(this, cfg);

        try {
            JSONObject meta = new JSONObject();
            meta.put("profile", activeProfile);
            meta.put("tag", tag);
            meta.put("rating", rating);
            meta.put("prompt", q);
            meta.put("response", r);
            meta.put("ts", System.currentTimeMillis());
            trainingMeta.put(meta);
            saveTrainingMeta();
        } catch (Exception ignored) {
        }
        Toast.makeText(this, "Sample saved [" + tag + " | " + rating + "/5]", Toast.LENGTH_SHORT).show();
    }

    private void showTrainingStatsDialog() {
        Map<String, Integer> tagCounts = new HashMap<>();
        int sumRating = 0;
        int ratedCount = 0;
        for (int i = 0; i < trainingMeta.length(); i++) {
            JSONObject obj = trainingMeta.optJSONObject(i);
            if (obj == null) continue;
            String tag = obj.optString("tag", "general");
            tagCounts.put(tag, tagCounts.getOrDefault(tag, 0) + 1);
            sumRating += obj.optInt("rating", 5);
            ratedCount++;
        }
        float avg = ratedCount == 0 ? 0f : (sumRating / (float) ratedCount);
        StringBuilder sb = new StringBuilder();
        sb.append("Profile: ").append(activeProfile)
                .append("\nTotal Samples: ").append(adminClient.getTrainingSamples().size())
                .append("\nAvg Rating: ").append(String.format(Locale.US, "%.1f / 5.0", avg))
                .append("\nTags:");
        if (tagCounts.isEmpty()) {
            sb.append(" none");
        } else {
            for (Map.Entry<String, Integer> e : tagCounts.entrySet()) {
                sb.append("\n  - ").append(e.getKey()).append(": ").append(e.getValue());
            }
        }
        new AlertDialog.Builder(this)
                .setTitle("Training Stats")
                .setMessage(sb.toString())
                .setPositiveButton("Export Filtered", (d, w) -> showExportFilteredDialog())
                .setNegativeButton("Close", null)
                .show();
    }

    private void showExportFilteredDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(18), dp(12), dp(18), dp(6));

        EditText tagInput = new EditText(this);
        tagInput.setHint("Tag filter (leave empty for all)");
        box.addView(tagInput);

        EditText minRatingInput = new EditText(this);
        minRatingInput.setHint("Min rating 1-5 (default 1)");
        minRatingInput.setText("1");
        box.addView(minRatingInput);

        new AlertDialog.Builder(this)
                .setTitle("Export Filtered JSONL")
                .setView(box)
                .setPositiveButton("Export", (d, w) -> {
                    String tagFilter = tagInput.getText().toString().trim().toLowerCase(Locale.ROOT);
                    int minRating = 1;
                    try {
                        minRating = Math.max(1, Math.min(5, Integer.parseInt(minRatingInput.getText().toString().trim())));
                    } catch (Exception ignored) {
                    }
                    exportFilteredJsonl(tagFilter, minRating);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void exportFilteredJsonl(String tagFilter, int minRating) {
        StringBuilder out = new StringBuilder();
        int count = 0;
        for (int i = 0; i < trainingMeta.length(); i++) {
            JSONObject obj = trainingMeta.optJSONObject(i);
            if (obj == null) continue;
            String tag = obj.optString("tag", "general").toLowerCase(Locale.ROOT);
            int rating = obj.optInt("rating", 5);
            if (!TextUtils.isEmpty(tagFilter) && !tag.contains(tagFilter)) continue;
            if (rating < minRating) continue;

            JSONObject row = new JSONObject();
            try {
                row.put("profile", obj.optString("profile", activeProfile));
                row.put("tag", obj.optString("tag", "general"));
                row.put("rating", rating);
                row.put("prompt", obj.optString("prompt", ""));
                row.put("response", obj.optString("response", ""));
                out.append(row.toString()).append("\n");
                count++;
            } catch (Exception ignored) {
            }
        }
        if (count == 0) {
            Toast.makeText(this, "Filter ke mutabiq koi sample nahi mila", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            File dir = new File(getExternalFilesDir(null), "datasets");
            if (!dir.exists() && !dir.mkdirs()) dir = getFilesDir();
            String suffix = TextUtils.isEmpty(tagFilter) ? "rated" : tagFilter;
            File outFile = new File(dir, "training_" + activeProfile + "_" + suffix + ".jsonl");
            try (FileOutputStream fos = new FileOutputStream(outFile)) {
                fos.write(out.toString().getBytes(StandardCharsets.UTF_8));
            }
            Toast.makeText(this, "Exported " + count + " rows: " + outFile.getName(), Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Toast.makeText(this, "Export error: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void showJsonlPreviewDialog() {
        String jsonl = adminClient.exportJsonl(adminClient.getTrainingSamples());
        String preview = TextUtils.isEmpty(jsonl) ? "Koi sample nahi hai." : jsonl;
        new AlertDialog.Builder(this)
                .setTitle("JSONL Preview (" + adminClient.getTrainingSamples().size() + ")")
                .setMessage(preview)
                .setPositiveButton("Export JSONL", (d, w) -> exportJsonlFlow())
                .setNeutralButton("Clear Meta", (d, w) -> {
                    while (trainingMeta.length() > 0) trainingMeta.remove(0);
                    saveTrainingMeta();
                    Toast.makeText(this, "Training metadata cleared", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Close", null)
                .show();
    }

    private void exportJsonlFlow() {
        String jsonl = adminClient.exportJsonl(adminClient.getTrainingSamples());
        if (jsonl.isEmpty()) {
            Toast.makeText(this, "Koi sample nahi hai", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            File dir = new File(getExternalFilesDir(null), "datasets");
            if (!dir.exists() && !dir.mkdirs()) dir = getFilesDir();
            File outFile = new File(dir, "training_" + activeProfile + ".jsonl");
            try (FileOutputStream fos = new FileOutputStream(outFile)) {
                fos.write(jsonl.getBytes(StandardCharsets.UTF_8));
            }
            Toast.makeText(this, "Exported: " + outFile.getName(), Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Toast.makeText(this, "Export error: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void exportChatTxtFlow() {
        if (chatHistory.isEmpty()) {
            Toast.makeText(this, "Chat empty hai", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            File dir = new File(getExternalFilesDir(null), "chats");
            if (!dir.exists() && !dir.mkdirs()) dir = getFilesDir();
            String stamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
            File outFile = new File(dir, "musa_chat_" + stamp + ".txt");
            String content = TextUtils.join("\n\n", chatHistory);
            try (FileOutputStream fos = new FileOutputStream(outFile)) {
                fos.write(content.getBytes(StandardCharsets.UTF_8));
            }
            Toast.makeText(this, "Saved: " + outFile.getName(), Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Toast.makeText(this, "Save error: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void showBookmarksDialog() {
        String msg = bookmarks.isEmpty() ? "Koi bookmark nahi hai." : TextUtils.join("\n\n---\n\n", bookmarks);
        new AlertDialog.Builder(this)
                .setTitle("Bookmarks (" + bookmarks.size() + ")")
                .setMessage(msg)
                .setPositiveButton("Share All", (d, w) -> {
                    if (!bookmarks.isEmpty()) shareText(TextUtils.join("\n\n---\n\n", bookmarks));
                })
                .setNeutralButton("Clear", (d, w) -> {
                    bookmarks.clear();
                    Toast.makeText(this, "Bookmarks cleared", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Close", null)
                .show();
    }

    private void showScratchpadDialog() {
        EditText input = new EditText(this);
        input.setHint("Notes, snippets, reminders...");
        input.setText(scratchpad);
        input.setMinLines(5);
        new AlertDialog.Builder(this)
                .setTitle("Scratchpad")
                .setView(input)
                .setPositiveButton("Save", (d, w) -> {
                    scratchpad = input.getText().toString();
                    getSharedPreferences(TopBarSettingsHelper.PREFS_NAME, Context.MODE_PRIVATE)
                            .edit().putString(KEY_SCRATCHPAD, scratchpad).apply();
                    Toast.makeText(this, "Scratchpad saved", Toast.LENGTH_SHORT).show();
                })
                .setNeutralButton("Send to Prompt", (d, w) -> {
                    String s = input.getText().toString().trim();
                    if (!TextUtils.isEmpty(s)) {
                        promptInput.setText(s);
                        promptInput.setSelection(s.length());
                    }
                })
                .setNegativeButton("Close", null)
                .show();
    }

    private void showLanguageModeDialog() {
        String[] langs = {"Auto (جیسے بولیں ویسے جواب)", "Urdu (صرف اردو)", "English (English only)"};
        new AlertDialog.Builder(this)
                .setTitle("Reply Language")
                .setItems(langs, (d, which) -> {
                    if (which == 0) replyLanguageHint = "Auto";
                    else if (which == 1) replyLanguageHint = "Urdu";
                    else replyLanguageHint = "English";
                    getSharedPreferences(TopBarSettingsHelper.PREFS_NAME, Context.MODE_PRIVATE)
                            .edit().putString(KEY_REPLY_LANG_HINT, replyLanguageHint).apply();
                    Toast.makeText(this, "Language: " + replyLanguageHint, Toast.LENGTH_SHORT).show();
                })
                .show();
    }

    private void showVoiceCharacterDialog() {
        String[] personas = {
                "Normal (متوازن آواز)",
                "Girl (لڑکی کی آواز)",
                "Boy (لڑکے کی آواز)",
                "Elder / Old (بزرگ / بوڑھے کی آواز)"
        };
        new AlertDialog.Builder(this)
                .setTitle("Voice Character")
                .setItems(personas, (d, which) -> {
                    if (which == 0) {
                        voicePersona = "normal";
                        ttsPitch = 1.0f;
                        ttsRate = 1.0f;
                    } else if (which == 1) {
                        voicePersona = "girl";
                        ttsPitch = 1.30f;
                        ttsRate = 1.03f;
                    } else if (which == 2) {
                        voicePersona = "boy";
                        ttsPitch = 0.90f;
                        ttsRate = 1.02f;
                    } else {
                        voicePersona = "elder";
                        ttsPitch = 0.72f;
                        ttsRate = 0.82f;
                    }
                    applyVoicePersonaToTts();
                    getSharedPreferences(TopBarSettingsHelper.PREFS_NAME, Context.MODE_PRIVATE)
                            .edit()
                            .putString(KEY_VOICE_PERSONA, voicePersona)
                            .putFloat(KEY_TTS_PITCH, ttsPitch)
                            .putFloat(KEY_TTS_RATE, ttsRate)
                            .apply();
                    speakTextForLocale("Assalam o Alaikum, ab main " + voicePersona + " voice mein bol raha hoon.", new Locale("ur", "PK"));
                })
                .show();
    }

    private void applyVoicePersonaToTts() {
        if (tts == null || !ttsReady) return;
        tts.setPitch(ttsPitch);
        tts.setSpeechRate(ttsRate);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            Set<Voice> voices = tts.getVoices();
            if (voices != null && !voices.isEmpty()) {
                Voice best = null;
                for (Voice v : voices) {
                    if (v.getLocale() == null) continue;
                    String lang = v.getLocale().getLanguage().toLowerCase(Locale.ROOT);
                    if (!lang.equals("en") && !lang.equals("ur")) continue;
                    String name = v.getName().toLowerCase(Locale.ROOT);
                    if ("girl".equals(voicePersona) && (name.contains("female") || name.contains("f0") || name.contains("sfg") || name.contains("ena"))) {
                        best = v;
                        break;
                    } else if ("boy".equals(voicePersona) && (name.contains("male") || name.contains("m0") || name.contains("bdl") || name.contains("rms"))) {
                        best = v;
                        break;
                    } else if ("elder".equals(voicePersona) && (name.contains("male") || name.contains("old") || name.contains("deep"))) {
                        best = v;
                        break;
                    }
                }
                if (best != null) {
                    tts.setVoice(best);
                }
            }
        }
    }

    private void showVoiceTuningDialog() {
        String[] presets = {
                "Normal (1.0x)",
                "Fast (1.25x)",
                "Calm / Slow (0.85x)",
                "Clear High Pitch (1.15x)"
        };
        new AlertDialog.Builder(this)
                .setTitle("Voice Tuning")
                .setItems(presets, (d, which) -> {
                    if (which == 0) { ttsRate = 1.0f; ttsPitch = 1.0f; }
                    else if (which == 1) { ttsRate = 1.25f; ttsPitch = 1.0f; }
                    else if (which == 2) { ttsRate = 0.85f; ttsPitch = 0.95f; }
                    else { ttsRate = 1.05f; ttsPitch = 1.15f; }
                    if (tts != null) {
                        tts.setSpeechRate(ttsRate);
                        tts.setPitch(ttsPitch);
                    }
                    getSharedPreferences(TopBarSettingsHelper.PREFS_NAME, Context.MODE_PRIVATE)
                            .edit()
                            .putFloat(KEY_TTS_RATE, ttsRate)
                            .putFloat(KEY_TTS_PITCH, ttsPitch)
                            .apply();
                    Toast.makeText(this, "Voice updated: " + presets[which], Toast.LENGTH_SHORT).show();
                })
                .show();
    }

    private void showSearchChatDialog() {
        EditText input = new EditText(this);
        input.setHint("Search keyword...");
        new AlertDialog.Builder(this)
                .setTitle("Search in Chat")
                .setView(input)
                .setPositiveButton("Find", (d, w) -> {
                    String q = input.getText().toString().trim().toLowerCase(Locale.ROOT);
                    if (q.isEmpty()) return;
                    List<String> hits = new ArrayList<>();
                    for (String line : chatHistory) {
                        if (line.toLowerCase(Locale.ROOT).contains(q)) hits.add(line);
                    }
                    String msg = hits.isEmpty() ? "Koi match nahi mila." : TextUtils.join("\n\n---\n\n", hits);
                    new AlertDialog.Builder(this)
                            .setTitle("Matches (" + hits.size() + ")")
                            .setMessage(msg)
                            .setPositiveButton("OK", null)
                            .show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showSystemPromptDialog() {
        EditText input = new EditText(this);
        input.setHint("e.g. Reply concisely in Urdu / Roman Urdu");
        input.setText(systemPrompt);
        new AlertDialog.Builder(this)
                .setTitle("System Prompt")
                .setView(input)
                .setPositiveButton("Save", (d, w) -> {
                    systemPrompt = input.getText().toString().trim();
                    getSharedPreferences(TopBarSettingsHelper.PREFS_NAME, Context.MODE_PRIVATE)
                            .edit().putString(KEY_SYSTEM_PROMPT, systemPrompt).apply();
                    Toast.makeText(this, "System prompt updated", Toast.LENGTH_SHORT).show();
                })
                .setNeutralButton("Clear", (d, w) -> {
                    systemPrompt = "";
                    getSharedPreferences(TopBarSettingsHelper.PREFS_NAME, Context.MODE_PRIVATE)
                            .edit().remove(KEY_SYSTEM_PROMPT).apply();
                    Toast.makeText(this, "System prompt cleared", Toast.LENGTH_SHORT).show();
                })
                .show();
    }

    private void showQuickPromptsDialog() {
        String[] presets = {
                "Summarize this in short Urdu",
                "Explain clearly with practical steps",
                "Review code and find bugs",
                "Translate to natural Roman Urdu",
                "Give 3 practical options"
        };
        new AlertDialog.Builder(this)
                .setTitle("Quick Prompts")
                .setItems(presets, (d, which) -> {
                    promptInput.setText(presets[which]);
                    promptInput.setSelection(presets[which].length());
                })
                .show();
    }

    private void showSessionStatsDialog() {
        SharedPreferences prefs = getSharedPreferences(TopBarSettingsHelper.PREFS_NAME, Context.MODE_PRIVATE);
        String proxy = prefs.getString(TopBarSettingsHelper.KEY_PROXY_URL, "");
        String info = "Profile: " + activeProfile
                + "\nMode: " + activeMode
                + "\nLanguage: " + replyLanguageHint
                + "\nVoice Persona: " + voicePersona
                + "\nTTS: " + (ttsEnabled ? "ON" : "OFF") + " (" + ttsRate + "x, pitch " + ttsPitch + ")"
                + "\nMessages: " + chatHistory.size()
                + "\nBookmarks: " + bookmarks.size()
                + "\nSamples: " + adminClient.getTrainingSamples().size()
                + "\nProxy: " + (TextUtils.isEmpty(proxy) ? "Direct/Default" : proxy)
                + "\nSystem Prompt: " + (TextUtils.isEmpty(systemPrompt) ? "None" : "Active");
        new AlertDialog.Builder(this)
                .setTitle("Session Info")
                .setMessage(info)
                .setPositiveButton("Regenerate Last", (d, w) -> regenerateLastReply())
                .setNeutralButton("Share Chat", (d, w) -> shareText(TextUtils.join("\n\n", chatHistory)))
                .setNegativeButton("Close", null)
                .show();
    }

    private void startServiceFlow() {
        startService(new Intent(this, ScreenHelperService.class));
        Toast.makeText(this, "ScreenHelperService started", Toast.LENGTH_SHORT).show();
        speakTextForLocale("ScreenHelperService started", Locale.US);
    }

    private void initTts() {
        tts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) {
                int res = tts.setLanguage(new Locale("ur", "PK"));
                if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                    tts.setLanguage(Locale.getDefault());
                }
                ttsReady = true;
                applyVoicePersonaToTts();
            }
        });
    }

    private void speakTextForLocale(String text, Locale locale) {
        if (!ttsEnabled || !ttsReady || tts == null || TextUtils.isEmpty(text)) return;
        Locale target = locale != null ? locale : new Locale("ur", "PK");
        int res = tts.setLanguage(target);
        if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
            if ("ur".equalsIgnoreCase(target.getLanguage())) {
                int fallback = tts.setLanguage(new Locale("hi", "IN"));
                if (fallback == TextToSpeech.LANG_MISSING_DATA || fallback == TextToSpeech.LANG_NOT_SUPPORTED) {
                    tts.setLanguage(Locale.getDefault());
                }
            } else {
                tts.setLanguage(Locale.getDefault());
            }
        }
        applyVoicePersonaToTts();
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "vlog_ai_reply");
    }

    private void requestBasicPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_PERM);
            }
        }
    }

    @Override
    public void onMenuClicked() {
        TopBarSettingsHelper.showSettingsSheet(this, this);
    }

    @Override
    public void onNewChatClicked() {
        chatMessages.removeAllViews();
        chatHistory.clear();
        clearAttachment();
        lastRawPrompt = "";
        lastPrompt = "";
        lastReply = "";
        if (tts != null) tts.stop();
        addBubble("Musa", "New chat started.", false);
    }

    @Override
    public void onModeChanged(String mode) {
        activeMode = mode;
        Toast.makeText(this, "Mode: " + mode, Toast.LENGTH_SHORT).show();
    }

    @Override
    public void onSettingsSaved() {
        SharedPreferences prefs = getSharedPreferences(TopBarSettingsHelper.PREFS_NAME, Context.MODE_PRIVATE);
        ttsEnabled = prefs.getBoolean(TopBarSettingsHelper.KEY_TTS_ENABLED, ttsEnabled);
        rebuildGeminiClientFromPrefs(currentConfig != null ? currentConfig.proxyUrl : null);
        Toast.makeText(this, "Settings saved", Toast.LENGTH_SHORT).show();
    }

    @Override
    public void onOpenSection(String sectionKey) {
        if ("library".equals(sectionKey)) {
            String[] items = {
                    "Save Sample (Tag & Rating)",
                    "Quick Pair Last Turn",
                    "Training Stats",
                    "Export Filtered JSONL",
                    "Preview JSONL",
                    "Export JSONL",
                    "Export Chat TXT",
                    "Bookmarks",
                    "Scratchpad"
            };
            new AlertDialog.Builder(this)
                    .setTitle("Training & Library")
                    .setItems(items, (d, which) -> {
                        if (which == 0) showSaveSampleDialog();
                        else if (which == 1) persistTrainingPair(lastPrompt, lastReply, "quick_pair", 5, true);
                        else if (which == 2) showTrainingStatsDialog();
                        else if (which == 3) showExportFilteredDialog();
                        else if (which == 4) showJsonlPreviewDialog();
                        else if (which == 5) exportJsonlFlow();
                        else if (which == 6) exportChatTxtFlow();
                        else if (which == 7) showBookmarksDialog();
                        else showScratchpadDialog();
                    })
                    .show();
        } else if ("audit_log".equals(sectionKey)) {
            String[] items = {"Search Chat", "Quick Prompts", "Regenerate Last", "Sync Admin", "ScreenHelper"};
            new AlertDialog.Builder(this)
                    .setTitle("Sync & Extras")
                    .setItems(items, (d, which) -> {
                        if (which == 0) showSearchChatDialog();
                        else if (which == 1) showQuickPromptsDialog();
                        else if (which == 2) regenerateLastReply();
                        else if (which == 3) syncAdminFlow();
                        else startServiceFlow();
                    })
                    .show();
        } else {
            String[] items = {
                    "Reply Language (Auto/Urdu/EN)",
                    "Voice Character (Girl/Boy/Elder)",
                    "System Prompt",
                    "Voice Tuning",
                    "Session Info",
                    "Share Chat"
            };
            new AlertDialog.Builder(this)
                    .setTitle("Profile & Voice")
                    .setItems(items, (d, which) -> {
                        if (which == 0) showLanguageModeDialog();
                        else if (which == 1) showVoiceCharacterDialog();
                        else if (which == 2) showSystemPromptDialog();
                        else if (which == 3) showVoiceTuningDialog();
                        else if (which == 4) showSessionStatsDialog();
                        else shareText(TextUtils.join("\n\n", chatHistory));
                    })
                    .show();
        }
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (geminiClient != null) geminiClient.shutdown();
        if (adminClient != null) adminClient.shutdown();
        if (tts != null) {
            tts.stop();
            tts.shutdown();
        }
    }
}

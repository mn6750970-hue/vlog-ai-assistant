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
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.speech.RecognizerIntent;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import org.json.JSONArray;
import org.json.JSONObject;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity implements TopBarSettingsHelper.TopBarListener {

    private static final int REQ_PERM = 101;
    private static final int REQ_SPEECH = 205;
    private static final int REQ_PICK_IMAGE = 301;
    private static final int REQ_PICK_VIDEO = 302;
    private static final int REQ_CAPTURE_IMAGE = 303;
    private static final int REQ_RECORD_AUDIO = 304;

    private static final String KEY_DRAFT = "musa_draft_prompt";
    private static final String KEY_REPLY_LANG_HINT = "musa_reply_lang_hint";
    private static final String KEY_TRAINING_META = "musa_training_meta_json";
    private static final String KEY_CHAT_SNAPSHOT = "musa_chat_snapshot_json";
    private static final String KEY_BOOKMARKS_JSON = "musa_bookmarks_json";

    private static final String STATE_MODE = "state_mode";
    private static final String STATE_LAST_PROMPT = "state_last_prompt";
    private static final String STATE_LAST_REPLY = "state_last_reply";

    private static final int BG_WHITE = Color.parseColor("#FFFFFF");
    private static final int BG_GOLDEN_SOFT = Color.parseColor("#FBF5E6");
    private static final int BG_GOLDEN_CARD = Color.parseColor("#F3E3B3");
    private static final int GOLD_ACCENT = Color.parseColor("#B8860B");
    private static final int GOLD_BORDER = Color.parseColor("#D4AF37");
    private static final int TEXT_DARK = Color.parseColor("#1F1A11");
    private static final int TEXT_MUTED = Color.parseColor("#6E5D3B");

    private final ExecutorService aiExecutor = Executors.newSingleThreadExecutor();

    private ScrollView chatScroll;
    private LinearLayout chatMessages;
    private TextView attachmentChip;
    private EditText promptInput;
    private Button sendBtn;
    private Button liveBtn;

    private Uri attachedUri;
    private String attachedType = "";

    private MusaVoiceHelper voiceHelper;
    private boolean ttsEnabled = true;
    private boolean isSending = false;
    private String replyLanguageHint = "Auto";
    private String lastSpokenLocaleTag = "ur-PK";

    private String activeMode = "Auto";
    private String lastPrompt = "";
    private String lastReply = "";

    private final List<String> chatHistory = new ArrayList<>();
    private final List<String> bookmarks = new ArrayList<>();
    private JSONArray trainingMeta = new JSONArray();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        SharedPreferences prefs = getSharedPreferences(TopBarSettingsHelper.PREFS_NAME, Context.MODE_PRIVATE);
        activeMode = prefs.getString(TopBarSettingsHelper.KEY_MODE, "Auto");
        ttsEnabled = prefs.getBoolean(TopBarSettingsHelper.KEY_TTS_ENABLED, true);
        replyLanguageHint = prefs.getString(KEY_REPLY_LANG_HINT, "Auto");
        loadTrainingMeta(prefs);
        loadBookmarks(prefs);

        if (savedInstanceState != null) {
            activeMode = savedInstanceState.getString(STATE_MODE, activeMode);
            lastPrompt = savedInstanceState.getString(STATE_LAST_PROMPT, "");
            lastReply = savedInstanceState.getString(STATE_LAST_REPLY, "");
        }

        initVoiceHelper();

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(BG_WHITE);

        LinearLayout mainCol = new LinearLayout(this);
        mainCol.setOrientation(LinearLayout.VERTICAL);
        mainCol.setBackgroundColor(BG_WHITE);
        mainCol.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        View topBar = TopBarSettingsHelper.buildTopBar(this, "App Musa", null, this);
        topBar.setBackgroundColor(BG_GOLDEN_SOFT);
        mainCol.addView(topBar);

        chatScroll = new ScrollView(this);
        chatScroll.setFillViewport(true);
        chatScroll.setBackgroundColor(BG_WHITE);
        chatScroll.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        chatMessages = new LinearLayout(this);
        chatMessages.setOrientation(LinearLayout.VERTICAL);
        chatMessages.setBackgroundColor(BG_WHITE);
        chatMessages.setPadding(dp(14), dp(12), dp(14), dp(138));
        chatScroll.addView(chatMessages);

        mainCol.addView(chatScroll);
        root.addView(mainCol);

        LinearLayout composerDock = new LinearLayout(this);
        composerDock.setOrientation(LinearLayout.VERTICAL);
        FrameLayout.LayoutParams dockLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        dockLp.setMargins(dp(12), dp(8), dp(12), dp(14));
        composerDock.setLayoutParams(dockLp);

        composerDock.addView(buildQuickChipsBar());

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

        sendBtn = makeRoundBtn("Send", GOLD_ACCENT, BG_WHITE);
        sendBtn.setOnClickListener(v -> sendMessageFlow());
        pill.addView(sendBtn);

        liveBtn = makeRoundBtn(ttsEnabled ? "Live" : "Mute", BG_GOLDEN_CARD, GOLD_ACCENT);
        liveBtn.setOnClickListener(v -> toggleLiveVoice());
        pill.addView(liveBtn);

        composerDock.addView(pill);
        root.addView(composerDock);

        setContentView(root);
        MusaGoldenOverlayHelper.attachToActivity(this);
        restoreChatHistory(prefs);
        requestBasicPermissions();
    }

    private View buildQuickChipsBar() {
        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout.LayoutParams hsvLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hsvLp.bottomMargin = dp(6);
        hsv.setLayoutParams(hsvLp);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);

        String[] chips = {"Summarize", "Translate", "Retry", "Search", "Lang", "Stats"};
        for (String label : chips) {
            TextView chip = new TextView(this);
            chip.setText(label);
            chip.setTextColor(TEXT_DARK);
            chip.setTextSize(11f);
            chip.setPadding(dp(10), dp(5), dp(10), dp(5));
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(14));
            bg.setColor(BG_GOLDEN_SOFT);
            bg.setStroke(dp(1), GOLD_BORDER);
            chip.setBackground(bg);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = dp(6);
            chip.setLayoutParams(lp);

            chip.setOnClickListener(v -> handleQuickChip(label));
            row.addView(chip);
        }

        hsv.addView(row);
        return hsv;
    }

    private void handleQuickChip(String label) {
        if ("Retry".equals(label)) {
            regenerateLastReply();
        } else if ("Search".equals(label)) {
            showChatSearchDialog();
        } else if ("Lang".equals(label)) {
            cycleLanguageHint();
        } else if ("Stats".equals(label)) {
            addBubble("Musa", getSessionStatsJson(), false);
        } else if ("Summarize".equals(label)) {
            insertPromptPrefix("Summarize briefly: ");
        } else if ("Translate".equals(label)) {
            insertPromptPrefix("Translate to Urdu: ");
        }
    }

    private void insertPromptPrefix(String prefix) {
        String cur = promptInput.getText().toString();
        if (!cur.startsWith(prefix)) {
            promptInput.setText(prefix + cur);
            promptInput.setSelection(promptInput.getText().length());
        }
        promptInput.requestFocus();
    }

    private void cycleLanguageHint() {
        if ("Auto".equalsIgnoreCase(replyLanguageHint)) {
            replyLanguageHint = "Urdu";
        } else if ("Urdu".equalsIgnoreCase(replyLanguageHint)) {
            replyLanguageHint = "English";
        } else {
            replyLanguageHint = "Auto";
        }
        getSharedPreferences(TopBarSettingsHelper.PREFS_NAME, Context.MODE_PRIVATE)
                .edit().putString(KEY_REPLY_LANG_HINT, replyLanguageHint).apply();
        Toast.makeText(this, "Language hint: " + replyLanguageHint, Toast.LENGTH_SHORT).show();
    }

    private void regenerateLastReply() {
        if (TextUtils.isEmpty(lastPrompt)) {
            Toast.makeText(this, "No previous prompt to retry", Toast.LENGTH_SHORT).show();
            return;
        }
        promptInput.setText(lastPrompt);
        sendMessageFlow();
    }

    private void showChatSearchDialog() {
        if (chatHistory.isEmpty()) {
            Toast.makeText(this, "No chat messages yet", Toast.LENGTH_SHORT).show();
            return;
        }
        EditText input = new EditText(this);
        input.setHint("Search keyword...");
        new AlertDialog.Builder(this)
                .setTitle("Search Chat")
                .setView(input)
                .setPositiveButton("Find", (d, w) -> {
                    String q = input.getText().toString().trim().toLowerCase(Locale.ROOT);
                    if (TextUtils.isEmpty(q)) return;
                    StringBuilder matches = new StringBuilder();
                    int count = 0;
                    for (String line : chatHistory) {
                        if (line.toLowerCase(Locale.ROOT).contains(q)) {
                            matches.append("• ").append(line).append("\n\n");
                            count++;
                        }
                    }
                    String out = count == 0 ? "No matches for \"" + q + "\"" : matches.toString().trim();
                    new AlertDialog.Builder(this)
                            .setTitle("Results (" + count + ")")
                            .setMessage(out)
                            .setPositiveButton("OK", null)
                            .show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private boolean isNetworkAvailable() {
        ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm == null) return true;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Network net = cm.getActiveNetwork();
            if (net == null) return false;
            NetworkCapabilities caps = cm.getNetworkCapabilities(net);
            return caps != null && (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                    || caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
                    || caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET));
        }
        return true;
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(STATE_MODE, activeMode);
        outState.putString(STATE_LAST_PROMPT, lastPrompt);
        outState.putString(STATE_LAST_REPLY, lastReply);
    }

    @Override
    protected void onPause() {
        super.onPause();
        saveChatHistory();
        if (voiceHelper != null) {
            voiceHelper.pauseIfInCall();
        }
        View root = findViewById(android.R.id.content);
        if (root != null) {
            MusaGoldenOverlayHelper.setPaused(root, true);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (voiceHelper != null) {
            voiceHelper.pruneCacheIfOlderThan(24L * 60L * 60L * 1000L);
        }
        View root = findViewById(android.R.id.content);
        if (root != null) {
            MusaGoldenOverlayHelper.setPaused(root, false);
        }
    }

    @Override
    protected void onDestroy() {
        saveChatHistory();
        if (voiceHelper != null) {
            voiceHelper.shutdown();
            voiceHelper = null;
        }
        aiExecutor.shutdownNow();
        View root = findViewById(android.R.id.content);
        if (root != null) {
            MusaGoldenOverlayHelper.detachAll(root);
        }
        super.onDestroy();
    }

    private void initVoiceHelper() {
        voiceHelper = new MusaVoiceHelper(this);
        voiceHelper.applyVoiceMode(MusaVoiceHelper.VoiceMode.MUSA_SOFT);
        voiceHelper.setMuted(!ttsEnabled);
        voiceHelper.setVoiceListener(new MusaVoiceHelper.VoiceListener() {
            @Override
            public void onSpeakingStarted(String engine, String language) {
                if (liveBtn != null) liveBtn.setText("Stop");
            }

            @Override
            public void onSpeakingFinished() {
                if (liveBtn != null) liveBtn.setText(ttsEnabled ? "Live" : "Mute");
            }

            @Override
            public void onFallbackUsed(String reason) {
                // Silent fallback to offline TTS
            }
        });
    }

    private void requestBasicPermissions() {
        List<String> needed = new ArrayList<>();
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.RECORD_AUDIO);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_IMAGES)
                != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.READ_MEDIA_IMAGES);
        }
        if (!needed.isEmpty()) {
            ActivityCompat.requestPermissions(this, needed.toArray(new String[0]), REQ_PERM);
        }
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

    private void loadTrainingMeta(SharedPreferences prefs) {
        String raw = prefs.getString(KEY_TRAINING_META, "[]");
        try {
            trainingMeta = new JSONArray(raw);
        } catch (Exception ignored) {
            trainingMeta = new JSONArray();
        }
    }

    private void loadBookmarks(SharedPreferences prefs) {
        bookmarks.clear();
        String raw = prefs.getString(KEY_BOOKMARKS_JSON, "[]");
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                String item = arr.optString(i, "");
                if (!TextUtils.isEmpty(item)) bookmarks.add(item);
            }
        } catch (Exception ignored) {
        }
    }

    private void saveBookmarks() {
        JSONArray arr = new JSONArray();
        for (String item : bookmarks) arr.put(item);
        getSharedPreferences(TopBarSettingsHelper.PREFS_NAME, Context.MODE_PRIVATE)
                .edit().putString(KEY_BOOKMARKS_JSON, arr.toString()).apply();
    }

    private void saveChatHistory() {
        JSONArray arr = new JSONArray();
        int start = Math.max(0, chatHistory.size() - 60);
        for (int i = start; i < chatHistory.size(); i++) {
            arr.put(chatHistory.get(i));
        }
        getSharedPreferences(TopBarSettingsHelper.PREFS_NAME, Context.MODE_PRIVATE)
                .edit().putString(KEY_CHAT_SNAPSHOT, arr.toString()).apply();
    }

    private void restoreChatHistory(SharedPreferences prefs) {
        String raw = prefs.getString(KEY_CHAT_SNAPSHOT, "[]");
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                String entry = arr.optString(i, "");
                if (TextUtils.isEmpty(entry)) continue;
                boolean isUser = entry.startsWith("You: ");
                String body = isUser ? entry.substring(5) : entry.replaceFirst("^[^:]+:\\s*", "");
                addBubbleInternal(isUser ? "You" : "Musa", body, isUser, false);
            }
        } catch (Exception ignored) {
        }
    }

    private void persistTrainingPair(String prompt, String reply, String tag, int rating, boolean auto) {
        try {
            JSONObject obj = new JSONObject();
            obj.put("prompt", prompt);
            obj.put("reply", reply);
            obj.put("tag", tag);
            obj.put("rating", rating);
            obj.put("auto", auto);
            obj.put("ts", System.currentTimeMillis());
            trainingMeta.put(obj);
            getSharedPreferences(TopBarSettingsHelper.PREFS_NAME, Context.MODE_PRIVATE)
                    .edit().putString(KEY_TRAINING_META, trainingMeta.toString()).apply();
            if (!auto) {
                Toast.makeText(this, "Saved to training", Toast.LENGTH_SHORT).show();
            }
        } catch (Exception ignored) {
        }
    }

    private String getSessionStatsJson() {
        try {
            return new JSONObject()
                    .put("mode", activeMode)
                    .put("langHint", replyLanguageHint)
                    .put("model", resolveActiveModelName())
                    .put("messages", chatHistory.size())
                    .put("bookmarks", bookmarks.size())
                    .put("trainingPairs", trainingMeta.length())
                    .put("ttsEnabled", ttsEnabled)
                    .toString(2);
        } catch (Exception e) {
            return "{}";
        }
    }

    private void exportTranscriptToClipboard() {
        if (chatHistory.isEmpty()) {
            Toast.makeText(this, "Transcript is empty", Toast.LENGTH_SHORT).show();
            return;
        }
        StringBuilder sb = new StringBuilder();
        for (String line : chatHistory) {
            sb.append(line).append("\n\n");
        }
        copyToClipboard(sb.toString().trim());
    }

    private boolean handleSlashCommand(String rawText) {
        if (TextUtils.isEmpty(rawText) || !rawText.startsWith("/")) return false;
        String cmd = rawText.trim().toLowerCase(Locale.ROOT);
        if ("/clear".equals(cmd)) {
            onNewChatClicked();
            Toast.makeText(this, "Chat cleared", Toast.LENGTH_SHORT).show();
            return true;
        }
        if ("/export".equals(cmd)) {
            exportTranscriptToClipboard();
            return true;
        }
        if ("/retry".equals(cmd)) {
            regenerateLastReply();
            return true;
        }
        if ("/lang".equals(cmd)) {
            cycleLanguageHint();
            return true;
        }
        if ("/voice".equals(cmd)) {
            String status = voiceHelper != null ? voiceHelper.getVoiceStatusJson() : "{}";
            addBubble("Musa", status, false);
            return true;
        }
        if ("/status".equals(cmd)) {
            addBubble("Musa", getSessionStatsJson(), false);
            return true;
        }
        if ("/help".equals(cmd)) {
            addBubble("Musa", "Commands: /status, /voice, /lang, /retry, /export, /clear, /help | Voice: stop, mute, unmute, skip, repeat, test voice", false);
            return true;
        }
        return false;
    }

    private Button makeRoundBtn(String text, int bgColor, int textColor) {
        Button btn = new Button(this);
        btn.setText(text);
        btn.setAllCaps(false);
        btn.setTextSize(12f);
        btn.setTextColor(textColor);
        btn.setMinimumWidth(0);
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
        addBubbleInternal(sender, text, isUser, true);
    }

    private void addBubbleInternal(String sender, String text, boolean isUser, boolean recordHistory) {
        String entry = (isUser ? "You" : sender) + ": " + text;
        if (recordHistory) {
            chatHistory.add(entry);
        }

        if (!isUser && voiceHelper != null) {
            View card = voiceHelper.buildMessageCardWithSpeakButton(this, sender, text);
            card.setOnLongClickListener(v -> {
                showBubbleActions(text);
                return true;
            });
            chatMessages.addView(card);
        } else {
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
        }

        MusaGoldenOverlayHelper.syncBubbleColors(chatMessages);
        chatScroll.post(() -> chatScroll.fullScroll(View.FOCUS_DOWN));
    }

    private void showBubbleActions(String text) {
        String[] options = {
                "Copy text", "Speak aloud", "Share text",
                "Bookmark", "Save as Training Reply", "Use as prompt",
                "Retry last", "Export transcript", "Stop voice"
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
                        saveBookmarks();
                        Toast.makeText(this, "Bookmarked (" + bookmarks.size() + ")", Toast.LENGTH_SHORT).show();
                    } else if (which == 4) {
                        persistTrainingPair(lastPrompt, text, "chat", 5, false);
                    } else if (which == 5) {
                        promptInput.setText(text);
                        promptInput.setSelection(text.length());
                    } else if (which == 6) {
                        regenerateLastReply();
                    } else if (which == 7) {
                        exportTranscriptToClipboard();
                    } else if (which == 8 && voiceHelper != null) {
                        voiceHelper.stop();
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
        if (voiceHelper != null && voiceHelper.isSpeaking()) {
            voiceHelper.stop();
            liveBtn.setText(ttsEnabled ? "Live" : "Mute");
            return;
        }
        ttsEnabled = !ttsEnabled;
        SharedPreferences prefs = getSharedPreferences(TopBarSettingsHelper.PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit().putBoolean(TopBarSettingsHelper.KEY_TTS_ENABLED, ttsEnabled).apply();
        if (voiceHelper != null) {
            voiceHelper.setMuted(!ttsEnabled);
        }
        liveBtn.setText(ttsEnabled ? "Live" : "Mute");
        String msg = ttsEnabled ? "Voice reply ON" : "Voice reply OFF";
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
        if (ttsEnabled && !TextUtils.isEmpty(lastReply)) {
            speakTextForLocale(lastReply, detectLocaleFromText(lastReply));
        }
    }

    private String resolveActiveModelName() {
        try {
            Class<?> routerClass = Class.forName("com.vlogai.assistant.GeminiModelRouter");
            Object chainObj = routerClass.getField("MODEL_CHAIN").get(null);
            if (chainObj instanceof String[] && ((String[]) chainObj).length > 0) {
                return ((String[]) chainObj)[0];
            }
        } catch (Throwable ignored) {
        }
        return "gemini-3.5-flash-lite";
    }

    private String invokeGeminiSafely(String prompt, String mode, String langHint) {
        try {
            Class<?> clientClass = Class.forName("com.vlogai.assistant.GeminiClient");
            for (Method m : clientClass.getDeclaredMethods()) {
                if (!java.lang.reflect.Modifier.isStatic(m.getModifiers())) continue;
                String name = m.getName();
                if (!"ask".equals(name) && !"sendPrompt".equals(name) && !"chat".equals(name) && !"generate".equals(name)) {
                    continue;
                }
                Class<?>[] params = m.getParameterTypes();
                Object res = null;
                if (params.length == 4 && params[0] == Context.class) {
                    res = m.invoke(null, this, prompt, mode, langHint);
                } else if (params.length == 3 && params[0] == Context.class) {
                    res = m.invoke(null, this, prompt, mode);
                } else if (params.length == 2 && params[0] == Context.class) {
                    res = m.invoke(null, this, prompt);
                } else if (params.length == 1 && params[0] == String.class) {
                    res = m.invoke(null, prompt);
                }
                if (res != null) {
                    return String.valueOf(res);
                }
            }
        } catch (Throwable t) {
            return "Error: " + (t.getMessage() != null ? t.getMessage() : "GeminiClient invocation failed");
        }
        return "Error: GeminiClient entry method not found.";
    }

    private void sendMessageFlow() {
        if (isSending) return;

        String rawText = promptInput.getText().toString().trim();
        Uri currentAttachment = attachedUri;
        String currentType = attachedType;

        if (TextUtils.isEmpty(rawText) && currentAttachment == null) return;

        if (handleSlashCommand(rawText)) {
            promptInput.setText("");
            return;
        }

        if (voiceHelper != null && voiceHelper.handleVoiceCommand(this, rawText)) {
            promptInput.setText("");
            Toast.makeText(this, "Voice command executed", Toast.LENGTH_SHORT).show();
            return;
        }

        if (!isNetworkAvailable()) {
            Toast.makeText(this, "No internet connection", Toast.LENGTH_SHORT).show();
            return;
        }

        lastPrompt = rawText;
        String displayPrompt = TextUtils.isEmpty(rawText) ? "[" + currentType + "]" : rawText;
        addBubble("You", displayPrompt, true);
        promptInput.setText("");
        clearAttachment();

        String effectivePrompt = rawText;
        if (currentAttachment != null) {
            String mediaNote = "[Attached " + currentType + ": " + currentAttachment + "]";
            effectivePrompt = TextUtils.isEmpty(rawText) ? mediaNote : (rawText + "\n" + mediaNote);
        }

        isSending = true;
        if (sendBtn != null) sendBtn.setEnabled(false);

        final String promptToSend = effectivePrompt;
        final String modeToUse = activeMode;
        final String langHint = replyLanguageHint;

        aiExecutor.execute(() -> {
            String reply = invokeGeminiSafely(promptToSend, modeToUse, langHint);
            final String finalReply = TextUtils.isEmpty(reply) ? "No response received." : reply.trim();
            runOnUiThread(() -> {
                isSending = false;
                if (sendBtn != null) sendBtn.setEnabled(true);

                lastReply = finalReply;
                addBubble("Musa", finalReply, false);
                persistTrainingPair(lastPrompt, finalReply, modeToUse, 4, true);
                saveChatHistory();

                if (ttsEnabled && voiceHelper != null && !finalReply.startsWith("Error:")) {
                    speakTextForLocale(finalReply, detectLocaleFromText(finalReply));
                }
            });
        });
    }

    private Locale detectLocaleFromText(String text) {
        if (text != null) {
            for (int i = 0; i < text.length(); i++) {
                Character.UnicodeBlock b = Character.UnicodeBlock.of(text.charAt(i));
                if (b == Character.UnicodeBlock.ARABIC) {
                    return new Locale("ur", "PK");
                }
            }
        }
        return Locale.forLanguageTag(lastSpokenLocaleTag);
    }

    private void speakTextForLocale(String text, Locale locale) {
        if (voiceHelper == null || TextUtils.isEmpty(text)) return;
        String lang = GeminiClient.detectLanguage(text);
        if ("Auto".equals(lang) && locale != null) {
            lang = locale.getLanguage().startsWith("ur") ? "Urdu" : "English";
        }
        voiceHelper.speakWithLanguage(this, text, lang);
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
            setAttachment(uri, "camera");
        } else if (requestCode == REQ_RECORD_AUDIO) {
            setAttachment(uri, "audio");
        }
    }

    @Override
    public void onMenuClicked() {
        MusaGoldenOverlayHelper.showPalettePickerDialog(this);
    }

    @Override
    public void onNewChatClicked() {
        chatMessages.removeAllViews();
        chatHistory.clear();
        clearAttachment();
        lastPrompt = "";
        lastReply = "";
        saveChatHistory();
        if (voiceHelper != null) {
            voiceHelper.stop();
        }
    }

    @Override
    public void onModeChanged(String mode) {
        activeMode = mode;
    }

    @Override
    public void onSettingsSaved() {
        SharedPreferences prefs = getSharedPreferences(TopBarSettingsHelper.PREFS_NAME, Context.MODE_PRIVATE);
        activeMode = prefs.getString(TopBarSettingsHelper.KEY_MODE, activeMode);
        ttsEnabled = prefs.getBoolean(TopBarSettingsHelper.KEY_TTS_ENABLED, ttsEnabled);
        if (voiceHelper != null) {
            voiceHelper.setMuted(!ttsEnabled);
            if (!ttsEnabled) voiceHelper.stop();
        }
        if (liveBtn != null) {
            liveBtn.setText(ttsEnabled ? "Live" : "Mute");
        }
    }

    @Override
    public void onOpenSection(String sectionKey) {
        if ("themes".equalsIgnoreCase(sectionKey) || "settings".equalsIgnoreCase(sectionKey)) {
            MusaGoldenOverlayHelper.showPalettePickerDialog(this);
        } else if ("models".equalsIgnoreCase(sectionKey)) {
            Toast.makeText(this, "Active model: " + resolveActiveModelName(), Toast.LENGTH_SHORT).show();
        } else if (!TextUtils.isEmpty(sectionKey)) {
            Toast.makeText(this, sectionKey, Toast.LENGTH_SHORT).show();
        }
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}

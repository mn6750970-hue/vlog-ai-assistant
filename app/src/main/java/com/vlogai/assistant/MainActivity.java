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

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class MainActivity extends AppCompatActivity implements TopBarSettingsHelper.TopBarListener {

    private static final int REQ_PERM = 101;
    private static final int REQ_SPEECH = 205;
    private static final int REQ_PICK_IMAGE = 301;
    private static final int REQ_PICK_VIDEO = 302;
    private static final int REQ_CAPTURE_IMAGE = 303;
    private static final int REQ_RECORD_AUDIO = 304;

    private static final String KEY_DRAFT = "musa_draft_prompt";
    private static final String KEY_TTS_RATE = "musa_tts_rate";
    private static final String KEY_TTS_PITCH = "musa_tts_pitch";
    private static final String KEY_REPLY_LANG_HINT = "musa_reply_lang_hint";
    private static final String KEY_TRAINING_META = "musa_training_meta_json";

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

    private ScrollView chatScroll;
    private LinearLayout chatMessages;
    private TextView attachmentChip;
    private EditText promptInput;

    private Uri attachedUri;
    private String attachedType = "";

    private TextToSpeech tts;
    private boolean ttsReady = false;
    private boolean ttsEnabled = true;
    private float ttsRate = 1.0f;
    private float ttsPitch = 1.0f;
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
        ttsRate = prefs.getFloat(KEY_TTS_RATE, 1.0f);
        ttsPitch = prefs.getFloat(KEY_TTS_PITCH, 1.0f);
        loadTrainingMeta(prefs);

        if (savedInstanceState != null) {
            activeMode = savedInstanceState.getString(STATE_MODE, activeMode);
            lastPrompt = savedInstanceState.getString(STATE_LAST_PROMPT, "");
            lastReply = savedInstanceState.getString(STATE_LAST_REPLY, "");
        }

        initTts();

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
        chatMessages.setPadding(dp(14), dp(12), dp(14), dp(116));
        chatScroll.addView(chatMessages);

        mainCol.addView(chatScroll);
        root.addView(mainCol);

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
        MusaGoldenOverlayHelper.attachToActivity(this);
        requestBasicPermissions();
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
        View root = findViewById(android.R.id.content);
        if (root != null) {
            MusaGoldenOverlayHelper.setPaused(root, true);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        View root = findViewById(android.R.id.content);
        if (root != null) {
            MusaGoldenOverlayHelper.setPaused(root, false);
        }
    }

    @Override
    protected void onDestroy() {
        if (tts != null) {
            tts.stop();
            tts.shutdown();
            ttsReady = false;
        }
        View root = findViewById(android.R.id.content);
        if (root != null) {
            MusaGoldenOverlayHelper.detachAll(root);
        }
        super.onDestroy();
    }

    private void initTts() {
        try {
            tts = new TextToSpeech(this, status -> {
                ttsReady = (status == TextToSpeech.SUCCESS);
                if (ttsReady) {
                    tts.setSpeechRate(ttsRate);
                    tts.setPitch(ttsPitch);
                }
            });
        } catch (Exception ignored) {
            ttsReady = false;
        }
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

    private void persistTrainingPair(String prompt, String reply, String tag, int rating, boolean auto) {
        try {
            JSONObject obj = new JSONObject();
            obj.put("prompt", prompt);
            obj.put("reply", reply);
            obj.put("tag", tag);
            obj.put("rating", rating);
            obj.put("auto", auto);
            trainingMeta.put(obj);
            getSharedPreferences(TopBarSettingsHelper.PREFS_NAME, Context.MODE_PRIVATE)
                    .edit().putString(KEY_TRAINING_META, trainingMeta.toString()).apply();
            if (!auto) {
                Toast.makeText(this, "Saved to training", Toast.LENGTH_SHORT).show();
            }
        } catch (Exception ignored) {
        }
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
        String entry = (isUser ? "You" : sender) + ": " + text;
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
        MusaGoldenOverlayHelper.syncBubbleColors(chatMessages);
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

    private void sendMessageFlow() {
        String text = promptInput.getText().toString().trim();
        if (TextUtils.isEmpty(text) && attachedUri == null) return;
        lastPrompt = text;
        addBubble("You", TextUtils.isEmpty(text) ? "[" + attachedType + "]" : text, true);
        promptInput.setText("");
        clearAttachment();

        String activeModel = resolveActiveModelName();
        lastReply = "Musa (" + activeMode + " · " + activeModel + "): Ready.";
        addBubble("Musa", lastReply, false);
        if (ttsEnabled) {
            speakTextForLocale(lastReply, detectLocaleFromText(lastReply));
        }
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
        if (!ttsReady || tts == null || TextUtils.isEmpty(text)) return;
        tts.setLanguage(locale != null ? locale : Locale.US);
        tts.setSpeechRate(ttsRate);
        tts.setPitch(ttsPitch);
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "musa_utt");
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
    public void onModeChanged(String newMode) {
        activeMode = newMode;
    }

    @Override
    public void onTtsChanged(boolean enabled) {
        ttsEnabled = enabled;
        if (!enabled && tts != null) tts.stop();
    }

    @Override
    public void onClearChatRequested() {
        chatMessages.removeAllViews();
        chatHistory.clear();
    }

    @Override
    public void onNewChatClicked() {
        chatMessages.removeAllViews();
        chatHistory.clear();
        clearAttachment();
        lastPrompt = "";
        lastReply = "";
    }

    @Override
    public void onOpenSettingsRequested() {
        MusaGoldenOverlayHelper.showPalettePickerDialog(this);
    }

    @Override
    public void onOpenSection(String section) {
        if ("themes".equalsIgnoreCase(section) || "settings".equalsIgnoreCase(section)) {
            MusaGoldenOverlayHelper.showPalettePickerDialog(this);
        } else if ("models".equalsIgnoreCase(section)) {
            Toast.makeText(this, "Active model: " + resolveActiveModelName(), Toast.LENGTH_SHORT).show();
        } else if (!TextUtils.isEmpty(section)) {
            Toast.makeText(this, section, Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onSettingsSaved() {
        SharedPreferences prefs = getSharedPreferences(TopBarSettingsHelper.PREFS_NAME, Context.MODE_PRIVATE);
        activeMode = prefs.getString(TopBarSettingsHelper.KEY_MODE, activeMode);
        ttsEnabled = prefs.getBoolean(TopBarSettingsHelper.KEY_TTS_ENABLED, ttsEnabled);
        if (!ttsEnabled && tts != null) {
            tts.stop();
        }
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}

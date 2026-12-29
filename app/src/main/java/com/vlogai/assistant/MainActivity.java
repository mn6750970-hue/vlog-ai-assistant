package com.vlogai.assistant;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.google.android.material.bottomsheet.BottomSheetDialog;

import org.json.JSONArray;

import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity
        implements TopBarSettingsHelper.TopBarListener, UiSyncBridge.Host {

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

    private FrameLayout rootLayout;
    private View topBarView;
    private ScrollView chatScroll;
    private LinearLayout chatMessages;
    private LinearLayout composerDock;
    private TextView attachmentChip;
    private EditText promptInput;
    private Button sendBtn;
    private Button liveBtn;
    private UiSyncBridge.ComposerRefs composerRefs;

    private Uri attachedUri;
    private Uri pendingCameraUri;
    private String attachedType = "";

    private MusaVoiceHelper voiceHelper;
    private SpeechRecognizer speechRecognizer;
    private boolean isListeningVoice = false;
    private boolean ttsEnabled = true;
    private boolean isSending = false;
    private String replyLanguageHint = "Auto";
    private String lastSpokenLocaleTag = "ur-PK";

    private String activeMode = "Auto";
    private String lastPrompt = "";
    private String lastReply = "";

    private LiveAppEngine.ThemePalette currentPalette;
    private final List<String> chatHistory = new ArrayList<>();
    private final List<String> bookmarks = new ArrayList<>();
    private JSONArray trainingMeta = new JSONArray();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        SharedPreferences prefs = getPrefs();
        currentPalette = LiveAppEngine.resolvePalette(prefs);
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
        initSpeechRecognizer();

        rootLayout = new FrameLayout(this);
        rootLayout.setBackgroundColor(currentPalette.bg);

        LinearLayout mainCol = new LinearLayout(this);
        mainCol.setOrientation(LinearLayout.VERTICAL);
        mainCol.setBackgroundColor(currentPalette.bg);
        mainCol.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        String headerTitle = prefs.getString(GoldenControlPanel.KEY_HEADER_BRAND, "اے آئی");
        topBarView = TopBarSettingsHelper.buildTopBar(this, headerTitle, null, this);
        topBarView.setBackgroundColor(currentPalette.card);
        mainCol.addView(topBarView);

        chatScroll = new ScrollView(this);
        chatScroll.setFillViewport(true);
        chatScroll.setBackgroundColor(currentPalette.bg);
        chatScroll.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        chatMessages = new LinearLayout(this);
        chatMessages.setOrientation(LinearLayout.VERTICAL);
        chatMessages.setBackgroundColor(currentPalette.bg);
        chatMessages.setPadding(dp(14), dp(12), dp(14), dp(220));
        chatScroll.addView(chatMessages);

        mainCol.addView(chatScroll);
        rootLayout.addView(mainCol);

        composerDock = new LinearLayout(this);
        composerDock.setOrientation(LinearLayout.VERTICAL);
        FrameLayout.LayoutParams dockLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        dockLp.setMargins(dp(12), dp(8), dp(12), dp(12));
        composerDock.setLayoutParams(dockLp);

        composerDock.addView(UiSyncBridge.buildQuickChipsBar(this));

        attachmentChip = UiSyncBridge.buildAttachmentChip(this);
        composerDock.addView(attachmentChip);

        String savedDraft = prefs.getString(KEY_DRAFT, "");
        composerRefs = UiSyncBridge.buildComposerCard(this, savedDraft);
        promptInput = composerRefs.promptInput;
        sendBtn = composerRefs.sendBtn;
        liveBtn = composerRefs.liveBtn;
        composerDock.addView(composerRefs.card);

        rootLayout.addView(composerDock);

        setContentView(rootLayout);
        MusaGoldenOverlayHelper.attachToActivity(this);
        restoreChatHistory(prefs);
        requestBasicPermissions();
        adjustChatBottomPadding();
    }

    private void adjustChatBottomPadding() {
        if (composerDock == null || chatMessages == null) return;
        composerDock.post(() -> {
            int h = composerDock.getHeight();
            if (h > 0 && chatMessages != null) {
                chatMessages.setPadding(dp(14), dp(12), dp(14), h + dp(20));
            }
        });
    }

    private void initSpeechRecognizer() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            speechRecognizer = null;
            return;
        }
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this);
        speechRecognizer.setRecognitionListener(new RecognitionListener() {
            @Override public void onReadyForSpeech(Bundle params) {
                isListeningVoice = true;
                UiSyncBridge.refreshStatus(MainActivity.this, composerRefs);
            }
            @Override public void onBeginningOfSpeech() {
                UiSyncBridge.refreshStatus(MainActivity.this, composerRefs);
            }
            @Override public void onRmsChanged(float rmsdB) {}
            @Override public void onBufferReceived(byte[] buffer) {}
            @Override public void onEndOfSpeech() {
                isListeningVoice = false;
                UiSyncBridge.refreshStatus(MainActivity.this, composerRefs);
            }
            @Override public void onError(int error) {
                isListeningVoice = false;
                UiSyncBridge.refreshStatus(MainActivity.this, composerRefs);
                if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                    Toast.makeText(MainActivity.this, "آواز واضح نہیں آئی، دوبارہ بولیں", Toast.LENGTH_SHORT).show();
                }
            }
            @Override public void onResults(Bundle results) {
                isListeningVoice = false;
                UiSyncBridge.refreshStatus(MainActivity.this, composerRefs);
                ArrayList<String> matches = results != null
                        ? results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION) : null;
                if (matches != null && !matches.isEmpty()) {
                    String spoken = matches.get(0).trim();
                    if (!TextUtils.isEmpty(spoken)) {
                        promptInput.setText(spoken);
                        promptInput.setSelection(spoken.length());
                        sendMessageFlow();
                    }
                }
            }
            @Override public void onPartialResults(Bundle partialResults) {
                ArrayList<String> matches = partialResults != null
                        ? partialResults.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION) : null;
                if (matches != null && !matches.isEmpty() && promptInput != null) {
                    String partial = matches.get(0).trim();
                    if (!TextUtils.isEmpty(partial)) {
                        promptInput.setText(partial);
                        promptInput.setSelection(partial.length());
                    }
                }
            }
            @Override public void onEvent(int eventType, Bundle params) {}
        });
    }

    private void toggleVoiceRecordingAndReply() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.RECORD_AUDIO}, REQ_PERM);
            return;
        }
        if (isListeningVoice && speechRecognizer != null) {
            speechRecognizer.stopListening();
            isListeningVoice = false;
            UiSyncBridge.refreshStatus(this, composerRefs);
            return;
        }
        if (speechRecognizer != null) {
            Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, lastSpokenLocaleTag);
            intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
            isListeningVoice = true;
            UiSyncBridge.refreshStatus(this, composerRefs);
            try {
                speechRecognizer.startListening(intent);
                return;
            } catch (Throwable ignored) {
                isListeningVoice = false;
            }
        }
        startVoiceInput();
    }

    private SharedPreferences getPrefs() {
        return getSharedPreferences(LiveAppEngine.PREFS_NAME, Context.MODE_PRIVATE);
    }

    private void speakSafe(String text) {
        if (voiceHelper == null || TextUtils.isEmpty(text)) return;
        try {
            Method m2 = voiceHelper.getClass().getMethod("speak", Context.class, String.class);
            m2.invoke(voiceHelper, this, text);
            return;
        } catch (Throwable ignored) {
        }
        try {
            Method m1 = voiceHelper.getClass().getMethod("speak", String.class);
            m1.invoke(voiceHelper, text);
        } catch (Throwable ignored) {
        }
    }

    private void handleQuickChip(String label) {
        if ("Retry".equals(label)) {
            regenerateLastReply();
        } else if ("Search".equals(label)) {
            showChatSearchDialog();
        } else if ("Bookmarks".equals(label)) {
            showBookmarksDialog();
        } else if ("Export".equals(label)) {
            exportChatToClipboard();
        } else if ("Lang".equals(label)) {
            cycleLanguageHint();
        } else if ("Stats".equals(label)) {
            addBubble("اے آئی", getSessionStatsJson(), false);
        } else if ("Summarize".equals(label)) {
            insertPromptPrefix("Summarize briefly: ");
        } else if ("Translate".equals(label)) {
            insertPromptPrefix("Translate to Urdu: ");
        } else if ("CodeFix".equals(label)) {
            insertPromptPrefix("Fix Java/Android build error and explain: ");
        } else if ("UrduReply".equals(label)) {
            replyLanguageHint = "Urdu";
            lastSpokenLocaleTag = "ur-PK";
            getPrefs().edit().putString(KEY_REPLY_LANG_HINT, "Urdu").apply();
            Toast.makeText(this, "Urdu reply enabled", Toast.LENGTH_SHORT).show();
        } else if ("Panel".equals(label)) {
            openGoldenControlPanel();
        }
    }

    private void showBookmarksDialog() {
        if (bookmarks.isEmpty()) {
            Toast.makeText(this, "No bookmarks yet", Toast.LENGTH_SHORT).show();
            return;
        }
        String[] items = bookmarks.toArray(new String[0]);
        new AlertDialog.Builder(this)
                .setTitle("Bookmarks (" + items.length + ")")
                .setItems(items, (d, which) -> copyToClipboard("musa_bookmark", items[which]))
                .setPositiveButton("Clear", (d, w) -> {
                    bookmarks.clear();
                    saveBookmarks();
                })
                .setNegativeButton("Close", null)
                .show();
    }

    private void exportChatToClipboard() {
        if (chatHistory.isEmpty()) {
            Toast.makeText(this, "No chat to export", Toast.LENGTH_SHORT).show();
            return;
        }
        copyToClipboard("musa_chat_export", TextUtils.join("\n\n", chatHistory));
    }

    private void copyToClipboard(String label, String text) {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText(label, text));
            Toast.makeText(this, "Copied", Toast.LENGTH_SHORT).show();
        }
    }

    private void openGoldenControlPanel() {
        GoldenControlPanel.open(this, getPrefs(), new GoldenControlPanel.Callbacks() {
            @Override public void onSettingsApplied() { syncLiveEngineState(); }
            @Override public void onThemeChanged(String themeName) { syncLiveEngineState(); }
            @Override public String getHistoryExport() { return TextUtils.join("\n", chatHistory); }
            @Override public void onClearHistory() {
                chatMessages.removeAllViews();
                chatHistory.clear();
                getPrefs().edit().remove(KEY_CHAT_SNAPSHOT).apply();
            }
        });
    }

    private void syncLiveEngineState() {
        SharedPreferences prefs = getPrefs();
        currentPalette = LiveAppEngine.resolvePalette(prefs);
        ttsEnabled = prefs.getBoolean(GoldenControlPanel.KEY_AUTO_VOICE, ttsEnabled);
        if (rootLayout != null) rootLayout.setBackgroundColor(currentPalette.bg);
        if (topBarView != null) topBarView.setBackgroundColor(currentPalette.card);
        if (chatScroll != null) chatScroll.setBackgroundColor(currentPalette.bg);
        if (chatMessages != null) chatMessages.setBackgroundColor(currentPalette.bg);
        if (voiceHelper != null) voiceHelper.setMuted(!ttsEnabled);
        UiSyncBridge.applyLiveState(this, composerRefs);
    }

    private void showLiveToolsSheet() {
        BottomSheetDialog sheet = new BottomSheetDialog(this);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(currentPalette.bg);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(14), dp(16), dp(26));
        box.setBackgroundColor(currentPalette.bg);

        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setWeightSum(3f);

        topRow.addView(makeBigCardTile(ToolIconsDrawable.TOOL_PHOTOS, "Photos", () -> {
            sheet.dismiss();
            pickMedia(Intent.ACTION_PICK, "image/*", REQ_PICK_IMAGE, "Select Photo");
        }));
        topRow.addView(makeBigCardTile(ToolIconsDrawable.TOOL_CAMERA, "Camera", () -> {
            sheet.dismiss();
            showAttachmentDialog();
        }));
        topRow.addView(makeBigCardTile(ToolIconsDrawable.TOOL_AVATAR, "Avatar", () -> {
            sheet.dismiss();
            toggleVoiceRecordingAndReply();
        }));
        box.addView(topRow);

        LinearLayout banner = new LinearLayout(this);
        banner.setOrientation(LinearLayout.HORIZONTAL);
        banner.setGravity(Gravity.CENTER_VERTICAL);
        banner.setPadding(dp(14), dp(12), dp(14), dp(12));
        GradientDrawable bannerBg = new GradientDrawable();
        bannerBg.setCornerRadius(dp(18));
        bannerBg.setColor(BG_GOLDEN_SOFT);
        bannerBg.setStroke(dp(1), GOLD_BORDER);
        banner.setBackground(bannerBg);
        LinearLayout.LayoutParams bannerLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bannerLp.setMargins(0, dp(12), 0, dp(12));
        banner.setLayoutParams(bannerLp);

        LinearLayout bannerText = new LinearLayout(this);
        bannerText.setOrientation(LinearLayout.VERTICAL);
        bannerText.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView bTitle = new TextView(this);
        bTitle.setText("اے آئی Live Engine");
        bTitle.setTextColor(TEXT_DARK);
        bTitle.setTextSize(14f);
        bTitle.setTypeface(Typeface.DEFAULT_BOLD);
        bannerText.addView(bTitle);

        TextView bSub = new TextView(this);
        bSub.setText(getSessionStatsJson());
        bSub.setTextColor(TEXT_MUTED);
        bSub.setTextSize(11f);
        bannerText.addView(bSub);

        TextView panelBtn = new TextView(this);
        panelBtn.setText("Panel");
        panelBtn.setTextColor(BG_WHITE);
        panelBtn.setTextSize(12f);
        panelBtn.setTypeface(Typeface.DEFAULT_BOLD);
        panelBtn.setPadding(dp(14), dp(8), dp(14), dp(8));
        GradientDrawable pBg = new GradientDrawable();
        pBg.setCornerRadius(dp(16));
        pBg.setColor(currentPalette.accent);
        panelBtn.setBackground(pBg);
        panelBtn.setOnClickListener(v -> {
            sheet.dismiss();
            openGoldenControlPanel();
        });

        banner.addView(bannerText);
        banner.addView(panelBtn);
        box.addView(banner);

        List<LiveAppEngine.ToolSpec> tools = LiveAppEngine.loadTools(getPrefs());
        for (LiveAppEngine.ToolSpec t : tools) {
            if (!t.enabled) continue;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(12), dp(12), dp(12), dp(12));
            row.setOnClickListener(v -> {
                sheet.dismiss();
                activeMode = t.mode;
                getPrefs().edit().putString(TopBarSettingsHelper.KEY_MODE, activeMode).apply();
                insertPromptPrefix(t.promptTemplate);
                UiSyncBridge.refreshStatus(this, composerRefs);
            });

            FrameLayout iconWrap = new FrameLayout(this);
            iconWrap.setLayoutParams(new LinearLayout.LayoutParams(dp(40), dp(40)));
            GradientDrawable iconBg = new GradientDrawable();
            iconBg.setCornerRadius(dp(12));
            iconBg.setColor(BG_GOLDEN_SOFT);
            iconWrap.setBackground(iconBg);

            ImageView iv = new ImageView(this);
            iv.setImageDrawable(ToolIconsDrawable.forTool(this, t.iconKey, currentPalette.accent));
            iconWrap.addView(iv, new FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER));
            row.addView(iconWrap);

            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setPadding(dp(14), 0, 0, 0);
            col.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView title = new TextView(this);
            title.setText(t.title);
            title.setTextColor(TEXT_DARK);
            title.setTextSize(15f);
            title.setTypeface(Typeface.DEFAULT_BOLD);
            col.addView(title);

            TextView sub = new TextView(this);
            sub.setText(t.subtitle);
            sub.setTextColor(TEXT_MUTED);
            sub.setTextSize(12f);
            col.addView(sub);

            row.addView(col);
            box.addView(row);
        }

        scroll.addView(box);
        sheet.setContentView(scroll);
        sheet.show();
    }

    private View makeBigCardTile(String iconKey, String label, Runnable onClick) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER);
        tile.setPadding(dp(10), dp(18), dp(10), dp(18));

        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setCornerRadius(dp(22));
        cardBg.setColor(BG_GOLDEN_SOFT);
        cardBg.setStroke(dp(1), GOLD_BORDER);
        tile.setBackground(cardBg);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMargins(dp(4), 0, dp(4), 0);
        tile.setLayoutParams(lp);
        tile.setOnClickListener(v -> onClick.run());

        ImageView iv = new ImageView(this);
        iv.setImageDrawable(ToolIconsDrawable.forTool(this, iconKey, TEXT_DARK));
        tile.addView(iv, new LinearLayout.LayoutParams(dp(28), dp(28)));

        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextColor(TEXT_DARK);
        tv.setTextSize(13f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setPadding(0, dp(8), 0, 0);
        tile.addView(tv);
        return tile;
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
            lastSpokenLocaleTag = "ur-PK";
        } else if ("Urdu".equalsIgnoreCase(replyLanguageHint)) {
            replyLanguageHint = "English";
            lastSpokenLocaleTag = "en-US";
        } else {
            replyLanguageHint = "Auto";
            lastSpokenLocaleTag = "ur-PK";
        }
        getPrefs().edit().putString(KEY_REPLY_LANG_HINT, replyLanguageHint).apply();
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

    @Override
    public boolean isNetworkAvailable() {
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
        saveBookmarks();
        if (speechRecognizer != null && isListeningVoice) {
            speechRecognizer.stopListening();
            isListeningVoice = false;
        }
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
        syncLiveEngineState();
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
        saveBookmarks();
        if (speechRecognizer != null) {
            speechRecognizer.destroy();
            speechRecognizer = null;
        }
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
            @Override public void onSpeakingStarted(String engine, String language) {
                if (liveBtn != null) liveBtn.setText("Stop");
            }
            @Override public void onSpeakingFinished() {
                if (liveBtn != null) liveBtn.setText(ttsEnabled ? "Live" : "Mute");
            }
            @Override public void onFallbackUsed(String reason) {}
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

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_PERM && grantResults.length > 0
                && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, "مائیک کی اجازت مل گئی", Toast.LENGTH_SHORT).show();
        }
    }

    private void showAttachmentDialog() {
        String[] options = {"Photo (Gallery)", "Video (Gallery)", "Camera Photo", "Record Audio"};
        new AlertDialog.Builder(this)
                .setTitle("Attach Media")
                .setItems(options, (d, which) -> {
                    if (which == 0) {
                        pickMedia(Intent.ACTION_PICK, "image/*", REQ_PICK_IMAGE, "Select Photo");
                    } else if (which == 1) {
                        pickMedia(Intent.ACTION_PICK, "video/*", REQ_PICK_VIDEO, "Select Video");
                    } else if (which == 2) {
                        Intent intent = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
                        try {
                            File camDir = new File(getCacheDir(), "camera");
                            if (!camDir.exists()) camDir.mkdirs();
                            File photoFile = new File(camDir, "capture_" + System.currentTimeMillis() + ".jpg");
                            pendingCameraUri = Uri.fromFile(photoFile);
                            intent.putExtra(MediaStore.EXTRA_OUTPUT, pendingCameraUri);
                            intent.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
                            startActivityForResult(intent, REQ_CAPTURE_IMAGE);
                        } catch (Exception e) {
                            pendingCameraUri = null;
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

    private void pickMedia(String action, String type, int reqCode, String title) {
        Intent intent = new Intent(action);
        intent.setType(type);
        try {
            startActivityForResult(Intent.createChooser(intent, title), reqCode);
        } catch (Exception e) {
            Toast.makeText(this, "Media picker unavailable", Toast.LENGTH_SHORT).show();
        }
    }

    private void startVoiceInput() {
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, lastSpokenLocaleTag);
        try {
            startActivityForResult(intent, REQ_SPEECH);
        } catch (Exception e) {
            Toast.makeText(this, "Speech input unavailable", Toast.LENGTH_SHORT).show();
        }
    }

    private void toggleLiveVoice() {
        ttsEnabled = !ttsEnabled;
        getPrefs().edit().putBoolean(TopBarSettingsHelper.KEY_TTS_ENABLED, ttsEnabled).apply();
        if (voiceHelper != null) voiceHelper.setMuted(!ttsEnabled);
        if (liveBtn != null) liveBtn.setText(ttsEnabled ? "Live" : "Mute");
    }

    private void sendMessageFlow() {
        if (isSending) return;
        String prompt = promptInput.getText().toString().trim();
        if (TextUtils.isEmpty(prompt) && attachedUri == null) {
            Toast.makeText(this, "Enter text or attach media", Toast.LENGTH_SHORT).show();
            return;
        }
        lastPrompt = prompt;
        String displayPrompt = attachedUri != null
                ? (TextUtils.isEmpty(prompt) ? "[" + attachedType + "]" : prompt + " [" + attachedType + "]")
                : prompt;

        addBubble("You", displayPrompt, true);
        promptInput.setText("");
        clearAttachment();

        isSending = true;
        sendBtn.setEnabled(false);

        aiExecutor.execute(() -> {
            String reply;
            try {
                if (!isNetworkAvailable()) {
                    reply = "انٹرنیٹ دستیاب نہیں ہے۔ کنکشن چیک کریں۔";
                } else {
                    String apiKey = GoldenControlPanel.resolveActiveApiKey(getPrefs());
                    String proxy = getPrefs().getString(GoldenControlPanel.KEY_PROXY_URL, "").trim();
                    String base = invokeGeminiClient(prompt, activeMode, replyLanguageHint);
                    if (TextUtils.isEmpty(base)) {
                        reply = apiKey.isEmpty()
                                ? "API Key محفوظ نہیں ہے۔ Panel سے کی ڈالیں۔"
                                : "موڈ (" + activeMode + ")" + (proxy.isEmpty() ? "" : " • Proxy") + ": " + displayPrompt;
                    } else {
                        reply = base;
                    }
                }
            } catch (Throwable t) {
                reply = "جواب تیار کرتے وقت مسئلہ آیا: " + t.getMessage();
            }

            final String finalReply = reply;
            runOnUiThread(() -> {
                isSending = false;
                sendBtn.setEnabled(true);
                lastReply = finalReply;
                addBubble("اے آئی", finalReply, false);
                if (ttsEnabled) {
                    speakSafe(finalReply);
                }
            });
        });
    }

    private String invokeGeminiClient(String prompt, String mode, String langHint) {
        try {
            Class<?> cls = Class.forName("com.vlogai.assistant.GeminiClient");
            for (Method m : cls.getMethods()) {
                if ("ask".equals(m.getName()) && m.getParameterCount() == 4) {
                    Object res = m.invoke(null, this, prompt, mode, langHint);
                    return res != null ? res.toString() : "";
                }
            }
        } catch (Throwable ignored) {
        }
        return "";
    }

    private void addBubble(String sender, String text, boolean isUser) {
        chatHistory.add(sender + ": " + text);
        saveChatHistory();

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(12), dp(10), dp(12), dp(10));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(18));
        bg.setColor(isUser ? BG_GOLDEN_CARD : BG_GOLDEN_SOFT);
        bg.setStroke(dp(1), GOLD_BORDER);
        box.setBackground(bg);

        TextView tv = new TextView(this);
        tv.setText(sender + ": " + text);
        tv.setTextColor(TEXT_DARK);
        tv.setTextSize(14f);
        box.addView(tv);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setPadding(0, dp(6), 0, 0);

        actions.addView(makeActionLabel("Copy", () -> copyToClipboard("musa_msg", text)));
        actions.addView(makeActionLabel("Save", () -> {
            bookmarks.add(sender + ": " + text);
            saveBookmarks();
            Toast.makeText(this, "Saved to bookmarks", Toast.LENGTH_SHORT).show();
        }));
        if (!isUser) {
            actions.addView(makeActionLabel("Speak", () -> speakSafe(text)));
        }

        box.addView(actions);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(10);
        chatMessages.addView(box, lp);
        LiveAppEngine.playEntryAnimation(this, getPrefs(), box);
        chatScroll.post(() -> chatScroll.fullScroll(View.FOCUS_DOWN));
    }

    private TextView makeActionLabel(String label, Runnable onClick) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextColor(GOLD_ACCENT);
        tv.setTextSize(11f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setPadding(0, 0, dp(14), 0);
        tv.setOnClickListener(v -> onClick.run());
        return tv;
    }

    private void setAttachment(Uri uri, String type) {
        attachedUri = uri;
        attachedType = type;
        if (attachmentChip != null) {
            attachmentChip.setText("Attached: " + type + "  ✕");
            attachmentChip.setVisibility(View.VISIBLE);
        }
        adjustChatBottomPadding();
    }

    private void clearAttachment() {
        attachedUri = null;
        attachedType = "";
        if (attachmentChip != null) {
            attachmentChip.setVisibility(View.GONE);
            attachmentChip.setText("");
        }
        adjustChatBottomPadding();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != Activity.RESULT_OK) return;

        if (requestCode == REQ_SPEECH && data != null) {
            ArrayList<String> matches = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if (matches != null && !matches.isEmpty()) {
                promptInput.setText(matches.get(0));
                promptInput.setSelection(promptInput.getText().length());
                sendMessageFlow();
            }
        } else if (requestCode == REQ_PICK_IMAGE && data != null && data.getData() != null) {
            setAttachment(data.getData(), "Image");
        } else if (requestCode == REQ_PICK_VIDEO && data != null && data.getData() != null) {
            setAttachment(data.getData(), "Video");
        } else if (requestCode == REQ_CAPTURE_IMAGE) {
            Uri uri = (data != null && data.getData() != null) ? data.getData() : pendingCameraUri;
            if (uri == null && data != null && data.getExtras() != null) {
                Object bmpObj = data.getExtras().get("data");
                if (bmpObj instanceof Bitmap) {
                    try {
                        File camDir = new File(getCacheDir(), "camera");
                        if (!camDir.exists()) camDir.mkdirs();
                        File outFile = new File(camDir, "thumb_" + System.currentTimeMillis() + ".jpg");
                        FileOutputStream fos = new FileOutputStream(outFile);
                        ((Bitmap) bmpObj).compress(Bitmap.CompressFormat.JPEG, 100, fos);
                        fos.flush();
                        fos.close();
                        uri = Uri.fromFile(outFile);
                    } catch (Throwable ignored) {
                    }
                }
            }
            pendingCameraUri = null;
            if (uri != null) {
                setAttachment(uri, "Camera Photo");
            } else {
                Toast.makeText(this, "Camera photo cancelled", Toast.LENGTH_SHORT).show();
            }
        } else if (requestCode == REQ_RECORD_AUDIO && data != null && data.getData() != null) {
            setAttachment(data.getData(), "Audio");
        }
    }

    private void saveChatHistory() {
        try {
            JSONArray arr = new JSONArray(chatHistory);
            getPrefs().edit().putString(KEY_CHAT_SNAPSHOT, arr.toString()).apply();
        } catch (Throwable ignored) {
        }
    }

    private void restoreChatHistory(SharedPreferences prefs) {
        String raw = prefs.getString(KEY_CHAT_SNAPSHOT, "");
        if (TextUtils.isEmpty(raw)) return;
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                String line = arr.optString(i, "");
                if (!TextUtils.isEmpty(line)) {
                    chatHistory.add(line);
                    TextView tv = new TextView(this);
                    tv.setText(line);
                    tv.setTextColor(TEXT_DARK);
                    tv.setTextSize(13f);
                    tv.setPadding(dp(10), dp(6), dp(10), dp(6));
                    chatMessages.addView(tv);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private void loadTrainingMeta(SharedPreferences prefs) {
        String raw = prefs.getString(KEY_TRAINING_META, "[]");
        try {
            trainingMeta = new JSONArray(raw);
        } catch (Throwable ignored) {
            trainingMeta = new JSONArray();
        }
    }

    private void loadBookmarks(SharedPreferences prefs) {
        bookmarks.clear();
        String raw = prefs.getString(KEY_BOOKMARKS_JSON, "[]");
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) bookmarks.add(arr.optString(i, ""));
        } catch (Throwable ignored) {
        }
    }

    private void saveBookmarks() {
        getPrefs().edit().putString(KEY_BOOKMARKS_JSON, new JSONArray(bookmarks).toString()).apply();
    }

    private String getSessionStatsJson() {
        return UiSyncBridge.buildStatsText(this);
    }

    @Override public MainActivity activity() { return this; }
    @Override public SharedPreferences prefs() { return getPrefs(); }
    @Override public LiveAppEngine.ThemePalette palette() { return currentPalette; }
    @Override public String activeMode() { return activeMode; }
    @Override public boolean isListeningVoice() { return isListeningVoice; }
    @Override public boolean ttsEnabled() { return ttsEnabled; }
    @Override public String replyLanguageHint() { return replyLanguageHint; }
    @Override public int messageCount() { return chatHistory.size(); }
    @Override public int bookmarkCount() { return bookmarks.size(); }
    @Override public int trainingCount() { return trainingMeta.length(); }

    @Override public int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override public int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override public void onQuickChip(String label) { handleQuickChip(label); }
    @Override public void onOpenToolsSheet() { showLiveToolsSheet(); }
    @Override public void onOpenPanel() { openGoldenControlPanel(); }
    @Override public void onToggleMic() { toggleVoiceRecordingAndReply(); }
    @Override public void onSend() { sendMessageFlow(); }
    @Override public void onToggleLive() { toggleLiveVoice(); }

    @Override public void onSpeakLastReply() {
        if (!TextUtils.isEmpty(lastReply)) {
            speakSafe(lastReply);
            Toast.makeText(this, "Speaking last reply", Toast.LENGTH_SHORT).show();
        }
    }

    @Override public void onClearAttachment() { clearAttachment(); }

    @Override public void onDraftChanged(String text) {
        getPrefs().edit().putString(KEY_DRAFT, text).apply();
    }

    @Override public void onComposerHeightChanged() { adjustChatBottomPadding(); }

    @Override
    public void onModeChanged(String mode) {
        activeMode = mode;
        getPrefs().edit().putString(TopBarSettingsHelper.KEY_MODE, mode).apply();
        UiSyncBridge.refreshStatus(this, composerRefs);
        Toast.makeText(this, "Mode: " + mode, Toast.LENGTH_SHORT).show();
    }

    public void onModeSelected(String mode) {
        onModeChanged(mode);
    }

    public void onOpenSettingsPanel() {
        openGoldenControlPanel();
    }

    @Override
    public void onOpenSection(String section) {
        if ("panel".equalsIgnoreCase(section) || "settings".equalsIgnoreCase(section)) {
            openGoldenControlPanel();
        } else {
            Toast.makeText(this, section, Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onSettingsSaved() {
        syncLiveEngineState();
    }

    @Override
    public void onNewChatClicked() {
        if (chatMessages != null) {
            chatMessages.removeAllViews();
        }
        chatHistory.clear();
        getPrefs().edit().remove(KEY_CHAT_SNAPSHOT).apply();
        Toast.makeText(this, "New chat started", Toast.LENGTH_SHORT).show();
    }

    @Override
    public void onMenuClicked() {
        showLiveToolsSheet();
    }

    public void onClearChatRequested() {
        onNewChatClicked();
    }
}

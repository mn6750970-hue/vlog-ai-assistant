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

import java.io.ByteArrayOutputStream;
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

    private FrameLayout rootLayout;
    private View topBarView;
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
        chatMessages.setPadding(dp(14), dp(12), dp(14), dp(138));
        chatScroll.addView(chatMessages);

        mainCol.addView(chatScroll);
        rootLayout.addView(mainCol);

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
        plusBtn.setOnClickListener(v -> showLiveToolsSheet());
        pill.addView(plusBtn);

        promptInput = new EditText(this);
        promptInput.setHint(prefs.getString(GoldenControlPanel.KEY_COMPOSER_HINT, "اے آئی سے پوچھیں..."));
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
                getPrefs().edit().putString(KEY_DRAFT, s.toString()).apply();
            }
        });
        pill.addView(promptInput);

        Button micBtn = makeRoundBtn("Mic", BG_GOLDEN_CARD, TEXT_DARK);
        micBtn.setOnClickListener(v -> startVoiceInput());
        pill.addView(micBtn);

        sendBtn = makeRoundBtn(prefs.getString(GoldenControlPanel.KEY_SEND_LABEL, "Send"),
                currentPalette.accent, BG_WHITE);
        sendBtn.setOnClickListener(v -> sendMessageFlow());
        pill.addView(sendBtn);

        liveBtn = makeRoundBtn(ttsEnabled ? "Live" : "Mute", BG_GOLDEN_CARD, currentPalette.accent);
        liveBtn.setOnClickListener(v -> toggleLiveVoice());
        liveBtn.setOnLongClickListener(v -> {
            if (!TextUtils.isEmpty(lastReply) && voiceHelper != null) {
                voiceHelper.speak(lastReply, lastSpokenLocaleTag);
                Toast.makeText(this, "Speaking last reply", Toast.LENGTH_SHORT).show();
            }
            return true;
        });
        pill.addView(liveBtn);

        composerDock.addView(pill);
        rootLayout.addView(composerDock);

        setContentView(rootLayout);
        MusaGoldenOverlayHelper.attachToActivity(this);
        restoreChatHistory(prefs);
        requestBasicPermissions();
    }

    private SharedPreferences getPrefs() {
        return getSharedPreferences(LiveAppEngine.PREFS_NAME, Context.MODE_PRIVATE);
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

        String[] chips = {
                "Summarize", "Translate", "CodeFix", "UrduReply",
                "Retry", "Search", "Bookmarks", "Export", "Lang", "Stats", "Panel"
        };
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
            @Override
            public void onSettingsApplied() {
                syncLiveEngineState();
            }

            @Override
            public void onThemeChanged(String themeName) {
                syncLiveEngineState();
            }

            @Override
            public String getHistoryExport() {
                return TextUtils.join("\n", chatHistory);
            }

            @Override
            public void onClearHistory() {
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
        if (promptInput != null) {
            promptInput.setHint(prefs.getString(GoldenControlPanel.KEY_COMPOSER_HINT, "اے آئی سے پوچھیں..."));
        }
        if (sendBtn != null) {
            sendBtn.setText(prefs.getString(GoldenControlPanel.KEY_SEND_LABEL, "Send"));
        }
        if (liveBtn != null) {
            liveBtn.setText(ttsEnabled ? "Live" : "Mute");
        }
        if (voiceHelper != null) {
            voiceHelper.setMuted(!ttsEnabled);
        }
    }

    private void showLiveToolsSheet() {
        BottomSheetDialog sheet = new BottomSheetDialog(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(14), dp(16), dp(22));
        box.setBackgroundColor(BG_WHITE);

        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setWeightSum(3f);

        topRow.addView(makeSheetTile(ToolIconsDrawable.TOOL_PHOTOS, "Photos", () -> {
            sheet.dismiss();
            pickMedia(Intent.ACTION_PICK, "image/*", REQ_PICK_IMAGE, "Select Photo");
        }));
        topRow.addView(makeSheetTile(ToolIconsDrawable.TOOL_CAMERA, "Camera", () -> {
            sheet.dismiss();
            showAttachmentDialog();
        }));
        topRow.addView(makeSheetTile(ToolIconsDrawable.TOOL_AVATAR, "Voice", () -> {
            sheet.dismiss();
            startVoiceInput();
        }));
        box.addView(topRow);

        List<LiveAppEngine.ToolSpec> tools = LiveAppEngine.loadTools(getPrefs());
        for (LiveAppEngine.ToolSpec t : tools) {
            if (!t.enabled) continue;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(8), dp(10), dp(8), dp(10));
            row.setOnClickListener(v -> {
                sheet.dismiss();
                activeMode = t.mode;
                getPrefs().edit().putString(TopBarSettingsHelper.KEY_MODE, activeMode).apply();
                insertPromptPrefix(t.promptTemplate);
            });

            ImageView iv = new ImageView(this);
            iv.setImageDrawable(ToolIconsDrawable.forTool(this, t.iconKey, currentPalette.accent));
            row.addView(iv, new LinearLayout.LayoutParams(dp(26), dp(26)));

            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setPadding(dp(12), 0, 0, 0);

            TextView title = new TextView(this);
            title.setText(t.title);
            title.setTextColor(TEXT_DARK);
            title.setTextSize(14f);
            col.addView(title);

            TextView sub = new TextView(this);
            sub.setText(t.subtitle);
            sub.setTextColor(TEXT_MUTED);
            sub.setTextSize(11f);
            col.addView(sub);

            row.addView(col);
            box.addView(row);
        }

        sheet.setContentView(box);
        sheet.show();
    }

    private View makeSheetTile(String iconKey, String label, Runnable onClick) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER);
        tile.setPadding(dp(8), dp(12), dp(8), dp(12));
        tile.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        tile.setOnClickListener(v -> onClick.run());

        ImageView iv = new ImageView(this);
        iv.setImageDrawable(ToolIconsDrawable.forTool(this, iconKey, currentPalette.accent));
        tile.addView(iv, new LinearLayout.LayoutParams(dp(28), dp(28)));

        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextColor(TEXT_DARK);
        tv.setTextSize(12f);
        tv.setPadding(0, dp(4), 0, 0);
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
        saveBookmarks();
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
                        pickMedia(Intent.ACTION_PICK, "image/*", REQ_PICK_IMAGE, "Select Photo");
                    } else if (which == 1) {
                        pickMedia(Intent.ACTION_PICK, "video/*", REQ_PICK_VIDEO, "Select Video");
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
        if (voiceHelper != null) {
            voiceHelper.setMuted(!ttsEnabled);
        }
        if (liveBtn != null) {
            liveBtn.setText(ttsEnabled ? "Live" : "Mute");
        }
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
                if (ttsEnabled && voiceHelper != null) {
                    voiceHelper.speak(finalReply, lastSpokenLocaleTag);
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

        TextView copyTv = makeActionLabel("Copy", () -> copyToClipboard("musa_msg", text));
        actions.addView(copyTv);

        TextView saveTv = makeActionLabel("Save", () -> {
            bookmarks.add(sender + ": " + text);
            saveBookmarks();
            Toast.makeText(this, "Saved to bookmarks", Toast.LENGTH_SHORT).show();
        });
        actions.addView(saveTv);

        if (!isUser) {
            TextView speakTv = makeActionLabel("Speak", () -> {
                if (voiceHelper != null) {
                    voiceHelper.speak(text, lastSpokenLocaleTag);
                }
            });
            actions.addView(speakTv);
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
    }

    private void clearAttachment() {
        attachedUri = null;
        attachedType = "";
        if (attachmentChip != null) {
            attachmentChip.setVisibility(View.GONE);
            attachmentChip.setText("");
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != Activity.RESULT_OK || data == null) return;

        if (requestCode == REQ_SPEECH) {
            ArrayList<String> matches = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if (matches != null && !matches.isEmpty()) {
                promptInput.setText(matches.get(0));
                promptInput.setSelection(promptInput.getText().length());
                sendMessageFlow();
            }
        } else if (requestCode == REQ_PICK_IMAGE && data.getData() != null) {
            setAttachment(data.getData(), "Image");
        } else if (requestCode == REQ_PICK_VIDEO && data.getData() != null) {
            setAttachment(data.getData(), "Video");
        } else if (requestCode == REQ_CAPTURE_IMAGE) {
            Uri uri = data.getData();
            if (uri == null && data.getExtras() != null) {
                Object bmpObj = data.getExtras().get("data");
                if (bmpObj instanceof Bitmap) {
                    ByteArrayOutputStream baos = new ByteArrayOutputStream();
                    ((Bitmap) bmpObj).compress(Bitmap.CompressFormat.JPEG, 85, baos);
                    String path = MediaStore.Images.Media.insertImage(
                            getContentResolver(), (Bitmap) bmpObj, "musa_cam_" + System.currentTimeMillis(), null);
                    if (!TextUtils.isEmpty(path)) uri = Uri.parse(path);
                }
            }
            setAttachment(uri, "Camera Photo");
        } else if (requestCode == REQ_RECORD_AUDIO && data.getData() != null) {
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
            for (int i = 0; i < arr.length(); i++) {
                bookmarks.add(arr.optString(i, ""));
            }
        } catch (Throwable ignored) {
        }
    }

    private void saveBookmarks() {
        getPrefs().edit().putString(KEY_BOOKMARKS_JSON, new JSONArray(bookmarks).toString()).apply();
    }

    private String getSessionStatsJson() {
        SharedPreferences prefs = getPrefs();
        boolean hasKey = !TextUtils.isEmpty(GoldenControlPanel.resolveActiveApiKey(prefs));
        boolean hasProxy = !TextUtils.isEmpty(prefs.getString(GoldenControlPanel.KEY_PROXY_URL, "").trim());
        return "Mode: " + activeMode
                + " | Net: " + (isNetworkAvailable() ? "Online" : "Offline")
                + " | API: " + (hasKey ? "Ready" : "Missing")
                + " | Proxy: " + (hasProxy ? "On" : "Off")
                + " | Messages: " + chatHistory.size()
                + " | Bookmarks: " + bookmarks.size()
                + " | Lang: " + replyLanguageHint;
    }

    private Button makeRoundBtn(String text, int bgColor, int textColor) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextColor(textColor);
        b.setTextSize(12f);
        b.setMinimumWidth(0);
        b.setMinimumHeight(0);
        b.setPadding(dp(10), dp(8), dp(10), dp(8));
        GradientDrawable gd = new GradientDrawable();
        gd.setCornerRadius(dp(20));
        gd.setColor(bgColor);
        gd.setStroke(dp(1), GOLD_BORDER);
        b.setBackground(gd);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(42));
        lp.leftMargin = dp(4);
        b.setLayoutParams(lp);
        return b;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override
    public void onModeSelected(String mode) {
        activeMode = mode;
        getPrefs().edit().putString(TopBarSettingsHelper.KEY_MODE, mode).apply();
        Toast.makeText(this, "Mode: " + mode, Toast.LENGTH_SHORT).show();
    }

    @Override
    public void onOpenSettingsPanel() {
        openGoldenControlPanel();
    }

    @Override
    public void onClearChatRequested() {
        chatMessages.removeAllViews();
        chatHistory.clear();
        getPrefs().edit().remove(KEY_CHAT_SNAPSHOT).apply();
    }
}

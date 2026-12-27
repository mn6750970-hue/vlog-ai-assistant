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
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognizerIntent;
import android.speech.tts.TextToSpeech;
import android.text.InputType;
import android.view.Gravity;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

public class AdminBackstageActivity extends AppCompatActivity {

    private static final String AUTH_PREFS = "vlog_ai_auth_prefs";
    private static final String KEY_BEARER = "bearer_token";
    private static final String KEY_CONFIG_URL = "config_url";
    private static final String KEY_GEMINI_API = "gemini_api_key";
    private static final String KEY_GEMINI_KEYS = "gemini_api_keys_list";
    private static final String KEY_ACTIVE_KEY_IDX = "gemini_active_key_idx";

    private AdminConfigClient adminClient;
    private AdminConfigClient.Config currentConfig;
    private GeminiClient geminiClient;

    private TextToSpeech tts;
    private boolean ttsReady = false;

    private TextView clockText;
    private TextView tzChip;
    private TextView summaryText;
    private TextView logText;
    private EditText pillInput;

    private String bearerToken = "";
    private String configUrl = "";
    private String geminiApiKey = "";
    private final String[] geminiKeys = new String[4];
    private int activeKeyIndex = 0;

    private String lastReply = "";
    private String auditLog = "Ready.";
    private boolean usePkt = true;
    private boolean liveVoiceMode = false;

    private final Handler clockHandler = new Handler(Looper.getMainLooper());
    private final Runnable clockRunnable = new Runnable() {
        @Override
        public void run() {
            updateClock();
            clockHandler.postDelayed(this, 1000L);
        }
    };

    private final ActivityResultLauncher<String> micPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) {
                    launchSpeechRecognizer();
                } else {
                    Toast.makeText(this, "مائیک کی اجازت ضروری ہے", Toast.LENGTH_SHORT).show();
                }
            });

    private final ActivityResultLauncher<Intent> speechLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    ArrayList<String> matches = result.getData()
                            .getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
                    if (matches != null && !matches.isEmpty()) {
                        String spoken = matches.get(0).trim();
                        pillInput.setText(spoken);
                        askGemini(spoken);
                    }
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        adminClient = new AdminConfigClient();
        geminiClient = new GeminiClient();
        loadAuthPrefs();
        loadGeminiKeys();

        AdminConfigClient.Config cached = adminClient.loadLocalConfig(this);
        currentConfig = cached != null
                ? cached
                : new AdminConfigClient.Config("", true, "default", configUrl, "", adminClient.getTrainingSamples());

        if (configUrl.isEmpty() && !currentConfig.trainingUrl.isEmpty()) {
            configUrl = currentConfig.trainingUrl;
        }

        initTts();
        setContentView(buildScreen());
        updateSummary();
        updateClock();
        clockHandler.postDelayed(clockRunnable, 1000L);
    }

    private void loadAuthPrefs() {
        SharedPreferences sp = getSharedPreferences(AUTH_PREFS, MODE_PRIVATE);
        bearerToken = sp.getString(KEY_BEARER, "");
        configUrl = sp.getString(KEY_CONFIG_URL, "");
        geminiApiKey = sp.getString(KEY_GEMINI_API, "");
    }

    private void saveAuthPrefs() {
        getSharedPreferences(AUTH_PREFS, MODE_PRIVATE)
                .edit()
                .putString(KEY_BEARER, bearerToken)
                .putString(KEY_CONFIG_URL, configUrl)
                .putString(KEY_GEMINI_API, getActiveGeminiKey())
                .apply();
    }

    private void loadGeminiKeys() {
        SharedPreferences sp = getSharedPreferences(AUTH_PREFS, MODE_PRIVATE);
        activeKeyIndex = sp.getInt(KEY_ACTIVE_KEY_IDX, 0);
        if (activeKeyIndex < 0 || activeKeyIndex >= 4) activeKeyIndex = 0;

        String packed = sp.getString(KEY_GEMINI_KEYS, "");
        for (int i = 0; i < 4; i++) geminiKeys[i] = "";

        if (!packed.isEmpty()) {
            String[] parts = packed.split("\\n", -1);
            for (int i = 0; i < Math.min(4, parts.length); i++) {
                geminiKeys[i] = parts[i].trim();
            }
        } else if (geminiApiKey != null && !geminiApiKey.isEmpty()) {
            geminiKeys[0] = geminiApiKey.trim();
        }
        geminiApiKey = getActiveGeminiKey();
    }

    private void saveGeminiKeys() {
        String packed = (geminiKeys[0] == null ? "" : geminiKeys[0].trim()) + "\n"
                + (geminiKeys[1] == null ? "" : geminiKeys[1].trim()) + "\n"
                + (geminiKeys[2] == null ? "" : geminiKeys[2].trim()) + "\n"
                + (geminiKeys[3] == null ? "" : geminiKeys[3].trim());

        geminiApiKey = getActiveGeminiKey();
        getSharedPreferences(AUTH_PREFS, MODE_PRIVATE)
                .edit()
                .putString(KEY_GEMINI_KEYS, packed)
                .putInt(KEY_ACTIVE_KEY_IDX, activeKeyIndex)
                .putString(KEY_GEMINI_API, geminiApiKey)
                .apply();
    }

    private String getActiveGeminiKey() {
        if (geminiKeys[activeKeyIndex] != null && !geminiKeys[activeKeyIndex].isEmpty()) {
            return geminiKeys[activeKeyIndex];
        }
        for (int i = 0; i < 4; i++) {
            if (geminiKeys[i] != null && !geminiKeys[i].isEmpty()) {
                return geminiKeys[i];
            }
        }
        return "";
    }

    private int countSavedKeys() {
        int count = 0;
        for (String k : geminiKeys) {
            if (k != null && !k.trim().isEmpty()) count++;
        }
        return count;
    }

    private void initTts() {
        tts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) {
                int res = tts.setLanguage(new Locale("ur", "PK"));
                if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                    res = tts.setLanguage(new Locale("hi", "IN"));
                }
                if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                    tts.setLanguage(Locale.getDefault());
                }
                tts.setSpeechRate(0.95f);
                ttsReady = true;
            }
        });
    }

    private void speakIfEnabled(String text) {
        if (currentConfig.ttsEnabled && ttsReady && tts != null && text != null && !text.isEmpty()) {
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "app_mousa_tts");
        }
    }

    private void stopSpeaking() {
        if (tts != null) {
            tts.stop();
        }
    }

    private LinearLayout buildScreen() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#F4F5F7"));

        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(18, 18, 18, 12);

        Button menuBtn = new Button(this);
        menuBtn.setText("≡");
        menuBtn.setOnClickListener(v -> openNavigationDrawerDialog());
        topBar.addView(menuBtn);

        TextView title = new TextView(this);
        title.setText("App Mousa");
        title.setTextSize(19f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        topBar.addView(title, titleLp);

        Button quickSyncBtn = new Button(this);
        quickSyncBtn.setText("Sync");
        quickSyncBtn.setOnClickListener(v -> syncRemoteConfig(configUrl));
        topBar.addView(quickSyncBtn);
        root.addView(topBar);

        ScrollView scroll = new ScrollView(this);
        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        root.addView(scroll, scrollLp);

        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(22, 10, 22, 24);
        scroll.addView(container);

        HorizontalScrollView metaScroll = new HorizontalScrollView(this);
        LinearLayout metaRow = new LinearLayout(this);
        metaRow.setOrientation(LinearLayout.HORIZONTAL);
        metaRow.setPadding(0, 0, 0, 14);

        tzChip = new TextView(this);
        tzChip.setText("PKT (UTC+5) v");
        tzChip.setPadding(24, 12, 24, 12);
        tzChip.setBackground(pillBg("#FFFFFF", "#E5E7EB"));
        tzChip.setOnClickListener(v -> {
            usePkt = !usePkt;
            tzChip.setText(usePkt ? "PKT (UTC+5) v" : "UTC+3 v");
            updateClock();
        });
        metaRow.addView(tzChip);

        clockText = new TextView(this);
        clockText.setTextColor(Color.parseColor("#D9534F"));
        clockText.setTypeface(Typeface.DEFAULT_BOLD);
        clockText.setPadding(24, 12, 24, 12);
        clockText.setBackground(pillBg("#FFFFFF", "#E5E7EB"));
        LinearLayout.LayoutParams clockLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        clockLp.setMarginStart(12);
        metaRow.addView(clockText, clockLp);

        metaScroll.addView(metaRow);
        container.addView(metaScroll);

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(16, 20, 16, 20);
        panel.setBackground(pillBg("#FFFFFF", "#ECEEF2"));

        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(3);
        grid.setRowCount(2);

        addTile(grid, "Proxy &\nAuth", "⚙", "#7C5DFA", this::openProxyAuthDialog);
        addTile(grid, "TTS &\nVoice", "🔊", "#FF7A2F", this::openTtsDialog);
        addTile(grid, "Profile &\nPrompt", "👤", "#F59E0B", this::openProfileDialog);
        addTile(grid, "Training\nDataset", "📚", "#EF4444", this::openDatasetDialog);
        addTile(grid, "JSONL\nExport", "📄", "#EAB308", this::openJsonlDialog);
        addTile(grid, "Gemini\nKeys", "🔑", "#2563EB", this::openGeminiKeyDialog);

        panel.addView(grid);
        container.addView(panel);

        LinearLayout actionsRow = new LinearLayout(this);
        actionsRow.setOrientation(LinearLayout.HORIZONTAL);
        actionsRow.setPadding(0, 12, 0, 6);

        Button speakLastBtn = new Button(this);
        speakLastBtn.setText("Speak Last");
        speakLastBtn.setOnClickListener(v -> speakIfEnabled(lastReply));
        LinearLayout.LayoutParams actLp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        actionsRow.addView(speakLastBtn, actLp);

        Button stopBtn = new Button(this);
        stopBtn.setText("Stop Voice");
        stopBtn.setOnClickListener(v -> stopSpeaking());
        actionsRow.addView(stopBtn, actLp);

        Button clearBtn = new Button(this);
        clearBtn.setText("Clear Samples");
        clearBtn.setOnClickListener(v -> confirmClearSamples());
        actionsRow.addView(clearBtn, actLp);
        container.addView(actionsRow);

        summaryText = new TextView(this);
        summaryText.setPadding(6, 12, 6, 8);
        summaryText.setTypeface(Typeface.DEFAULT_BOLD);
        container.addView(summaryText);

        logText = new TextView(this);
        logText.setPadding(18, 18, 18, 18);
        logText.setBackground(pillBg("#FFFFFF", "#E5E7EB"));
        logText.setText("App Mousa تیار ہے۔ نیچے پِل بار سے ٹائپ کریں یا مائیک دبائیں۔");
        logText.setTextIsSelectable(true);
        logText.setOnLongClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("app_mousa_reply", logText.getText()));
                Toast.makeText(this, "کاپی ہو گیا", Toast.LENGTH_SHORT).show();
            }
            return true;
        });
        container.addView(logText);

        LinearLayout pillBar = new LinearLayout(this);
        pillBar.setOrientation(LinearLayout.HORIZONTAL);
        pillBar.setGravity(Gravity.CENTER_VERTICAL);
        pillBar.setPadding(16, 10, 16, 10);
        pillBar.setBackground(pillBg("#FFFFFF", "#D1D5DB"));
        LinearLayout.LayoutParams pillLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        pillLp.setMargins(18, 8, 18, 18);

        Button plusBtn = new Button(this);
        plusBtn.setText("+");
        plusBtn.setOnClickListener(v -> openPlusMenuDialog());
        pillBar.addView(plusBtn);

        pillInput = new EditText(this);
        pillInput.setHint("Ask App Mousa...");
        pillInput.setBackgroundColor(Color.TRANSPARENT);
        pillInput.setPadding(14, 8, 14, 8);
        LinearLayout.LayoutParams inLp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        pillBar.addView(pillInput, inLp);

        Button micBtn = new Button(this);
        micBtn.setText("🎙");
        micBtn.setOnClickListener(v -> startVoiceCapture());
        pillBar.addView(micBtn);

        Button liveBtn = new Button(this);
        liveBtn.setText("🔊");
        liveBtn.setOnClickListener(v -> {
            liveVoiceMode = !liveVoiceMode;
            currentConfig = new AdminConfigClient.Config(
                    currentConfig.proxyUrl,
                    liveVoiceMode,
                    currentConfig.activeProfile,
                    currentConfig.trainingUrl,
                    currentConfig.trainingPrompt,
                    adminClient.getTrainingSamples()
            );
            adminClient.saveLocalConfig(this, currentConfig);
            updateSummary();
            Toast.makeText(this, liveVoiceMode ? "لائیو وائس آن" : "لائیو وائس آف", Toast.LENGTH_SHORT).show();
            if (liveVoiceMode) {
                startVoiceCapture();
            } else {
                stopSpeaking();
            }
        });
        pillBar.addView(liveBtn);

        Button sendBtn = new Button(this);
        sendBtn.setText("➤");
        sendBtn.setOnClickListener(v -> askGemini(pillInput.getText().toString().trim()));
        pillBar.addView(sendBtn);

        root.addView(pillBar, pillLp);
        return root;
    }

    private void openNavigationDrawerDialog() {
        String[] items = {
                "Library",
                "Images",
                "Scheduled",
                "Customise",
                "Videos",
                "Notebooks",
                "🛡 Sync & Audit Log",
                "⏹ Stop Voice",
                "⚙ Settings (4 Gemini Keys & TTS)"
        };
        new AlertDialog.Builder(this)
                .setTitle("App Mousa")
                .setItems(items, (d, which) -> {
                    switch (which) {
                        case 0:
                            appendLog("Library: " + adminClient.getTrainingSamples().size() + " samples saved.");
                            break;
                        case 1:
                            appendLog("Images: Ready for future media module.");
                            break;
                        case 2:
                            appendLog("Scheduled: No active tasks.");
                            break;
                        case 3:
                            openProfileDialog();
                            break;
                        case 4:
                            appendLog("Videos: Ready for future media module.");
                            break;
                        case 5:
                            openDatasetDialog();
                            break;
                        case 6:
                            openAuditDialog();
                            break;
                        case 7:
                            stopSpeaking();
                            appendLog("آواز روک دی گئی۔");
                            break;
                        case 8:
                            openGeminiKeyDialog();
                            break;
                    }
                })
                .setNegativeButton("Close", null)
                .show();
    }

    private void openPlusMenuDialog() {
        String[] actions = {"Add Training Sample", "Export JSONL", "Sync Config", "Clear Samples"};
        new AlertDialog.Builder(this)
                .setTitle("Quick Actions")
                .setItems(actions, (d, which) -> {
                    if (which == 0) openDatasetDialog();
                    else if (which == 1) openJsonlDialog();
                    else if (which == 2) syncRemoteConfig(configUrl);
                    else confirmClearSamples();
                })
                .show();
    }

    private void openGeminiKeyDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(36, 18, 36, 6);

        EditText[] inputs = new EditText[4];
        for (int i = 0; i < 4; i++) {
            EditText et = new EditText(this);
            et.setHint("Gemini API Key " + (i + 1));
            et.setText(geminiKeys[i]);
            et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
            inputs[i] = et;
            box.addView(et);
        }

        EditText activeSlotInput = new EditText(this);
        activeSlotInput.setHint("Active Key (1 - 4)");
        activeSlotInput.setInputType(InputType.TYPE_CLASS_NUMBER);
        activeSlotInput.setText(String.valueOf(activeKeyIndex + 1));
        box.addView(activeSlotInput);

        CheckBox ttsCb = new CheckBox(this);
        ttsCb.setText("Enable TTS Voice Reply");
        ttsCb.setChecked(currentConfig.ttsEnabled);
        box.addView(ttsCb);

        new AlertDialog.Builder(this)
                .setTitle("Settings — 4 Gemini Keys & TTS")
                .setView(box)
                .setPositiveButton("Save", (d, w) -> {
                    for (int i = 0; i < 4; i++) {
                        geminiKeys[i] = inputs[i].getText().toString().trim();
                    }
                    int chosen = 1;
                    try {
                        chosen = Integer.parseInt(activeSlotInput.getText().toString().trim());
                    } catch (Exception ignored) { }
                    activeKeyIndex = Math.max(0, Math.min(3, chosen - 1));

                    saveGeminiKeys();
                    saveAuthPrefs();

                    currentConfig = new AdminConfigClient.Config(
                            currentConfig.proxyUrl,
                            ttsCb.isChecked(),
                            currentConfig.activeProfile,
                            currentConfig.trainingUrl,
                            currentConfig.trainingPrompt,
                            adminClient.getTrainingSamples()
                    );
                    adminClient.saveLocalConfig(this, currentConfig);
                    updateSummary();
                    appendLog("4 Gemini Keys اور Active Key #" + (activeKeyIndex + 1) + " محفوظ ہو گئے۔");
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void openAuditDialog() {
        new AlertDialog.Builder(this)
                .setTitle("Sync & Audit Log")
                .setMessage(auditLog)
                .setPositiveButton("Close", null)
                .show();
    }

    private void confirmClearSamples() {
        new AlertDialog.Builder(this)
                .setTitle("Clear Samples")
                .setMessage("کیا آپ تمام محفوظ شدہ ٹریننگ سیمپلز ختم کرنا چاہتے ہیں؟")
                .setPositiveButton("Clear", (d, w) -> {
                    adminClient.getTrainingSamples().clear();
                    adminClient.saveLocalConfig(this, currentConfig);
                    updateSummary();
                    appendLog("تمام سیمپلز صاف کر دیے گئے۔");
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void startVoiceCapture() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO);
            return;
        }
        launchSpeechRecognizer();
    }

    private void launchSpeechRecognizer() {
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNITION_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ur-PK");
        intent.putExtra(RecognizerIntent.EXTRA_PROMPT, "اردو میں بولیں...");
        try {
            speechLauncher.launch(intent);
        } catch (Exception e) {
            Toast.makeText(this, "Speech recognizer دستیاب نہیں", Toast.LENGTH_SHORT).show();
        }
    }

    private void askGemini(String prompt) {
        if (prompt == null || prompt.isEmpty()) {
            Toast.makeText(this, "سوال لکھیں یا بولیں", Toast.LENGTH_SHORT).show();
            return;
        }
        if (countSavedKeys() == 0) {
            openGeminiKeyDialog();
            Toast.makeText(this, "پہلے کم از کم ایک Gemini API Key سیو کریں", Toast.LENGTH_SHORT).show();
            return;
        }

        String urduPrompt = "ہمیشہ سادہ اور واضح اردو میں جواب دیں۔ سوال: " + prompt;
        appendLog("آپ: " + prompt + "\nجواب آرہا ہے...");
        recordAudit("ASK: " + prompt);
        askGeminiWithFallback(urduPrompt, prompt, activeKeyIndex);
    }

    private void askGeminiWithFallback(String urduPrompt, String originalPrompt, int startIdx) {
        int keyIdx = -1;
        for (int offset = 0; offset < 4; offset++) {
            int idx = (startIdx + offset) % 4;
            if (geminiKeys[idx] != null && !geminiKeys[idx].isEmpty()) {
                keyIdx = idx;
                break;
            }
        }

        if (keyIdx == -1) {
            appendLog("کوئی فعال Gemini API Key دستیاب نہیں۔");
            return;
        }

        final int usedIdx = keyIdx;
        geminiClient.ask(geminiKeys[usedIdx], currentConfig.proxyUrl, urduPrompt, new GeminiClient.ResponseCallback() {
            @Override
            public void onSuccess(String reply) {
                runOnUiThread(() -> {
                    activeKeyIndex = usedIdx;
                    saveGeminiKeys();
                    updateSummary();
                    lastReply = reply;
                    appendLog("آپ: " + originalPrompt + "\n\nApp Mousa (Key #" + (usedIdx + 1) + "): " + reply);
                    recordAudit("REPLY OK (Key #" + (usedIdx + 1) + ")");
                    speakIfEnabled(reply);
                });
            }

            @Override
            public void onError(String error) {
                runOnUiThread(() -> {
                    recordAudit("KEY #" + (usedIdx + 1) + " ERR: " + error);
                    int nextIdx = (usedIdx + 1) % 4;
                    boolean hasAnother = false;
                    for (int i = 0; i < 4; i++) {
                        if (i != usedIdx && geminiKeys[i] != null && !geminiKeys[i].isEmpty()) {
                            hasAnother = true;
                            break;
                        }
                    }
                    if (hasAnother) {
                        appendLog("Key #" + (usedIdx + 1) + " ناکام، اگلی کی آزمائی جا رہی ہے...");
                        askGeminiWithFallback(urduPrompt, originalPrompt, nextIdx);
                    } else {
                        appendLog("Gemini Error: " + error);
                    }
                });
            }
        });
    }

    private void addTile(GridLayout grid, String label, String glyph, String hexColor, Runnable action) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER_HORIZONTAL);
        tile.setPadding(8, 14, 8, 14);

        GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
        lp.width = 0;
        lp.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
        tile.setLayoutParams(lp);

        TextView icon = new TextView(this);
        icon.setText(glyph);
        icon.setTextSize(22f);
        icon.setTextColor(Color.WHITE);
        icon.setGravity(Gravity.CENTER);
        GradientDrawable badge = new GradientDrawable();
        badge.setShape(GradientDrawable.RECTANGLE);
        badge.setCornerRadius(32f);
        badge.setColor(Color.parseColor(hexColor));
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(120, 120);
        tile.addView(icon, iconLp);

        TextView text = new TextView(this);
        text.setText(label);
        text.setTextSize(12.5f);
        text.setGravity(Gravity.CENTER);
        text.setPadding(0, 12, 0, 0);
        tile.addView(text);

        tile.setOnClickListener(v -> action.run());
        grid.addView(tile);
    }

    private void openProxyAuthDialog() {
        EditText proxyInput = new EditText(this);
        proxyInput.setHint("Proxy URL");
        proxyInput.setText(currentConfig.proxyUrl);

        EditText cfgUrlInput = new EditText(this);
        cfgUrlInput.setHint("Config JSON URL");
        cfgUrlInput.setText(configUrl);

        EditText tokenInput = new EditText(this);
        tokenInput.setHint("Bearer Token (optional)");
        tokenInput.setText(bearerToken);

        LinearLayout box = dialogBox(proxyInput, cfgUrlInput, tokenInput);
        new AlertDialog.Builder(this)
                .setTitle("Proxy & Auth")
                .setView(box)
                .setPositiveButton("Save", (d, w) -> {
                    configUrl = cfgUrlInput.getText().toString().trim();
                    bearerToken = tokenInput.getText().toString().trim();
                    saveAuthPrefs();

                    currentConfig = new AdminConfigClient.Config(
                            proxyInput.getText().toString().trim(),
                            currentConfig.ttsEnabled,
                            currentConfig.activeProfile,
                            configUrl,
                            currentConfig.trainingPrompt,
                            adminClient.getTrainingSamples()
                    );
                    adminClient.saveLocalConfig(this, currentConfig);
                    updateSummary();
                    appendLog("Saved proxy, config URL & token.");
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void syncRemoteConfig(String url) {
        if (url == null || url.trim().isEmpty()) {
            appendLog("Sync skipped: Config URL empty.");
            return;
        }
        appendLog("Syncing config...");
        adminClient.fetchConfig(url.trim(), bearerToken, new AdminConfigClient.ConfigCallback() {
            @Override
            public void onLoaded(AdminConfigClient.Config config) {
                runOnUiThread(() -> {
                    currentConfig = config;
                    adminClient.saveLocalConfig(AdminBackstageActivity.this, config);
                    updateSummary();
                    String msg = "پروفائل ہم آہنگ ہو گیا: " + config.activeProfile;
                    lastReply = msg;
                    appendLog(msg);
                    recordAudit(msg);
                    speakIfEnabled(msg);
                });
            }

            @Override
            public void onError(String error) {
                runOnUiThread(() -> {
                    appendLog("Sync failed: " + error);
                    recordAudit("SYNC ERR: " + error);
                });
            }
        });
    }

    private void openTtsDialog() {
        CheckBox cb = new CheckBox(this);
        cb.setText("Enable TTS Voice");
        cb.setChecked(currentConfig.ttsEnabled);

        EditText sampleSpeech = new EditText(this);
        sampleSpeech.setHint("Test TTS text");
        sampleSpeech.setText("ایپ موسیٰ بیک اسٹیج اردو آواز میں فعال ہے");

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(36, 18, 36, 6);
        box.addView(cb);
        box.addView(sampleSpeech);

        new AlertDialog.Builder(this)
                .setTitle("TTS & Voice")
                .setView(box)
                .setPositiveButton("Apply", (d, w) -> {
                    currentConfig = new AdminConfigClient.Config(
                            currentConfig.proxyUrl,
                            cb.isChecked(),
                            currentConfig.activeProfile,
                            currentConfig.trainingUrl,
                            currentConfig.trainingPrompt,
                            adminClient.getTrainingSamples()
                    );
                    adminClient.saveLocalConfig(this, currentConfig);
                    updateSummary();
                    appendLog("TTS updated: " + cb.isChecked());
                })
                .setNeutralButton("Test Voice", (d, w) -> {
                    if (ttsReady && tts != null) {
                        tts.speak(sampleSpeech.getText().toString(), TextToSpeech.QUEUE_FLUSH, null, "tts_test");
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void openProfileDialog() {
        EditText profileInput = new EditText(this);
        profileInput.setHint("Active Profile");
        profileInput.setText(currentConfig.activeProfile);

        EditText promptInput = new EditText(this);
        promptInput.setHint("System / Training Prompt");
        promptInput.setText(currentConfig.trainingPrompt);

        LinearLayout box = dialogBox(profileInput, promptInput, null);
        new AlertDialog.Builder(this)
                .setTitle("Profile & Prompt")
                .setView(box)
                .setPositiveButton("Save", (d, w) -> {
                    String prof = profileInput.getText().toString().trim();
                    if (prof.isEmpty()) prof = "default";
                    currentConfig = new AdminConfigClient.Config(
                            currentConfig.proxyUrl,
                            currentConfig.ttsEnabled,
                            prof,
                            currentConfig.trainingUrl,
                            promptInput.getText().toString().trim(),
                            adminClient.getTrainingSamples()
                    );
                    adminClient.saveLocalConfig(this, currentConfig);
                    updateSummary();
                    appendLog("Profile saved: " + prof);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void openDatasetDialog() {
        EditText qInput = new EditText(this);
        qInput.setHint("Prompt");
        qInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);

        EditText aInput = new EditText(this);
        aInput.setHint("Expected Response");
        aInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);

        LinearLayout box = dialogBox(qInput, aInput, null);
        new AlertDialog.Builder(this)
                .setTitle("Add Training Sample")
                .setView(box)
                .setPositiveButton("Add", (d, w) -> {
                    adminClient.addTrainingSample(
                            currentConfig.activeProfile,
                            qInput.getText().toString().trim(),
                            aInput.getText().toString().trim()
                    );
                    adminClient.saveLocalConfig(this, currentConfig);
                    updateSummary();
                    appendLog("Sample added. Total: " + adminClient.getTrainingSamples().size());
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void openJsonlDialog() {
        String jsonl = adminClient.exportJsonl(adminClient.getTrainingSamples());
        if (jsonl.isEmpty()) {
            appendLog("No samples to export.");
            return;
        }

        new AlertDialog.Builder(this)
                .setTitle("JSONL Export")
                .setMessage(jsonl)
                .setPositiveButton("Save & Share", (d, w) -> saveAndShareJsonl(jsonl))
                .setNeutralButton("Copy", (d, w) -> {
                    ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) {
                        cm.setPrimaryClip(ClipData.newPlainText("training_jsonl", jsonl));
                        Toast.makeText(this, "JSONL copied", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Close", null)
                .show();
    }

    private void saveAndShareJsonl(String jsonl) {
        try {
            File dir = new File(getExternalFilesDir(null), "datasets");
            if (!dir.exists() && !dir.mkdirs()) dir = getFilesDir();
            File file = new File(dir, "training_dataset.jsonl");
            try (FileOutputStream fos = new FileOutputStream(file)) {
                fos.write(jsonl.getBytes(StandardCharsets.UTF_8));
            }
            Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", file);
            Intent share = new Intent(Intent.ACTION_SEND);
            share.setType("application/jsonl");
            share.putExtra(Intent.EXTRA_STREAM, uri);
            share.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(share, "Share JSONL"));
        } catch (Exception e) {
            appendLog("Export failed: " + e.getMessage());
        }
    }

    private LinearLayout dialogBox(EditText a, EditText b, EditText c) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(36, 18, 36, 6);
        if (a != null) box.addView(a);
        if (b != null) box.addView(b);
        if (c != null) box.addView(c);
        return box;
    }

    private GradientDrawable pillBg(String fillHex, String strokeHex) {
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.RECTANGLE);
        gd.setCornerRadius(36f);
        gd.setColor(Color.parseColor(fillHex));
        gd.setStroke(2, Color.parseColor(strokeHex));
        return gd;
    }

    private void updateClock() {
        SimpleDateFormat sdf = new SimpleDateFormat("hh:mm:ss a", Locale.US);
        sdf.setTimeZone(TimeZone.getTimeZone(usePkt ? "Asia/Karachi" : "Etc/GMT-3"));
        if (clockText != null) {
            clockText.setText(sdf.format(new Date()));
        }
    }

    private void updateSummary() {
        if (summaryText != null) {
            int savedCount = countSavedKeys();
            String keyState = savedCount == 0
                    ? "Missing"
                    : "Key #" + (activeKeyIndex + 1) + " (" + savedCount + "/4)";
            summaryText.setText("Profile: " + currentConfig.activeProfile
                    + " | TTS: " + (currentConfig.ttsEnabled ? "ON" : "OFF")
                    + " | Keys: " + keyState
                    + " | Samples: " + adminClient.getTrainingSamples().size());
        }
    }

    private void recordAudit(String entry) {
        String stamp = new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date());
        auditLog = "[" + stamp + "] " + entry + "\n" + auditLog;
        if (auditLog.length() > 1500) {
            auditLog = auditLog.substring(0, 1500);
        }
    }

    private void appendLog(String line) {
        if (logText != null) {
            logText.setText(line);
        }
    }

    @Override
    protected void onDestroy() {
        clockHandler.removeCallbacks(clockRunnable);
        if (tts != null) {
            tts.stop();
            tts.shutdown();
        }
        super.onDestroy();
    }
}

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
import android.view.ViewGroup;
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
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

public class AdminBackstageActivity extends AppCompatActivity {

    private static final String AUTH_PREFS = "app_mousa_auth_prefs";
    private static final String KEY_BEARER = "bearer_token";
    private static final String KEY_CONFIG_URL = "config_url";
    private static final String KEY_GEMINI_KEYS = "gemini_api_keys_list";
    private static final String KEY_ACTIVE_IDX = "gemini_active_key_idx";
    private static final String KEY_AUTO_LOG_QA = "auto_log_qa_samples";

    private AdminConfigClient adminClient;
    private AdminConfigClient.Config currentConfig;

    private TextToSpeech tts;
    private boolean ttsReady = false;

    private TextView clockText;
    private TextView tzChip;
    private TextView summaryText;
    private TextView logText;
    private EditText pillInput;

    private String bearerToken = "";
    private String configUrl = "";
    private final String[] geminiKeys = new String[4];
    private int activeKeyIndex = 0;
    private boolean autoLogQaToDataset = true;

    private String lastPrompt = "";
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
        loadPrefs();

        AdminConfigClient.Config cached = adminClient.loadLocalConfig(this);
        List<AdminConfigClient.TrainingSample> initialSamples =
                (cached != null && cached.trainingSamples != null)
                        ? new ArrayList<>(cached.trainingSamples)
                        : new ArrayList<>(adminClient.getTrainingSamples());

        String initialProxy = AdminConfigClient.getProxyUrl(this);
        if (initialProxy.isEmpty() && cached != null) {
            initialProxy = cached.proxyUrl;
        }

        currentConfig = cached != null
                ? new AdminConfigClient.Config(
                        initialProxy,
                        cached.ttsEnabled,
                        cached.activeProfile,
                        cached.trainingUrl,
                        cached.trainingPrompt,
                        initialSamples)
                : new AdminConfigClient.Config(initialProxy, true, "default", configUrl, "", initialSamples);

        if (configUrl.isEmpty() && currentConfig.trainingUrl != null && !currentConfig.trainingUrl.isEmpty()) {
            configUrl = currentConfig.trainingUrl;
        }

        initTts();
        setContentView(buildScreen());
        updateSummary();
        updateClock();
        clockHandler.postDelayed(clockRunnable, 1000L);
    }

    private void loadPrefs() {
        SharedPreferences sp = getSharedPreferences(AUTH_PREFS, MODE_PRIVATE);
        bearerToken = sp.getString(KEY_BEARER, "");
        configUrl = sp.getString(KEY_CONFIG_URL, "");
        autoLogQaToDataset = sp.getBoolean(KEY_AUTO_LOG_QA, true);
        activeKeyIndex = clampKeyIndex(sp.getInt(KEY_ACTIVE_IDX, 0));

        for (int i = 0; i < 4; i++) geminiKeys[i] = "";
        String packed = sp.getString(KEY_GEMINI_KEYS, "");
        if (!packed.isEmpty()) {
            String[] parts = packed.split("\\n", -1);
            for (int i = 0; i < Math.min(4, parts.length); i++) {
                geminiKeys[i] = parts[i].trim();
            }
        }

        // Sync with AdminConfigClient single source of truth
        String primary = AdminConfigClient.getPrimaryApiKey(this);
        if (!primary.isEmpty() && geminiKeys[0].isEmpty()) {
            geminiKeys[0] = primary;
        }
        for (int slot = 2; slot <= 4; slot++) {
            String backup = AdminConfigClient.getBackupKey(this, slot);
            if (!backup.isEmpty() && geminiKeys[slot - 1].isEmpty()) {
                geminiKeys[slot - 1] = backup;
            }
        }
    }

    private void savePrefs() {
        activeKeyIndex = clampKeyIndex(activeKeyIndex);
        String packed = safeKey(0) + "\n" + safeKey(1) + "\n" + safeKey(2) + "\n" + safeKey(3);
        getSharedPreferences(AUTH_PREFS, MODE_PRIVATE)
                .edit()
                .putString(KEY_BEARER, bearerToken)
                .putString(KEY_CONFIG_URL, configUrl)
                .putString(KEY_GEMINI_KEYS, packed)
                .putInt(KEY_ACTIVE_IDX, activeKeyIndex)
                .putBoolean(KEY_AUTO_LOG_QA, autoLogQaToDataset)
                .apply();

        // Push to AdminConfigClient unified storage
        String activeKey = safeKey(activeKeyIndex);
        if (!activeKey.isEmpty()) {
            AdminConfigClient.setPrimaryApiKey(this, activeKey);
        } else if (!safeKey(0).isEmpty()) {
            AdminConfigClient.setPrimaryApiKey(this, safeKey(0));
        }
        for (int i = 1; i < 4; i++) {
            if (!safeKey(i).isEmpty()) {
                AdminConfigClient.setBackupKey(this, i + 1, safeKey(i));
            }
        }
    }

    private int clampKeyIndex(int idx) {
        return Math.max(0, Math.min(3, idx));
    }

    private String safeKey(int idx) {
        if (idx < 0 || idx >= 4 || geminiKeys[idx] == null) return "";
        return geminiKeys[idx].trim();
    }

    private int countSavedKeys() {
        int c = 0;
        for (int i = 0; i < 4; i++) {
            if (!safeKey(i).isEmpty()) c++;
        }
        return c;
    }

    private List<AdminConfigClient.TrainingSample> samplesList() {
        if (currentConfig.trainingSamples == null) {
            currentConfig = new AdminConfigClient.Config(
                    currentConfig.proxyUrl,
                    currentConfig.ttsEnabled,
                    currentConfig.activeProfile,
                    currentConfig.trainingUrl,
                    currentConfig.trainingPrompt,
                    new ArrayList<>()
            );
        }
        return currentConfig.trainingSamples;
    }

    private void appendSampleUnique(String profile, String prompt, String response) {
        List<AdminConfigClient.TrainingSample> clientList = adminClient.getTrainingSamples();
        List<AdminConfigClient.TrainingSample> localList = samplesList();
        AdminConfigClient.TrainingSample sample = new AdminConfigClient.TrainingSample(profile, prompt, response);

        boolean sameRef = (clientList == localList);
        if (!sameRef && clientList != null) {
            clientList.add(sample);
        }
        localList.add(sample);
        adminClient.saveLocalConfig(this, currentConfig);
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
        if (tts != null) tts.stop();
    }

    private LinearLayout buildScreen() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#0F1218"));

        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(16, 16, 16, 10);

        Button menuBtn = new Button(this);
        menuBtn.setText("≡");
        menuBtn.setOnClickListener(v -> openNavigationDrawerDialog());
        topBar.addView(menuBtn);

        TextView title = new TextView(this);
        title.setText("App Mousa");
        title.setTextColor(Color.WHITE);
        title.setTextSize(19f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setGravity(Gravity.CENTER);
        topBar.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button quickSyncBtn = new Button(this);
        quickSyncBtn.setText("Sync");
        quickSyncBtn.setOnClickListener(v -> syncRemoteConfig(configUrl));
        topBar.addView(quickSyncBtn);
        root.addView(topBar);

        ScrollView scroll = new ScrollView(this);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(20, 8, 20, 20);
        scroll.addView(container);

        HorizontalScrollView metaScroll = new HorizontalScrollView(this);
        LinearLayout metaRow = new LinearLayout(this);
        metaRow.setOrientation(LinearLayout.HORIZONTAL);
        metaRow.setPadding(0, 0, 0, 12);

        tzChip = new TextView(this);
        tzChip.setText("PKT (UTC+5) v");
        tzChip.setTextColor(Color.WHITE);
        tzChip.setPadding(22, 10, 22, 10);
        tzChip.setBackground(pillBg("#1A1F2B", "#2D3648"));
        tzChip.setOnClickListener(v -> {
            usePkt = !usePkt;
            tzChip.setText(usePkt ? "PKT (UTC+5) v" : "UTC+3 v");
            updateClock();
        });
        metaRow.addView(tzChip);

        clockText = new TextView(this);
        clockText.setTextColor(Color.parseColor("#FF7A7A"));
        clockText.setTypeface(Typeface.DEFAULT_BOLD);
        clockText.setPadding(22, 10, 22, 10);
        clockText.setBackground(pillBg("#1A1F2B", "#2D3648"));
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cLp.setMarginStart(10);
        metaRow.addView(clockText, cLp);

        metaScroll.addView(metaRow);
        container.addView(metaScroll);

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(14, 16, 14, 16);
        panel.setBackground(pillBg("#161B26", "#263042"));

        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(3);
        grid.setRowCount(2);

        addTile(grid, "Proxy &\nAuth", "⚙", "#7C5DFA", this::openProxyAuthDialog);
        addTile(grid, "TTS &\nVoice", "🔊", "#FF7A2F", this::openTtsDialog);
        addTile(grid, "Profile &\nPrompt", "👤", "#F59E0B", this::openProfileDialog);
        addTile(grid, "Training\nDataset", "📚", "#EF4444", this::openDatasetManagerDialog);
        addTile(grid, "JSONL\nExport", "📄", "#EAB308", this::openJsonlDialog);
        addTile(grid, "Gemini\nKeys", "🔑", "#2563EB", this::openGeminiKeyDialog);

        panel.addView(grid);
        container.addView(panel);

        LinearLayout actionsRow = new LinearLayout(this);
        actionsRow.setOrientation(LinearLayout.HORIZONTAL);
        actionsRow.setPadding(0, 10, 0, 6);
        LinearLayout.LayoutParams aLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);

        Button speakBtn = new Button(this);
        speakBtn.setText("Speak Last");
        speakBtn.setOnClickListener(v -> speakIfEnabled(lastReply));
        actionsRow.addView(speakBtn, aLp);

        Button stopBtn = new Button(this);
        stopBtn.setText("Stop Voice");
        stopBtn.setOnClickListener(v -> stopSpeaking());
        actionsRow.addView(stopBtn, aLp);

        Button clearBtn = new Button(this);
        clearBtn.setText("Clear");
        clearBtn.setOnClickListener(v -> confirmClearSamples());
        actionsRow.addView(clearBtn, aLp);
        container.addView(actionsRow);

        summaryText = new TextView(this);
        summaryText.setTextColor(Color.parseColor("#CBD5E1"));
        summaryText.setPadding(6, 10, 6, 8);
        summaryText.setTypeface(Typeface.DEFAULT_BOLD);
        container.addView(summaryText);

        logText = new TextView(this);
        logText.setTextColor(Color.parseColor("#F1F5F9"));
        logText.setPadding(16, 16, 16, 16);
        logText.setBackground(pillBg("#161B26", "#263042"));
        logText.setText("App Mousa تیار ہے۔ نیچے پِل بار سے اردو میں لکھیں یا مائیک دبائیں۔");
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
        pillBar.setPadding(14, 8, 14, 8);
        pillBar.setBackground(pillBg("#1A2030", "#334155"));
        LinearLayout.LayoutParams pillLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pillLp.setMargins(16, 6, 16, 16);

        Button plusBtn = new Button(this);
        plusBtn.setText("+");
        plusBtn.setOnClickListener(v -> openPlusMenuDialog());
        pillBar.addView(plusBtn);

        pillInput = new EditText(this);
        pillInput.setHint("Ask App Mousa...");
        pillInput.setHintTextColor(Color.parseColor("#94A3B8"));
        pillInput.setTextColor(Color.WHITE);
        pillInput.setBackgroundColor(Color.TRANSPARENT);
        pillInput.setPadding(12, 6, 12, 6);
        pillBar.addView(pillInput, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button micBtn = new Button(this);
        micBtn.setText("🎙");
        micBtn.setOnClickListener(v -> startVoiceCapture());
        pillBar.addView(micBtn);

        Button liveBtn = new Button(this);
        liveBtn.setText("🔊");
        liveBtn.setOnClickListener(v -> {
            liveVoiceMode = !liveVoiceMode;
            saveConfig(currentConfig.proxyUrl, liveVoiceMode, currentConfig.activeProfile,
                    currentConfig.trainingUrl, currentConfig.trainingPrompt, samplesList());
            Toast.makeText(this, liveVoiceMode ? "لائیو وائس آن" : "لائیو وائس آف", Toast.LENGTH_SHORT).show();
            if (liveVoiceMode) startVoiceCapture();
            else stopSpeaking();
        });
        pillBar.addView(liveBtn);

        Button sendBtn = new Button(this);
        sendBtn.setText("➤");
        sendBtn.setOnClickListener(v -> askGemini(pillInput.getText().toString().trim()));
        pillBar.addView(sendBtn);

        root.addView(pillBar, pillLp);
        return root;
    }

    private void saveConfig(
            String proxy,
            boolean ttsOn,
            String profile,
            String tUrl,
            String tPrompt,
            List<AdminConfigClient.TrainingSample> samples
    ) {
        String cleanProxy = proxy != null ? proxy.trim() : "";
        AdminConfigClient.setProxyUrl(this, cleanProxy);
        AdminConfigClient.setAutoTtsEnabled(this, ttsOn);

        currentConfig = new AdminConfigClient.Config(
                cleanProxy, ttsOn, profile, tUrl, tPrompt, new ArrayList<>(samples)
        );
        adminClient.saveLocalConfig(this, currentConfig);
        updateSummary();
    }

    private void openNavigationDrawerDialog() {
        String[] items = {
                "Library (Samples)",
                "Images",
                "Scheduled",
                "Customise (Profile & Prompt)",
                "Videos",
                "Notebooks (Add / Delete / Export)",
                "🛡 Sync & Audit Log",
                "⏹ Stop Voice",
                "⚙ Settings (4 Gemini Keys & Auto-Log)"
        };
        new AlertDialog.Builder(this)
                .setTitle("App Mousa")
                .setItems(items, (d, which) -> {
                    switch (which) {
                        case 0: openDatasetManagerDialog(); break;
                        case 1: appendLog("Images: Ready."); break;
                        case 2: appendLog("Scheduled: No active tasks."); break;
                        case 3: openProfileDialog(); break;
                        case 4: appendLog("Videos: Ready."); break;
                        case 5: openAddSampleDialog(); break;
                        case 6: openAuditDialog(); break;
                        case 7: stopSpeaking(); appendLog("آواز روک دی گئی۔"); break;
                        case 8: openGeminiKeyDialog(); break;
                    }
                })
                .setNegativeButton("Close", null)
                .show();
    }

    private void openPlusMenuDialog() {
        String[] actions = {
                "Add Training Sample",
                "Save Last Q&A as Sample",
                "Manage / Delete Samples",
                "Export JSONL",
                "Sync Remote Config",
                "Clear All Samples"
        };
        new AlertDialog.Builder(this)
                .setTitle("Training & Quick Actions")
                .setItems(actions, (d, which) -> {
                    if (which == 0) openAddSampleDialog();
                    else if (which == 1) saveLastQaSample();
                    else if (which == 2) openDatasetManagerDialog();
                    else if (which == 3) openJsonlDialog();
                    else if (which == 4) syncRemoteConfig(configUrl);
                    else confirmClearSamples();
                })
                .show();
    }

    private void saveLastQaSample() {
        String q = lastPrompt.isEmpty() ? pillInput.getText().toString().trim() : lastPrompt;
        if (q.isEmpty() || lastReply.isEmpty()) {
            Toast.makeText(this, "محفوظ کرنے کے لیے سوال اور جواب دونوں ہونے چاہئیں", Toast.LENGTH_SHORT).show();
            return;
        }
        appendSampleUnique(currentConfig.activeProfile, q, lastReply);
        updateSummary();
        appendLog("آخری Q&A ٹریننگ سیمپل میں محفوظ ہو گیا۔");
        recordAudit("AUTO-SAMPLE SAVED");
    }

    private void openGeminiKeyDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(36, 18, 36, 6);

        EditText[] inputs = new EditText[4];
        for (int i = 0; i < 4; i++) {
            EditText et = new EditText(this);
            et.setHint("Gemini API Key " + (i + 1));
            et.setText(safeKey(i));
            et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
            inputs[i] = et;
            box.addView(et);
        }

        EditText activeSlot = new EditText(this);
        activeSlot.setHint("Active Key (1 - 4)");
        activeSlot.setInputType(InputType.TYPE_CLASS_NUMBER);
        activeSlot.setText(String.valueOf(activeKeyIndex + 1));
        box.addView(activeSlot);

        CheckBox ttsCb = new CheckBox(this);
        ttsCb.setText("Enable TTS Voice Reply");
        ttsCb.setChecked(currentConfig.ttsEnabled);
        box.addView(ttsCb);

        CheckBox autoLogCb = new CheckBox(this);
        autoLogCb.setText("Auto-save successful Q&A to Training Dataset");
        autoLogCb.setChecked(autoLogQaToDataset);
        box.addView(autoLogCb);

        new AlertDialog.Builder(this)
                .setTitle("Settings — 4 Gemini Keys & Training")
                .setView(box)
                .setPositiveButton("Save", (d, w) -> {
                    for (int i = 0; i < 4; i++) geminiKeys[i] = inputs[i].getText().toString().trim();
                    int chosen = 1;
                    try { chosen = Integer.parseInt(activeSlot.getText().toString().trim()); } catch (Exception ignored) {}
                    activeKeyIndex = clampKeyIndex(chosen - 1);
                    autoLogQaToDataset = autoLogCb.isChecked();
                    savePrefs();
                    saveConfig(currentConfig.proxyUrl, ttsCb.isChecked(), currentConfig.activeProfile,
                            currentConfig.trainingUrl, currentConfig.trainingPrompt, samplesList());
                    appendLog("Keys محفوظ ہو گئیں۔ فعال کی: #" + (activeKeyIndex + 1));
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
                .setMessage("کیا آپ تمام ٹریننگ سیمپلز ختم کرنا چاہتے ہیں؟")
                .setPositiveButton("Clear", (d, w) -> {
                    List<AdminConfigClient.TrainingSample> clientList = adminClient.getTrainingSamples();
                    if (clientList != null) clientList.clear();
                    samplesList().clear();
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
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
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
        if (countSavedKeys() == 0 && !AdminConfigClient.hasValidKey(this)) {
            openGeminiKeyDialog();
            Toast.makeText(this, "پہلے کم از کم ایک Gemini API Key سیو کریں", Toast.LENGTH_SHORT).show();
            return;
        }

        lastPrompt = prompt;
        StringBuilder fullPrompt = new StringBuilder("ہمیشہ سادہ اور واضح اردو میں جواب دیں۔");
        if (currentConfig.trainingPrompt != null && !currentConfig.trainingPrompt.trim().isEmpty()) {
            fullPrompt.append("\nہدایات: ").append(currentConfig.trainingPrompt.trim());
        }
        fullPrompt.append("\nسوال: ").append(prompt);

        appendLog("آپ: " + prompt + "\nجواب آرہا ہے...");
        recordAudit("ASK: " + prompt);
        askGeminiWithFallback(fullPrompt.toString(), prompt, activeKeyIndex, 0);
    }

    private void askGeminiWithFallback(String urduPrompt, String originalPrompt, int startIdx, int attempts) {
        if (attempts >= 4) {
            appendLog("تمام محفوظ شدہ Gemini Keys ناکام ہو گئیں۔");
            return;
        }

        int keyIdx = -1;
        for (int offset = 0; offset < 4; offset++) {
            int idx = (startIdx + offset) % 4;
            if (!safeKey(idx).isEmpty()) {
                keyIdx = idx;
                break;
            }
        }
        if (keyIdx == -1) {
            String fallbackKey = AdminConfigClient.getActiveApiKey(this);
            if (fallbackKey.isEmpty()) {
                appendLog("کوئی Gemini API Key موجود نہیں۔");
                return;
            }
            sendWithClient(fallbackKey, 0, urduPrompt, originalPrompt);
            return;
        }

        sendWithClient(safeKey(keyIdx), keyIdx, urduPrompt, originalPrompt);
    }

    private void sendWithClient(String apiKey, int usedIdx, String urduPrompt, String originalPrompt) {
        String proxy = AdminConfigClient.getProxyUrl(this);
        if (proxy.isEmpty()) proxy = currentConfig.proxyUrl;
        String model = AdminConfigClient.getModelName(this);

        GeminiClient client = new GeminiClient(apiKey, model, proxy.isEmpty() ? null : proxy);
        client.setSystemInstruction("ہمیشہ سادہ اور واضح اردو میں جواب دیں۔");
        client.sendMessage(urduPrompt, new GeminiClient.ResponseCallback() {
            @Override
            public void onSuccess(String reply) {
                runOnUiThread(() -> {
                    activeKeyIndex = usedIdx;
                    savePrefs();
                    lastReply = reply;

                    if (autoLogQaToDataset) {
                        appendSampleUnique(currentConfig.activeProfile, originalPrompt, reply);
                    }
                    updateSummary();

                    appendLog("آپ: " + originalPrompt + "\n\nApp Mousa (Key #" + (usedIdx + 1) + "): " + reply);
                    recordAudit("REPLY OK (Key #" + (usedIdx + 1) + ")");
                    speakIfEnabled(reply);
                });
            }

            @Override
            public void onError(String error) {
                runOnUiThread(() -> {
                    recordAudit("KEY #" + (usedIdx + 1) + " ERR: " + error);
                    askGeminiWithFallback(urduPrompt, originalPrompt, (usedIdx + 1) % 4, usedIdx + 1);
                });
            }
        });
    }

    private void addTile(GridLayout grid, String label, String glyph, String hexColor, Runnable action) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER_HORIZONTAL);
        tile.setPadding(8, 12, 8, 12);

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
        icon.setBackground(badge);
        tile.addView(icon, new LinearLayout.LayoutParams(120, 120));

        TextView text = new TextView(this);
        text.setText(label);
        text.setTextColor(Color.WHITE);
        text.setTextSize(12.5f);
        text.setGravity(Gravity.CENTER);
        text.setPadding(0, 10, 0, 0);
        tile.addView(text);

        tile.setOnClickListener(v -> action.run());
        grid.addView(tile);
    }

    private void openProxyAuthDialog() {
        EditText proxyInput = new EditText(this);
        proxyInput.setHint("Proxy URL");
        proxyInput.setText(currentConfig.proxyUrl);

        EditText cfgInput = new EditText(this);
        cfgInput.setHint("Config JSON URL");
        cfgInput.setText(configUrl);

        EditText tokenInput = new EditText(this);
        tokenInput.setHint("Bearer Token (optional)");
        tokenInput.setText(bearerToken);

        new AlertDialog.Builder(this)
                .setTitle("Proxy & Auth")
                .setView(dialogBox(proxyInput, cfgInput, tokenInput))
                .setPositiveButton("Save", (d, w) -> {
                    configUrl = cfgInput.getText().toString().trim();
                    bearerToken = tokenInput.getText().toString().trim();
                    savePrefs();
                    saveConfig(proxyInput.getText().toString().trim(), currentConfig.ttsEnabled,
                            currentConfig.activeProfile, configUrl, currentConfig.trainingPrompt, samplesList());
                    appendLog("Proxy & Auth محفوظ ہو گیا۔");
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

        EditText sample = new EditText(this);
        sample.setText("ایپ موسیٰ بیک اسٹیج اردو آواز میں فعال ہے");

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(36, 18, 36, 6);
        box.addView(cb);
        box.addView(sample);

        new AlertDialog.Builder(this)
                .setTitle("TTS & Voice")
                .setView(box)
                .setPositiveButton("Apply", (d, w) -> {
                    saveConfig(currentConfig.proxyUrl, cb.isChecked(), currentConfig.activeProfile,
                            currentConfig.trainingUrl, currentConfig.trainingPrompt, samplesList());
                    appendLog("TTS: " + (cb.isChecked() ? "ON" : "OFF"));
                })
                .setNeutralButton("Test Voice", (d, w) -> {
                    if (ttsReady && tts != null) {
                        tts.speak(sample.getText().toString(), TextToSpeech.QUEUE_FLUSH, null, "tts_test");
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void openProfileDialog() {
        EditText prof = new EditText(this);
        prof.setHint("Active Profile");
        prof.setText(currentConfig.activeProfile);

        EditText prompt = new EditText(this);
        prompt.setHint("System / Training Prompt");
        prompt.setText(currentConfig.trainingPrompt);

        new AlertDialog.Builder(this)
                .setTitle("Profile & Prompt")
                .setView(dialogBox(prof, prompt, null))
                .setPositiveButton("Save", (d, w) -> {
                    String p = prof.getText().toString().trim();
                    if (p.isEmpty()) p = "default";
                    saveConfig(currentConfig.proxyUrl, currentConfig.ttsEnabled, p,
                            currentConfig.trainingUrl, prompt.getText().toString().trim(), samplesList());
                    appendLog("Profile saved: " + p);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void openAddSampleDialog() {
        EditText q = new EditText(this);
        q.setHint("Prompt / سوال");
        q.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);

        EditText a = new EditText(this);
        a.setHint("Expected Response / جواب");
        a.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);

        new AlertDialog.Builder(this)
                .setTitle("Add Training Sample")
                .setView(dialogBox(q, a, null))
                .setPositiveButton("Add", (d, w) -> {
                    String prompt = q.getText().toString().trim();
                    String answer = a.getText().toString().trim();
                    appendSampleUnique(currentConfig.activeProfile, prompt, answer);
                    updateSummary();
                    appendLog("Sample added. Total: " + samplesList().size());
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void openDatasetManagerDialog() {
        List<AdminConfigClient.TrainingSample> samples = samplesList();
        if (samples.isEmpty()) {
            new AlertDialog.Builder(this)
                    .setTitle("Training Dataset")
                    .setMessage("کوئی سیمپل محفوظ نہیں ہے۔")
                    .setPositiveButton("Add Sample", (d, w) -> openAddSampleDialog())
                    .setNegativeButton("Close", null)
                    .show();
            return;
        }

        String[] labels = new String[samples.size()];
        for (int i = 0; i < samples.size(); i++) {
            AdminConfigClient.TrainingSample s = samples.get(i);
            String line = (i + 1) + ". [" + s.profile + "] " + s.prompt + " -> " + s.response;
            labels[i] = line.length() > 90 ? line.substring(0, 90) + "..." : line;
        }

        new AlertDialog.Builder(this)
                .setTitle("Training Dataset (" + samples.size() + ") — Tap to Delete")
                .setItems(labels, (d, which) -> {
                    samples.remove(which);
                    adminClient.saveLocalConfig(this, currentConfig);
                    updateSummary();
                    appendLog("Sample #" + (which + 1) + " حذف کر دیا گیا۔");
                })
                .setPositiveButton("Add Sample", (d, w) -> openAddSampleDialog())
                .setNeutralButton("Export JSONL", (d, w) -> openJsonlDialog())
                .setNegativeButton("Close", null)
                .show();
    }

    private void openJsonlDialog() {
        String jsonl = adminClient.exportJsonl(samplesList());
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
        if (clockText != null) clockText.setText(sdf.format(new Date()));
    }

    private void updateSummary() {
        if (summaryText != null) {
            int saved = countSavedKeys();
            String keyState = saved == 0 ? "Missing" : "Key #" + (activeKeyIndex + 1) + " (" + saved + "/4)";
            String model = AdminConfigClient.getModelName(this);
            summaryText.setText("Profile: " + currentConfig.activeProfile
                    + " | Model: " + model
                    + " | TTS: " + (currentConfig.ttsEnabled ? "ON" : "OFF")
                    + " | Keys: " + keyState
                    + " | AutoLog: " + (autoLogQaToDataset ? "ON" : "OFF")
                    + " | Samples: " + samplesList().size());
        }
    }

    private void recordAudit(String entry) {
        String stamp = new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date());
        auditLog = "[" + stamp + "] " + entry + "\n" + auditLog;
        if (auditLog.length() > 1500) auditLog = auditLog.substring(0, 1500);
    }

    private void appendLog(String line) {
        if (logText != null) logText.setText(line);
    }

    @Override
    protected void onDestroy() {
        clockHandler.removeCallbacksAndMessages(null);
        if (tts != null) {
            tts.stop();
            tts.shutdown();
        }
        if (adminClient != null) {
            adminClient.shutdown();
        }
        super.onDestroy();
    }
}

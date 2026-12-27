package com.vlogai.assistant;

import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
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

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.FileProvider;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

public class AdminBackstageActivity extends AppCompatActivity {

    private static final String AUTH_PREFS = "vlog_ai_auth_prefs";
    private static final String KEY_BEARER = "bearer_token";
    private static final String KEY_CONFIG_URL = "config_url";

    private AdminConfigClient adminClient;
    private AdminConfigClient.Config currentConfig;

    private TextToSpeech tts;
    private boolean ttsReady = false;

    private TextView clockText;
    private TextView tzChip;
    private TextView summaryText;
    private TextView logText;

    private String bearerToken = "";
    private String configUrl = "";
    private boolean usePkt = true;

    private final Handler clockHandler = new Handler(Looper.getMainLooper());
    private final Runnable clockRunnable = new Runnable() {
        @Override
        public void run() {
            updateClock();
            clockHandler.postDelayed(this, 1000L);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        adminClient = new AdminConfigClient();
        loadAuthPrefs();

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
    }

    private void saveAuthPrefs() {
        getSharedPreferences(AUTH_PREFS, MODE_PRIVATE)
                .edit()
                .putString(KEY_BEARER, bearerToken)
                .putString(KEY_CONFIG_URL, configUrl)
                .apply();
    }

    private void initTts() {
        tts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) {
                int res = tts.setLanguage(new Locale("ur", "PK"));
                if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                    tts.setLanguage(Locale.getDefault());
                }
                ttsReady = true;
            }
        });
    }

    private void speakIfEnabled(String text) {
        if (currentConfig.ttsEnabled && ttsReady && tts != null && text != null && !text.isEmpty()) {
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "backstage_tts");
        }
    }

    private ScrollView buildScreen() {
        ScrollView root = new ScrollView(this);
        root.setBackgroundColor(Color.parseColor("#F4F5F7"));

        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(24, 24, 24, 32);
        root.addView(container);

        // Top Bar
        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(6, 6, 6, 18);

        Button backBtn = new Button(this);
        backBtn.setText("<");
        backBtn.setOnClickListener(v -> finish());
        topBar.addView(backBtn);

        TextView title = new TextView(this);
        title.setText("Vlog AI Backstage");
        title.setTextSize(20f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        topBar.addView(title, titleLp);

        Button quickSyncBtn = new Button(this);
        quickSyncBtn.setText("Sync");
        quickSyncBtn.setOnClickListener(v -> syncRemoteConfig(configUrl));
        topBar.addView(quickSyncBtn);
        container.addView(topBar);

        // Timezone + Clock
        HorizontalScrollView metaScroll = new HorizontalScrollView(this);
        LinearLayout metaRow = new LinearLayout(this);
        metaRow.setOrientation(LinearLayout.HORIZONTAL);
        metaRow.setPadding(0, 0, 0, 16);

        tzChip = new TextView(this);
        tzChip.setText("PKT (UTC+5) v");
        tzChip.setPadding(26, 12, 26, 12);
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
        clockText.setPadding(26, 12, 26, 12);
        clockText.setBackground(pillBg("#FFFFFF", "#E5E7EB"));
        LinearLayout.LayoutParams clockLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        clockLp.setMarginStart(12);
        metaRow.addView(clockText, clockLp);

        metaScroll.addView(metaRow);
        container.addView(metaScroll);

        // 3x2 Grid Card (Nady Backstage style)
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(18, 24, 18, 24);
        panel.setBackground(pillBg("#FFFFFF", "#ECEEF2"));

        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(3);
        grid.setRowCount(2);

        addTile(grid, "Proxy &\nAuth", "⚙", "#7C5DFA", this::openProxyAuthDialog);
        addTile(grid, "TTS &\nVoice", "🔊", "#FF7A2F", this::openTtsDialog);
        addTile(grid, "Profile &\nPrompt", "👤", "#F59E0B", this::openProfileDialog);
        addTile(grid, "Training\nDataset", "📚", "#EF4444", this::openDatasetDialog);
        addTile(grid, "JSONL\nExport", "📄", "#EAB308", this::openJsonlDialog);
        addTile(grid, "Sync &\nAudit Log", "🛡", "#E11D48", this::openAuditDialog);

        panel.addView(grid);
        container.addView(panel);

        // Extra quick actions
        LinearLayout actionsRow = new LinearLayout(this);
        actionsRow.setOrientation(LinearLayout.HORIZONTAL);
        actionsRow.setPadding(0, 14, 0, 6);

        Button fetchDatasetBtn = new Button(this);
        fetchDatasetBtn.setText("Fetch Remote JSONL");
        LinearLayout.LayoutParams btnLp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        fetchDatasetBtn.setOnClickListener(v -> fetchRemoteDatasetDialog());
        actionsRow.addView(fetchDatasetBtn, btnLp);

        Button clearCacheBtn = new Button(this);
        clearCacheBtn.setText("Clear Samples");
        clearCacheBtn.setOnClickListener(v -> confirmClearSamples());
        actionsRow.addView(clearCacheBtn, btnLp);
        container.addView(actionsRow);

        summaryText = new TextView(this);
        summaryText.setPadding(8, 14, 8, 8);
        summaryText.setTypeface(Typeface.DEFAULT_BOLD);
        container.addView(summaryText);

        logText = new TextView(this);
        logText.setPadding(18, 18, 18, 18);
        logText.setBackground(pillBg("#FFFFFF", "#E5E7EB"));
        logText.setText("Ready.");
        container.addView(logText);

        return root;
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
                .setNeutralButton("Sync Now", (d, w) -> {
                    configUrl = cfgUrlInput.getText().toString().trim();
                    bearerToken = tokenInput.getText().toString().trim();
                    saveAuthPrefs();
                    syncRemoteConfig(configUrl);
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
                    String msg = "Synced profile: " + config.activeProfile;
                    appendLog(msg);
                    speakIfEnabled(msg);
                });
            }

            @Override
            public void onError(String error) {
                runOnUiThread(() -> appendLog("Sync failed: " + error));
            }
        });
    }

    private void openTtsDialog() {
        CheckBox cb = new CheckBox(this);
        cb.setText("Enable TTS Voice");
        cb.setChecked(currentConfig.ttsEnabled);

        EditText sampleSpeech = new EditText(this);
        sampleSpeech.setHint("Test TTS text");
        sampleSpeech.setText("و لاگ اے آئی بیک اسٹیج فعال ہے");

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

    private void fetchRemoteDatasetDialog() {
        EditText urlInput = new EditText(this);
        urlInput.setHint("Dataset URL (.jsonl / .json)");
        urlInput.setText(currentConfig.trainingUrl);

        new AlertDialog.Builder(this)
                .setTitle("Fetch Remote Dataset")
                .setView(urlInput)
                .setPositiveButton("Fetch", (d, w) -> {
                    String u = urlInput.getText().toString().trim();
                    if (u.isEmpty()) {
                        appendLog("Dataset URL empty.");
                        return;
                    }
                    appendLog("Fetching dataset...");
                    adminClient.fetchTrainingDataset(u, bearerToken, new AdminConfigClient.DatasetCallback() {
                        @Override
                        public void onLoaded(List<AdminConfigClient.TrainingSample> samples, String jsonlOutput) {
                            runOnUiThread(() -> {
                                adminClient.saveLocalConfig(AdminBackstageActivity.this, currentConfig);
                                updateSummary();
                                appendLog("Loaded " + samples.size() + " remote samples.");
                            });
                        }

                        @Override
                        public void onError(String error) {
                            runOnUiThread(() -> appendLog("Dataset error: " + error));
                        }
                    });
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
            File out = new File(dir, "training_" + currentConfig.activeProfile + ".jsonl");
            try (FileOutputStream fos = new FileOutputStream(out)) {
                fos.write(jsonl.getBytes(StandardCharsets.UTF_8));
            }
            appendLog("Saved: " + out.getAbsolutePath());

            try {
                Intent share = new Intent(Intent.ACTION_SEND);
                share.setType("text/plain");
                share.putExtra(Intent.EXTRA_STREAM,
                        FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", out));
                share.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                startActivity(Intent.createChooser(share, "Share JSONL"));
            } catch (Exception ignored) {
                Intent textShare = new Intent(Intent.ACTION_SEND);
                textShare.setType("text/plain");
                textShare.putExtra(Intent.EXTRA_TEXT, jsonl);
                startActivity(Intent.createChooser(textShare, "Share JSONL Text"));
            }
        } catch (Exception e) {
            appendLog("Export error: " + e.getMessage());
        }
    }

    private void openAuditDialog() {
        List<AdminConfigClient.TrainingSample> samples = adminClient.getTrainingSamples();
        String body = "Profile: " + currentConfig.activeProfile
                + "\nProxy: " + (currentConfig.proxyUrl.isEmpty() ? "(none)" : currentConfig.proxyUrl)
                + "\nConfig URL: " + (configUrl.isEmpty() ? "(none)" : configUrl)
                + "\nToken set: " + (!bearerToken.isEmpty())
                + "\nTTS: " + currentConfig.ttsEnabled
                + "\nSamples: " + samples.size();

        new AlertDialog.Builder(this)
                .setTitle("Sync & Audit Log")
                .setMessage(body)
                .setPositiveButton("OK", null)
                .show();
    }

    private void confirmClearSamples() {
        new AlertDialog.Builder(this)
                .setTitle("Clear Samples")
                .setMessage("Delete all cached training samples?")
                .setPositiveButton("Delete", (d, w) -> {
                    adminClient.clearTrainingSamples();
                    adminClient.saveLocalConfig(this, currentConfig);
                    updateSummary();
                    appendLog("Cleared all samples.");
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private LinearLayout dialogBox(EditText first, EditText second, EditText third) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(36, 18, 36, 6);
        box.addView(first);
        if (second != null) box.addView(second);
        if (third != null) box.addView(third);
        return box;
    }

    private GradientDrawable pillBg(String fillHex, String strokeHex) {
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.RECTANGLE);
        gd.setCornerRadius(24f);
        gd.setColor(Color.parseColor(fillHex));
        gd.setStroke(2, Color.parseColor(strokeHex));
        return gd;
    }

    private void updateClock() {
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
        sdf.setTimeZone(TimeZone.getTimeZone(usePkt ? "Asia/Karachi" : "Etc/GMT-3"));
        clockText.setText("Current Time: " + sdf.format(new Date()));
    }

    private void updateSummary() {
        summaryText.setText("Profile: " + currentConfig.activeProfile
                + " | TTS: " + (currentConfig.ttsEnabled ? "ON" : "OFF")
                + " | Samples: " + adminClient.getTrainingSamples().size());
    }

    private void appendLog(String msg) {
        String now = new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date());
        logText.setText("[" + now + "] " + msg);
    }

    @Override
    protected void onDestroy() {
        clockHandler.removeCallbacks(clockRunnable);
        if (adminClient != null) adminClient.shutdown();
        if (tts != null) {
            tts.stop();
            tts.shutdown();
        }
        super.onDestroy();
    }
}

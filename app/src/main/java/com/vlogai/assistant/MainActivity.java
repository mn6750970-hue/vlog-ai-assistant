package com.vlogai.assistant;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

public class MainActivity extends AppCompatActivity {

    private static final int REQ_PERM = 101;
    private static final String DEFAULT_CONFIG_URL = "";
    private static final String DEFAULT_BEARER_TOKEN = "";

    private TextView statusText;
    private TextView profileText;
    private EditText promptInput;
    private EditText expectedReplyInput;

    private GeminiClient geminiClient;
    private AdminConfigClient adminClient;
    private AdminConfigClient.Config currentConfig;

    private TextToSpeech tts;
    private boolean ttsReady = false;
    private boolean ttsEnabled = true;
    private String activeProfile = "default";
    private String lastReply = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        geminiClient = new GeminiClient("");
        adminClient = new AdminConfigClient();
        initTts();

        ScrollView scrollView = new ScrollView(this);
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(28, 28, 28, 28);
        scrollView.addView(layout);

        profileText = new TextView(this);
        profileText.setText("Profile: default | TTS: ON");
        layout.addView(profileText);

        statusText = new TextView(this);
        statusText.setText("Vlog AI Assistant ready");
        statusText.setPadding(0, 12, 0, 16);
        layout.addView(statusText);

        promptInput = new EditText(this);
        promptInput.setHint("Prompt likhein...");
        layout.addView(promptInput);

        expectedReplyInput = new EditText(this);
        expectedReplyInput.setHint("Training response (optional)");
        layout.addView(expectedReplyInput);

        Button askButton = new Button(this);
        askButton.setText("Ask Gemini");
        askButton.setOnClickListener(v -> askGeminiFlow());
        layout.addView(askButton);

        Button syncAdminButton = new Button(this);
        syncAdminButton.setText("Sync Admin");
        syncAdminButton.setOnClickListener(v -> syncAdminFlow());
        layout.addView(syncAdminButton);

        Button saveSampleButton = new Button(this);
        saveSampleButton.setText("Save Sample");
        saveSampleButton.setOnClickListener(v -> saveSampleFlow());
        layout.addView(saveSampleButton);

        Button exportJsonlButton = new Button(this);
        exportJsonlButton.setText("Export JSONL");
        exportJsonlButton.setOnClickListener(v -> exportJsonlFlow());
        layout.addView(exportJsonlButton);

        Button serviceBtn = new Button(this);
        serviceBtn.setText("Open ScreenHelperService");
        serviceBtn.setOnClickListener(v -> {
            startService(new Intent(this, ScreenHelperService.class));
            statusText.setText("ScreenHelperService started");
            speakText("ScreenHelperService started");
        });
        layout.addView(serviceBtn);

        setContentView(scrollView);
        requestBasicPermissions();
        loadCachedConfigOnStart();
    }

    private void loadCachedConfigOnStart() {
        AdminConfigClient.Config cached = adminClient.loadLocalConfig(this);
        if (cached != null) {
            applyConfig(cached, false);
            statusText.setText("Cached config loaded (" + adminClient.getTrainingSamples().size() + ")");
        }
    }

    private void askGeminiFlow() {
        String q = promptInput.getText().toString().trim();
        if (q.isEmpty()) {
            statusText.setText("Pehle prompt likhein");
            return;
        }
        statusText.setText("Loading...");
        geminiClient.askGemini(q, new GeminiClient.ResponseCallback() {
            @Override
            public void onSuccess(String replyText) {
                runOnUiThread(() -> {
                    lastReply = replyText;
                    statusText.setText(replyText);
                    speakText(replyText);
                });
            }

            @Override
            public void onError(String errorMessage) {
                runOnUiThread(() -> {
                    statusText.setText("Error: " + errorMessage);
                    speakText(errorMessage);
                });
            }
        });
    }

    private void syncAdminFlow() {
        if (DEFAULT_CONFIG_URL.trim().isEmpty()) {
            statusText.setText("DEFAULT_CONFIG_URL set karein");
            return;
        }
        statusText.setText("Syncing admin config...");
        adminClient.fetchConfig(DEFAULT_CONFIG_URL, DEFAULT_BEARER_TOKEN, new AdminConfigClient.ConfigCallback() {
            @Override
            public void onLoaded(AdminConfigClient.Config config) {
                runOnUiThread(() -> {
                    applyConfig(config, true);
                    statusText.setText("Admin synced: " + activeProfile);
                    speakText("Admin synced");
                });
            }

            @Override
            public void onError(String error) {
                runOnUiThread(() -> statusText.setText("Sync error: " + error));
            }
        });
    }

    private void applyConfig(AdminConfigClient.Config config, boolean persistLocally) {
        currentConfig = config;
        activeProfile = config.activeProfile.isEmpty() ? "default" : config.activeProfile;
        ttsEnabled = config.ttsEnabled;
        if (!config.proxyUrl.trim().isEmpty()) {
            if (geminiClient != null) geminiClient.shutdown();
            geminiClient = new GeminiClient("", "gemini-2.5-flash", config.proxyUrl.trim());
        }
        if (persistLocally) adminClient.saveLocalConfig(this, config);
        profileText.setText("Profile: " + activeProfile + " | TTS: " + (ttsEnabled ? "ON" : "OFF"));
    }

    private void saveSampleFlow() {
        String q = promptInput.getText().toString().trim();
        String r = expectedReplyInput.getText().toString().trim();
        if (r.isEmpty()) r = lastReply;
        if (q.isEmpty() && r.isEmpty()) {
            statusText.setText("Prompt ya jawab zaroori hai");
            return;
        }
        adminClient.addTrainingSample(activeProfile, q, r);
        AdminConfigClient.Config cfg = currentConfig != null
                ? currentConfig
                : new AdminConfigClient.Config("", ttsEnabled, activeProfile, "", "", adminClient.getTrainingSamples());
        adminClient.saveLocalConfig(this, cfg);
        statusText.setText("Sample saved (" + adminClient.getTrainingSamples().size() + ")");
    }

    private void exportJsonlFlow() {
        String jsonl = adminClient.exportJsonl(adminClient.getTrainingSamples());
        if (jsonl.isEmpty()) {
            statusText.setText("Koi sample nahi hai");
            return;
        }
        try {
            File dir = new File(getExternalFilesDir(null), "datasets");
            if (!dir.exists() && !dir.mkdirs()) dir = getFilesDir();
            File outFile = new File(dir, "training_" + activeProfile + ".jsonl");
            try (FileOutputStream fos = new FileOutputStream(outFile)) {
                fos.write(jsonl.getBytes(StandardCharsets.UTF_8));
            }
            statusText.setText("Exported: " + outFile.getAbsolutePath() + "\n\n" + jsonl);
        } catch (Exception e) {
            statusText.setText("Export error: " + e.getMessage());
        }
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

    private void speakText(String text) {
        if (ttsEnabled && ttsReady && tts != null && text != null && !text.isEmpty()) {
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "vlog_ai_reply");
        }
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

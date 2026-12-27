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
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import java.util.Locale;

public class MainActivity extends AppCompatActivity {

    private static final int REQ_PERM = 101;
    private TextView statusText;
    private GeminiClient geminiClient;
    private TextToSpeech tts;
    private boolean ttsReady = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // API key: BuildConfig ya backend proxy URL yahan set karein
        String apiKey = "";
        String proxyUrl = ""; // Example: "https://your-server/api/gemini"
        geminiClient = proxyUrl.isEmpty()
                ? new GeminiClient(apiKey)
                : new GeminiClient("", "gemini-2.5-flash", proxyUrl);

        initTts();

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = 32;
        layout.setPadding(pad, pad, pad, pad);

        statusText = new TextView(this);
        statusText.setText("Vlog AI Assistant ready");
        layout.addView(statusText);

        EditText promptInput = new EditText(this);
        promptInput.setHint("Prompt likhein...");
        layout.addView(promptInput);

        Button askButton = new Button(this);
        askButton.setText("Ask Gemini");
        askButton.setOnClickListener(v -> {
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
                        statusText.setText(replyText);
                        speakText(replyText);
                    });
                }

                @Override
                public void onError(String errorMessage) {
                    runOnUiThread(() -> {
                        String msg = "Error: " + errorMessage;
                        statusText.setText(msg);
                        speakText(msg);
                    });
                }
            });
        });
        layout.addView(askButton);

        Button serviceBtn = new Button(this);
        serviceBtn.setText("Open ScreenHelperService");
        serviceBtn.setOnClickListener(v -> {
            startService(new Intent(this, ScreenHelperService.class));
            String msg = "ScreenHelperService started";
            statusText.setText(msg);
            speakText(msg);
        });
        layout.addView(serviceBtn);

        setContentView(layout);
        requestBasicPermissions();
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
        if (ttsReady && tts != null && text != null && !text.isEmpty()) {
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "vlog_ai_reply");
        }
    }

    private void requestBasicPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(
                        this,
                        new String[]{Manifest.permission.POST_NOTIFICATIONS},
                        REQ_PERM
                );
            }
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (geminiClient != null) {
            geminiClient.shutdown();
        }
        if (tts != null) {
            tts.stop();
            tts.shutdown();
        }
    }
}

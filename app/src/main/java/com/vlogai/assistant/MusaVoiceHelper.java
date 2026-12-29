package com.vlogai.assistant;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

public final class MusaVoiceHelper {

    public enum VoiceMode {
        MUSA_SOFT,
        DIRECT_FAST,
        CALM_NIGHT
    }

    public interface VoiceListener {
        void onSpeakingStarted(String engine, String language);
        void onSpeakingFinished();
        void onFallbackUsed(String reason);
    }

    private static final String CACHE_AUDIO_FILE = "musa_voice_reply.mp3";
    private static final String KEY_VOICE_MODE = "musa_voice_mode";
    private static final String KEY_VOICE_RATE = "musa_voice_rate";
    private static final String KEY_VOICE_PITCH = "musa_voice_pitch";

    private final Context appContext;
    private final AudioManager audioManager;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService ioExecutor = Executors.newSingleThreadExecutor();
    private final AtomicBoolean speaking = new AtomicBoolean(false);
    private final AtomicInteger pendingChunks = new AtomicInteger(0);

    private final Runnable autoStopRunnable = this::stop;

    private TextToSpeech tts;
    private volatile boolean ready = false;
    private MediaPlayer mediaPlayer;
    private AudioFocusRequest focusRequest;

    private VoiceListener voiceListener;
    private VoiceMode activeMode = VoiceMode.MUSA_SOFT;
    private String lastSpokenText = "";
    private String lastLanguage = "Urdu";
    private String activeEngine = "offline_tts";

    private String cloudModelId = "eleven_multilingual_v2";
    private double cloudStability = 0.45;
    private double cloudSimilarityBoost = 0.80;

    private float speechRate = 0.98f;
    private float pitch = 1.16f;
    private boolean autoAudioFocus = true;
    private boolean muted = false;

    public MusaVoiceHelper(Context context) {
        this.appContext = context.getApplicationContext();
        this.audioManager = (AudioManager) this.appContext.getSystemService(Context.AUDIO_SERVICE);
        loadVoicePrefs();

        tts = new TextToSpeech(this.appContext, status -> {
            if (status == TextToSpeech.SUCCESS) {
                applyFemaleVoice(resolveLocale(lastLanguage));
                tts.setSpeechRate(speechRate);
                tts.setPitch(pitch);
                tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                    @Override
                    public void onStart(String utteranceId) {
                        speaking.set(true);
                        notifyStarted("offline_tts", lastLanguage);
                    }

                    @Override
                    public void onDone(String utteranceId) {
                        if (utteranceId != null && utteranceId.startsWith("musa_chunk_")) {
                            int left = Math.max(0, pendingChunks.decrementAndGet());
                            if (left == 0) {
                                cancelAutoStop();
                                speaking.set(false);
                                abandonAudioFocus();
                                notifyFinished();
                            }
                        }
                    }

                    @Override
                    public void onError(String utteranceId) {
                        cancelAutoStop();
                        pendingChunks.set(0);
                        speaking.set(false);
                        abandonAudioFocus();
                        notifyFinished();
                    }
                });
                ready = true;
            }
        });
    }

    public boolean isReady() {
        return ready;
    }

    public String getLastSpokenText() {
        return lastSpokenText;
    }

    public String getLastLanguage() {
        return lastLanguage;
    }

    public void setVoiceListener(VoiceListener listener) {
        this.voiceListener = listener;
    }

    public void setAutoAudioFocus(boolean enabled) {
        this.autoAudioFocus = enabled;
    }

    public void setMuted(boolean muted) {
        this.muted = muted;
        if (muted) {
            stop();
        }
    }

    public boolean isMuted() {
        return muted;
    }

    public boolean isPhoneCallActive() {
        if (audioManager == null) return false;
        try {
            int mode = audioManager.getMode();
            return mode == AudioManager.MODE_IN_CALL || mode == AudioManager.MODE_IN_COMMUNICATION;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public boolean pauseIfInCall() {
        if (isPhoneCallActive()) {
            stop();
            return true;
        }
        return false;
    }

    public void setCloudVoiceSettings(String modelId, double stability, double similarityBoost) {
        if (!TextUtils.isEmpty(modelId)) {
            this.cloudModelId = modelId.trim();
        }
        this.cloudStability = clampDouble(stability, 0.0, 1.0);
        this.cloudSimilarityBoost = clampDouble(similarityBoost, 0.0, 1.0);
    }

    public void setSpeakerphoneOn(boolean enabled) {
        if (audioManager == null) return;
        try {
            audioManager.setMode(enabled ? AudioManager.MODE_IN_COMMUNICATION : AudioManager.MODE_NORMAL);
            audioManager.setSpeakerphoneOn(enabled);
        } catch (Throwable ignored) {
        }
    }

    public void applyVoiceMode(VoiceMode mode) {
        if (mode == null) return;
        this.activeMode = mode;
        switch (mode) {
            case DIRECT_FAST:
                setVoiceTuning(1.12f, 1.14f);
                break;
            case CALM_NIGHT:
                setVoiceTuning(0.88f, 1.20f);
                break;
            case MUSA_SOFT:
            default:
                setVoiceTuning(0.98f, 1.16f);
                break;
        }
        saveVoicePrefs();
    }

    public VoiceMode getActiveMode() {
        return activeMode;
    }

    public void bumpSpeechRate(float delta) {
        setVoiceTuning(this.speechRate + delta, this.pitch);
        saveVoicePrefs();
    }

    public void resetVoiceTuning() {
        applyVoiceMode(VoiceMode.MUSA_SOFT);
    }

    public void scheduleAutoStopAfterMs(long delayMs) {
        cancelAutoStop();
        if (delayMs > 0L) {
            mainHandler.postDelayed(autoStopRunnable, delayMs);
        }
    }

    public void cancelAutoStop() {
        mainHandler.removeCallbacks(autoStopRunnable);
    }

    public boolean handleVoiceCommand(Context context, String command) {
        if (TextUtils.isEmpty(command)) return false;
        String cmd = command.trim().toLowerCase(Locale.ROOT);
        switch (cmd) {
            case "stop":
            case "chup":
            case "ruk":
                stop();
                return true;
            case "mute":
                setMuted(true);
                return true;
            case "unmute":
                setMuted(false);
                return true;
            case "skip":
                skipCurrentChunk();
                return true;
            case "repeat":
            case "dobara":
                if (!TextUtils.isEmpty(lastSpokenText)) {
                    speakWithLanguage(context, lastSpokenText, lastLanguage);
                }
                return true;
            case "test voice":
                speakSample(context, lastLanguage);
                return true;
            default:
                return false;
        }
    }

    public void speakExcerpt(Context context, String text, int startIndex, int maxChars) {
        if (TextUtils.isEmpty(text) || maxChars <= 0) return;
        String clean = GeminiClient.cleanForVoice(text);
        if (TextUtils.isEmpty(clean)) return;
        int safeStart = Math.max(0, Math.min(startIndex, clean.length()));
        int safeEnd = Math.min(clean.length(), safeStart + maxChars);
        if (safeEnd > safeStart) {
            speak(context, clean.substring(safeStart, safeEnd));
        }
    }

    public void speakParagraphs(Context context, List<String> paragraphs, String language) {
        if (paragraphs == null || paragraphs.isEmpty() || muted) return;
        StringBuilder combined = new StringBuilder();
        for (String p : paragraphs) {
            if (!TextUtils.isEmpty(p)) {
                if (combined.length() > 0) combined.append(". ");
                combined.append(p.trim());
            }
        }
        if (combined.length() > 0) {
            speakWithLanguage(context, combined.toString(), language);
        }
    }

    public void saveVoicePrefs() {
        SharedPreferences prefs = appContext.getSharedPreferences(
                TopBarSettingsHelper.PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit()
                .putString(KEY_VOICE_MODE, activeMode.name())
                .putFloat(KEY_VOICE_RATE, speechRate)
                .putFloat(KEY_VOICE_PITCH, pitch)
                .apply();
    }

    public void loadVoicePrefs() {
        SharedPreferences prefs = appContext.getSharedPreferences(
                TopBarSettingsHelper.PREFS_NAME, Context.MODE_PRIVATE);
        String modeName = prefs.getString(KEY_VOICE_MODE, VoiceMode.MUSA_SOFT.name());
        try {
            activeMode = VoiceMode.valueOf(modeName);
        } catch (Throwable ignored) {
            activeMode = VoiceMode.MUSA_SOFT;
        }
        speechRate = clamp(prefs.getFloat(KEY_VOICE_RATE, 0.98f), 0.65f, 1.4f);
        pitch = clamp(prefs.getFloat(KEY_VOICE_PITCH, 1.16f), 0.75f, 1.45f);
    }

    public void speakSample(Context context, String language) {
        String lang = !TextUtils.isEmpty(language) ? language : "Urdu";
        String sample;
        if ("Pashto".equalsIgnoreCase(lang)) {
            sample = "زه موسیٰ یم، مستقیم ځواب درکوم.";
        } else if ("Saraiki".equalsIgnoreCase(lang)) {
            sample = "میں موسیٰ ہاں، سدھا جواب ݙیندی ہاں۔";
        } else if ("English".equalsIgnoreCase(lang)) {
            sample = "I am Musa. Direct answers, no filler.";
        } else {
            sample = "میں موسیٰ ہوں، سیدھا جواب دیتی ہوں۔";
        }
        speakWithLanguage(context, sample, lang);
    }

    public boolean isTtsEnabled(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(
                TopBarSettingsHelper.PREFS_NAME, Context.MODE_PRIVATE);
        return prefs.getBoolean(TopBarSettingsHelper.KEY_TTS_ENABLED, true);
    }

    public boolean isSpeaking() {
        return speaking.get() || (tts != null && tts.isSpeaking());
    }

    public int getPendingChunkCount() {
        return pendingChunks.get();
    }

    public void skipCurrentChunk() {
        if (tts != null && ready) {
            try {
                tts.stop();
            } catch (Throwable ignored) {
            }
        }
    }

    public boolean isLanguageSupported(String language) {
        if (!ready || tts == null) return false;
        Locale locale = resolveLocale(language);
        try {
            int res = tts.isLanguageAvailable(locale);
            return res >= TextToSpeech.LANG_AVAILABLE;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public boolean hasFemaleVoiceAvailable() {
        if (!ready || tts == null) return false;
        try {
            Set<Voice> voices = tts.getVoices();
            if (voices == null) return false;
            for (Voice v : voices) {
                String name = v.getName().toLowerCase(Locale.ROOT);
                if (name.contains("female") || name.contains("f0")
                        || name.contains("wavenet-a") || name.contains("neural")) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    public int getAvailableVoiceCount() {
        if (!ready || tts == null) return 0;
        try {
            Set<Voice> voices = tts.getVoices();
            return voices != null ? voices.size() : 0;
        } catch (Throwable ignored) {
            return 0;
        }
    }

    public boolean hasCachedAudio() {
        return getCacheSizeBytes() > 0L;
    }

    public long getCacheSizeBytes() {
        try {
            File cached = new File(appContext.getCacheDir(), CACHE_AUDIO_FILE);
            return cached.exists() ? cached.length() : 0L;
        } catch (Throwable ignored) {
            return 0L;
        }
    }

    public void pruneCacheIfOlderThan(long maxAgeMs) {
        if (maxAgeMs <= 0L) return;
        try {
            File cached = new File(appContext.getCacheDir(), CACHE_AUDIO_FILE);
            if (cached.exists() && (System.currentTimeMillis() - cached.lastModified()) > maxAgeMs) {
                //noinspection ResultOfMethodCallIgnored
                cached.delete();
            }
        } catch (Throwable ignored) {
        }
    }

    public void setVoiceTuning(float rate, float pitch) {
        this.speechRate = clamp(rate, 0.65f, 1.4f);
        this.pitch = clamp(pitch, 0.75f, 1.45f);
        if (ready && tts != null) {
            tts.setSpeechRate(this.speechRate);
            tts.setPitch(this.pitch);
        }
    }

    public void speak(Context context, String text) {
        String lang = GeminiClient.detectLanguage(text);
        speakWithLanguage(context, text, lang);
    }

    public void speakWithLanguage(Context context, String text, String language) {
        if (muted || pauseIfInCall() || TextUtils.isEmpty(text)) return;
        String clean = GeminiClient.cleanForVoice(text);
        if (TextUtils.isEmpty(clean)) return;

        lastSpokenText = clean;
        lastLanguage = !TextUtils.isEmpty(language) ? language : GeminiClient.detectLanguage(clean);

        SharedPreferences prefs = appContext.getSharedPreferences(
                TopBarSettingsHelper.PREFS_NAME, Context.MODE_PRIVATE);
        String voiceCfg = prefs.getString(TopBarSettingsHelper.KEY_PROXY_URL, "");
        if (!TextUtils.isEmpty(voiceCfg) && voiceCfg.trim().startsWith("elevenlabs:")) {
            String[] parts = voiceCfg.trim().split(":", 3);
            if (parts.length == 3 && !parts[1].trim().isEmpty() && !parts[2].trim().isEmpty()) {
                speakElevenLabs(context, clean, parts[1].trim(), parts[2].trim(), lastLanguage);
                return;
            }
        }

        speakOfflineChunks(context, clean, lastLanguage);
    }

    private void speakElevenLabs(
            Context context,
            String text,
            String apiKey,
            String voiceId,
            String language
    ) {
        ioExecutor.execute(() -> {
            HttpURLConnection conn = null;
            try {
                URL url = new URL("https://api.elevenlabs.io/v1/text-to-speech/" + voiceId);
                conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("POST");
                conn.setConnectTimeout(15000);
                conn.setReadTimeout(25000);
                conn.setDoOutput(true);
                conn.setRequestProperty("Content-Type", "application/json");
                conn.setRequestProperty("xi-api-key", apiKey);

                JSONObject body = new JSONObject()
                        .put("text", text)
                        .put("model_id", cloudModelId)
                        .put("voice_settings", new JSONObject()
                                .put("stability", cloudStability)
                                .put("similarity_boost", cloudSimilarityBoost));

                byte[] bytes = body.toString().getBytes(StandardCharsets.UTF_8);
                try (OutputStream os = conn.getOutputStream()) {
                    os.write(bytes);
                }

                if (conn.getResponseCode() < 200 || conn.getResponseCode() >= 300) {
                    notifyFallback("ElevenLabs HTTP " + conn.getResponseCode());
                    speakOfflineChunks(context, text, language);
                    return;
                }

                File outFile = new File(appContext.getCacheDir(), CACHE_AUDIO_FILE);
                try (InputStream in = conn.getInputStream();
                     FileOutputStream out = new FileOutputStream(outFile)) {
                    byte[] buf = new byte[4096];
                    int n;
                    while ((n = in.read(buf)) != -1) {
                        out.write(buf, 0, n);
                    }
                }

                playAudioFile(context, outFile, text, language);
            } catch (Throwable t) {
                notifyFallback(t.getMessage() != null ? t.getMessage() : "Cloud TTS error");
                speakOfflineChunks(context, text, language);
            } finally {
                if (conn != null) {
                    conn.disconnect();
                }
            }
        });
    }

    private void playAudioFile(Context context, File file, String fallbackText, String language) {
        if (muted || pauseIfInCall()) return;
        try {
            stop();
            requestAudioFocus();
            speaking.set(true);
            pendingChunks.set(1);
            activeEngine = "elevenlabs";
            mediaPlayer = new MediaPlayer();
            mediaPlayer.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build());
            mediaPlayer.setDataSource(file.getAbsolutePath());
            mediaPlayer.setOnCompletionListener(mp -> {
                cancelAutoStop();
                pendingChunks.set(0);
                speaking.set(false);
                abandonAudioFocus();
                notifyFinished();
            });
            mediaPlayer.setOnErrorListener((mp, what, extra) -> {
                cancelAutoStop();
                pendingChunks.set(0);
                speaking.set(false);
                abandonAudioFocus();
                notifyFallback("MediaPlayer error " + what);
                speakOfflineChunks(context, fallbackText, language);
                return true;
            });
            mediaPlayer.prepare();
            mediaPlayer.start();
            notifyStarted("elevenlabs", language);
        } catch (Throwable t) {
            cancelAutoStop();
            pendingChunks.set(0);
            speaking.set(false);
            abandonAudioFocus();
            notifyFallback("Audio playback failed");
            speakOfflineChunks(context, fallbackText, language);
        }
    }

    private void speakOfflineChunks(Context context, String cleanText, String language) {
        if (muted || pauseIfInCall()) return;
        if (!ready || tts == null) {
            runOnMain(() -> Toast.makeText(context, "Voice engine loading...", Toast.LENGTH_SHORT).show());
            return;
        }

        stop();
        requestAudioFocus();
        activeEngine = "offline_tts";
        Locale targetLocale = resolveLocale(language);
        applyFemaleVoice(targetLocale);
        tts.setSpeechRate(speechRate);
        tts.setPitch(pitch);

        List<String> chunks = GeminiClient.splitForVoiceChunks(cleanText, 240);
        if (chunks.isEmpty()) {
            abandonAudioFocus();
            return;
        }

        pendingChunks.set(chunks.size());
        speaking.set(true);
        for (int i = 0; i < chunks.size(); i++) {
            int mode = (i == 0) ? TextToSpeech.QUEUE_FLUSH : TextToSpeech.QUEUE_ADD;
            tts.speak(chunks.get(i), mode, null, "musa_chunk_" + i);
        }
    }

    private void requestAudioFocus() {
        if (!autoAudioFocus || audioManager == null) return;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                AudioAttributes attrs = new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build();
                focusRequest = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                        .setAudioAttributes(attrs)
                        .build();
                audioManager.requestAudioFocus(focusRequest);
            } else {
                //noinspection deprecation
                audioManager.requestAudioFocus(null, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK);
            }
        } catch (Throwable ignored) {
        }
    }

    private void abandonAudioFocus() {
        if (!autoAudioFocus || audioManager == null) return;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && focusRequest != null) {
                audioManager.abandonAudioFocusRequest(focusRequest);
                focusRequest = null;
            } else {
                //noinspection deprecation
                audioManager.abandonAudioFocus(null);
            }
        } catch (Throwable ignored) {
        }
    }

    private Locale resolveLocale(String language) {
        if ("Pashto".equalsIgnoreCase(language)) {
            return new Locale("ps", "AF");
        }
        if ("Saraiki".equalsIgnoreCase(language) || "Urdu".equalsIgnoreCase(language)) {
            return new Locale("ur", "PK");
        }
        if ("English".equalsIgnoreCase(language)) {
            return Locale.US;
        }
        return Locale.getDefault();
    }

    private void applyFemaleVoice(Locale locale) {
        if (tts == null) return;
        int res = tts.setLanguage(locale);
        if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
            int urRes = tts.setLanguage(new Locale("ur", "PK"));
            if (urRes == TextToSpeech.LANG_MISSING_DATA || urRes == TextToSpeech.LANG_NOT_SUPPORTED) {
                tts.setLanguage(Locale.getDefault());
            }
        }
        try {
            Set<Voice> voices = tts.getVoices();
            if (voices != null) {
                for (Voice v : voices) {
                    String name = v.getName().toLowerCase(Locale.ROOT);
                    if (name.contains("female") || name.contains("f0")
                            || name.contains("wavenet-a") || name.contains("neural")) {
                        tts.setVoice(v);
                        break;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
    }

    public void clearAudioCache() {
        try {
            File cached = new File(appContext.getCacheDir(), CACHE_AUDIO_FILE);
            if (cached.exists()) {
                //noinspection ResultOfMethodCallIgnored
                cached.delete();
            }
        } catch (Throwable ignored) {
        }
    }

    public String getVoiceStatusJson() {
        try {
            return new JSONObject()
                    .put("ready", ready)
                    .put("muted", muted)
                    .put("inCall", isPhoneCallActive())
                    .put("speaking", isSpeaking())
                    .put("pendingChunks", pendingChunks.get())
                    .put("engine", activeEngine)
                    .put("mode", activeMode.name())
                    .put("language", lastLanguage)
                    .put("speechRate", speechRate)
                    .put("pitch", pitch)
                    .put("hasFemaleVoice", hasFemaleVoiceAvailable())
                    .put("availableVoices", getAvailableVoiceCount())
                    .put("cacheBytes", getCacheSizeBytes())
                    .toString(2);
        } catch (JSONException e) {
            return "{}";
        }
    }

    public void speakLastOrToggle(Context context) {
        if (isSpeaking()) {
            stop();
            Toast.makeText(context, "Stopped speaking", Toast.LENGTH_SHORT).show();
            return;
        }
        if (TextUtils.isEmpty(lastSpokenText)) {
            Toast.makeText(context, "No text to read yet", Toast.LENGTH_SHORT).show();
            return;
        }
        speakWithLanguage(context, lastSpokenText, lastLanguage);
    }

    public void stop() {
        cancelAutoStop();
        pendingChunks.set(0);
        speaking.set(false);
        abandonAudioFocus();
        try {
            if (mediaPlayer != null) {
                if (mediaPlayer.isPlaying()) mediaPlayer.stop();
                mediaPlayer.release();
                mediaPlayer = null;
            }
        } catch (Throwable ignored) {
        }
        if (tts != null) {
            try {
                tts.stop();
            } catch (Throwable ignored) {
            }
        }
    }

    public void shutdown() {
        stop();
        clearAudioCache();
        if (tts != null) {
            try {
                tts.shutdown();
            } catch (Throwable ignored) {
            }
            tts = null;
        }
        ready = false;
        ioExecutor.shutdownNow();
    }

    private void runOnMain(Runnable r) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            r.run();
        } else {
            mainHandler.post(r);
        }
    }

    private void notifyStarted(String engine, String language) {
        VoiceListener l = this.voiceListener;
        if (l != null) runOnMain(() -> l.onSpeakingStarted(engine, language));
    }

    private void notifyFinished() {
        VoiceListener l = this.voiceListener;
        if (l != null) runOnMain(() -> l.onSpeakingFinished());
    }

    private void notifyFallback(String reason) {
        VoiceListener l = this.voiceListener;
        if (l != null) runOnMain(() -> l.onFallbackUsed(reason));
    }

    public void updateSpeakerButtonState(View speakerView, boolean active) {
        if (!(speakerView instanceof TextView)) return;
        TextView btn = (TextView) speakerView;
        btn.setText(active ? "⏹" : (muted ? "🔇" : "🔊"));
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(Color.parseColor(active ? "#DBEAFE" : "#FFFFFF"));
        bg.setStroke(dp(btn.getContext(), 1), Color.parseColor(active ? "#2563EB" : "#E2E8F0"));
        btn.setBackground(bg);
    }

    public View buildTopSpeakerButton(Activity activity) {
        TextView btn = new TextView(activity);
        btn.setText(muted ? "🔇" : "🔊");
        btn.setTextSize(16f);
        btn.setGravity(Gravity.CENTER);

        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(Color.parseColor("#FFFFFF"));
        bg.setStroke(dp(activity, 1), Color.parseColor("#E2E8F0"));
        btn.setBackground(bg);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(activity, 40), dp(activity, 40));
        lp.leftMargin = dp(activity, 6);
        btn.setLayoutParams(lp);

        btn.setOnClickListener(v -> speakLastOrToggle(activity));
        btn.setOnLongClickListener(v -> {
            setMuted(!muted);
            updateSpeakerButtonState(v, false);
            Toast.makeText(activity, muted ? "Voice muted" : "Voice unmuted", Toast.LENGTH_SHORT).show();
            return true;
        });
        return btn;
    }

    public View buildMessageCardWithSpeakButton(Activity activity, String senderLabel, String messageText) {
        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(activity, 14), dp(activity, 12), dp(activity, 14), dp(activity, 10));

        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(activity, 18));
        bg.setColor(Color.parseColor("#FFFFFF"));
        bg.setStroke(dp(activity, 1), Color.parseColor("#E2E8F0"));
        card.setBackground(bg);

        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cardLp.bottomMargin = dp(activity, 10);
        card.setLayoutParams(cardLp);

        if (!TextUtils.isEmpty(senderLabel)) {
            TextView lbl = new TextView(activity);
            lbl.setText(senderLabel);
            lbl.setTextColor(Color.parseColor("#64748B"));
            lbl.setTextSize(12f);
            lbl.setTypeface(Typeface.DEFAULT_BOLD);
            card.addView(lbl);
        }

        TextView msgTv = new TextView(activity);
        msgTv.setText(messageText);
        msgTv.setTextColor(Color.parseColor("#0F172A"));
        msgTv.setTextSize(15f);
        msgTv.setPadding(0, dp(activity, 4), 0, dp(activity, 8));
        card.addView(msgTv);

        LinearLayout footer = new LinearLayout(activity);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);

        TextView speakChip = new TextView(activity);
        speakChip.setText("🔊 Speak");
        speakChip.setTextColor(Color.parseColor("#0F172A"));
        speakChip.setTextSize(12f);
        speakChip.setTypeface(Typeface.DEFAULT_BOLD);
        speakChip.setPadding(dp(activity, 12), dp(activity, 6), dp(activity, 12), dp(activity, 6));

        GradientDrawable chipBg = new GradientDrawable();
        chipBg.setCornerRadius(dp(activity, 16));
        chipBg.setColor(Color.parseColor("#DBEAFE"));
        speakChip.setBackground(chipBg);

        speakChip.setOnClickListener(v -> speak(activity, messageText));
        footer.addView(speakChip);
        card.addView(footer);

        return card;
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    private static double clampDouble(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    private int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}

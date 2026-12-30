package com.vlogai.assistant;

import android.animation.ValueAnimator;
import android.app.ActivityManager;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.AssetFileDescriptor;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.os.Handler;
import android.os.Looper;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.VideoView;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

public class SplashActivity extends AppCompatActivity {

    private static final long SPLASH_DURATION_MS = 6000L;

    private static final String FALLBACK_PREFS_NAME = "vlogai_top_bar_prefs";
    private static final String FALLBACK_KEY_MODE = "mode";
    private static final String KEY_LAUNCH_COUNT = "musa_launch_count";
    private static final String KEY_LAST_THEME_IDX = "musa_last_theme_idx";
    private static final String KEY_REPLY_LANG_HINT = "musa_reply_lang_hint";
    private static final String STATE_REMAINING_MS = "state_remaining_ms";
    private static final String STATE_PAUSED_BY_USER = "state_paused_by_user";

    private static final EntryPalette[] PALETTES = {
            new EntryPalette("Royal Gold", Color.parseColor("#D4AF37"), Color.parseColor("#FFF6DB"),
                    new int[]{0xFFB388FF, 0xFF69F0AE, 0xFFFF80AB, 0xFFFFD54F, 0xFFB71C1C, 0xFF00E5FF}),
            new EntryPalette("Ruby Sunset", Color.parseColor("#FF5252"), Color.parseColor("#FFE4EC"),
                    new int[]{0xFFFF1744, 0xFFB388FF, 0xFF69F0AE, 0xFFFF80AB, 0xFFFFD54F, 0xFF00E5FF}),
            new EntryPalette("Emerald Prism", Color.parseColor("#00BFA5"), Color.parseColor("#D8FFF7"),
                    new int[]{0xFF69F0AE, 0xFFB388FF, 0xFFFF80AB, 0xFFFFD54F, 0xFF00B0FF, 0xFFB71C1C}),
            new EntryPalette("Violet Aurora", Color.parseColor("#9C27B0"), Color.parseColor("#F0E2FF"),
                    new int[]{0xFFB388FF, 0xFF69F0AE, 0xFFFF80AB, 0xFFFFD54F, 0xFFE040FB, 0xFF00E5FF}),
            new EntryPalette("Ocean Pulse", Color.parseColor("#00B0FF"), Color.parseColor("#DFF4FF"),
                    new int[]{0xFF00E5FF, 0xFFB388FF, 0xFF69F0AE, 0xFFFF80AB, 0xFFFFD54F, 0xFFD500F9}),
            new EntryPalette("Copper Flame", Color.parseColor("#FF7043"), Color.parseColor("#FFE7DA"),
                    new int[]{0xFFB71C1C, 0xFFFFD54F, 0xFFB388FF, 0xFF69F0AE, 0xFFFF80AB, 0xFF00E5FF})
    };

    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private FrameLayout root;
    private VideoView introVideoView;
    private TouchSparkOverlayView sparkOverlay;
    private WingedRainbowFrameView musaWingFrame;
    private View screenFlashOverlay;

    private TextView timerBadge;
    private CountDownTimer countDownTimer;
    private MediaPlayer introPlayer;
    private AudioManager audioManager;
    private GestureDetector gestureDetector;

    private EntryPalette activePalette = PALETTES[0];
    private int activeThemeIndex = 0;

    private long remainingMs = SPLASH_DURATION_MS;
    private boolean timerPausedByUser = false;
    private boolean introAudioMuted = false;
    private boolean introAudioPresent = false;
    private boolean introVideoPresent = false;
    private String videoSourceLabel = "none";
    private boolean networkOnline = false;
    private boolean launchedNext = false;
    private boolean activityPaused = false;
    private String engineModeLabel = "Auto";
    private String langHintLabel = "Auto";
    private int launchCount = 0;
    private long freeRamMb = 0L;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        enableFullScreenEdgeToEdge();
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        if (savedInstanceState != null) {
            remainingMs = savedInstanceState.getLong(STATE_REMAINING_MS, SPLASH_DURATION_MS);
            timerPausedByUser = savedInstanceState.getBoolean(STATE_PAUSED_BY_USER, false);
        }

        audioManager = (AudioManager) getSystemService(Context.AUDIO_SERVICE);

        checkReadySignals();
        rotateEntryPalette();
        logLaunchCount();
        installBackGuard();

        buildVideoSplashScene();
    }

    private SharedPreferences getSettingsPrefs() {
        return getSharedPreferences(FALLBACK_PREFS_NAME, Context.MODE_PRIVATE);
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void buildVideoSplashScene() {
        root = new FrameLayout(this);
        root.setBackgroundColor(Color.parseColor("#05070D"));

        introVideoView = new VideoView(this);
        introVideoView.setMediaController(null);
        root.addView(introVideoView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER));

        View bottomScrim = new View(this);
        GradientDrawable scrimGrad = new GradientDrawable(
                GradientDrawable.Orientation.BOTTOM_TOP,
                new int[]{Color.argb(215, 5, 7, 13), Color.TRANSPARENT});
        bottomScrim.setBackground(scrimGrad);
        FrameLayout.LayoutParams scrimLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(180), Gravity.BOTTOM);
        root.addView(bottomScrim, scrimLp);

        sparkOverlay = new TouchSparkOverlayView(this, activePalette.burstColors);
        root.addView(sparkOverlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        gestureDetector = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDoubleTap(MotionEvent e) {
                openMainDashboard();
                return true;
            }
        });

        root.setOnTouchListener((v, event) -> {
            if (gestureDetector != null) {
                gestureDetector.onTouchEvent(event);
            }
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN && sparkOverlay != null) {
                sparkOverlay.burst(event.getX(), event.getY());
            }
            return false;
        });

        screenFlashOverlay = new View(this);
        screenFlashOverlay.setBackgroundColor(activePalette.flashColor);
        screenFlashOverlay.setAlpha(0f);
        root.addView(screenFlashOverlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        TextView skipBtn = new TextView(this);
        skipBtn.setText("Skip");
        skipBtn.setTextColor(Color.WHITE);
        skipBtn.setTextSize(13f);
        skipBtn.setTypeface(Typeface.DEFAULT_BOLD);
        skipBtn.setPadding(dp(12), dp(6), dp(12), dp(6));
        skipBtn.setBackground(makeChipBg(activePalette.accent));
        skipBtn.setOnClickListener(v -> openMainDashboard());

        FrameLayout.LayoutParams skipLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        skipLp.gravity = Gravity.TOP | Gravity.START;
        skipLp.setMargins(dp(14), dp(36), 0, 0);
        root.addView(skipBtn, skipLp);

        timerBadge = new TextView(this);
        timerBadge.setText(((remainingMs + 999L) / 1000L) + "s");
        timerBadge.setTextColor(Color.WHITE);
        timerBadge.setTextSize(15f);
        timerBadge.setTypeface(Typeface.DEFAULT_BOLD);
        timerBadge.setPadding(dp(12), dp(6), dp(12), dp(6));
        timerBadge.setBackground(makeChipBg(activePalette.accent));
        timerBadge.setOnClickListener(v -> toggleUserPause());
        timerBadge.setOnLongClickListener(v -> {
            toggleIntroAudioMute();
            return true;
        });

        FrameLayout.LayoutParams timerLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        timerLp.gravity = Gravity.TOP | Gravity.END;
        timerLp.setMargins(dp(14), dp(36), dp(14), 0);
        root.addView(timerBadge, timerLp);

        Drawable customFrame = loadOptionalDrawable("gold_wing_frame");
        if (customFrame == null) {
            customFrame = loadOptionalDrawable("vip5_frame");
        }
        Drawable centerAvatar = loadOptionalDrawable("musa_frame_avatar");
        musaWingFrame = new WingedRainbowFrameView(
                this, "موسیٰ", activePalette.burstColors, customFrame, centerAvatar);
        musaWingFrame.setOnClickListener(v -> showDiagnosticsDialog());

        FrameLayout.LayoutParams frameLp = new FrameLayout.LayoutParams(dp(250), dp(96));
        frameLp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        frameLp.setMargins(dp(16), 0, dp(16), dp(24));
        root.addView(musaWingFrame, frameLp);

        setContentView(root);
        playIntroVideoOrAudio();

        if (!timerPausedByUser) {
            startCountdown(Math.max(500L, remainingMs));
        }
    }

    private int resolveTigerVideoResId() {
        String[] rawNames = {"tiger", "tiger_intro", "musa_intro"};
        for (String name : rawNames) {
            int resId = getResources().getIdentifier(name, "raw", getPackageName());
            if (resId != 0) {
                return resId;
            }
        }
        return 0;
    }

    private Uri resolveTigerVideoUri() {
        int rawId = resolveTigerVideoResId();
        if (rawId != 0) {
            videoSourceLabel = "raw";
            return Uri.parse("android.resource://" + getPackageName() + "/" + rawId);
        }

        String[] assetNames = {"tiger.mp4", "tiger_intro.mp4", "musa_intro.mp4"};
        for (String name : assetNames) {
            try (AssetFileDescriptor ignored = getAssets().openFd(name)) {
                videoSourceLabel = "asset:" + name;
                return Uri.parse("file:///android_asset/" + name);
            } catch (Throwable ignored) {
            }
            try (InputStream in = getAssets().open(name)) {
                File outFile = new File(getCacheDir(), name);
                try (FileOutputStream out = new FileOutputStream(outFile)) {
                    byte[] buf = new byte[8192];
                    int read;
                    while ((read = in.read(buf)) != -1) {
                        out.write(buf, 0, read);
                    }
                }
                if (outFile.length() > 0L) {
                    videoSourceLabel = "cache:" + name;
                    return Uri.fromFile(outFile);
                }
            } catch (Throwable ignored) {
            }
        }

        File localFile = new File(getFilesDir(), "tiger.mp4");
        if (localFile.exists() && localFile.length() > 0L) {
            videoSourceLabel = "files:tiger.mp4";
            return Uri.fromFile(localFile);
        }

        videoSourceLabel = "none";
        return null;
    }

    private void applyAudioAttributes(MediaPlayer mp) {
        if (mp == null) return;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                mp.setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                        .build());
            } else {
                //noinspection deprecation
                mp.setAudioStreamType(AudioManager.STREAM_MUSIC);
            }
        } catch (Throwable ignored) {
        }
    }

    private void requestTransientAudioFocus() {
        if (audioManager == null || introAudioMuted) return;
        try {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
                //noinspection deprecation
                audioManager.requestAudioFocus(null, AudioManager.STREAM_MUSIC,
                        AudioManager.AUDIOFOCUS_GAIN_TRANSIENT);
            }
        } catch (Throwable ignored) {
        }
    }

    private void abandonTransientAudioFocus() {
        if (audioManager == null) return;
        try {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
                //noinspection deprecation
                audioManager.abandonAudioFocus(null);
            }
        } catch (Throwable ignored) {
        }
    }

    private Drawable loadOptionalDrawable(String name) {
        try {
            int id = getResources().getIdentifier(name, "drawable", getPackageName());
            if (id != 0) {
                return ContextCompat.getDrawable(this, id);
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private GradientDrawable makeChipBg(int strokeColor) {
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(16));
        bg.setColor(Color.argb(175, 10, 14, 24));
        bg.setStroke(dp(1.5f), strokeColor);
        return bg;
    }

    private void playIntroVideoOrAudio() {
        Uri videoUri = resolveTigerVideoUri();
        introVideoPresent = videoUri != null;

        if (introVideoPresent && introVideoView != null) {
            try {
                introVideoView.setVisibility(View.VISIBLE);
                introVideoView.setVideoURI(videoUri);
                introVideoView.setOnPreparedListener(mp -> {
                    if (launchedNext || isFinishing()) return;
                    introPlayer = mp;
                    mp.setLooping(false);
                    applyAudioAttributes(mp);
                    try {
                        mp.setVideoScalingMode(MediaPlayer.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING);
                    } catch (Throwable ignored) {
                    }
                    float vol = introAudioMuted ? 0f : 1f;
                    mp.setVolume(vol, vol);
                    requestTransientAudioFocus();
                    if (!timerPausedByUser) {
                        introVideoView.start();
                    }
                });
                introVideoView.setOnCompletionListener(mp -> {
                    if (!launchedNext) openMainDashboard();
                });
                introVideoView.setOnErrorListener((mp, what, extra) -> {
                    introVideoPresent = false;
                    videoSourceLabel = "error:" + what;
                    introVideoView.setVisibility(View.GONE);
                    playIntroAudioIfAvailable();
                    return true;
                });
                return;
            } catch (Throwable ignored) {
                introVideoPresent = false;
                videoSourceLabel = "exception";
                introVideoView.setVisibility(View.GONE);
            }
        }
        if (introVideoView != null) {
            introVideoView.setVisibility(View.GONE);
        }
        playIntroAudioIfAvailable();
    }

    private void playIntroAudioIfAvailable() {
        try {
            int resId = getResources().getIdentifier("musa_intro", "raw", getPackageName());
            if (resId == 0) return;
            Uri uri = Uri.parse("android.resource://" + getPackageName() + "/" + resId);
            introPlayer = new MediaPlayer();
            applyAudioAttributes(introPlayer);
            introPlayer.setDataSource(this, uri);
            float vol = introAudioMuted ? 0f : 1f;
            introPlayer.setVolume(vol, vol);
            introPlayer.setOnCompletionListener(mp -> releaseIntroAudio());
            introPlayer.setOnErrorListener((mp, what, extra) -> {
                releaseIntroAudio();
                return true;
            });
            requestTransientAudioFocus();
            introPlayer.prepare();
            introPlayer.start();
        } catch (Throwable ignored) {
            releaseIntroAudio();
        }
    }

    private void rotateEntryPalette() {
        try {
            SharedPreferences prefs = getSettingsPrefs();
            int lastIdx = prefs.getInt(KEY_LAST_THEME_IDX, -1);
            int nextIdx = (lastIdx + 1 + new Random().nextInt(PALETTES.length - 1)) % PALETTES.length;
            if (nextIdx == lastIdx) {
                nextIdx = (lastIdx + 1) % PALETTES.length;
            }
            activeThemeIndex = nextIdx;
            activePalette = PALETTES[activeThemeIndex];
            prefs.edit().putInt(KEY_LAST_THEME_IDX, activeThemeIndex).apply();
        } catch (Throwable ignored) {
            activeThemeIndex = (int) (System.currentTimeMillis() % PALETTES.length);
            activePalette = PALETTES[activeThemeIndex];
        }
    }

    private void enableFullScreenEdgeToEdge() {
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        Window w = getWindow();
        w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        w.clearFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS);
        w.setStatusBarColor(Color.TRANSPARENT);
        w.setNavigationBarColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            w.setDecorFitsSystemWindows(false);
        } else {
            //noinspection deprecation
            w.getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        }
    }

    private void startCountdown(long durationMs) {
        if (countDownTimer != null) countDownTimer.cancel();
        countDownTimer = new CountDownTimer(durationMs, 100L) {
            @Override
            public void onTick(long millisUntilFinished) {
                remainingMs = millisUntilFinished;
                long secondsLeft = (millisUntilFinished + 999L) / 1000L;
                timerBadge.setText(secondsLeft + "s");
                if (musaWingFrame != null) {
                    musaWingFrame.setProgress(Math.max(0f, Math.min(1f, millisUntilFinished / (float) SPLASH_DURATION_MS)));
                }
            }

            @Override
            public void onFinish() {
                remainingMs = 0L;
                timerBadge.setText("0s");
                if (musaWingFrame != null) musaWingFrame.setProgress(0f);
                openMainDashboard();
            }
        }.start();
    }

    private void toggleUserPause() {
        if (launchedNext) return;
        timerPausedByUser = !timerPausedByUser;
        if (timerPausedByUser) {
            if (countDownTimer != null) countDownTimer.cancel();
            if (introVideoView != null && introVideoView.isPlaying()) introVideoView.pause();
            if (introPlayer != null && !introVideoPresent && introPlayer.isPlaying()) introPlayer.pause();
            Toast.makeText(this, "Paused", Toast.LENGTH_SHORT).show();
        } else {
            if (introVideoView != null && introVideoPresent) {
                try { introVideoView.start(); } catch (Throwable ignored) {}
            } else if (introPlayer != null) {
                try { introPlayer.start(); } catch (Throwable ignored) {}
            }
            startCountdown(Math.max(500L, remainingMs));
            Toast.makeText(this, "Resumed", Toast.LENGTH_SHORT).show();
        }
    }

    private void toggleIntroAudioMute() {
        introAudioMuted = !introAudioMuted;
        if (introPlayer != null) {
            try {
                float vol = introAudioMuted ? 0f : 1f;
                introPlayer.setVolume(vol, vol);
            } catch (Throwable ignored) {}
        }
        if (introAudioMuted) {
            abandonTransientAudioFocus();
        } else {
            requestTransientAudioFocus();
        }
        Toast.makeText(this, introAudioMuted ? "Audio: Off" : "Audio: On", Toast.LENGTH_SHORT).show();
    }

    private void showDiagnosticsDialog() {
        boolean pausedBefore = timerPausedByUser;
        if (!pausedBefore) toggleUserPause();
        new AlertDialog.Builder(this)
                .setTitle("App Musa Diagnostics")
                .setMessage(getSplashTelemetryJson())
                .setPositiveButton("Resume", (d, w) -> {
                    if (timerPausedByUser) toggleUserPause();
                })
                .setNegativeButton("Enter App", (d, w) -> openMainDashboard())
                .show();
    }

    public String getSplashTelemetryJson() {
        try {
            return new JSONObject()
                    .put("launchCount", launchCount)
                    .put("theme", activePalette.name)
                    .put("mode", engineModeLabel)
                    .put("langHint", langHintLabel)
                    .put("online", networkOnline)
                    .put("freeRamMb", freeRamMb)
                    .put("introVideoPresent", introVideoPresent)
                    .put("videoSource", videoSourceLabel)
                    .put("introAudioPresent", introAudioPresent)
                    .put("audioMuted", introAudioMuted)
                    .put("remainingMs", remainingMs)
                    .put("paused", timerPausedByUser)
                    .toString(2);
        } catch (Throwable ignored) {
            return "{}";
        }
    }

    private void checkReadySignals() {
        try {
            SharedPreferences prefs = getSettingsPrefs();
            engineModeLabel = prefs.getString(FALLBACK_KEY_MODE, "Auto");
            langHintLabel = prefs.getString(KEY_REPLY_LANG_HINT, "Auto");
        } catch (Throwable ignored) {}
        try {
            ActivityManager am = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
            if (am != null) {
                ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
                am.getMemoryInfo(mi);
                freeRamMb = mi.availMem / (1024L * 1024L);
            }
        } catch (Throwable ignored) {}
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                Network net = cm.getActiveNetwork();
                NetworkCapabilities caps = net != null ? cm.getNetworkCapabilities(net) : null;
                networkOnline = caps != null && (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                        || caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
                        || caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET));
            }
        } catch (Throwable ignored) {}
        introAudioPresent = getResources().getIdentifier("musa_intro", "raw", getPackageName()) != 0;
        introVideoPresent = resolveTigerVideoUri() != null;
    }

    private void logLaunchCount() {
        try {
            SharedPreferences prefs = getSettingsPrefs();
            launchCount = prefs.getInt(KEY_LAUNCH_COUNT, 0) + 1;
            prefs.edit().putInt(KEY_LAUNCH_COUNT, launchCount).apply();
        } catch (Throwable ignored) {
            launchCount = 1;
        }
    }

    private void installBackGuard() {
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                openMainDashboard();
            }
        });
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putLong(STATE_REMAINING_MS, remainingMs);
        outState.putBoolean(STATE_PAUSED_BY_USER, timerPausedByUser);
    }

    private void releaseIntroAudio() {
        mainHandler.removeCallbacksAndMessages(null);
        abandonTransientAudioFocus();
        if (introVideoView != null) {
            try { introVideoView.stopPlayback(); } catch (Throwable ignored) {}
            introVideoView = null;
        }
        if (introPlayer != null && !introVideoPresent) {
            try {
                if (introPlayer.isPlaying()) introPlayer.stop();
                introPlayer.release();
            } catch (Throwable ignored) {}
        }
        introPlayer = null;
    }

    private void openMainDashboard() {
        if (launchedNext || isFinishing()) return;
        launchedNext = true;

        if (countDownTimer != null) {
            countDownTimer.cancel();
            countDownTimer = null;
        }
        if (musaWingFrame != null) musaWingFrame.setRunning(false);
        if (sparkOverlay != null) sparkOverlay.setRunning(false);
        releaseIntroAudio();

        if (screenFlashOverlay != null) {
            screenFlashOverlay.setAlpha(0.35f);
            screenFlashOverlay.animate().alpha(0f).setDuration(180L).start();
        }

        Runnable launchAction = () -> {
            try {
                Intent intent = new Intent(SplashActivity.this, MainActivity.class);
                startActivity(intent);
                overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
                finish();
            } catch (Throwable ignored) {
                finish();
            }
        };

        if (root != null) {
            root.animate().alpha(0f).setDuration(200L).withEndAction(launchAction).start();
        } else {
            launchAction.run();
        }
    }

    @Override
    protected void onPause() {
        activityPaused = true;
        if (countDownTimer != null) countDownTimer.cancel();
        if (introVideoView != null && introVideoView.isPlaying()) introVideoView.pause();
        if (introPlayer != null && !introVideoPresent && introPlayer.isPlaying()) introPlayer.pause();
        if (musaWingFrame != null) musaWingFrame.setRunning(false);
        if (sparkOverlay != null) sparkOverlay.setRunning(false);
        abandonTransientAudioFocus();
        super.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (activityPaused && !launchedNext && remainingMs > 0L) {
            activityPaused = false;
            if (musaWingFrame != null) musaWingFrame.setRunning(true);
            if (sparkOverlay != null) sparkOverlay.setRunning(true);
            if (introVideoView != null && introVideoPresent && !timerPausedByUser) {
                try {
                    requestTransientAudioFocus();
                    introVideoView.start();
                } catch (Throwable ignored) {}
            } else if (introPlayer != null && !timerPausedByUser) {
                try {
                    requestTransientAudioFocus();
                    introPlayer.start();
                } catch (Throwable ignored) {}
            }
            if (!timerPausedByUser) startCountdown(remainingMs);
        }
    }

    @Override
    protected void onDestroy() {
        if (countDownTimer != null) {
            countDownTimer.cancel();
            countDownTimer = null;
        }
        if (musaWingFrame != null) musaWingFrame.release();
        if (sparkOverlay != null) sparkOverlay.setRunning(false);
        releaseIntroAudio();
        super.onDestroy();
    }

    private static final class EntryPalette {
        final String name;
        final int accent;
        final int flashColor;
        final int[] burstColors;

        EntryPalette(String name, int accent, int flashColor, int[] burstColors) {
            this.name = name;
            this.accent = accent;
            this.flashColor = flashColor;
            this.burstColors = burstColors;
        }
    }

    private static final class TouchSparkOverlayView extends View {
        private final int[] colors;
        private final Random random = new Random();
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final List<Dot> dots = new ArrayList<>();
        private boolean running = true;

        TouchSparkOverlayView(Context context, int[] colors) {
            super(context);
            this.colors = colors;
        }

        void burst(float x, float y) {
            for (int i = 0; i < 24; i++) {
                double ang = random.nextDouble() * Math.PI * 2.0;
                float spd = 2.5f + random.nextFloat() * 9f;
                Dot d = new Dot();
                d.x = x;
                d.y = y;
                d.vx = (float) Math.cos(ang) * spd;
                d.vy = (float) Math.sin(ang) * spd;
                d.r = 3f + random.nextFloat() * 4.5f;
                d.color = colors[random.nextInt(colors.length)];
                d.life = 24;
                dots.add(d);
            }
            if (running) invalidate();
        }

        void setRunning(boolean running) {
            this.running = running;
            if (running) invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            Iterator<Dot> it = dots.iterator();
            while (it.hasNext()) {
                Dot d = it.next();
                d.x += d.vx;
                d.y += d.vy;
                d.vx *= 0.94f;
                d.vy *= 0.94f;
                d.life--;
                if (d.life <= 0) {
                    it.remove();
                    continue;
                }
                int alpha = (int) (240f * (d.life / 24f));
                paint.setColor(Color.argb(Math.max(0, Math.min(255, alpha)),
                        Color.red(d.color), Color.green(d.color), Color.blue(d.color)));
                canvas.drawCircle(d.x, d.y, d.r, paint);
            }
            if (running && !dots.isEmpty()) {
                postInvalidateOnAnimation();
            }
        }

        private static final class Dot {
            float x, y, vx, vy, r;
            int color, life;
        }
    }

    private static final class WingedRainbowFrameView extends View {
        private final String label;
        private final int[] colors;
        private final Drawable customFrame;
        private final Drawable centerAvatar;

        private final Paint pillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint pillBorderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rayPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint sparklePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        private final Path rayPath = new Path();
        private final Path glintPath = new Path();
        private final RectF pillRect = new RectF();
        private final Matrix textMatrix = new Matrix();
        private final ValueAnimator animator;

        private float phase = 0f;
        private float progress = 1f;
        private boolean running = true;

        WingedRainbowFrameView(Context context, String label, int[] colors,
                               Drawable customFrame, Drawable centerAvatar) {
            super(context);
            this.label = label;
            this.colors = colors;
            this.customFrame = customFrame;
            this.centerAvatar = centerAvatar;

            float density = context.getResources().getDisplayMetrics().density;

            pillPaint.setStyle(Paint.Style.FILL);
            pillBorderPaint.setStyle(Paint.Style.STROKE);
            pillBorderPaint.setStrokeWidth(2.2f * density);
            glowPaint.setStyle(Paint.Style.FILL);
            rayPaint.setStyle(Paint.Style.FILL);

            textStrokePaint.setTextSize(26f * density);
            textStrokePaint.setTypeface(Typeface.DEFAULT_BOLD);
            textStrokePaint.setTextAlign(Paint.Align.CENTER);
            textStrokePaint.setStyle(Paint.Style.STROKE);
            textStrokePaint.setStrokeWidth(4.5f * density);
            textStrokePaint.setColor(Color.argb(230, 18, 6, 12));

            textPaint.setTextSize(26f * density);
            textPaint.setTypeface(Typeface.DEFAULT_BOLD);
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setShadowLayer(12f * density, 0f, 0f, Color.BLACK);

            sparklePaint.setStyle(Paint.Style.FILL);

            animator = ValueAnimator.ofFloat(0f, 1f);
            animator.setDuration(1300L);
            animator.setRepeatCount(ValueAnimator.INFINITE);
            animator.setInterpolator(new LinearInterpolator());
            animator.addUpdateListener(a -> {
                phase = (float) a.getAnimatedValue();
                if (running) invalidate();
            });
            animator.start();
        }

        void setProgress(float progress) {
            this.progress = progress;
        }

        void setRunning(boolean running) {
            this.running = running;
            if (running && !animator.isRunning()) animator.start();
            else if (!running && animator.isRunning()) animator.cancel();
        }

        void release() {
            running = false;
            animator.removeAllUpdateListeners();
            animator.cancel();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth();
            float h = getHeight();
            if (w <= 0f || h <= 0f) return;

            double blink = 0.5 + 0.5 * Math.sin(phase * Math.PI * 2.0);
            float frameAlpha = (float) (0.72 + 0.28 * blink);
            float frameScale = (float) (0.97 + 0.04 * blink);

            float cx = w * 0.5f;
            float cy = h * 0.5f;

            canvas.save();
            canvas.translate(cx, cy);
            canvas.rotate(phase * 180f);
            int rayCount = 12;
            float maxRayLen = Math.max(w, h) * 0.68f;
            for (int i = 0; i < rayCount; i++) {
                canvas.rotate(360f / rayCount);
                int rc = (i % 2 == 0) ? 0xFFFFD54F : 0xFFB71C1C;
                int rayAlpha = (int) (35 + 65 * blink);
                rayPaint.setColor(Color.argb(rayAlpha, Color.red(rc), Color.green(rc), Color.blue(rc)));
                rayPath.reset();
                rayPath.moveTo(0f, 0f);
                rayPath.lineTo(-9f, -maxRayLen);
                rayPath.lineTo(9f, -maxRayLen);
                rayPath.close();
                canvas.drawPath(rayPath, rayPaint);
            }
            canvas.restore();

            float padX = w * 0.06f;
            float padY = h * 0.16f;
            pillRect.set(padX, padY, w - padX, h - padY);

            canvas.save();
            canvas.translate(cx, cy);
            canvas.scale(frameScale, frameScale);
            canvas.translate(-cx, -cy);

            glowPaint.setShader(new RadialGradient(
                    cx, cy, w * 0.55f,
                    new int[]{
                            Color.argb((int) (105 * frameAlpha), 0xB7, 0x1C, 0x1C),
                            Color.argb((int) (65 * frameAlpha), 0xFF, 0xD5, 0x4F),
                            Color.TRANSPARENT
                    },
                    null, Shader.TileMode.CLAMP));
            canvas.drawRoundRect(pillRect, h * 0.45f, h * 0.45f, glowPaint);
            glowPaint.setShader(null);

            pillPaint.setShader(new LinearGradient(
                    pillRect.left, pillRect.top, pillRect.right, pillRect.bottom,
                    new int[]{0xCC3B0712, 0xCC1B0A14, 0xCC4A1408},
                    null, Shader.TileMode.CLAMP));
            canvas.drawRoundRect(pillRect, h * 0.42f, h * 0.42f, pillPaint);
            pillPaint.setShader(null);

            if (customFrame != null) {
                customFrame.setAlpha((int) (255 * frameAlpha));
                customFrame.setBounds((int) pillRect.left, (int) pillRect.top,
                        (int) pillRect.right, (int) pillRect.bottom);
                customFrame.draw(canvas);
            }

            if (centerAvatar != null) {
                int avSize = (int) Math.min(pillRect.height() * 0.65f, 48f);
                int avLeft = (int) (pillRect.left + 12f);
                int avTop = (int) (cy - avSize * 0.5f);
                centerAvatar.setAlpha((int) (255 * frameAlpha));
                centerAvatar.setBounds(avLeft, avTop, avLeft + avSize, avTop + avSize);
                centerAvatar.draw(canvas);
            }

            pillBorderPaint.setColor(Color.argb((int) (235 * frameAlpha), 0xFF, 0xD5, 0x4F));
            canvas.drawRoundRect(pillRect, h * 0.42f, h * 0.42f, pillBorderPaint);

            int[] nameColors = new int[]{
                    0xFFB388FF,
                    0xFF69F0AE,
                    0xFFFF80AB,
                    0xFFFFD54F,
                    0xFFB388FF
            };
            LinearGradient nameGrad = new LinearGradient(
                    pillRect.left, cy, pillRect.right, cy,
                    nameColors, null, Shader.TileMode.REPEAT);
            textMatrix.reset();
            textMatrix.setTranslate(phase * w * 0.75f, 0f);
            nameGrad.setLocalMatrix(textMatrix);

            double textBlink = 0.5 + 0.5 * Math.sin(phase * Math.PI * 4.0);
            int textAlpha = (int) (165 + 90 * textBlink);
            float textY = cy - (textPaint.descent() + textPaint.ascent()) * 0.5f;

            textStrokePaint.setAlpha(textAlpha);
            canvas.drawText(label, cx, textY, textStrokePaint);

            textPaint.setShader(nameGrad);
            textPaint.setAlpha(textAlpha);
            canvas.drawText(label, cx, textY, textPaint);
            textPaint.setShader(null);

            for (int i = 0; i < 6; i++) {
                float sx = pillRect.left + ((i + 0.5f) / 6f) * pillRect.width();
                float sy = (i % 2 == 0) ? pillRect.top + 4f : pillRect.bottom - 4f;
                int sc = colors[i % colors.length];
                float gSize = 3.5f + 3.5f * (float) Math.abs(Math.sin(phase * Math.PI * 3.0 + i));
                sparklePaint.setColor(Color.argb((int) (220 * frameAlpha),
                        Color.red(sc), Color.green(sc), Color.blue(sc)));
                drawDiamondGlint(canvas, sx, sy, gSize, sparklePaint);
            }

            canvas.restore();
        }

        private void drawDiamondGlint(Canvas canvas, float x, float y, float size, Paint paint) {
            glintPath.reset();
            glintPath.moveTo(x, y - size * 1.6f);
            glintPath.quadTo(x + size * 0.22f, y - size * 0.22f, x + size * 1.6f, y);
            glintPath.quadTo(x + size * 0.22f, y + size * 0.22f, x, y + size * 1.6f);
            glintPath.quadTo(x - size * 0.22f, y + size * 0.22f, x - size * 1.6f, y);
            glintPath.quadTo(x - size * 0.22f, y - size * 0.22f, x, y - size * 1.6f);
            glintPath.close();
            canvas.drawPath(glintPath, paint);
        }
    }
}

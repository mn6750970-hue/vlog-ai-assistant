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
import android.os.SystemClock;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.AccelerateDecelerateInterpolator;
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

    // Screenshot VIP 8 colors: Gold -> Fire Orange/Red -> Purple Crown Gem -> Bright Gold
    private static final int[] GTH_GRADIENT_COLORS = new int[]{
            0xFFFFE047,
            0xFFFF6D00,
            0xFFD50000,
            0xFF8E24AA,
            0xFFFFE047
    };

    private static final EntryPalette[] PALETTES = {
            new EntryPalette("VIP 5", "vip5_frame", Color.parseColor("#FFD54F"), Color.parseColor("#FFF8E1"),
                    new int[]{0xFFFFE047, 0xFFFF6D00, 0xFFD50000, 0xFF8E24AA, 0xFFFFF176, 0xFFFF3D00},
                    1.00f, 1.00f),
            new EntryPalette("VIP 6", "vip6_frame", Color.parseColor("#FFD54F"), Color.parseColor("#FFF8E1"),
                    new int[]{0xFFFFE047, 0xFFFF6D00, 0xFFD50000, 0xFF8E24AA, 0xFFFFF176, 0xFFFF3D00},
                    1.06f, 1.04f),
            new EntryPalette("VIP 7", "vip7_frame", Color.parseColor("#FFD54F"), Color.parseColor("#FFF8E1"),
                    new int[]{0xFFFFE047, 0xFFFF6D00, 0xFFD50000, 0xFF8E24AA, 0xFFFFF176, 0xFFFF3D00},
                    1.12f, 1.08f),
            new EntryPalette("VIP 8", "vip8_frame", Color.parseColor("#FFD54F"), Color.parseColor("#FFF8E1"),
                    new int[]{0xFFFFE047, 0xFFFF6D00, 0xFFD50000, 0xFF8E24AA, 0xFFFFF176, 0xFFFF3D00},
                    1.18f, 1.12f)
    };

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Handler fadeHandler = new Handler(Looper.getMainLooper());

    private FrameLayout root;
    private FullScreenVideoView introVideoView;
    private TouchSparkOverlayView sparkOverlay;
    private WingedRainbowFrameView musaWingFrame;
    private View fadeToBlackOverlay;
    private View bottomScrim;

    private TextView timerBadge;
    private CountDownTimer countDownTimer;
    private MediaPlayer videoMediaPlayer;
    private MediaPlayer audioPlayer;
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
            long saved = savedInstanceState.getLong(STATE_REMAINING_MS, SPLASH_DURATION_MS);
            remainingMs = Math.min(SPLASH_DURATION_MS, Math.max(0L, saved));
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

        introVideoView = new FullScreenVideoView(this);
        introVideoView.setMediaController(null);
        root.addView(introVideoView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER));

        bottomScrim = new View(this);
        GradientDrawable scrimGrad = new GradientDrawable(
                GradientDrawable.Orientation.BOTTOM_TOP,
                new int[]{Color.argb(175, 28, 4, 8), Color.TRANSPARENT});
        bottomScrim.setBackground(scrimGrad);
        FrameLayout.LayoutParams scrimLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(170), Gravity.BOTTOM);
        root.addView(bottomScrim, scrimLp);

        sparkOverlay = new TouchSparkOverlayView(this, activePalette.burstColors);
        root.addView(sparkOverlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        gestureDetector = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDoubleTap(MotionEvent e) {
                if (sparkOverlay != null) {
                    sparkOverlay.burst(e.getX(), e.getY());
                }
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

        fadeToBlackOverlay = new View(this);
        fadeToBlackOverlay.setBackgroundColor(Color.BLACK);
        fadeToBlackOverlay.setAlpha(0f);
        root.addView(fadeToBlackOverlay, new FrameLayout.LayoutParams(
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

        Drawable customFrame = loadOptionalDrawable(activePalette.drawableName);
        if (customFrame == null) {
            customFrame = loadOptionalDrawable("vip8_frame");
        }
        if (customFrame == null) {
            customFrame = loadOptionalDrawable("vip5_frame");
        }
        if (customFrame == null) {
            customFrame = loadOptionalDrawable("gold_wing_frame");
        }
        Drawable centerAvatar = loadOptionalDrawable("musa_frame_avatar");

        musaWingFrame = new WingedRainbowFrameView(
                this, activePalette.name, activePalette.burstColors,
                customFrame, centerAvatar, activePalette.wingScale, activePalette.crownScale);
        musaWingFrame.setOnClickListener(v -> showDiagnosticsDialog());

        FrameLayout.LayoutParams frameLp = new FrameLayout.LayoutParams(dp(236), dp(178));
        frameLp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        frameLp.setMargins(dp(10), 0, dp(10), dp(10));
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

    private void applyCurrentVolumeToPlayers() {
        float vol = introAudioMuted ? 0f : 1f;
        if (videoMediaPlayer != null) {
            try {
                videoMediaPlayer.setVolume(vol, vol);
            } catch (Throwable ignored) {
            }
        }
        if (audioPlayer != null) {
            try {
                audioPlayer.setVolume(vol, vol);
            } catch (Throwable ignored) {
            }
        }
    }

    private void playIntroVideoOrAudio() {
        Uri videoUri = resolveTigerVideoUri();
        introVideoPresent = videoUri != null;

        if (introVideoPresent && introVideoView != null) {
            try {
                releaseAudioPlayerOnly();
                introVideoView.setVisibility(View.VISIBLE);
                introVideoView.setVideoURI(videoUri);
                introVideoView.setOnPreparedListener(mp -> {
                    if (launchedNext || isFinishing()) return;
                    videoMediaPlayer = mp;
                    mp.setLooping(false);
                    applyAudioAttributes(mp);
                    int vw = mp.getVideoWidth();
                    int vh = mp.getVideoHeight();
                    if (vw > 0 && vh > 0 && introVideoView != null) {
                        introVideoView.setVideoDimensions(vw, vh);
                    }
                    try {
                        mp.setVideoScalingMode(MediaPlayer.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING);
                    } catch (Throwable ignored) {
                    }
                    applyCurrentVolumeToPlayers();
                    requestTransientAudioFocus();
                    if (!timerPausedByUser && !activityPaused) {
                        introVideoView.start();
                    }
                });
                introVideoView.setOnCompletionListener(mp -> {
                    if (!launchedNext) openMainDashboard();
                });
                introVideoView.setOnErrorListener((mp, what, extra) -> {
                    introVideoPresent = false;
                    videoMediaPlayer = null;
                    videoSourceLabel = "error:" + what;
                    introVideoView.setVisibility(View.GONE);
                    playIntroAudioIfAvailable();
                    return true;
                });
                return;
            } catch (Throwable ignored) {
                introVideoPresent = false;
                videoMediaPlayer = null;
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
            releaseAudioPlayerOnly();
            Uri uri = Uri.parse("android.resource://" + getPackageName() + "/" + resId);
            audioPlayer = new MediaPlayer();
            applyAudioAttributes(audioPlayer);
            audioPlayer.setDataSource(this, uri);
            applyCurrentVolumeToPlayers();
            audioPlayer.setOnCompletionListener(mp -> releaseAudioPlayerOnly());
            audioPlayer.setOnErrorListener((mp, what, extra) -> {
                releaseAudioPlayerOnly();
                return true;
            });
            requestTransientAudioFocus();
            audioPlayer.prepare();
            if (!timerPausedByUser && !activityPaused) {
                audioPlayer.start();
            }
        } catch (Throwable ignored) {
            releaseAudioPlayerOnly();
        }
    }

    private void rotateEntryPalette() {
        try {
            SharedPreferences prefs = getSettingsPrefs();
            int lastIdx = prefs.getInt(KEY_LAST_THEME_IDX, -1);
            int nextIdx = (lastIdx + 1) % PALETTES.length;
            activeThemeIndex = nextIdx;
            activePalette = PALETTES[activeThemeIndex];
            prefs.edit().putInt(KEY_LAST_THEME_IDX, activeThemeIndex).apply();
        } catch (Throwable ignored) {
            activeThemeIndex = 0;
            activePalette = PALETTES[0];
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
                float ratio = Math.max(0f, Math.min(1f, millisUntilFinished / (float) SPLASH_DURATION_MS));
                if (musaWingFrame != null) {
                    musaWingFrame.setProgress(ratio);
                }
                if (sparkOverlay != null && millisUntilFinished % 1000L < 140L) {
                    float fx = root != null ? root.getWidth() * 0.5f : 400f;
                    float fy = root != null ? root.getHeight() * 0.88f : 1200f;
                    sparkOverlay.burst(fx, fy);
                }
                if (bottomScrim != null && millisUntilFinished < 1200L) {
                    float fadeIn = 1f - (millisUntilFinished / 1200f);
                    bottomScrim.setAlpha(Math.min(1f, 0.7f + 0.3f * fadeIn));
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
            if (audioPlayer != null && audioPlayer.isPlaying()) audioPlayer.pause();
            Toast.makeText(this, "Paused", Toast.LENGTH_SHORT).show();
        } else {
            if (introVideoView != null && introVideoPresent) {
                try {
                    requestTransientAudioFocus();
                    applyCurrentVolumeToPlayers();
                    introVideoView.start();
                } catch (Throwable ignored) {
                }
            } else if (audioPlayer != null) {
                try {
                    requestTransientAudioFocus();
                    applyCurrentVolumeToPlayers();
                    audioPlayer.start();
                } catch (Throwable ignored) {
                }
            }
            startCountdown(Math.max(500L, remainingMs));
            Toast.makeText(this, "Resumed", Toast.LENGTH_SHORT).show();
        }
    }

    private void toggleIntroAudioMute() {
        introAudioMuted = !introAudioMuted;
        applyCurrentVolumeToPlayers();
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
                    .put("frameDrawable", activePalette.drawableName)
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
        } catch (Throwable ignored) {
        }
        try {
            ActivityManager am = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
            if (am != null) {
                ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
                am.getMemoryInfo(mi);
                freeRamMb = mi.availMem / (1024L * 1024L);
            }
        } catch (Throwable ignored) {
        }
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                Network net = cm.getActiveNetwork();
                NetworkCapabilities caps = net != null ? cm.getNetworkCapabilities(net) : null;
                networkOnline = caps != null && (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                        || caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
                        || caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET));
            }
        } catch (Throwable ignored) {
        }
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

    private void releaseAudioPlayerOnly() {
        if (audioPlayer != null) {
            try {
                if (audioPlayer.isPlaying()) audioPlayer.stop();
                audioPlayer.release();
            } catch (Throwable ignored) {
            }
            audioPlayer = null;
        }
    }

    private void releaseIntroMedia() {
        fadeHandler.removeCallbacksAndMessages(null);
        mainHandler.removeCallbacksAndMessages(null);
        abandonTransientAudioFocus();
        videoMediaPlayer = null;
        if (introVideoView != null) {
            try {
                introVideoView.stopPlayback();
            } catch (Throwable ignored) {
            }
            introVideoView = null;
        }
        releaseAudioPlayerOnly();
    }

    private void fadeOutIntroMediaSmoothly(long durationMs) {
        fadeHandler.removeCallbacksAndMessages(null);
        final long start = SystemClock.uptimeMillis();
        Runnable step = new Runnable() {
            @Override
            public void run() {
                if (isFinishing() || isDestroyed()) return;
                float elapsed = SystemClock.uptimeMillis() - start;
                float t = Math.min(1f, elapsed / Math.max(1f, (float) durationMs));
                float vol = introAudioMuted ? 0f : (1f - t);

                if (videoMediaPlayer != null) {
                    try {
                        videoMediaPlayer.setVolume(vol, vol);
                    } catch (Throwable ignored) {
                    }
                }
                if (audioPlayer != null) {
                    try {
                        audioPlayer.setVolume(vol, vol);
                    } catch (Throwable ignored) {
                    }
                }
                if (t < 1f) {
                    fadeHandler.postDelayed(this, 35L);
                }
            }
        };
        fadeHandler.post(step);
    }

    private void openMainDashboard() {
        if (launchedNext || isFinishing()) return;
        launchedNext = true;

        if (countDownTimer != null) {
            countDownTimer.cancel();
            countDownTimer = null;
        }
        abandonTransientAudioFocus();
        fadeOutIntroMediaSmoothly(350L);

        Runnable launchSoftly = () -> {
            if (isFinishing() || isDestroyed()) return;
            try {
                Intent intent = new Intent(SplashActivity.this, MainActivity.class);
                intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                startActivity(intent);
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    overrideActivityTransition(
                            OVERRIDE_TRANSITION_OPEN,
                            android.R.anim.fade_in,
                            android.R.anim.fade_out);
                } else {
                    //noinspection deprecation
                    overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
                }
            } catch (Throwable ignored) {
            }

            if (musaWingFrame != null) musaWingFrame.setRunning(false);
            if (sparkOverlay != null) sparkOverlay.setRunning(false);

            mainHandler.postDelayed(() -> {
                releaseIntroMedia();
                if (!isFinishing()) {
                    finish();
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        //noinspection deprecation
                        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
                    }
                }
            }, 520L);
        };

        if (fadeToBlackOverlay != null) {
            fadeToBlackOverlay.bringToFront();
            fadeToBlackOverlay.setAlpha(0f);
            fadeToBlackOverlay.animate()
                    .alpha(0.88f)
                    .setDuration(680L)
                    .setInterpolator(new AccelerateDecelerateInterpolator())
                    .withEndAction(launchSoftly)
                    .start();
        } else {
            launchSoftly.run();
        }
    }

    @Override
    protected void onPause() {
        activityPaused = true;
        if (countDownTimer != null) countDownTimer.cancel();
        if (introVideoView != null && introVideoView.isPlaying()) introVideoView.pause();
        if (audioPlayer != null && audioPlayer.isPlaying()) audioPlayer.pause();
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
                    applyCurrentVolumeToPlayers();
                    introVideoView.start();
                } catch (Throwable ignored) {
                }
            } else if (audioPlayer != null && !timerPausedByUser) {
                try {
                    requestTransientAudioFocus();
                    applyCurrentVolumeToPlayers();
                    audioPlayer.start();
                } catch (Throwable ignored) {
                }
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
        if (fadeToBlackOverlay != null) {
            fadeToBlackOverlay.animate().cancel();
        }
        if (musaWingFrame != null) musaWingFrame.release();
        if (sparkOverlay != null) sparkOverlay.setRunning(false);
        releaseIntroMedia();
        super.onDestroy();
    }

    private static final class FullScreenVideoView extends VideoView {
        private int videoWidth = 0;
        private int videoHeight = 0;

        FullScreenVideoView(Context context) {
            super(context);
        }

        void setVideoDimensions(int width, int height) {
            this.videoWidth = width;
            this.videoHeight = height;
            requestLayout();
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int viewW = MeasureSpec.getSize(widthMeasureSpec);
            int viewH = MeasureSpec.getSize(heightMeasureSpec);
            if (viewW > 0 && viewH > 0) {
                setMeasuredDimension(viewW, viewH);
            } else {
                super.onMeasure(widthMeasureSpec, heightMeasureSpec);
            }
        }

        @Override
        protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
            super.onLayout(changed, left, top, right, bottom);
            int viewW = right - left;
            int viewH = bottom - top;
            if (videoWidth > 0 && videoHeight > 0 && viewW > 0 && viewH > 0) {
                float viewAspect = (float) viewW / viewH;
                float videoAspect = (float) videoWidth / videoHeight;
                float scaleX = 1f;
                float scaleY = 1f;
                if (videoAspect > viewAspect) {
                    scaleX = videoAspect / viewAspect;
                } else {
                    scaleY = viewAspect / videoAspect;
                }
                setPivotX(viewW * 0.5f);
                setPivotY(viewH * 0.5f);
                setScaleX(scaleX);
                setScaleY(scaleY);
            }
        }
    }

    private static final class EntryPalette {
        final String name;
        final String drawableName;
        final int accent;
        final int flashColor;
        final int[] burstColors;
        final float wingScale;
        final float crownScale;

        EntryPalette(String name, String drawableName, int accent, int flashColor,
                     int[] burstColors, float wingScale, float crownScale) {
            this.name = name;
            this.drawableName = drawableName;
            this.accent = accent;
            this.flashColor = flashColor;
            this.burstColors = burstColors;
            this.wingScale = wingScale;
            this.crownScale = crownScale;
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
            for (int i = 0; i < 28; i++) {
                double ang = random.nextDouble() * Math.PI * 2.0;
                float spd = 2.8f + random.nextFloat() * 10f;
                Dot d = new Dot();
                d.x = x;
                d.y = y;
                d.vx = (float) Math.cos(ang) * spd;
                d.vy = (float) Math.sin(ang) * spd;
                d.r = 3f + random.nextFloat() * 4.8f;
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
                int alpha = (int) (245f * (d.life / 24f));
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
        private final float wingScale;
        private final float crownScale;

        private final Paint goldFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint goldStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint arcPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint pulseRingPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint cornerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint shimmerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint innerMaroonPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint jewelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint sparklePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        private final Path wingPath = new Path();
        private final Path crownPath = new Path();
        private final Path bannerPath = new Path();
        private final Path glintPath = new Path();
        private final Path cornerBracketPath = new Path();
        private final RectF medallionRect = new RectF();
        private final RectF arcRect = new RectF();
        private final Matrix textMatrix = new Matrix();
        private final ValueAnimator animator;

        private float phase = 0f;
        private float progress = 1f;
        private boolean running = true;

        WingedRainbowFrameView(Context context, String label, int[] colors,
                               Drawable customFrame, Drawable centerAvatar,
                               float wingScale, float crownScale) {
            super(context);
            this.label = label;
            this.colors = colors;
            this.customFrame = customFrame;
            this.centerAvatar = centerAvatar;
            this.wingScale = wingScale;
            this.crownScale = crownScale;

            float density = context.getResources().getDisplayMetrics().density;

            goldFillPaint.setStyle(Paint.Style.FILL);
            goldStrokePaint.setStyle(Paint.Style.STROKE);
            goldStrokePaint.setStrokeWidth(2.8f * density);
            goldStrokePaint.setColor(0xFFFFE047);

            arcPaint.setStyle(Paint.Style.STROKE);
            arcPaint.setStrokeCap(Paint.Cap.ROUND);
            arcPaint.setStrokeWidth(3.0f * density);

            pulseRingPaint.setStyle(Paint.Style.STROKE);
            pulseRingPaint.setStrokeWidth(2.5f * density);

            cornerPaint.setStyle(Paint.Style.STROKE);
            cornerPaint.setStrokeCap(Paint.Cap.ROUND);
            cornerPaint.setStrokeWidth(3.6f * density);

            shimmerPaint.setStyle(Paint.Style.FILL);
            innerMaroonPaint.setStyle(Paint.Style.FILL);
            glowPaint.setStyle(Paint.Style.FILL);
            jewelPaint.setStyle(Paint.Style.FILL);

            textStrokePaint.setTextSize(21f * density);
            textStrokePaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD_ITALIC));
            textStrokePaint.setTextAlign(Paint.Align.CENTER);
            textStrokePaint.setStyle(Paint.Style.STROKE);
            textStrokePaint.setStrokeWidth(4.8f * density);
            textStrokePaint.setColor(Color.argb(252, 42, 4, 8));

            textPaint.setTextSize(21f * density);
            textPaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD_ITALIC));
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setShadowLayer(12f * density, 0f, 0f, Color.BLACK);

            sparklePaint.setStyle(Paint.Style.FILL);

            animator = ValueAnimator.ofFloat(0f, 1f);
            animator.setDuration(230L);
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

            float cx = w * 0.5f;
            float cy = h * 0.54f;

            // Fast strobe blink + glide/drift inside the frame
            double rawWave = Math.sin(phase * Math.PI * 6.0);
            double sharpBlink = rawWave > 0.0 ? 1.0 : 0.12;
            float frameAlpha = (float) (0.14 + 0.86 * sharpBlink);
            float frameScale = (float) (0.91 + 0.15 * sharpBlink);

            float glideX = (float) Math.sin(phase * Math.PI * 4.0) * (w * 0.085f);
            float glideY = (float) Math.cos(phase * Math.PI * 4.0) * (h * 0.06f);

            float radius = Math.min(w * 0.29f, h * 0.31f);
            medallionRect.set(cx - radius, cy - radius, cx + radius, cy + radius);

            LinearGradient gthGrad = new LinearGradient(
                    cx - radius * 1.85f, cy - radius * 1.15f,
                    cx + radius * 1.85f, cy + radius * 1.15f,
                    GTH_GRADIENT_COLORS, null, Shader.TileMode.REPEAT);
            Matrix frameMatrix = new Matrix();
            frameMatrix.setTranslate(phase * w * 2.5f, 0f);
            gthGrad.setLocalMatrix(frameMatrix);

            float ringR = radius * (1.05f + 0.56f * phase);
            int ringAlpha = (int) ((1f - phase) * 220f);
            pulseRingPaint.setColor(Color.argb(Math.max(0, ringAlpha), 0xFF, 0xE0, 0x47));
            canvas.drawCircle(cx + glideX * 0.5f, cy + glideY * 0.5f, ringR, pulseRingPaint);

            glowPaint.setShader(new RadialGradient(
                    cx + glideX, cy + glideY, Math.max(w, h) * 0.65f,
                    new int[]{
                            Color.argb((int) (235 * frameAlpha), 0xFF, 0xF1, 0x76),
                            Color.argb((int) (200 * frameAlpha), 0xFF, 0x6D, 0x00),
                            Color.argb((int) (135 * frameAlpha), 0xD5, 0x00, 0x00),
                            Color.TRANSPARENT
                    },
                    new float[]{0.0f, 0.42f, 0.75f, 1.0f},
                    Shader.TileMode.CLAMP));
            canvas.drawCircle(cx + glideX, cy + glideY, Math.max(w, h) * 0.60f, glowPaint);
            glowPaint.setShader(null);

            canvas.save();
            canvas.translate(cx + glideX, cy + glideY);
            canvas.scale(frameScale, frameScale);
            canvas.translate(-cx, -cy);

            drawSideWings(canvas, cx, cy, radius, frameAlpha, gthGrad, true);
            drawSideWings(canvas, cx, cy, radius, frameAlpha, gthGrad, false);
            drawTopCrown(canvas, cx, medallionRect.top, radius, frameAlpha, gthGrad);

            innerMaroonPaint.setShader(new RadialGradient(
                    cx, cy, radius * 1.18f,
                    new int[]{0xFFFFF8E1, 0xFF7F0000, 0xFF280307},
                    new float[]{0.0f, 0.65f, 1.0f},
                    Shader.TileMode.CLAMP));
            innerMaroonPaint.setAlpha((int) (250 * frameAlpha));
            canvas.drawOval(medallionRect, innerMaroonPaint);
            innerMaroonPaint.setShader(null);

            float arcPad = radius * 0.16f;
            arcRect.set(
                    medallionRect.left - arcPad,
                    medallionRect.top - arcPad,
                    medallionRect.right + arcPad,
                    medallionRect.bottom + arcPad);
            arcPaint.setColor(Color.argb((int) (235 * frameAlpha), 0xFF, 0xE0, 0x47));
            canvas.drawArc(arcRect, -90f + phase * 720f, 360f * progress, false, arcPaint);

            goldStrokePaint.setShader(gthGrad);
            goldStrokePaint.setAlpha((int) (255 * frameAlpha));
            goldStrokePaint.setStrokeWidth(Math.max(5.5f, radius * 0.18f));
            canvas.drawOval(medallionRect, goldStrokePaint);
            goldStrokePaint.setShader(null);

            if (customFrame != null) {
                customFrame.setAlpha((int) (250 * frameAlpha));
                customFrame.setBounds(0, 0, (int) w, (int) h);
                customFrame.draw(canvas);
            }

            if (centerAvatar != null) {
                int avInset = (int) (radius * 0.35f);
                centerAvatar.setAlpha((int) (220 * frameAlpha));
                centerAvatar.setBounds(
                        (int) (medallionRect.left + avInset),
                        (int) (medallionRect.top + avInset),
                        (int) (medallionRect.right - avInset),
                        (int) (medallionRect.bottom - avInset));
                centerAvatar.draw(canvas);
            }

            float bannerW = radius * 2.38f;
            float bannerH = Math.max(30f, radius * 0.74f);
            float bannerTop = medallionRect.bottom - bannerH * 0.55f;
            bannerPath.reset();
            bannerPath.moveTo(cx - bannerW * 0.5f, bannerTop + bannerH * 0.2f);
            bannerPath.lineTo(cx - bannerW * 0.38f, bannerTop);
            bannerPath.lineTo(cx + bannerW * 0.38f, bannerTop);
            bannerPath.lineTo(cx + bannerW * 0.5f, bannerTop + bannerH * 0.2f);
            bannerPath.lineTo(cx + bannerW * 0.42f, bannerTop + bannerH);
            bannerPath.lineTo(cx, bannerTop + bannerH * 1.18f);
            bannerPath.lineTo(cx - bannerW * 0.42f, bannerTop + bannerH);
            bannerPath.close();

            innerMaroonPaint.setColor(Color.argb((int) (250 * frameAlpha), 0x6A, 0x06, 0x0B));
            canvas.drawPath(bannerPath, innerMaroonPaint);

            goldStrokePaint.setShader(gthGrad);
            goldStrokePaint.setStrokeWidth(3.6f);
            canvas.drawPath(bannerPath, goldStrokePaint);
            goldStrokePaint.setShader(null);

            int textAlpha = (int) (24 + 231 * sharpBlink);
            LinearGradient nameGrad = new LinearGradient(
                    cx - bannerW * 0.45f, cy, cx + bannerW * 0.45f, cy,
                    GTH_GRADIENT_COLORS, null, Shader.TileMode.REPEAT);
            textMatrix.reset();
            textMatrix.setTranslate(phase * bannerW * 2.2f, 0f);
            nameGrad.setLocalMatrix(textMatrix);

            float labelY = cy - (textPaint.descent() + textPaint.ascent()) * 0.5f;
            textStrokePaint.setAlpha(textAlpha);
            canvas.drawText(label, cx, labelY, textStrokePaint);

            textPaint.setShader(nameGrad);
            textPaint.setAlpha(textAlpha);
            canvas.drawText(label, cx, labelY, textPaint);
            textPaint.setShader(null);

            float sweepX = -w * 0.5f + phase * (w * 2.2f);
            shimmerPaint.setShader(new LinearGradient(
                    sweepX - 54f, 0f, sweepX + 54f, h,
                    new int[]{
                            Color.TRANSPARENT,
                            Color.argb((int) (205 * frameAlpha), 0xFF, 0xF8, 0xDC),
                            Color.TRANSPARENT
                    },
                    null, Shader.TileMode.CLAMP));
            canvas.drawRoundRect(0f, 0f, w, h, 24f, 24f, shimmerPaint);
            shimmerPaint.setShader(null);

            drawCornerStrobeBeacons(canvas, w, h, sharpBlink);

            for (int i = 0; i < 16; i++) {
                double angle = (i / 16.0) * Math.PI * 2.0 + phase * Math.PI * 6.0;
                float sx = cx + (float) Math.cos(angle) * (radius * 1.38f);
                float sy = cy + (float) Math.sin(angle) * (radius * 1.28f);
                int sc = colors[i % colors.length];
                double nodeWave = Math.sin(phase * Math.PI * 14.0 + i * 1.7);
                float nodeAlpha = nodeWave > 0.0 ? 1.0f : 0.14f;
                float gSize = 2.6f + 4.4f * nodeAlpha;
                sparklePaint.setColor(Color.argb((int) (255 * nodeAlpha),
                        Color.red(sc), Color.green(sc), Color.blue(sc)));
                drawRotatingStarFlare(canvas, sx, sy, gSize, phase * 1080f + i * 35f, sparklePaint);
            }

            canvas.restore();
        }

        private void drawCornerStrobeBeacons(Canvas canvas, float w, float h, double sharpBlink) {
            float pad = 12f;
            float arm = 22f;
            int cornerAlpha = (int) (24 + 231 * sharpBlink);
            float spinDeg = phase * 1080f;

            float[][] bracketCenters = {
                    {pad, pad},
                    {w - pad, pad},
                    {pad, h - pad},
                    {w - pad, h - pad}
            };
            float[] baseAngles = {0f, 90f, 270f, 180f};

            for (int i = 0; i < 4; i++) {
                int c = GTH_GRADIENT_COLORS[(i + (int) (phase * 16)) % (GTH_GRADIENT_COLORS.length - 1)];
                cornerPaint.setColor(Color.argb(cornerAlpha, Color.red(c), Color.green(c), Color.blue(c)));

                canvas.save();
                canvas.translate(bracketCenters[i][0], bracketCenters[i][1]);
                canvas.rotate(baseAngles[i] + spinDeg);
                cornerBracketPath.reset();
                cornerBracketPath.moveTo(0f, arm);
                cornerBracketPath.lineTo(0f, 0f);
                cornerBracketPath.lineTo(arm, 0f);
                canvas.drawPath(cornerBracketPath, cornerPaint);
                canvas.restore();

                sparklePaint.setColor(Color.argb(cornerAlpha, Color.red(c), Color.green(c), Color.blue(c)));
                drawRotatingStarFlare(canvas, bracketCenters[i][0], bracketCenters[i][1],
                        6.0f * (float) sharpBlink + 2.2f, -spinDeg, sparklePaint);
            }
        }

        private void drawSideWings(Canvas canvas, float cx, float cy, float radius,
                                   float alpha, Shader frameShader, boolean left) {
            float dir = left ? -1f : 1f;
            for (int i = 0; i < 3; i++) {
                float yOff = -radius * 0.45f + i * radius * 0.42f;
                float len = radius * (1.22f - i * 0.18f) * wingScale;
                wingPath.reset();
                wingPath.moveTo(cx + dir * radius * 0.72f, cy + yOff);
                wingPath.lineTo(cx + dir * (radius * 0.72f + len), cy + yOff - radius * 0.26f * wingScale);
                wingPath.lineTo(cx + dir * (radius * 0.72f + len * 0.78f), cy + yOff + radius * 0.08f);
                wingPath.lineTo(cx + dir * radius * 0.72f, cy + yOff + radius * 0.22f);
                wingPath.close();

                goldFillPaint.setShader(frameShader);
                goldFillPaint.setAlpha((int) (248 * alpha));
                canvas.drawPath(wingPath, goldFillPaint);
                goldFillPaint.setShader(null);

                goldStrokePaint.setColor(Color.argb((int) (245 * alpha), 0xFF, 0xE0, 0x47));
                goldStrokePaint.setStrokeWidth(1.8f);
                canvas.drawPath(wingPath, goldStrokePaint);
            }
        }

        private void drawTopCrown(Canvas canvas, float cx, float topY, float radius,
                                  float alpha, Shader frameShader) {
            float cw = radius * 1.24f * crownScale;
            float ch = radius * 0.60f * crownScale;
            crownPath.reset();
            crownPath.moveTo(cx - cw * 0.5f, topY + ch * 0.45f);
            crownPath.lineTo(cx - cw * 0.35f, topY - ch * 0.35f);
            crownPath.lineTo(cx - cw * 0.14f, topY + ch * 0.1f);
            crownPath.lineTo(cx, topY - ch * 0.68f);
            crownPath.lineTo(cx + cw * 0.14f, topY + ch * 0.1f);
            crownPath.lineTo(cx + cw * 0.35f, topY - ch * 0.35f);
            crownPath.lineTo(cx + cw * 0.5f, topY + ch * 0.45f);
            crownPath.close();

            goldFillPaint.setShader(frameShader);
            goldFillPaint.setAlpha((int) (252 * alpha));
            canvas.drawPath(crownPath, goldFillPaint);
            goldFillPaint.setShader(null);

            goldStrokePaint.setColor(Color.argb((int) (250 * alpha), 0xFF, 0xE0, 0x47));
            goldStrokePaint.setStrokeWidth(2.4f);
            canvas.drawPath(crownPath, goldStrokePaint);

            jewelPaint.setColor(Color.argb((int) (250 * alpha), 0x8E, 0x24, 0xAA));
            canvas.drawCircle(cx, topY - ch * 0.08f, Math.max(5f, radius * 0.15f * crownScale), jewelPaint);
        }

        private void drawRotatingStarFlare(Canvas canvas, float x, float y, float size,
                                           float degrees, Paint paint) {
            canvas.save();
            canvas.translate(x, y);
            canvas.rotate(degrees);
            glintPath.reset();
            glintPath.moveTo(0f, -size * 1.85f);
            glintPath.quadTo(size * 0.25f, -size * 0.25f, size * 1.85f, 0f);
            glintPath.quadTo(size * 0.25f, size * 0.25f, 0f, size * 1.85f);
            glintPath.quadTo(-size * 0.25f, size * 0.25f, -size * 1.85f, 0f);
            glintPath.quadTo(-size * 0.25f, -size * 0.25f, 0f, -size * 1.85f);
            glintPath.close();
            canvas.drawPath(glintPath, paint);
            canvas.restore();
        }
    }
}

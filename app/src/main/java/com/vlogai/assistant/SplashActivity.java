package com.vlogai.assistant;

import android.animation.ValueAnimator;
import android.app.ActivityManager;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.SweepGradient;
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
                    new int[]{0xFFFFD54F, 0xFFFF1744, 0xFFFF9100, 0xFF00E5FF, 0xFFE040FB, 0xFF00E676}),
            new EntryPalette("Ruby Sunset", Color.parseColor("#FF5252"), Color.parseColor("#FFE4EC"),
                    new int[]{0xFFFF1744, 0xFFFFAB00, 0xFFFFEA00, 0xFFE040FB, 0xFF00E5FF, 0xFFFF4081}),
            new EntryPalette("Emerald Prism", Color.parseColor("#00BFA5"), Color.parseColor("#D8FFF7"),
                    new int[]{0xFF00E676, 0xFFFFD54F, 0xFF00B0FF, 0xFFFF4081, 0xFF7C4DFF, 0xFF1DE9B6}),
            new EntryPalette("Violet Aurora", Color.parseColor("#9C27B0"), Color.parseColor("#F0E2FF"),
                    new int[]{0xFF7C4DFF, 0xFFE040FB, 0xFFFFD54F, 0xFF00E5FF, 0xFFFF4081, 0xFF69F0AE}),
            new EntryPalette("Ocean Pulse", Color.parseColor("#00B0FF"), Color.parseColor("#DFF4FF"),
                    new int[]{0xFF00E5FF, 0xFFFFD54F, 0xFF2979FF, 0xFF00E676, 0xFFFF4081, 0xFFD500F9}),
            new EntryPalette("Copper Flame", Color.parseColor("#FF7043"), Color.parseColor("#FFE7DA"),
                    new int[]{0xFFFF3D00, 0xFFFFD54F, 0xFFFFEA00, 0xFF00E5FF, 0xFFE040FB, 0xFF00E676})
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
                ViewGroup.LayoutParams.MATCH_PARENT, 600, Gravity.BOTTOM);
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
        skipBtn.setPadding(30, 14, 30, 14);
        skipBtn.setBackground(makeChipBg(activePalette.accent));
        skipBtn.setOnClickListener(v -> openMainDashboard());

        FrameLayout.LayoutParams skipLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        skipLp.gravity = Gravity.TOP | Gravity.START;
        skipLp.setMargins(34, 88, 0, 0);
        root.addView(skipBtn, skipLp);

        timerBadge = new TextView(this);
        timerBadge.setText(((remainingMs + 999L) / 1000L) + "s");
        timerBadge.setTextColor(Color.WHITE);
        timerBadge.setTextSize(15f);
        timerBadge.setTypeface(Typeface.DEFAULT_BOLD);
        timerBadge.setPadding(30, 14, 30, 14);
        timerBadge.setBackground(makeChipBg(activePalette.accent));
        timerBadge.setOnClickListener(v -> toggleUserPause());
        timerBadge.setOnLongClickListener(v -> {
            toggleIntroAudioMute();
            return true;
        });

        FrameLayout.LayoutParams timerLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        timerLp.gravity = Gravity.TOP | Gravity.END;
        timerLp.setMargins(34, 88, 34, 0);
        root.addView(timerBadge, timerLp);

        Drawable customFrame = loadOptionalDrawable("gold_wing_frame");
        Drawable centerAvatar = loadOptionalDrawable("musa_frame_avatar");
        musaWingFrame = new WingedRainbowFrameView(
                this, "موسیٰ", activePalette.burstColors, customFrame, centerAvatar);
        musaWingFrame.setOnClickListener(v -> showDiagnosticsDialog());

        FrameLayout.LayoutParams frameLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 460);
        frameLp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        frameLp.setMargins(20, 0, 20, 96);
        root.addView(musaWingFrame, frameLp);

        setContentView(root);
        playIntroVideoOrAudio();

        if (!timerPausedByUser) {
            startCountdown(Math.max(500L, remainingMs));
        }
    }

    private int resolveTigerVideoResId() {
        int resId = getResources().getIdentifier("tiger", "raw", getPackageName());
        if (resId == 0) {
            resId = getResources().getIdentifier("tiger_intro", "raw", getPackageName());
        }
        if (resId == 0) {
            resId = getResources().getIdentifier("musa_intro", "raw", getPackageName());
        }
        return resId;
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
        bg.setCornerRadius(40f);
        bg.setColor(Color.argb(175, 10, 14, 24));
        bg.setStroke(3, strokeColor);
        return bg;
    }

    private void playIntroVideoOrAudio() {
        int videoResId = resolveTigerVideoResId();
        introVideoPresent = videoResId != 0;

        if (introVideoPresent && introVideoView != null) {
            try {
                introVideoView.setVisibility(View.VISIBLE);
                Uri uri = Uri.parse("android.resource://" + getPackageName() + "/" + videoResId);
                introVideoView.setVideoURI(uri);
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
                    introVideoView.setVisibility(View.GONE);
                    playIntroAudioIfAvailable();
                    return true;
                });
                return;
            } catch (Throwable ignored) {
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
        introVideoPresent = resolveTigerVideoResId() != 0;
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
        if (musaWingFrame != null) musaWingFrame.setRunning(false);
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
            for (int i = 0; i < 28; i++) {
                double ang = random.nextDouble() * Math.PI * 2.0;
                float spd = 3f + random.nextFloat() * 11f;
                Dot d = new Dot();
                d.x = x;
                d.y = y;
                d.vx = (float) Math.cos(ang) * spd;
                d.vy = (float) Math.sin(ang) * spd;
                d.r = 3.5f + random.nextFloat() * 5.5f;
                d.color = colors[random.nextInt(colors.length)];
                d.life = 28;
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
                int alpha = (int) (240f * (d.life / 28f));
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

        private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rayPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint wingPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint crownPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint outerRingPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint progressPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint sweepLinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ribbonPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ribbonTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint sparklePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        private final Path wingPath = new Path();
        private final Path crownPath = new Path();
        private final Path glintPath = new Path();
        private final RectF ovalRect = new RectF();
        private final RectF outerOvalRect = new RectF();
        private final RectF progressRect = new RectF();
        private final RectF ribbonRect = new RectF();
        private final Matrix sweepMatrix = new Matrix();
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

            glowPaint.setStyle(Paint.Style.FILL);
            rayPaint.setStyle(Paint.Style.FILL);
            wingPaint.setStyle(Paint.Style.FILL);
            crownPaint.setStyle(Paint.Style.FILL);

            ringPaint.setStyle(Paint.Style.STROKE);
            ringPaint.setStrokeWidth(11f);

            outerRingPaint.setStyle(Paint.Style.STROKE);
            outerRingPaint.setStrokeWidth(5f);

            progressPaint.setStyle(Paint.Style.STROKE);
            progressPaint.setStrokeWidth(6.5f);
            progressPaint.setStrokeCap(Paint.Cap.ROUND);

            sweepLinePaint.setStyle(Paint.Style.FILL);

            textStrokePaint.setTextSize(76f);
            textStrokePaint.setTypeface(Typeface.DEFAULT_BOLD);
            textStrokePaint.setTextAlign(Paint.Align.CENTER);
            textStrokePaint.setStyle(Paint.Style.STROKE);
            textStrokePaint.setStrokeWidth(10f);
            textStrokePaint.setColor(Color.argb(210, 12, 10, 20));

            textPaint.setTextSize(76f);
            textPaint.setTypeface(Typeface.DEFAULT_BOLD);
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setShadowLayer(28f, 0f, 0f, Color.BLACK);

            ribbonPaint.setStyle(Paint.Style.FILL);
            ribbonTextPaint.setTextSize(25f);
            ribbonTextPaint.setTypeface(Typeface.DEFAULT_BOLD);
            ribbonTextPaint.setTextAlign(Paint.Align.CENTER);
            ribbonTextPaint.setColor(Color.WHITE);

            sparklePaint.setStyle(Paint.Style.FILL);

            animator = ValueAnimator.ofFloat(0f, 1f);
            animator.setDuration(1350L);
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

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth();
            float h = getHeight();
            if (w <= 0f || h <= 0f) return;

            double frameBlink = 0.5 + 0.5 * Math.sin(phase * Math.PI * 2.0);
            float frameAlpha = (float) (0.76 + 0.24 * frameBlink);
            float frameScale = (float) (0.96 + 0.055 * frameBlink);

            float cx = w * 0.5f;
            float cy = h * 0.53f;
            float radius = Math.min(w * 0.22f, h * 0.34f);

            canvas.save();
            canvas.translate(cx, cy);
            canvas.scale(frameScale, frameScale);
            canvas.translate(-cx, -cy);

            // 1. پیچھے رنگ برنگی شعاعیں (Starburst Rays)
            int glowColor = colors[(int) (phase * colors.length) % colors.length];
            canvas.save();
            canvas.translate(cx, cy);
            canvas.rotate(phase * 90f);
            for (int i = 0; i < 8; i++) {
                canvas.rotate(45f);
                int rc = colors[i % colors.length];
                rayPaint.setColor(Color.argb(38, Color.red(rc), Color.green(rc), Color.blue(rc)));
                wingPath.reset();
                wingPath.moveTo(0f, 0f);
                wingPath.lineTo(-18f, -radius * 2.65f);
                wingPath.lineTo(18f, -radius * 2.65f);
                wingPath.close();
                canvas.drawPath(wingPath, rayPaint);
            }
            canvas.restore();

            // 2. پیچھے رنگ برنگی چمک (Aura Glow)
            int glowAlpha = (int) (120 + 125 * frameBlink);
            glowPaint.setShader(new RadialGradient(
                    cx, cy, radius * 2.55f,
                    new int[]{
                            Color.argb(glowAlpha, Color.red(glowColor), Color.green(glowColor), Color.blue(glowColor)),
                            Color.TRANSPARENT
                    },
                    null, Shader.TileMode.CLAMP));
            canvas.drawCircle(cx, cy, radius * 2.55f, glowPaint);
            glowPaint.setShader(null);

            if (customFrame != null) {
                customFrame.setAlpha((int) (255 * frameAlpha));
                customFrame.setBounds(0, 0, (int) w, (int) h);
                customFrame.draw(canvas);
            } else {
                // 3. متحرک سنہرے پر (Flapping Wings)
                float flapOffset = (float) Math.sin(phase * Math.PI * 2.0) * 14f;
                wingPaint.setAlpha((int) (255 * frameAlpha));
                drawWing(canvas, cx, cy, radius, -1f, flapOffset);
                drawWing(canvas, cx, cy, radius, 1f, flapOffset);

                // 4. فریم کے اوپر شاہی تاج (Royal Crown)
                drawCrown(canvas, cx, cy - radius - 14f, radius * 0.72f, frameAlpha);

                // 5. بیرونی کاؤنٹر روٹیٹنگ رنگ
                outerOvalRect.set(cx - radius - 26f, cy - radius - 26f,
                        cx + radius + 26f, cy + radius + 26f);
                SweepGradient outerSweep = new SweepGradient(cx, cy, colors, null);
                sweepMatrix.reset();
                sweepMatrix.setRotate(-phase * 360f, cx, cy);
                outerSweep.setLocalMatrix(sweepMatrix);
                outerRingPaint.setShader(outerSweep);
                outerRingPaint.setAlpha((int) (185 * frameAlpha));
                canvas.drawOval(outerOvalRect, outerRingPaint);
                outerRingPaint.setShader(null);

                // 6. بیضوی فریم + تصویر/گلاس + شائن لکیر
                ovalRect.set(cx - radius, cy - radius, cx + radius, cy + radius);
                canvas.save();
                Path clip = new Path();
                clip.addOval(ovalRect, Path.Direction.CW);
                canvas.clipPath(clip);
                if (centerAvatar != null) {
                    centerAvatar.setAlpha((int) (255 * frameAlpha));
                    centerAvatar.setBounds((int) ovalRect.left, (int) ovalRect.top,
                            (int) ovalRect.right, (int) ovalRect.bottom);
                    centerAvatar.draw(canvas);
                } else {
                    glowPaint.setColor(Color.argb(232, 14, 16, 26));
                    canvas.drawOval(ovalRect, glowPaint);
                }

                float sweepX = -radius + (phase * radius * 4.4f);
                sweepLinePaint.setShader(new LinearGradient(
                        cx + sweepX - 60f, cy - radius, cx + sweepX + 60f, cy + radius,
                        new int[]{Color.TRANSPARENT, Color.argb(115, 255, 255, 255), Color.TRANSPARENT},
                        null, Shader.TileMode.CLAMP));
                canvas.drawOval(ovalRect, sweepLinePaint);
                sweepLinePaint.setShader(null);
                canvas.restore();

                SweepGradient sweep = new SweepGradient(cx, cy, colors, null);
                sweepMatrix.reset();
                sweepMatrix.setRotate(phase * 360f, cx, cy);
                sweep.setLocalMatrix(sweepMatrix);
                ringPaint.setShader(sweep);
                ringPaint.setAlpha((int) (255 * frameAlpha));
                canvas.drawOval(ovalRect, ringPaint);
                ringPaint.setShader(null);

                // 7. 6s پروگریس رنگ
                progressRect.set(cx - radius - 14f, cy - radius - 14f,
                        cx + radius + 14f, cy + radius + 14f);
                progressPaint.setColor(Color.argb(220, Color.red(glowColor), Color.green(glowColor), Color.blue(glowColor)));
                canvas.drawArc(progressRect, -90f, 360f * progress, false, progressPaint);
            }

            // 8. بلنک اور چمکتا ہوا "موسیٰ" ٹیکسٹ
            double textBlink = 0.5 + 0.5 * Math.sin(phase * Math.PI * 4.0);
            int textAlpha = (int) (140 + 115 * textBlink);
            float textScale = (float) (0.94 + 0.10 * textBlink);

            LinearGradient textGrad = new LinearGradient(
                    cx - radius, cy - 32f, cx + radius, cy + 32f,
                    colors, null, Shader.TileMode.MIRROR);
            Matrix textMat = new Matrix();
            textMat.setTranslate(phase * radius * 1.7f, 0f);
            textGrad.setLocalMatrix(textMat);

            canvas.save();
            canvas.translate(cx, cy);
            canvas.scale(textScale, textScale);
            float textY = -(textPaint.descent() + textPaint.ascent()) * 0.5f;
            textStrokePaint.setAlpha(Math.max(120, Math.min(255, textAlpha)));
            canvas.drawText(label, 0f, textY, textStrokePaint);
            textPaint.setShader(textGrad);
            textPaint.setAlpha(Math.max(110, Math.min(255, textAlpha)));
            canvas.drawText(label, 0f, textY, textPaint);
            canvas.restore();
            textPaint.setShader(null);

            // 9. نیچے شاہی ربن بیج
            float ribbonW = Math.min(w * 0.56f, 340f);
            float ribbonH = 54f;
            float ribbonTop = cy + radius + 24f;
            ribbonRect.set(cx - ribbonW * 0.5f, ribbonTop, cx + ribbonW * 0.5f, ribbonTop + ribbonH);
            ribbonPaint.setShader(new LinearGradient(
                    ribbonRect.left, ribbonTop, ribbonRect.right, ribbonTop + ribbonH,
                    new int[]{0xFFB8860B, glowColor, 0xFFD4AF37},
                    null, Shader.TileMode.CLAMP));
            canvas.drawRoundRect(ribbonRect, 27f, 27f, ribbonPaint);
            ribbonPaint.setShader(null);
            float rTextY = ribbonTop + ribbonH * 0.5f - (ribbonTextPaint.descent() + ribbonTextPaint.ascent()) * 0.5f;
            canvas.drawText("ROYAL MUSA", cx, rTextY, ribbonTextPaint);

            // 10. ہیروں جیسی کراس چمک (Diamond Glints) + اسپارکس
            for (int i = 0; i < 10; i++) {
                double ang = (phase * Math.PI * 2.0) + (i * Math.PI / 5.0);
                float sx = cx + (float) Math.cos(ang) * (radius * 1.48f);
                float sy = cy + (float) Math.sin(ang) * (radius * 1.10f);
                int sc = colors[i % colors.length];
                sparklePaint.setColor(Color.argb(235, Color.red(sc), Color.green(sc), Color.blue(sc)));
                if (i % 2 == 0) {
                    float gSize = 6f + 7f * (float) Math.abs(Math.sin(phase * Math.PI * 3.0 + i));
                    drawDiamondGlint(canvas, sx, sy, gSize, sparklePaint);
                } else {
                    float sr = 3f + 4.2f * (float) Math.abs(Math.sin(phase * Math.PI * 3.0 + i));
                    canvas.drawCircle(sx, sy, sr, sparklePaint);
                }
            }

            canvas.restore();
        }

        private void drawCrown(Canvas canvas, float cx, float baseY, float width, float alpha) {
            float halfW = width * 0.5f;
            float h = width * 0.42f;
            crownPaint.setShader(new LinearGradient(
                    cx - halfW, baseY - h, cx + halfW, baseY,
                    new int[]{0xFFFFF3C4, 0xFFFFD54F, 0xFFFF9100, 0xFFE040FB},
                    null, Shader.TileMode.CLAMP));
            crownPaint.setAlpha((int) (255 * alpha));

            crownPath.reset();
            crownPath.moveTo(cx - halfW, baseY);
            crownPath.lineTo(cx - halfW * 0.85f, baseY - h * 0.72f);
            crownPath.lineTo(cx - halfW * 0.35f, baseY - h * 0.25f);
            crownPath.lineTo(cx, baseY - h);
            crownPath.lineTo(cx + halfW * 0.35f, baseY - h * 0.25f);
            crownPath.lineTo(cx + halfW * 0.85f, baseY - h * 0.72f);
            crownPath.lineTo(cx + halfW, baseY);
            crownPath.close();
            canvas.drawPath(crownPath, crownPaint);
            crownPaint.setShader(null);

            sparklePaint.setColor(Color.argb(245, 255, 23, 68));
            canvas.drawCircle(cx, baseY - h * 0.35f, 7.5f, sparklePaint);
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

        private void drawWing(Canvas canvas, float cx, float cy, float radius, float dir, float flapOffset) {
            LinearGradient wingGrad = new LinearGradient(
                    cx, cy - radius, cx + dir * radius * 2.2f, cy + radius * 0.5f,
                    new int[]{0xFFFFF3C4, 0xFFD4AF37, 0xFFFF9100, 0xFFE040FB},
                    null, Shader.TileMode.CLAMP);
            wingPaint.setShader(wingGrad);

            for (int i = 0; i < 4; i++) {
                float offsetY = -radius * 0.45f + i * (radius * 0.34f);
                float length = radius * (1.92f - i * 0.24f);
                float lift = flapOffset * (1f - i * 0.18f);
                wingPath.reset();
                wingPath.moveTo(cx + dir * (radius * 0.78f), cy + offsetY);
                wingPath.quadTo(
                        cx + dir * (radius * 0.78f + length * 0.55f),
                        cy + offsetY - 38f - i * 6f + lift,
                        cx + dir * (radius * 0.78f + length),
                        cy + offsetY + 12f + i * 8f + lift * 0.6f);
                wingPath.quadTo(
                        cx + dir * (radius * 0.78f + length * 0.5f),
                        cy + offsetY + 28f,
                        cx + dir * (radius * 0.78f),
                        cy + offsetY + 24f);
                wingPath.close();
                canvas.drawPath(wingPath, wingPaint);
            }
            wingPaint.setShader(null);
        }
    }
}

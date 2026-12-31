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
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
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
import android.util.DisplayMetrics;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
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
    private static final String KEY_LAUNCH_COUNT = "nova_launch_count";
    private static final String KEY_REPLY_LANG_HINT = "nova_reply_lang_hint";
    private static final String STATE_REMAINING_MS = "state_remaining_ms";
    private static final String STATE_PAUSED_BY_USER = "state_paused_by_user";

    private static final int NOVA_BG_COLOR = Color.parseColor("#14060A");
    private static final int NOVA_GOLD_TEXT = Color.parseColor("#FFD56B");

    private static final int[] SPARK_COLORS = new int[]{
            0xFFB388FF,
            0xFFA5F8CE,
            0xFFFF80AB,
            0xFFFFD56B,
            0xFFE040FB,
            0xFF80DEEA
    };

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Handler fadeHandler = new Handler(Looper.getMainLooper());

    private FrameLayout root;
    private FullScreenVideoView introVideoView;
    private TouchSparkOverlayView sparkOverlay;
    private FrameNameSparkView frameNameSparks;
    private View bottomScrim;

    private TextView timerBadge;
    private CountDownTimer countDownTimer;
    private MediaPlayer videoMediaPlayer;
    private MediaPlayer audioPlayer;
    private AudioManager audioManager;
    private GestureDetector gestureDetector;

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
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, android.R.anim.fade_in, 0);
        } else {
            //noinspection deprecation
            overridePendingTransition(android.R.anim.fade_in, 0);
        }
        getWindow().setBackgroundDrawable(new ColorDrawable(NOVA_BG_COLOR));
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        if (savedInstanceState != null) {
            long saved = savedInstanceState.getLong(STATE_REMAINING_MS, SPLASH_DURATION_MS);
            remainingMs = Math.min(SPLASH_DURATION_MS, Math.max(0L, saved));
            timerPausedByUser = savedInstanceState.getBoolean(STATE_PAUSED_BY_USER, false);
        }

        audioManager = (AudioManager) getSystemService(Context.AUDIO_SERVICE);

        checkReadySignals();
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

    private void buildVideoSplashScene() {
        root = new FrameLayout(this);
        root.setBackgroundColor(NOVA_BG_COLOR);
        root.setClipChildren(true);
        root.setClipToPadding(true);

        introVideoView = new FullScreenVideoView(this);
        introVideoView.setZOrderOnTop(false);
        introVideoView.setZOrderMediaOverlay(false);
        introVideoView.setMediaController(null);
        root.addView(introVideoView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER));

        bottomScrim = new View(this);
        GradientDrawable scrimGrad = new GradientDrawable(
                GradientDrawable.Orientation.BOTTOM_TOP,
                new int[]{Color.argb(110, 20, 6, 10), Color.TRANSPARENT});
        bottomScrim.setBackground(scrimGrad);
        FrameLayout.LayoutParams scrimLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(120), Gravity.BOTTOM);
        root.addView(bottomScrim, scrimLp);

        sparkOverlay = new TouchSparkOverlayView(this, SPARK_COLORS);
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
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                if (sparkOverlay != null) {
                    sparkOverlay.burst(event.getX(), event.getY());
                }
                if (frameNameSparks != null) {
                    frameNameSparks.burstInsideFrame(14);
                }
            }
            return false;
        });

        TextView skipBtn = new TextView(this);
        skipBtn.setText("Skip");
        skipBtn.setTextColor(NOVA_GOLD_TEXT);
        skipBtn.setTextSize(13f);
        skipBtn.setTypeface(Typeface.DEFAULT_BOLD);
        skipBtn.setPadding(dp(12), dp(6), dp(12), dp(6));
        skipBtn.setBackground(makeChipBg(Color.parseColor("#B388FF")));
        skipBtn.setOnClickListener(v -> openMainDashboard());

        FrameLayout.LayoutParams skipLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        skipLp.gravity = Gravity.TOP | Gravity.START;
        skipLp.setMargins(dp(14), dp(36), 0, 0);
        root.addView(skipBtn, skipLp);

        timerBadge = new TextView(this);
        timerBadge.setText(((remainingMs + 999L) / 1000L) + "s");
        timerBadge.setTextColor(Color.parseColor("#A5F8CE"));
        timerBadge.setTextSize(15f);
        timerBadge.setTypeface(Typeface.DEFAULT_BOLD);
        timerBadge.setPadding(dp(12), dp(6), dp(12), dp(6));
        timerBadge.setBackground(makeChipBg(Color.parseColor("#FF80AB")));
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

        Drawable frameDrawable = loadOptionalDrawable("vip8_frame");
        if (frameDrawable == null) {
            frameDrawable = loadOptionalDrawable("nova_musa_frame");
        }
        if (frameDrawable != null) {
            FrameLayout frameBox = new FrameLayout(this);
            frameBox.setClipChildren(true);
            frameBox.setClipToPadding(true);
            frameBox.setOnClickListener(v -> showDiagnosticsDialog());

            ImageView frameIv = new ImageView(this);
            frameIv.setImageDrawable(frameDrawable);
            frameIv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            frameIv.setAdjustViewBounds(true);
            frameBox.addView(frameIv, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            frameNameSparks = new FrameNameSparkView(this, SPARK_COLORS);
            frameBox.addView(frameNameSparks, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            TextView novaInsideText = new TextView(this) {
                @Override
                protected void onSizeChanged(int w, int h, int oldw, int oldh) {
                    super.onSizeChanged(w, h, oldw, oldh);
                    if (w > 0) {
                        getPaint().setShader(new LinearGradient(
                                0f, 0f, w, 0f,
                                new int[]{0xFFFFE047, 0xFFFFD56B, 0xFFFFA000},
                                null, Shader.TileMode.CLAMP));
                    }
                }
            };
            novaInsideText.setText("Nova AI");
            novaInsideText.setTextColor(Color.WHITE);
            novaInsideText.setTextSize(12f);
            novaInsideText.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD_ITALIC));
            novaInsideText.setGravity(Gravity.CENTER);
            novaInsideText.setShadowLayer(6f, 0f, 0f, Color.BLACK);
            FrameLayout.LayoutParams insideLp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            insideLp.gravity = Gravity.CENTER;
            insideLp.setMargins(0, dp(2), 0, 0);
            frameBox.addView(novaInsideText, insideLp);

            FrameLayout.LayoutParams boxLp = new FrameLayout.LayoutParams(dp(146), dp(136));
            boxLp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
            boxLp.setMargins(0, 0, 0, dp(40));
            root.addView(frameBox, boxLp);
        }

        setContentView(root);
        playIntroVideoOrAudio();

        if (!timerPausedByUser) {
            startCountdown(Math.max(500L, remainingMs));
        }
    }

    private int resolveTigerVideoResId() {
        String[] rawNames = {"tiger", "tiger_intro", "nova_ai_intro"};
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

        String[] assetNames = {"tiger.mp4", "tiger_intro.mp4", "nova_ai_intro.mp4"};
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

    private GradientDrawable makeChipBg(int strokeColor) {
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(16));
        bg.setColor(Color.argb(175, 20, 6, 10));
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
                    try {
                        DisplayMetrics metrics = new DisplayMetrics();
                        getWindowManager().getDefaultDisplay().getRealMetrics(metrics);
                        ViewGroup.LayoutParams params = introVideoView.getLayoutParams();
                        params.width = metrics.widthPixels;
                        params.height = metrics.heightPixels;
                        introVideoView.setLayoutParams(params);
                    } catch (Throwable ignored) {
                    }
                    applyCurrentVolumeToPlayers();
                    requestTransientAudioFocus();
                    if (!timerPausedByUser && !activityPaused) {
                        mainHandler.post(() -> {
                            if (introVideoView != null && !launchedNext) {
                                introVideoView.start();
                            }
                        });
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

    private int resolveIntroAudioResId() {
        return getResources().getIdentifier("nova_ai_intro", "raw", getPackageName());
    }

    private void playIntroAudioIfAvailable() {
        try {
            int resId = resolveIntroAudioResId();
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

    private void enableFullScreenEdgeToEdge() {
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        Window w = getWindow();
        w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        w.addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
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
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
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
                if (millisUntilFinished % 1000L < 140L) {
                    if (sparkOverlay != null) {
                        float fx = root != null ? root.getWidth() * 0.5f : 400f;
                        float fy = root != null ? root.getHeight() * 0.90f : 1200f;
                        sparkOverlay.burst(fx, fy);
                    }
                    if (frameNameSparks != null) {
                        frameNameSparks.burstInsideFrame(12);
                    }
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
                .setTitle("NOVA AI Diagnostics")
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
        introAudioPresent = resolveIntroAudioResId() != 0;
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
        fadeOutIntroMediaSmoothly(260L);

        if (sparkOverlay != null) sparkOverlay.setRunning(false);
        if (frameNameSparks != null) frameNameSparks.setRunning(false);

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

        mainHandler.postDelayed(() -> {
            releaseIntroMedia();
            if (!isFinishing()) {
                finish();
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    //noinspection deprecation
                    overridePendingTransition(0, android.R.anim.fade_out);
                }
            }
        }, 220L);
    }

    @Override
    protected void onPause() {
        activityPaused = true;
        if (countDownTimer != null) countDownTimer.cancel();
        if (introVideoView != null && introVideoView.isPlaying()) introVideoView.pause();
        if (audioPlayer != null && audioPlayer.isPlaying()) audioPlayer.pause();
        if (sparkOverlay != null) sparkOverlay.setRunning(false);
        if (frameNameSparks != null) frameNameSparks.setRunning(false);
        abandonTransientAudioFocus();
        super.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (activityPaused && !launchedNext && remainingMs > 0L) {
            activityPaused = false;
            if (sparkOverlay != null) sparkOverlay.setRunning(true);
            if (frameNameSparks != null) frameNameSparks.setRunning(true);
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
        if (sparkOverlay != null) sparkOverlay.setRunning(false);
        if (frameNameSparks != null) frameNameSparks.release();
        releaseIntroMedia();
        super.onDestroy();
    }

    private static final class FrameNameSparkView extends View {
        private final int[] colors;
        private final Random random = new Random();
        private final Paint sparkPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rayPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path clipMask = new Path();
        private final Path flarePath = new Path();
        private final List<Spark> sparks = new ArrayList<>();
        private final ValueAnimator ticker;
        private float phase = 0f;
        private boolean running = true;

        FrameNameSparkView(Context context, int[] colors) {
            super(context);
            this.colors = colors;
            sparkPaint.setStyle(Paint.Style.FILL);
            sparkPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.ADD));
            rayPaint.setStyle(Paint.Style.FILL);
            rayPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.ADD));

            ticker = ValueAnimator.ofFloat(0f, 1f);
            ticker.setDuration(520L);
            ticker.setRepeatCount(ValueAnimator.INFINITE);
            ticker.setInterpolator(new LinearInterpolator());
            ticker.addUpdateListener(a -> {
                if (!running) return;
                phase = (float) a.getAnimatedValue();
                if (getWidth() > 0 && getHeight() > 0) {
                    spawnAmbientSparks(4);
                    invalidate();
                }
            });
            ticker.start();
        }

        void burstInsideFrame(int count) {
            if (!running || getWidth() <= 0 || getHeight() <= 0) return;
            spawnAmbientSparks(count);
            invalidate();
        }

        private void rebuildInteriorClip(float w, float h) {
            clipMask.reset();
            clipMask.addCircle(w * 0.5f, h * 0.46f, Math.min(w, h) * 0.34f, Path.Direction.CW);
        }

        private void spawnAmbientSparks(int count) {
            float w = getWidth();
            float h = getHeight();
            float cx = w * 0.5f;
            float cy = h * 0.46f;
            float maxR = Math.min(w, h) * 0.28f;

            for (int i = 0; i < count; i++) {
                Spark s = new Spark();
                double ang = random.nextDouble() * Math.PI * 2.0;
                float r = random.nextFloat() * maxR;
                s.x = cx + (float) Math.cos(ang) * r;
                s.y = cy + (float) Math.sin(ang) * r;
                double dir = random.nextDouble() * Math.PI * 2.0;
                float spd = 0.8f + random.nextFloat() * 1.9f;
                s.vx = (float) Math.cos(dir) * spd;
                s.vy = (float) Math.sin(dir) * spd;
                s.size = 1.6f + random.nextFloat() * 2.5f;
                s.rot = random.nextFloat() * 360f;
                s.vRot = (random.nextFloat() - 0.5f) * 14f;
                s.color = colors[random.nextInt(colors.length)];
                s.star = random.nextBoolean();
                s.maxLife = 16 + random.nextInt(12);
                s.life = s.maxLife;
                sparks.add(s);
            }
            if (sparks.size() > 150) {
                sparks.subList(0, sparks.size() - 150).clear();
            }
        }

        void setRunning(boolean running) {
            this.running = running;
            if (running && !ticker.isRunning()) ticker.start();
            else if (!running && ticker.isRunning()) ticker.cancel();
        }

        void release() {
            running = false;
            ticker.removeAllUpdateListeners();
            ticker.cancel();
            sparks.clear();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth();
            float h = getHeight();
            if (w <= 0f || h <= 0f) return;

            rebuildInteriorClip(w, h);
            canvas.save();
            canvas.clipPath(clipMask);

            float cx = w * 0.5f;
            float cy = h * 0.46f;
            float maxR = Math.min(w, h) * 0.36f;
            int rayCount = 16;
            for (int i = 0; i < rayCount; i++) {
                float deg = i * (360f / rayCount) + phase * 72f;
                double rad = Math.toRadians(deg);
                double spread = Math.toRadians(5.2);
                float pulse = 0.65f + 0.35f * (float) Math.sin(phase * Math.PI * 4.0 + i * 1.3);
                int col = colors[i % colors.length];
                flarePath.reset();
                flarePath.moveTo(cx, cy);
                flarePath.lineTo(cx + (float) Math.cos(rad - spread) * maxR * pulse,
                        cy + (float) Math.sin(rad - spread) * maxR * pulse);
                flarePath.lineTo(cx + (float) Math.cos(rad + spread) * maxR * pulse,
                        cy + (float) Math.sin(rad + spread) * maxR * pulse);
                flarePath.close();
                rayPaint.setShader(new RadialGradient(
                        cx, cy, Math.max(1f, maxR * pulse),
                        new int[]{
                                Color.argb(235, Color.red(col), Color.green(col), Color.blue(col)),
                                Color.argb(120, 255, 213, 107),
                                Color.TRANSPARENT
                        },
                        new float[]{0f, 0.45f, 1f},
                        Shader.TileMode.CLAMP));
                canvas.drawPath(flarePath, rayPaint);
                rayPaint.setShader(null);
            }

            Iterator<Spark> it = sparks.iterator();
            while (it.hasNext()) {
                Spark s = it.next();
                s.x += s.vx;
                s.y += s.vy;
                s.vx *= 0.95f;
                s.vy *= 0.95f;
                s.rot += s.vRot;
                s.life--;
                if (s.life <= 0) {
                    it.remove();
                    continue;
                }
                float t = s.life / (float) s.maxLife;
                int alpha = (int) (245f * t);
                sparkPaint.setColor(Color.argb(Math.max(0, Math.min(255, alpha)),
                        Color.red(s.color), Color.green(s.color), Color.blue(s.color)));

                if (s.star) {
                    canvas.save();
                    canvas.translate(s.x, s.y);
                    canvas.rotate(s.rot);
                    float sz = s.size * (0.6f + 0.7f * t);
                    flarePath.reset();
                    flarePath.moveTo(0f, -sz * 1.5f);
                    flarePath.quadTo(sz * 0.22f, -sz * 0.22f, sz * 1.5f, 0f);
                    flarePath.quadTo(sz * 0.22f, sz * 0.22f, 0f, sz * 1.5f);
                    flarePath.quadTo(-sz * 0.22f, sz * 0.22f, -sz * 1.5f, 0f);
                    flarePath.quadTo(-sz * 0.22f, -sz * 0.22f, 0f, -sz * 1.5f);
                    flarePath.close();
                    canvas.drawPath(flarePath, sparkPaint);
                    canvas.restore();
                } else {
                    canvas.drawCircle(s.x, s.y, s.size * t, sparkPaint);
                }
            }

            canvas.restore();
        }

        private static final class Spark {
            float x, y, vx, vy, size, rot, vRot;
            int color, life, maxLife;
            boolean star;
        }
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
            for (int i = 0; i < 18; i++) {
                double ang = random.nextDouble() * Math.PI * 2.0;
                float spd = 2.0f + random.nextFloat() * 6.5f;
                Dot d = new Dot();
                d.x = x;
                d.y = y;
                d.vx = (float) Math.cos(ang) * spd;
                d.vy = (float) Math.sin(ang) * spd;
                d.r = 2.0f + random.nextFloat() * 2.8f;
                d.color = colors[random.nextInt(colors.length)];
                d.life = 20;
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
                int alpha = (int) (240f * (d.life / 20f));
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
}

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
import android.text.TextUtils;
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
import android.widget.ImageView;
import android.widget.LinearLayout;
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
    private static final String KEY_LAST_THEME_IDX = "nova_last_theme_idx";
    private static final String KEY_REPLY_LANG_HINT = "nova_reply_lang_hint";
    private static final String STATE_REMAINING_MS = "state_remaining_ms";
    private static final String STATE_PAUSED_BY_USER = "state_paused_by_user";

    private static final int NOVA_BG_COLOR = Color.parseColor("#14060A");
    private static final int NOVA_GOLD_TEXT = Color.parseColor("#FFD56B");

    private static final int[] GTH_GRADIENT_COLORS = new int[]{
            0xFFFFE047,
            0xFFB388FF,
            0xFFA5F8CE,
            0xFFFF80AB,
            0xFFFFE047
    };

    private static final int[] RAY_COLORS = new int[]{
            0xFFB388FF,
            0xFFA5F8CE,
            0xFFFF80AB,
            0xFFFFD56B,
            0xFFE040FB,
            0xFF80DEEA
    };

    private static final int[] NOVA_TEXT_COLORS = new int[]{
            0xFFB388FF,
            0xFFA5F8CE,
            0xFFFF80AB,
            0xFFB388FF
    };

    private static final EntryPalette[] PALETTES = {
            new EntryPalette("NOVA AI", "vip8_frame", NOVA_GOLD_TEXT, Color.parseColor("#FFF8E1"),
                    RAY_COLORS, 1.05f, 1.05f),
            new EntryPalette("NOVA AI", "vip8_frame", NOVA_GOLD_TEXT, Color.parseColor("#FFF8E1"),
                    RAY_COLORS, 1.05f, 1.05f),
            new EntryPalette("NOVA AI", "vip8_frame", NOVA_GOLD_TEXT, Color.parseColor("#FFF8E1"),
                    RAY_COLORS, 1.05f, 1.05f),
            new EntryPalette("NOVA AI", "vip8_frame", NOVA_GOLD_TEXT, Color.parseColor("#FFF8E1"),
                    RAY_COLORS, 1.05f, 1.05f)
    };

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Handler fadeHandler = new Handler(Looper.getMainLooper());

    private FrameLayout root;
    private FullScreenVideoView introVideoView;
    private TouchSparkOverlayView sparkOverlay;
    private FrameLayout novaFrameContainer;
    private NovaFrameRaysView novaFrameRays;
    private ImageView novaFrameImage;
    private WingedRainbowFrameView novaWingFrame;
    private TextView novaBrandText;
    private TextView novaSubStatusText;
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
        getWindow().setBackgroundDrawable(new ColorDrawable(NOVA_BG_COLOR));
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
        root.setBackgroundColor(NOVA_BG_COLOR);
        root.setClipChildren(false);
        root.setClipToPadding(false);

        introVideoView = new FullScreenVideoView(this);
        introVideoView.setBackgroundColor(NOVA_BG_COLOR);
        introVideoView.setMediaController(null);
        root.addView(introVideoView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER));

        bottomScrim = new View(this);
        GradientDrawable scrimGrad = new GradientDrawable(
                GradientDrawable.Orientation.BOTTOM_TOP,
                new int[]{Color.argb(195, 20, 6, 10), Color.TRANSPARENT});
        bottomScrim.setBackground(scrimGrad);
        FrameLayout.LayoutParams scrimLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(165), Gravity.BOTTOM);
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
        fadeToBlackOverlay.setBackgroundColor(NOVA_BG_COLOR);
        fadeToBlackOverlay.setAlpha(0f);
        fadeToBlackOverlay.setVisibility(View.GONE);
        root.addView(fadeToBlackOverlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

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

        Drawable customFrame = loadOptionalDrawable("vip8_frame");
        if (customFrame == null) {
            customFrame = loadOptionalDrawable(activePalette.drawableName);
        }
        Drawable centerAvatar = loadOptionalDrawable("nova_frame_avatar");

        novaFrameContainer = new FrameLayout(this);
        novaFrameContainer.setBackgroundColor(NOVA_BG_COLOR);
        novaFrameContainer.setClipChildren(false);
        novaFrameContainer.setClipToPadding(false);
        novaFrameContainer.setOnClickListener(v -> showDiagnosticsDialog());

        novaFrameRays = new NovaFrameRaysView(this);
        FrameLayout.LayoutParams raysLp = new FrameLayout.LayoutParams(dp(236), dp(202), Gravity.CENTER);
        novaFrameContainer.addView(novaFrameRays, raysLp);

        if (customFrame != null) {
            novaFrameImage = new ImageView(this);
            novaFrameImage.setImageDrawable(customFrame);
            novaFrameImage.setScaleType(ImageView.ScaleType.FIT_CENTER);
            novaFrameImage.setAdjustViewBounds(true);
            novaFrameContainer.addView(novaFrameImage, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER));
        }

        novaWingFrame = new WingedRainbowFrameView(
                this, "", activePalette.burstColors,
                null, centerAvatar, activePalette.wingScale, activePalette.crownScale);
        novaFrameContainer.addView(novaWingFrame, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout centerStack = new LinearLayout(this);
        centerStack.setOrientation(LinearLayout.VERTICAL);
        centerStack.setGravity(Gravity.CENTER);

        novaBrandText = new TextView(this) {
            @Override
            protected void onSizeChanged(int w, int h, int oldw, int oldh) {
                super.onSizeChanged(w, h, oldw, oldh);
                if (w > 0) {
                    getPaint().setShader(new LinearGradient(
                            0f, 0f, w, 0f,
                            NOVA_TEXT_COLORS, null, Shader.TileMode.CLAMP));
                }
            }
        };
        novaBrandText.setText("NOVA AI");
        novaBrandText.setTextColor(Color.WHITE);
        novaBrandText.setTextSize(13.5f);
        novaBrandText.setSingleLine(true);
        novaBrandText.setEllipsize(TextUtils.TruncateAt.END);
        novaBrandText.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD_ITALIC));
        novaBrandText.setGravity(Gravity.CENTER);
        novaBrandText.setAlpha(1f);
        novaBrandText.setPadding(dp(16), dp(1), dp(16), 0);
        novaBrandText.setShadowLayer(8f, 0f, 0f, Color.parseColor("#B388FF"));
        centerStack.addView(novaBrandText);

        novaSubStatusText = new TextView(this);
        novaSubStatusText.setText(networkOnline ? "ONLINE" : "READY");
        novaSubStatusText.setTextColor(Color.parseColor("#A5F8CE"));
        novaSubStatusText.setTextSize(7.5f);
        novaSubStatusText.setLetterSpacing(0.14f);
        novaSubStatusText.setSingleLine(true);
        novaSubStatusText.setGravity(Gravity.CENTER);
        novaSubStatusText.setShadowLayer(4f, 0f, 0f, NOVA_BG_COLOR);
        centerStack.addView(novaSubStatusText);

        FrameLayout.LayoutParams brandLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        novaFrameContainer.addView(centerStack, brandLp);

        FrameLayout.LayoutParams frameLp = new FrameLayout.LayoutParams(dp(158), dp(126));
        frameLp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        frameLp.setMargins(0, 0, 0, dp(14));
        root.addView(novaFrameContainer, frameLp);

        setContentView(root);
        playIntroVideoOrAudio();

        if (!timerPausedByUser) {
            startCountdown(Math.max(500L, remainingMs));
        }
    }

    private static final class NovaFrameRaysView extends View {
        private final Paint rayPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint sheenPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path rayPath = new Path();
        private final RectF sheenRect = new RectF();
        private final ValueAnimator animator;
        private float phase = 0f;
        private boolean running = true;

        NovaFrameRaysView(Context context) {
            super(context);
            rayPaint.setStyle(Paint.Style.FILL);
            sheenPaint.setStyle(Paint.Style.FILL);
            animator = ValueAnimator.ofFloat(0f, 1f);
            animator.setDuration(1900L);
            animator.setRepeatCount(ValueAnimator.INFINITE);
            animator.setInterpolator(new LinearInterpolator());
            animator.addUpdateListener(a -> {
                phase = (float) a.getAnimatedValue();
                if (running) invalidate();
            });
            animator.start();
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
            float cy = h * 0.5f;
            float maxR = Math.min(w, h) * 0.52f;
            int rayCount = 16;

            for (int i = 0; i < rayCount; i++) {
                float deg = (i * (360f / rayCount)) + (phase * 22.5f);
                double rad = Math.toRadians(deg);
                double spread = Math.toRadians(5.8);

                float wave = 0.65f + 0.35f * (float) Math.sin(phase * Math.PI * 2.0 + i * 0.85f);
                float innerR = maxR * 0.33f;
                float outerR = maxR * (0.80f + 0.20f * wave);

                int c = NOVA_TEXT_COLORS[i % NOVA_TEXT_COLORS.length];
                int alpha = (int) (145f * wave);

                rayPath.reset();
                rayPath.moveTo(cx + (float) Math.cos(rad - spread) * innerR,
                        cy + (float) Math.sin(rad - spread) * innerR);
                rayPath.lineTo(cx + (float) Math.cos(rad) * outerR,
                        cy + (float) Math.sin(rad) * outerR);
                rayPath.lineTo(cx + (float) Math.cos(rad + spread) * innerR,
                        cy + (float) Math.sin(rad + spread) * innerR);
                rayPath.close();

                rayPaint.setShader(new RadialGradient(
                        cx, cy, outerR,
                        new int[]{
                                Color.argb(Math.min(255, alpha), Color.red(c), Color.green(c), Color.blue(c)),
                                Color.TRANSPARENT
                        },
                        new float[]{0.25f, 1.0f},
                        Shader.TileMode.CLAMP));
                canvas.drawPath(rayPath, rayPaint);
                rayPaint.setShader(null);
            }

            float sweepX = -w * 0.5f + phase * (w * 2.0f);
            sheenRect.set(sweepX - w * 0.22f, h * 0.18f, sweepX + w * 0.22f, h * 0.82f);
            sheenPaint.setShader(new LinearGradient(
                    sheenRect.left, sheenRect.top, sheenRect.right, sheenRect.bottom,
                    new int[]{Color.TRANSPARENT, Color.argb(65, 0xFF, 0x80, 0xAB), Color.TRANSPARENT},
                    null, Shader.TileMode.CLAMP));
            canvas.drawRoundRect(sheenRect, 24f, 24f, sheenPaint);
            sheenPaint.setShader(null);
        }
    }

    private int resolveTigerVideoResId() {
        String[] rawNames = {"tiger", "tiger_intro", "nova_ai_intro", "musa_intro"};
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

        String[] assetNames = {"tiger.mp4", "tiger_intro.mp4", "nova_ai_intro.mp4", "musa_intro.mp4"};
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

    private int resolveIntroAudioResId() {
        int id = getResources().getIdentifier("nova_ai_intro", "raw", getPackageName());
        return id != 0 ? id : getResources().getIdentifier("musa_intro", "raw", getPackageName());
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
        w.setStatusBarColor(NOVA_BG_COLOR);
        w.setNavigationBarColor(NOVA_BG_COLOR);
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
                if (novaWingFrame != null) {
                    novaWingFrame.setProgress(ratio);
                }
                if (sparkOverlay != null && millisUntilFinished % 1000L < 140L) {
                    float fx = root != null ? root.getWidth() * 0.5f : 400f;
                    float fy = root != null ? root.getHeight() * 0.90f : 1200f;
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
                if (novaWingFrame != null) novaWingFrame.setProgress(0f);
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

            if (novaWingFrame != null) novaWingFrame.setRunning(false);
            if (novaFrameRays != null) novaFrameRays.setRunning(false);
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
            fadeToBlackOverlay.setVisibility(View.VISIBLE);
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
        if (novaWingFrame != null) novaWingFrame.setRunning(false);
        if (novaFrameRays != null) novaFrameRays.setRunning(false);
        if (sparkOverlay != null) sparkOverlay.setRunning(false);
        abandonTransientAudioFocus();
        super.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (activityPaused && !launchedNext && remainingMs > 0L) {
            activityPaused = false;
            if (novaWingFrame != null) novaWingFrame.setRunning(true);
            if (novaFrameRays != null) novaFrameRays.setRunning(true);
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
        if (novaWingFrame != null) novaWingFrame.release();
        if (novaFrameRays != null) novaFrameRays.release();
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
        private final Paint rayPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint innerMaroonPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint jewelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint sparklePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        private final Path wingPath = new Path();
        private final Path crownPath = new Path();
        private final Path glintPath = new Path();
        private final Path rayPath = new Path();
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
            goldStrokePaint.setStrokeWidth(2.1f * density);
            goldStrokePaint.setColor(0xFFFFD56B);

            arcPaint.setStyle(Paint.Style.STROKE);
            arcPaint.setStrokeCap(Paint.Cap.ROUND);
            arcPaint.setStrokeWidth(2.0f * density);

            pulseRingPaint.setStyle(Paint.Style.STROKE);
            pulseRingPaint.setStrokeWidth(1.8f * density);

            rayPaint.setStyle(Paint.Style.FILL);
            innerMaroonPaint.setStyle(Paint.Style.FILL);
            glowPaint.setStyle(Paint.Style.FILL);
            jewelPaint.setStyle(Paint.Style.FILL);

            textStrokePaint.setTextSize(14f * density);
            textStrokePaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD_ITALIC));
            textStrokePaint.setTextAlign(Paint.Align.CENTER);
            textStrokePaint.setStyle(Paint.Style.STROKE);
            textStrokePaint.setStrokeWidth(3.4f * density);
            textStrokePaint.setColor(Color.argb(255, 20, 6, 10));

            textPaint.setTextSize(14f * density);
            textPaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD_ITALIC));
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setShadowLayer(8f * density, 0f, 0f, 0xFFB388FF);

            sparklePaint.setStyle(Paint.Style.FILL);

            animator = ValueAnimator.ofFloat(0f, 1f);
            animator.setDuration(1400L);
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
            float cy = h * 0.5f;

            float radius = Math.min(w * 0.28f, h * 0.34f);
            medallionRect.set(cx - radius, cy - radius, cx + radius, cy + radius);

            LinearGradient gthGrad = new LinearGradient(
                    cx - radius * 2.1f, cy - radius * 1.3f,
                    cx + radius * 2.1f, cy + radius * 1.3f,
                    GTH_GRADIENT_COLORS, null, Shader.TileMode.REPEAT);
            Matrix frameMatrix = new Matrix();
            frameMatrix.setTranslate(phase * w * 1.2f, 0f);
            gthGrad.setLocalMatrix(frameMatrix);

            for (int rIdx = 0; rIdx < 3; rIdx++) {
                float p = (phase + rIdx * 0.33f) % 1f;
                int rc = RAY_COLORS[rIdx % RAY_COLORS.length];
                float ringR = radius * (1.02f + 0.52f * p);
                int ringAlpha = (int) ((1f - p) * 210f);
                pulseRingPaint.setColor(Color.argb(Math.max(0, ringAlpha),
                        Color.red(rc), Color.green(rc), Color.blue(rc)));
                canvas.drawCircle(cx, cy, ringR, pulseRingPaint);
            }

            float arcPad = radius * 0.16f;
            arcRect.set(
                    medallionRect.left - arcPad,
                    medallionRect.top - arcPad,
                    medallionRect.right + arcPad,
                    medallionRect.bottom + arcPad);
            arcPaint.setColor(Color.argb(240, 0xB3, 0x88, 0xFF));
            canvas.drawArc(arcRect, -90f + phase * 360f, 360f * progress, false, arcPaint);

            glowPaint.setShader(new RadialGradient(
                    cx, cy, radius * 1.85f,
                    new int[]{
                            Color.argb(145, 0xB3, 0x88, 0xFF),
                            Color.argb(100, 0xFF, 0x80, 0xAB),
                            Color.argb(60, 0xA5, 0xF8, 0xCE),
                            Color.TRANSPARENT
                    },
                    new float[]{0.0f, 0.45f, 0.78f, 1.0f},
                    Shader.TileMode.CLAMP));
            canvas.drawCircle(cx, cy, radius * 1.85f, glowPaint);
            glowPaint.setShader(null);

            if (customFrame == null) {
                drawSideWings(canvas, cx, cy, radius, 1f, gthGrad, true);
                drawSideWings(canvas, cx, cy, radius, 1f, gthGrad, false);
                drawTopCrown(canvas, cx, medallionRect.top, radius, 1f, gthGrad);

                innerMaroonPaint.setShader(new RadialGradient(
                        cx, cy, radius * 1.15f,
                        new int[]{0xFFFFFDF5, 0xFFFFD56B, 0xFF6A1B4D, 0xFF14060A},
                        new float[]{0.0f, 0.48f, 0.85f, 1.0f},
                        Shader.TileMode.CLAMP));
                canvas.drawOval(medallionRect, innerMaroonPaint);
                innerMaroonPaint.setShader(null);

                goldStrokePaint.setShader(gthGrad);
                goldStrokePaint.setStrokeWidth(Math.max(4.0f, radius * 0.16f));
                canvas.drawOval(medallionRect, goldStrokePaint);
                goldStrokePaint.setShader(null);
            } else {
                drawFitCenterDrawable(canvas, customFrame, w, h, 255);
            }

            if (centerAvatar != null) {
                int avInset = (int) (radius * 0.34f);
                centerAvatar.setAlpha(235);
                centerAvatar.setBounds(
                        (int) (medallionRect.left + avInset),
                        (int) (medallionRect.top + avInset),
                        (int) (medallionRect.right - avInset),
                        (int) (medallionRect.bottom - avInset));
                centerAvatar.draw(canvas);
            }

            drawColorfulRays(canvas, cx, cy, radius, 1f);

            if (label != null && !label.isEmpty()) {
                float labelY = cy - (textPaint.descent() + textPaint.ascent()) * 0.5f;
                drawNameRays(canvas, cx, labelY, radius, 1f);

                LinearGradient nameGrad = new LinearGradient(
                        cx - radius * 0.95f, labelY,
                        cx + radius * 0.95f, labelY,
                        NOVA_TEXT_COLORS,
                        null, Shader.TileMode.CLAMP);
                textMatrix.reset();
                textMatrix.setTranslate((float) Math.sin(phase * Math.PI * 2.0) * radius * 0.12f, 0f);
                nameGrad.setLocalMatrix(textMatrix);

                textStrokePaint.setColor(Color.argb(255, 20, 6, 10));
                canvas.drawText(label, cx, labelY, textStrokePaint);

                textPaint.setShader(nameGrad);
                textPaint.setAlpha(255);
                canvas.drawText(label, cx, labelY, textPaint);
                textPaint.setShader(null);
            }

            for (int i = 0; i < 10; i++) {
                double angle = (i / 10.0) * Math.PI * 2.0 + 0.25;
                float travel = (phase + i * 0.10f) % 1f;
                float dist = radius * (1.16f + travel * 0.62f);
                float sx = cx + (float) Math.cos(angle) * dist;
                float sy = cy + (float) Math.sin(angle) * dist;
                int sc = RAY_COLORS[i % RAY_COLORS.length];
                int sAlpha = (int) ((1f - travel) * 245f);
                float gSize = 1.6f + 2.6f * (1f - travel);
                sparklePaint.setColor(Color.argb(Math.max(0, sAlpha),
                        Color.red(sc), Color.green(sc), Color.blue(sc)));
                drawRotatingStarFlare(canvas, sx, sy, gSize, phase * 180f + i * 36f, sparklePaint);
            }
        }

        private void drawFitCenterDrawable(Canvas canvas, Drawable d, float viewW, float viewH, int alpha) {
            int dw = d.getIntrinsicWidth();
            int dh = d.getIntrinsicHeight();
            if (dw <= 0 || dh <= 0) {
                d.setAlpha(alpha);
                d.setBounds(0, 0, (int) viewW, (int) viewH);
                d.draw(canvas);
                return;
            }
            float scale = Math.min(viewW / dw, viewH / dh);
            int rw = Math.round(dw * scale);
            int rh = Math.round(dh * scale);
            int left = Math.round((viewW - rw) * 0.5f);
            int top = Math.round((viewH - rh) * 0.5f);
            d.setAlpha(alpha);
            d.setBounds(left, top, left + rw, top + rh);
            d.draw(canvas);
        }

        private void drawNameRays(Canvas canvas, float cx, float cy, float radius, float pulse) {
            int rayCount = 12;
            for (int i = 0; i < rayCount; i++) {
                float deg = (i * (360f / rayCount)) + (phase * 12f);
                double rad = Math.toRadians(deg);
                double spread = Math.toRadians(5.0);

                float rayWave = 0.65f + 0.35f * (float) Math.sin(phase * Math.PI * 2.0 + i * 0.8f);
                float innerR = radius * 0.10f;
                float outerR = radius * (0.72f + 0.34f * rayWave);

                int c = NOVA_TEXT_COLORS[i % NOVA_TEXT_COLORS.length];
                int alpha = (int) (115f * pulse * rayWave);

                rayPath.reset();
                rayPath.moveTo(cx + (float) Math.cos(rad - spread) * innerR,
                        cy + (float) Math.sin(rad - spread) * innerR);
                rayPath.lineTo(cx + (float) Math.cos(rad) * outerR,
                        cy + (float) Math.sin(rad) * outerR);
                rayPath.lineTo(cx + (float) Math.cos(rad + spread) * innerR,
                        cy + (float) Math.sin(rad + spread) * innerR);
                rayPath.close();

                rayPaint.setShader(new RadialGradient(
                        cx, cy, outerR,
                        new int[]{
                                Color.argb(Math.min(255, alpha), Color.red(c), Color.green(c), Color.blue(c)),
                                Color.TRANSPARENT
                        },
                        new float[]{0.2f, 1.0f},
                        Shader.TileMode.CLAMP));
                canvas.drawPath(rayPath, rayPaint);
                rayPaint.setShader(null);
            }
        }

        private void drawColorfulRays(Canvas canvas, float cx, float cy, float radius, float frameAlpha) {
            int rayCount = 14;
            for (int i = 0; i < rayCount; i++) {
                float deg = (i * (360f / rayCount)) + (phase * 25.7f);
                double rad = Math.toRadians(deg);
                double spread = Math.toRadians(4.5);

                float pulse = 0.62f + 0.38f * (float) Math.sin(phase * Math.PI * 2.0 + i * 0.9f);
                float innerR = radius * 0.18f;
                float outerR = radius * (1.42f + 0.42f * pulse);

                int c = RAY_COLORS[i % RAY_COLORS.length];
                int alpha = (int) (155f * pulse * frameAlpha);

                rayPath.reset();
                rayPath.moveTo(cx + (float) Math.cos(rad - spread) * innerR,
                        cy + (float) Math.sin(rad - spread) * innerR);
                rayPath.lineTo(cx + (float) Math.cos(rad) * outerR,
                        cy + (float) Math.sin(rad) * outerR);
                rayPath.lineTo(cx + (float) Math.cos(rad + spread) * innerR,
                        cy + (float) Math.sin(rad + spread) * innerR);
                rayPath.close();

                rayPaint.setShader(new RadialGradient(
                        cx, cy, outerR,
                        new int[]{
                                Color.argb(Math.min(255, alpha), Color.red(c), Color.green(c), Color.blue(c)),
                                Color.argb(Math.min(130, alpha / 2), Color.red(c), Color.green(c), Color.blue(c)),
                                Color.TRANSPARENT
                        },
                        new float[]{0.15f, 0.65f, 1.0f},
                        Shader.TileMode.CLAMP));
                canvas.drawPath(rayPath, rayPaint);
                rayPaint.setShader(null);
            }
        }

        private void drawSideWings(Canvas canvas, float cx, float cy, float radius,
                                   float alpha, Shader frameShader, boolean left) {
            float dir = left ? -1f : 1f;

            wingPath.reset();
            wingPath.moveTo(cx + dir * radius * 0.72f, cy + radius * 0.28f);
            wingPath.cubicTo(
                    cx + dir * radius * 1.42f, cy + radius * 0.18f,
                    cx + dir * radius * 1.78f, cy + radius * 0.58f,
                    cx + dir * radius * 1.32f, cy + radius * 0.98f);
            wingPath.cubicTo(
                    cx + dir * radius * 1.04f, cy + radius * 0.88f,
                    cx + dir * radius * 0.86f, cy + radius * 0.68f,
                    cx + dir * radius * 0.62f, cy + radius * 0.54f);
            wingPath.close();

            glowPaint.setColor(Color.argb((int) (180 * alpha), 0xB3, 0x88, 0xFF));
            canvas.drawPath(wingPath, glowPaint);

            for (int i = 0; i < 4; i++) {
                float yOff = -radius * 0.60f + i * radius * 0.35f;
                float len = radius * (1.30f - i * 0.15f) * wingScale;
                wingPath.reset();
                wingPath.moveTo(cx + dir * radius * 0.68f, cy + yOff);
                wingPath.lineTo(cx + dir * (radius * 0.68f + len), cy + yOff - radius * 0.28f * wingScale);
                wingPath.lineTo(cx + dir * (radius * 0.68f + len * 0.72f), cy + yOff + radius * 0.06f);
                wingPath.lineTo(cx + dir * radius * 0.68f, cy + yOff + radius * 0.24f);
                wingPath.close();

                goldFillPaint.setShader(frameShader);
                goldFillPaint.setAlpha((int) (248 * alpha));
                canvas.drawPath(wingPath, goldFillPaint);
                goldFillPaint.setShader(null);

                goldStrokePaint.setColor(Color.argb((int) (245 * alpha), 0xFF, 0xD5, 0x6B));
                goldStrokePaint.setStrokeWidth(1.5f);
                canvas.drawPath(wingPath, goldStrokePaint);
            }

            float headX = cx + dir * radius * 1.14f;
            float headY = cy - radius * 0.35f;
            jewelPaint.setColor(Color.argb((int) (240 * alpha), 0xFF, 0xD5, 0x6B));
            canvas.drawCircle(headX, headY, Math.max(3.8f, radius * 0.17f), jewelPaint);
            jewelPaint.setColor(Color.argb((int) (255 * alpha), 0xFF, 0x80, 0xAB));
            canvas.drawCircle(headX + dir * radius * 0.05f, headY - radius * 0.03f,
                    Math.max(1.8f, radius * 0.06f), jewelPaint);
        }

        private void drawTopCrown(Canvas canvas, float cx, float topY, float radius,
                                  float alpha, Shader frameShader) {
            float cw = radius * 1.44f * crownScale;
            float ch = radius * 0.72f * crownScale;

            crownPath.reset();
            crownPath.moveTo(cx - cw * 0.42f, topY + ch * 0.38f);
            crownPath.lineTo(cx - cw * 0.28f, topY - ch * 0.42f);
            crownPath.lineTo(cx, topY - ch * 0.72f);
            crownPath.lineTo(cx + cw * 0.28f, topY - ch * 0.42f);
            crownPath.lineTo(cx + cw * 0.42f, topY + ch * 0.38f);
            crownPath.close();
            innerMaroonPaint.setColor(Color.argb((int) (245 * alpha), 0x3A, 0x0B, 0x1E));
            canvas.drawPath(crownPath, innerMaroonPaint);

            crownPath.reset();
            crownPath.moveTo(cx - cw * 0.56f, topY + ch * 0.46f);
            crownPath.lineTo(cx - cw * 0.42f, topY - ch * 0.45f);
            crownPath.lineTo(cx - cw * 0.20f, topY + ch * 0.06f);
            crownPath.lineTo(cx, topY - ch * 0.85f);
            crownPath.lineTo(cx + cw * 0.20f, topY + ch * 0.06f);
            crownPath.lineTo(cx + cw * 0.42f, topY - ch * 0.45f);
            crownPath.lineTo(cx + cw * 0.56f, topY + ch * 0.46f);
            crownPath.close();

            goldFillPaint.setShader(frameShader);
            goldFillPaint.setAlpha((int) (252 * alpha));
            canvas.drawPath(crownPath, goldFillPaint);
            goldFillPaint.setShader(null);

            goldStrokePaint.setColor(Color.argb((int) (250 * alpha), 0xFF, 0xD5, 0x6B));
            goldStrokePaint.setStrokeWidth(2.0f);
            canvas.drawPath(crownPath, goldStrokePaint);

            float gemR = Math.max(4.8f, radius * 0.20f * crownScale);
            jewelPaint.setColor(Color.argb((int) (255 * alpha), 0xA5, 0xF8, 0xCE));
            canvas.drawCircle(cx, topY + ch * 0.04f, gemR, jewelPaint);
            jewelPaint.setColor(Color.argb((int) (220 * alpha), 0xFF, 0x80, 0xAB));
            canvas.drawCircle(cx - gemR * 0.28f, topY + ch * 0.04f - gemR * 0.28f, gemR * 0.32f, jewelPaint);
        }

        private void drawRotatingStarFlare(Canvas canvas, float x, float y, float size,
                                           float degrees, Paint paint) {
            canvas.save();
            canvas.translate(x, y);
            canvas.rotate(degrees);
            glintPath.reset();
            glintPath.moveTo(0f, -size * 1.65f);
            glintPath.quadTo(size * 0.22f, -size * 0.22f, size * 1.65f, 0f);
            glintPath.quadTo(size * 0.22f, size * 0.22f, 0f, size * 1.65f);
            glintPath.quadTo(-size * 0.22f, size * 0.22f, -size * 1.65f, 0f);
            glintPath.quadTo(-size * 0.22f, -size * 0.22f, 0f, -size * 1.65f);
            glintPath.close();
            canvas.drawPath(glintPath, paint);
            canvas.restore();
        }
    }
}

package com.vlogai.assistant;

import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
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
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.ClipDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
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
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.animation.LinearInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

public class SplashActivity extends AppCompatActivity {

    private static final long SPLASH_DURATION_MS = 5000L;
    private static final int MAX_SPARKS = 380;

    private static final String KEY_LAUNCH_COUNT = "musa_launch_count";
    private static final String KEY_LAST_THEME_IDX = "musa_last_theme_idx";
    private static final String KEY_REPLY_LANG_HINT = "musa_reply_lang_hint";
    private static final String STATE_REMAINING_MS = "state_remaining_ms";
    private static final String STATE_PAUSED_BY_USER = "state_paused_by_user";

    private static final int BG_WHITE = Color.parseColor("#FFFFFF");
    private static final int TEXT_DARK = Color.parseColor("#1F1A11");
    private static final int TEXT_MUTED = Color.parseColor("#6E5D3B");

    private static final EntryPalette[] PALETTES = {
            new EntryPalette(
                    "Royal Gold",
                    Color.parseColor("#B8860B"),
                    Color.parseColor("#D4AF37"),
                    Color.parseColor("#FBF5E6"),
                    Color.parseColor("#F3E3B3"),
                    Color.parseColor("#FFF6DB"),
                    new int[]{
                            Color.parseColor("#D4AF37"), Color.parseColor("#FFB300"),
                            Color.parseColor("#26C6DA"), Color.parseColor("#EC407A"),
                            Color.parseColor("#7E57C2"), Color.parseColor("#66BB6A")
                    }
            ),
            new EntryPalette(
                    "Ruby Sunset",
                    Color.parseColor("#C2185B"),
                    Color.parseColor("#FF5252"),
                    Color.parseColor("#FFF0F5"),
                    Color.parseColor("#FFD6E4"),
                    Color.parseColor("#FFE4EC"),
                    new int[]{
                            Color.parseColor("#FF1744"), Color.parseColor("#FF9100"),
                            Color.parseColor("#FFEA00"), Color.parseColor("#D500F9"),
                            Color.parseColor("#FF4081"), Color.parseColor("#00E5FF")
                    }
            ),
            new EntryPalette(
                    "Emerald Prism",
                    Color.parseColor("#00897B"),
                    Color.parseColor("#00BFA5"),
                    Color.parseColor("#E8FDF9"),
                    Color.parseColor("#B2F2E6"),
                    Color.parseColor("#D8FFF7"),
                    new int[]{
                            Color.parseColor("#00E676"), Color.parseColor("#00B0FF"),
                            Color.parseColor("#FFD600"), Color.parseColor("#AEEA00"),
                            Color.parseColor("#1DE9B6"), Color.parseColor("#FF6D00")
                    }
            ),
            new EntryPalette(
                    "Violet Aurora",
                    Color.parseColor("#5E35B1"),
                    Color.parseColor("#9C27B0"),
                    Color.parseColor("#F5EEFF"),
                    Color.parseColor("#E1C9FF"),
                    Color.parseColor("#F0E2FF"),
                    new int[]{
                            Color.parseColor("#7C4DFF"), Color.parseColor("#E040FB"),
                            Color.parseColor("#00E5FF"), Color.parseColor("#FF4081"),
                            Color.parseColor("#FFAB00"), Color.parseColor("#69F0AE")
                    }
            ),
            new EntryPalette(
                    "Ocean Pulse",
                    Color.parseColor("#0277BD"),
                    Color.parseColor("#00B0FF"),
                    Color.parseColor("#EAF7FF"),
                    Color.parseColor("#C5EAFF"),
                    Color.parseColor("#DFF4FF"),
                    new int[]{
                            Color.parseColor("#00B0FF"), Color.parseColor("#00E5FF"),
                            Color.parseColor("#1DE9B6"), Color.parseColor("#FFCA28"),
                            Color.parseColor("#FF5252"), Color.parseColor("#7C4DFF")
                    }
            ),
            new EntryPalette(
                    "Copper Flame",
                    Color.parseColor("#BF360C"),
                    Color.parseColor("#FF7043"),
                    Color.parseColor("#FFF3EC"),
                    Color.parseColor("#FFD4BE"),
                    Color.parseColor("#FFE7DA"),
                    new int[]{
                            Color.parseColor("#FF3D00"), Color.parseColor("#FFAB00"),
                            Color.parseColor("#FFD740"), Color.parseColor("#00BFA5"),
                            Color.parseColor("#FF4081"), Color.parseColor("#40C4FF")
                    }
            )
    };

    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private FrameLayout root;
    private AuroraBackdropView auroraView;
    private FlashBeamView flashBeamView;
    private PrismShardView prismShardView;
    private SparkBackgroundView sparkView;
    private PulseWaveView pulseWaveView;
    private HaloRingView haloRingView;
    private View screenFlashOverlay;

    private TextView timerBadge;
    private TextView statusText;
    private TextView hudBadge;
    private TextView audioChip;
    private ProgressBar progressBar;
    private CountDownTimer countDownTimer;
    private ValueAnimator shimmerAnimator;
    private ObjectAnimator pulseAnimator;
    private MediaPlayer introPlayer;
    private GestureDetector gestureDetector;

    private final List<TextView> stagePills = new ArrayList<>();
    private final boolean[] stagePopped = new boolean[4];

    private EntryPalette activePalette = PALETTES[0];
    private int activeThemeIndex = 0;

    private long remainingMs = SPLASH_DURATION_MS;
    private boolean timerPausedByUser = false;
    private boolean introAudioMuted = false;
    private boolean introAudioPresent = false;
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

        checkReadySignals();
        rotateEntryPalette();
        logLaunchCount();
        installBackGuard();

        buildSplashScene();
    }

    private void buildSplashScene() {
        for (int i = 0; i < stagePopped.length; i++) {
            stagePopped[i] = false;
        }

        root = new FrameLayout(this);
        root.setBackgroundColor(BG_WHITE);

        auroraView = new AuroraBackdropView(this, activePalette);
        root.addView(auroraView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        flashBeamView = new FlashBeamView(this, activePalette);
        root.addView(flashBeamView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        prismShardView = new PrismShardView(this, activePalette);
        root.addView(prismShardView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        sparkView = new SparkBackgroundView(this, activePalette);
        root.addView(sparkView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        screenFlashOverlay = new View(this);
        screenFlashOverlay.setBackgroundColor(activePalette.flashColor);
        screenFlashOverlay.setAlpha(0f);
        root.addView(screenFlashOverlay, new FrameLayout.LayoutParams(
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
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) {
                int idx = event.getActionIndex();
                float tx = event.getX(idx);
                float ty = event.getY(idx);
                if (sparkView != null) {
                    sparkView.spawnWideRainbowBurst(tx, ty, action == MotionEvent.ACTION_POINTER_DOWN ? 140 : 110);
                }
                if (flashBeamView != null) {
                    flashBeamView.triggerPulse(tx, ty);
                }
                triggerScreenFlash(action == MotionEvent.ACTION_POINTER_DOWN ? 0.42f : 0.30f, 220L);
                triggerLightVibration(18L);
            }
            return false;
        });

        TextView skipBtn = new TextView(this);
        skipBtn.setText("Skip");
        skipBtn.setTextColor(TEXT_DARK);
        skipBtn.setTextSize(13f);
        skipBtn.setTypeface(Typeface.DEFAULT_BOLD);
        skipBtn.setPadding(30, 14, 30, 14);
        skipBtn.setBackground(makeGlassChipBg(activePalette.softBg, activePalette.bright, 38f, 2));
        skipBtn.setOnClickListener(v -> openMainDashboard());

        FrameLayout.LayoutParams skipLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        skipLp.gravity = Gravity.TOP | Gravity.START;
        skipLp.setMargins(34, 88, 0, 0);
        root.addView(skipBtn, skipLp);

        timerBadge = new TextView(this);
        timerBadge.setText(((remainingMs + 999L) / 1000L) + "s");
        timerBadge.setTextColor(activePalette.accent);
        timerBadge.setTextSize(15f);
        timerBadge.setTypeface(Typeface.DEFAULT_BOLD);
        timerBadge.setPadding(30, 14, 30, 14);
        timerBadge.setBackground(makeGlassChipBg(activePalette.softBg, activePalette.accent, 42f, 2));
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

        LinearLayout centerBox = new LinearLayout(this);
        centerBox.setOrientation(LinearLayout.VERTICAL);
        centerBox.setGravity(Gravity.CENTER);
        centerBox.setAlpha(0f);
        centerBox.setScaleX(0.65f);
        centerBox.setScaleY(0.65f);

        TextView vipChip = new TextView(this);
        vipChip.setText("APP MUSA  •  " + activePalette.name.toUpperCase());
        vipChip.setTextColor(TEXT_DARK);
        vipChip.setTextSize(11f);
        vipChip.setTypeface(Typeface.DEFAULT_BOLD);
        vipChip.setPadding(28, 10, 28, 10);
        vipChip.setBackground(makeGlassChipBg(activePalette.cardBg, activePalette.bright, 28f, 2));
        LinearLayout.LayoutParams chipLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        chipLp.setMargins(0, 0, 0, 16);
        centerBox.addView(vipChip, chipLp);

        FrameLayout logoHolder = new FrameLayout(this);
        pulseWaveView = new PulseWaveView(this, activePalette);
        logoHolder.addView(pulseWaveView, new FrameLayout.LayoutParams(420, 420, Gravity.CENTER));

        haloRingView = new HaloRingView(this, activePalette);
        logoHolder.addView(haloRingView, new FrameLayout.LayoutParams(340, 340, Gravity.CENTER));

        TextView logoBadge = new TextView(this);
        logoBadge.setText("M");
        logoBadge.setTextColor(BG_WHITE);
        logoBadge.setTextSize(52f);
        logoBadge.setTypeface(Typeface.DEFAULT_BOLD);
        logoBadge.setGravity(Gravity.CENTER);

        GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setShape(GradientDrawable.OVAL);
        badgeBg.setColor(activePalette.accent);
        badgeBg.setStroke(7, activePalette.bright);
        logoBadge.setBackground(badgeBg);
        logoHolder.addView(logoBadge, new FrameLayout.LayoutParams(232, 232, Gravity.CENTER));

        centerBox.addView(logoHolder, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView title = new TextView(this);
        title.setText("اے آئی موسیٰ");
        title.setTextColor(activePalette.accent);
        title.setTextSize(40f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setPadding(0, 14, 0, 6);
        setupThemeShimmer(title);
        centerBox.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText(activePalette.name + " Edition");
        subtitle.setTextColor(TEXT_MUTED);
        subtitle.setTextSize(15f);
        subtitle.setTypeface(Typeface.DEFAULT_BOLD);
        centerBox.addView(subtitle);

        hudBadge = new TextView(this);
        hudBadge.setText(buildHudLine());
        hudBadge.setTextColor(TEXT_DARK);
        hudBadge.setTextSize(11f);
        hudBadge.setPadding(26, 9, 26, 9);
        hudBadge.setBackground(makeGlassChipBg(activePalette.softBg, activePalette.bright, 26f, 1));
        LinearLayout.LayoutParams hudLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hudLp.setMargins(0, 14, 0, 0);
        centerBox.addView(hudBadge, hudLp);

        FrameLayout.LayoutParams centerLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        centerLp.gravity = Gravity.CENTER;
        root.addView(centerBox, centerLp);

        LinearLayout bottomBox = new LinearLayout(this);
        bottomBox.setOrientation(LinearLayout.VERTICAL);
        bottomBox.setGravity(Gravity.CENTER);
        bottomBox.setPadding(52, 0, 52, 76);
        bottomBox.setTranslationY(90f);
        bottomBox.setAlpha(0f);

        bottomBox.addView(buildStageRow());

        progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setMax(100);
        progressBar.setProgress(100);

        GradientDrawable track = new GradientDrawable();
        track.setCornerRadius(14f);
        track.setColor(activePalette.softBg);

        GradientDrawable fill = new GradientDrawable();
        fill.setCornerRadius(14f);
        fill.setColor(activePalette.accent);

        ClipDrawable clip = new ClipDrawable(fill, Gravity.START, ClipDrawable.HORIZONTAL);
        LayerDrawable layer = new LayerDrawable(new Drawable[]{track, clip});
        layer.setId(0, android.R.id.background);
        layer.setId(1, android.R.id.progress);
        progressBar.setProgressDrawable(layer);
        LinearLayout.LayoutParams pbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 16);
        pbLp.topMargin = 14;
        bottomBox.addView(progressBar, pbLp);

        statusText = new TextView(this);
        statusText.setText(getDeviceHealthSummary());
        statusText.setTextColor(TEXT_MUTED);
        statusText.setTextSize(12f);
        statusText.setPadding(0, 12, 0, 8);
        bottomBox.addView(statusText);

        bottomBox.addView(buildActionChipsRow());

        TextView buildTag = new TextView(this);
        buildTag.setText("Tap: Burst • Multi-Touch: Wave • Timer: Pause • Double-tap: Enter");
        buildTag.setTextColor(TEXT_MUTED);
        buildTag.setTextSize(11f);
        buildTag.setPadding(0, 10, 0, 0);
        bottomBox.addView(buildTag);

        FrameLayout.LayoutParams bottomLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bottomLp.gravity = Gravity.BOTTOM;
        root.addView(bottomBox, bottomLp);

        setContentView(root);
        playIntroAudioIfAvailable();
        runGrandOpeningSequence(centerBox, bottomBox);

        if (!timerPausedByUser) {
            startCountdown(Math.max(500L, remainingMs));
        } else {
            statusText.setText("Paused — tap timer to resume");
        }
    }

    private GradientDrawable makeGlassChipBg(int fillColor, int strokeColor, float radius, int strokeWidth) {
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(radius);
        bg.setColor(Color.argb(235, Color.red(fillColor), Color.green(fillColor), Color.blue(fillColor)));
        bg.setStroke(strokeWidth, strokeColor);
        return bg;
    }

    private void cycleThemeNow() {
        cleanupVisuals();
        activeThemeIndex = (activeThemeIndex + 1) % PALETTES.length;
        activePalette = PALETTES[activeThemeIndex];
        try {
            getSharedPreferences(TopBarSettingsHelper.PREFS_NAME, Context.MODE_PRIVATE)
                    .edit().putInt(KEY_LAST_THEME_IDX, activeThemeIndex).apply();
        } catch (Throwable ignored) {
        }
        remainingMs = SPLASH_DURATION_MS;
        timerPausedByUser = false;
        buildSplashScene();
        Toast.makeText(this, "Theme: " + activePalette.name, Toast.LENGTH_SHORT).show();
    }

    private void rotateEntryPalette() {
        try {
            SharedPreferences prefs = getSharedPreferences(TopBarSettingsHelper.PREFS_NAME, Context.MODE_PRIVATE);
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

    private void runGrandOpeningSequence(View centerBox, View bottomBox) {
        triggerScreenFlash(0.72f, 460L);
        triggerLightVibration(32L);

        root.post(() -> {
            float w = root.getWidth();
            float h = root.getHeight();
            float cx = w * 0.5f;
            float cy = h * 0.46f;
            if (sparkView != null) {
                sparkView.clearAll();
                sparkView.spawnWideRainbowBurst(cx, cy, 190);
                mainHandler.postDelayed(() -> sparkView.spawnWideRainbowBurst(w * 0.22f, h * 0.28f, 80), 320L);
                mainHandler.postDelayed(() -> sparkView.spawnWideRainbowBurst(w * 0.78f, h * 0.72f, 80), 620L);
            }
            if (flashBeamView != null) {
                flashBeamView.triggerPulse(cx, cy);
            }
        });

        centerBox.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(680L)
                .setInterpolator(new OvershootInterpolator(1.15f))
                .withEndAction(() -> {
                    pulseAnimator = ObjectAnimator.ofPropertyValuesHolder(
                            centerBox,
                            PropertyValuesHolder.ofFloat(View.SCALE_X, 0.97f, 1.04f),
                            PropertyValuesHolder.ofFloat(View.SCALE_Y, 0.97f, 1.04f)
                    );
                    pulseAnimator.setDuration(980L);
                    pulseAnimator.setRepeatCount(ObjectAnimator.INFINITE);
                    pulseAnimator.setRepeatMode(ObjectAnimator.REVERSE);
                    pulseAnimator.setInterpolator(new AccelerateDecelerateInterpolator());
                    pulseAnimator.start();
                })
                .start();

        bottomBox.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(220L)
                .setDuration(560L)
                .setInterpolator(new AccelerateDecelerateInterpolator())
                .start();
    }

    private void triggerScreenFlash(float peakAlpha, long durationMs) {
        if (screenFlashOverlay == null) return;
        screenFlashOverlay.animate().cancel();
        screenFlashOverlay.setAlpha(peakAlpha);
        screenFlashOverlay.animate()
                .alpha(0f)
                .setDuration(durationMs)
                .setInterpolator(new AccelerateDecelerateInterpolator())
                .start();
    }

    private LinearLayout buildStageRow() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);
        stagePills.clear();

        String[] stages = {"Core", "Voice", "Keys", "UI"};
        for (int i = 0; i < stages.length; i++) {
            TextView pill = new TextView(this);
            pill.setText(stages[i]);
            pill.setTextSize(11f);
            pill.setTypeface(Typeface.DEFAULT_BOLD);
            pill.setPadding(20, 7, 20, 7);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) lp.leftMargin = 10;
            pill.setLayoutParams(lp);
            styleStagePill(pill, false);
            stagePills.add(pill);
            row.addView(pill);
        }
        return row;
    }

    private void styleStagePill(TextView pill, boolean active) {
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(22f);
        bg.setColor(active ? activePalette.cardBg : activePalette.softBg);
        bg.setStroke(active ? 2 : 1, active ? activePalette.accent : activePalette.bright);
        pill.setBackground(bg);
        pill.setTextColor(active ? activePalette.accent : TEXT_MUTED);
    }

    private void updateStageProgress(long millisUntilFinished) {
        int activeIdx = 0;
        if (millisUntilFinished <= 1200L) activeIdx = 3;
        else if (millisUntilFinished <= 2500L) activeIdx = 2;
        else if (millisUntilFinished <= 3800L) activeIdx = 1;

        for (int i = 0; i < stagePills.size(); i++) {
            boolean active = i <= activeIdx;
            TextView pill = stagePills.get(i);
            styleStagePill(pill, active);
            if (active && !stagePopped[i]) {
                stagePopped[i] = true;
                pill.setScaleX(0.82f);
                pill.setScaleY(0.82f);
                pill.animate().scaleX(1.06f).scaleY(1.06f).setDuration(180L)
                        .withEndAction(() -> pill.animate().scaleX(1f).scaleY(1f).setDuration(120L).start())
                        .start();
            }
        }
    }

    private LinearLayout buildActionChipsRow() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);

        TextView diagChip = makeActionChip("Diag");
        diagChip.setOnClickListener(v -> showDiagnosticsDialog());
        row.addView(diagChip);

        audioChip = makeActionChip(introAudioPresent ? (introAudioMuted ? "Audio: Off" : "Audio: On") : "Audio: None");
        audioChip.setOnClickListener(v -> toggleIntroAudioMute());
        LinearLayout.LayoutParams aLp = (LinearLayout.LayoutParams) audioChip.getLayoutParams();
        aLp.leftMargin = 10;
        row.addView(audioChip);

        TextView resetChip = makeActionChip("Reset 5s");
        resetChip.setOnClickListener(v -> resetCountdownToFull());
        LinearLayout.LayoutParams rLp = (LinearLayout.LayoutParams) resetChip.getLayoutParams();
        rLp.leftMargin = 10;
        row.addView(resetChip);

        return row;
    }

    private TextView makeActionChip(String text) {
        TextView chip = new TextView(this);
        chip.setText(text);
        chip.setTextColor(TEXT_DARK);
        chip.setTextSize(11f);
        chip.setTypeface(Typeface.DEFAULT_BOLD);
        chip.setPadding(22, 8, 22, 8);
        chip.setBackground(makeGlassChipBg(activePalette.softBg, activePalette.bright, 22f, 1));
        chip.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return chip;
    }

    private String buildHudLine() {
        String net = networkOnline ? "Online" : "Offline";
        String ram = freeRamMb > 0L ? (freeRamMb + "MB") : "N/A";
        return "Theme: " + activePalette.name + "  •  " + net + "  •  RAM: " + ram;
    }

    private void showDiagnosticsDialog() {
        boolean pausedBefore = timerPausedByUser;
        if (!pausedBefore) {
            toggleUserPause();
        }
        new AlertDialog.Builder(this)
                .setTitle("App Musa Diagnostics")
                .setMessage(getSplashTelemetryJson())
                .setPositiveButton("Next Theme", (d, w) -> cycleThemeNow())
                .setNeutralButton("Resume", (d, w) -> {
                    if (timerPausedByUser) toggleUserPause();
                })
                .setNegativeButton("Enter App", (d, w) -> openMainDashboard())
                .show();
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

    private void checkReadySignals() {
        try {
            SharedPreferences prefs = getSharedPreferences(TopBarSettingsHelper.PREFS_NAME, Context.MODE_PRIVATE);
            engineModeLabel = prefs.getString(TopBarSettingsHelper.KEY_MODE, "Auto");
            langHintLabel = prefs.getString(KEY_REPLY_LANG_HINT, "Auto");
        } catch (Throwable ignored) {
            engineModeLabel = "Auto";
            langHintLabel = "Auto";
        }
        try {
            ActivityManager am = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
            if (am != null) {
                ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
                am.getMemoryInfo(mi);
                freeRamMb = mi.availMem / (1024L * 1024L);
            }
        } catch (Throwable ignored) {
            freeRamMb = 0L;
        }
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                Network net = cm.getActiveNetwork();
                NetworkCapabilities caps = net != null ? cm.getNetworkCapabilities(net) : null;
                networkOnline = caps != null && (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                        || caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
                        || caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET));
            } else {
                networkOnline = true;
            }
        } catch (Throwable ignored) {
            networkOnline = false;
        }
        introAudioPresent = getResources().getIdentifier("musa_intro", "raw", getPackageName()) != 0;
    }

    private String getDeviceHealthSummary() {
        String ramPart = freeRamMb > 0L ? (" · " + freeRamMb + "MB free") : "";
        return "AI Engine (" + engineModeLabel + " · " + langHintLabel + ramPart + ")";
    }

    private void logLaunchCount() {
        try {
            SharedPreferences prefs = getSharedPreferences(TopBarSettingsHelper.PREFS_NAME, Context.MODE_PRIVATE);
            launchCount = prefs.getInt(KEY_LAUNCH_COUNT, 0) + 1;
            prefs.edit().putInt(KEY_LAUNCH_COUNT, launchCount).apply();
        } catch (Throwable ignored) {
            launchCount = 1;
        }
    }

    public void resetCountdownToFull() {
        remainingMs = SPLASH_DURATION_MS;
        timerPausedByUser = false;
        triggerScreenFlash(0.45f, 240L);
        if (sparkView != null && root != null) {
            sparkView.spawnWideRainbowBurst(root.getWidth() * 0.5f, root.getHeight() * 0.46f, 150);
        }
        startCountdown(remainingMs);
        Toast.makeText(this, "Timer reset to 5s", Toast.LENGTH_SHORT).show();
    }

    public String getSplashTelemetryJson() {
        try {
            return new JSONObject()
                    .put("launchCount", launchCount)
                    .put("theme", activePalette.name)
                    .put("themeIndex", activeThemeIndex)
                    .put("mode", engineModeLabel)
                    .put("langHint", langHintLabel)
                    .put("online", networkOnline)
                    .put("freeRamMb", freeRamMb)
                    .put("introAudioPresent", introAudioPresent)
                    .put("audioMuted", introAudioMuted)
                    .put("remainingMs", remainingMs)
                    .put("paused", timerPausedByUser)
                    .toString(2);
        } catch (Throwable ignored) {
            return "{}";
        }
    }

    private void toggleIntroAudioMute() {
        introAudioMuted = !introAudioMuted;
        if (introPlayer != null) {
            try {
                float vol = introAudioMuted ? 0f : 1f;
                introPlayer.setVolume(vol, vol);
            } catch (Throwable ignored) {
            }
        }
        if (audioChip != null) {
            audioChip.setText(introAudioPresent ? (introAudioMuted ? "Audio: Off" : "Audio: On") : "Audio: None");
        }
        Toast.makeText(this, introAudioMuted ? "Intro audio muted" : "Intro audio unmuted", Toast.LENGTH_SHORT).show();
    }

    private void playIntroAudioIfAvailable() {
        try {
            int resId = getResources().getIdentifier("musa_intro", "raw", getPackageName());
            if (resId == 0) return;
            Uri uri = Uri.parse("android.resource://" + getPackageName() + "/" + resId);
            introPlayer = new MediaPlayer();
            introPlayer.setDataSource(this, uri);
            float vol = introAudioMuted ? 0f : 1f;
            introPlayer.setVolume(vol, vol);
            introPlayer.setOnCompletionListener(mp -> releaseIntroAudio());
            introPlayer.setOnErrorListener((mp, what, extra) -> {
                releaseIntroAudio();
                return true;
            });
            introPlayer.prepare();
            introPlayer.start();
        } catch (Throwable ignored) {
            releaseIntroAudio();
        }
    }

    private void fadeOutIntroAudio() {
        if (introPlayer == null || introAudioMuted) {
            releaseIntroAudio();
            return;
        }
        final float[] vol = {1.0f};
        Runnable step = new Runnable() {
            @Override
            public void run() {
                if (introPlayer == null) return;
                vol[0] -= 0.25f;
                if (vol[0] <= 0.05f) {
                    releaseIntroAudio();
                } else {
                    try {
                        introPlayer.setVolume(vol[0], vol[0]);
                        mainHandler.postDelayed(this, 45L);
                    } catch (Throwable ignored) {
                        releaseIntroAudio();
                    }
                }
            }
        };
        mainHandler.post(step);
    }

    private void releaseIntroAudio() {
        mainHandler.removeCallbacksAndMessages(null);
        if (introPlayer != null) {
            try {
                if (introPlayer.isPlaying()) introPlayer.stop();
                introPlayer.release();
            } catch (Throwable ignored) {
            }
            introPlayer = null;
        }
    }

    private void toggleUserPause() {
        if (launchedNext) return;
        timerPausedByUser = !timerPausedByUser;
        if (timerPausedByUser) {
            if (countDownTimer != null) countDownTimer.cancel();
            if (introPlayer != null && introPlayer.isPlaying()) introPlayer.pause();
            statusText.setText("Paused — tap timer to resume");
            triggerLightVibration(18L);
        } else {
            if (introPlayer != null) {
                try {
                    introPlayer.start();
                } catch (Throwable ignored) {
                }
            }
            startCountdown(Math.max(500L, remainingMs));
            triggerLightVibration(18L);
        }
    }

    private void startCountdown(long durationMs) {
        if (countDownTimer != null) {
            countDownTimer.cancel();
        }
        countDownTimer = new CountDownTimer(durationMs, 50L) {
            @Override
            public void onTick(long millisUntilFinished) {
                remainingMs = millisUntilFinished;
                long secondsLeft = (millisUntilFinished + 999L) / 1000L;
                timerBadge.setText(secondsLeft + "s");

                int pct = (int) ((millisUntilFinished * 100L) / SPLASH_DURATION_MS);
                progressBar.setProgress(Math.max(0, Math.min(100, pct)));
                updateStageProgress(millisUntilFinished);

                if (millisUntilFinished > 3800L) {
                    statusText.setText("Booting Core Engine (#" + launchCount + ")...");
                } else if (millisUntilFinished > 2500L) {
                    statusText.setText("Warming Voice & Audio Pipeline...");
                } else if (millisUntilFinished > 1200L) {
                    statusText.setText("Verifying Keys & Routing...");
                } else {
                    statusText.setText("Launching App Musa...");
                }
            }

            @Override
            public void onFinish() {
                remainingMs = 0L;
                timerBadge.setText("0s");
                progressBar.setProgress(0);
                updateStageProgress(0L);
                openMainDashboard();
            }
        }.start();
    }

    private void setupThemeShimmer(TextView title) {
        title.post(() -> {
            float width = title.getPaint().measureText(title.getText().toString());
            if (width <= 0f) return;

            int[] colors = activePalette.burstColors;
            LinearGradient shader = new LinearGradient(
                    -width, 0f, 0f, 0f,
                    new int[]{
                            activePalette.accent,
                            colors[0],
                            colors[Math.min(1, colors.length - 1)],
                            colors[Math.min(2, colors.length - 1)],
                            activePalette.accent
                    },
                    new float[]{0f, 0.25f, 0.5f, 0.75f, 1f},
                    Shader.TileMode.CLAMP
            );
            Matrix matrix = new Matrix();
            shader.setLocalMatrix(matrix);
            title.getPaint().setShader(shader);

            shimmerAnimator = ValueAnimator.ofFloat(0f, width * 2.5f);
            shimmerAnimator.setDuration(1650L);
            shimmerAnimator.setRepeatCount(ValueAnimator.INFINITE);
            shimmerAnimator.setInterpolator(new LinearInterpolator());
            shimmerAnimator.addUpdateListener(anim -> {
                float dx = (float) anim.getAnimatedValue();
                matrix.setTranslate(dx, 0f);
                shader.setLocalMatrix(matrix);
                title.invalidate();
            });
            shimmerAnimator.start();
        });
    }

    private void triggerLightVibration(long ms) {
        try {
            Vibrator vibrator = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
            if (vibrator == null || !vibrator.hasVibrator()) return;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE));
            } else {
                //noinspection deprecation
                vibrator.vibrate(ms);
            }
        } catch (Exception ignored) {
        }
    }

    private void openMainDashboard() {
        if (launchedNext || isFinishing()) return;
        launchedNext = true;

        if (countDownTimer != null) countDownTimer.cancel();
        fadeOutIntroAudio();
        triggerScreenFlash(0.45f, 220L);

        Runnable launchAction = () -> {
            cleanupVisuals();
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
            root.animate().alpha(0f).setDuration(240L).withEndAction(launchAction).start();
        } else {
            launchAction.run();
        }
    }

    private void cleanupVisuals() {
        mainHandler.removeCallbacksAndMessages(null);
        if (shimmerAnimator != null) shimmerAnimator.cancel();
        if (pulseAnimator != null) pulseAnimator.cancel();
        if (sparkView != null) sparkView.clearAll();
        setViewsRunning(false);
    }

    @Override
    protected void onPause() {
        activityPaused = true;
        if (countDownTimer != null) countDownTimer.cancel();
        if (introPlayer != null && introPlayer.isPlaying()) introPlayer.pause();
        if (shimmerAnimator != null) shimmerAnimator.pause();
        if (pulseAnimator != null) pulseAnimator.pause();
        setViewsRunning(false);
        super.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (activityPaused && !launchedNext && remainingMs > 0L) {
            activityPaused = false;
            setViewsRunning(true);
            if (shimmerAnimator != null && shimmerAnimator.isPaused()) shimmerAnimator.resume();
            if (pulseAnimator != null && pulseAnimator.isPaused()) pulseAnimator.resume();
            if (introPlayer != null && !timerPausedByUser) {
                try {
                    introPlayer.start();
                } catch (Throwable ignored) {
                }
            }
            if (!timerPausedByUser) {
                startCountdown(remainingMs);
            }
        }
    }

    @Override
    protected void onDestroy() {
        if (countDownTimer != null) countDownTimer.cancel();
        releaseIntroAudio();
        cleanupVisuals();
        super.onDestroy();
    }

    private void setViewsRunning(boolean running) {
        if (auroraView != null) auroraView.setRunning(running);
        if (flashBeamView != null) flashBeamView.setRunning(running);
        if (prismShardView != null) prismShardView.setRunning(running);
        if (sparkView != null) sparkView.setRunning(running);
        if (pulseWaveView != null) pulseWaveView.setRunning(running);
        if (haloRingView != null) haloRingView.setRunning(running);
    }

    private static final class EntryPalette {
        final String name;
        final int accent;
        final int bright;
        final int softBg;
        final int cardBg;
        final int flashColor;
        final int[] burstColors;

        EntryPalette(String name, int accent, int bright, int softBg, int cardBg, int flashColor, int[] burstColors) {
            this.name = name;
            this.accent = accent;
            this.bright = bright;
            this.softBg = softBg;
            this.cardBg = cardBg;
            this.flashColor = flashColor;
            this.burstColors = burstColors;
        }
    }

    private static final class AuroraBackdropView extends View {
        private final EntryPalette palette;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float phase = 0f;
        private boolean running = true;

        AuroraBackdropView(Context context, EntryPalette palette) {
            super(context);
            this.palette = palette;
        }

        void setRunning(boolean running) {
            this.running = running;
            if (running) postInvalidateOnAnimation();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = Math.max(1f, getWidth());
            float h = Math.max(1f, getHeight());
            float maxDim = Math.max(w, h);
            int[] colors = palette.burstColors;

            for (int i = 0; i < 3; i++) {
                float p = phase + i * 2.1f;
                float cx = w * (0.5f + 0.36f * (float) Math.sin(p));
                float cy = h * (0.5f + 0.34f * (float) Math.cos(p * 0.85f));
                int base = colors[(int) ((phase * 0.45f + i) % colors.length)];
                int color = Color.argb(95, Color.red(base), Color.green(base), Color.blue(base));
                paint.setShader(new RadialGradient(
                        cx, cy, maxDim * 0.62f,
                        new int[]{color, Color.parseColor("#00FFFFFF")},
                        null, Shader.TileMode.CLAMP));
                canvas.drawRect(0, 0, w, h, paint);
            }
            paint.setShader(null);

            phase += 0.03f;
            if (running) postInvalidateOnAnimation();
        }
    }

    private static final class FlashBeamView extends View {
        private final EntryPalette palette;
        private final Paint beamPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float rotation = 0f;
        private float pulseAlpha = 1f;
        private float cxOverride = -1f;
        private float cyOverride = -1f;
        private boolean running = true;

        FlashBeamView(Context context, EntryPalette palette) {
            super(context);
            this.palette = palette;
        }

        void setRunning(boolean running) {
            this.running = running;
            if (running) postInvalidateOnAnimation();
        }

        void triggerPulse(float x, float y) {
            cxOverride = x;
            cyOverride = y;
            pulseAlpha = 1f;
            postInvalidateOnAnimation();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = Math.max(1f, getWidth());
            float h = Math.max(1f, getHeight());
            float cx = cxOverride >= 0f ? cxOverride : w * 0.5f;
            float cy = cyOverride >= 0f ? cyOverride : h * 0.46f;
            float len = (float) Math.hypot(w, h);
            int[] raysPalette = palette.burstColors;

            canvas.save();
            canvas.translate(cx, cy);
            canvas.rotate(rotation);

            int rays = raysPalette.length;
            for (int i = 0; i < rays; i++) {
                canvas.rotate(360f / rays);
                int c = raysPalette[i];
                int alpha = (int) (50f * pulseAlpha);
                beamPaint.setColor(Color.argb(Math.max(0, Math.min(255, alpha)),
                        Color.red(c), Color.green(c), Color.blue(c)));
                canvas.drawRect(-24f, -len, 24f, len, beamPaint);
            }
            canvas.restore();

            rotation = (rotation + 1.25f) % 360f;
            pulseAlpha = Math.max(0.32f, pulseAlpha - 0.02f);
            if (running) postInvalidateOnAnimation();
        }
    }

    private static final class PrismShardView extends View {
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path diamondPath = new Path();
        private final List<Shard> shards = new ArrayList<>();
        private final Random random = new Random();
        private boolean running = true;

        PrismShardView(Context context, EntryPalette palette) {
            super(context);
            fillPaint.setStyle(Paint.Style.FILL);
            strokePaint.setStyle(Paint.Style.STROKE);
            strokePaint.setStrokeWidth(2.2f);
            for (int i = 0; i < 14; i++) {
                shards.add(new Shard(random, palette.burstColors));
            }
        }

        void setRunning(boolean running) {
            this.running = running;
            if (running) postInvalidateOnAnimation();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = Math.max(1f, getWidth());
            float h = Math.max(1f, getHeight());

            for (Shard s : shards) {
                s.y -= s.speed;
                s.angle += s.spin;
                if (s.y < -60f) {
                    s.y = h + 60f;
                    s.x = random.nextFloat() * w;
                }

                canvas.save();
                canvas.translate(s.x, s.y);
                canvas.rotate(s.angle);

                float r = s.size;
                diamondPath.reset();
                diamondPath.moveTo(0f, -r);
                diamondPath.lineTo(r * 0.72f, 0f);
                diamondPath.lineTo(0f, r);
                diamondPath.lineTo(-r * 0.72f, 0f);
                diamondPath.close();

                fillPaint.setColor(Color.argb(38, Color.red(s.color), Color.green(s.color), Color.blue(s.color)));
                strokePaint.setColor(Color.argb(120, Color.red(s.color), Color.green(s.color), Color.blue(s.color)));
                canvas.drawPath(diamondPath, fillPaint);
                canvas.drawPath(diamondPath, strokePaint);
                canvas.restore();
            }

            if (running) postInvalidateOnAnimation();
        }

        private static final class Shard {
            float x, y, size, speed, angle, spin;
            final int color;

            Shard(Random random, int[] colors) {
                x = random.nextFloat() * 1080f;
                y = random.nextFloat() * 1920f;
                size = 18f + random.nextFloat() * 26f;
                speed = 0.8f + random.nextFloat() * 1.9f;
                angle = random.nextFloat() * 360f;
                spin = (random.nextFloat() - 0.5f) * 2.6f;
                color = colors[random.nextInt(colors.length)];
            }
        }
    }

    private static final class PulseWaveView extends View {
        private final EntryPalette palette;
        private final Paint wavePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float waveProgress = 0f;
        private boolean running = true;

        PulseWaveView(Context context, EntryPalette palette) {
            super(context);
            this.palette = palette;
            wavePaint.setStyle(Paint.Style.STROKE);
            wavePaint.setStrokeWidth(4f);
        }

        void setRunning(boolean running) {
            this.running = running;
            if (running) postInvalidateOnAnimation();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float cx = getWidth() / 2f;
            float cy = getHeight() / 2f;
            float maxR = Math.min(cx, cy) - 6f;
            float minR = maxR * 0.54f;
            int[] colors = palette.burstColors;

            for (int i = 0; i < 4; i++) {
                float p = (waveProgress + i * 0.25f) % 1f;
                float r = minR + (maxR - minR) * p;
                int alpha = (int) ((1f - p) * 170f);
                wavePaint.setColor(colors[i % colors.length]);
                wavePaint.setAlpha(Math.max(0, Math.min(255, alpha)));
                canvas.drawCircle(cx, cy, r, wavePaint);
            }

            waveProgress = (waveProgress + 0.018f) % 1f;
            if (running) postInvalidateOnAnimation();
        }
    }

    private static final class HaloRingView extends View {
        private final EntryPalette palette;
        private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float outerAngle = 0f;
        private float innerAngle = 360f;
        private boolean running = true;

        HaloRingView(Context context, EntryPalette palette) {
            super(context);
            this.palette = palette;
            ringPaint.setStyle(Paint.Style.STROKE);
        }

        void setRunning(boolean running) {
            this.running = running;
            if (running) postInvalidateOnAnimation();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float cx = getWidth() / 2f;
            float cy = getHeight() / 2f;
            float outerR = Math.min(cx, cy) - 10f;
            float innerR = outerR - 14f;
            int[] colors = palette.burstColors;

            ringPaint.setStrokeWidth(5f);
            ringPaint.setColor(Color.argb(105, Color.red(palette.bright), Color.green(palette.bright), Color.blue(palette.bright)));
            canvas.drawCircle(cx, cy, outerR, ringPaint);

            ringPaint.setColor(palette.accent);
            canvas.drawArc(cx - outerR, cy - outerR, cx + outerR, cy + outerR,
                    outerAngle, 125f, false, ringPaint);

            ringPaint.setStrokeWidth(3.5f);
            int innerColor = colors[Math.min(2, colors.length - 1)];
            ringPaint.setColor(Color.argb(210, Color.red(innerColor), Color.green(innerColor), Color.blue(innerColor)));
            canvas.drawArc(cx - innerR, cy - innerR, cx + innerR, cy + innerR,
                    innerAngle, 95f, false, ringPaint);

            outerAngle = (outerAngle + 5.8f) % 360f;
            innerAngle = (innerAngle - 7.4f + 360f) % 360f;

            if (running) postInvalidateOnAnimation();
        }
    }

    private static final class SparkBackgroundView extends View {

        private final EntryPalette palette;
        private final Random random = new Random();
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ripplePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final List<Spark> sparks = new ArrayList<>();
        private final List<Ripple> ripples = new ArrayList<>();
        private boolean running = true;

        SparkBackgroundView(Context context, EntryPalette palette) {
            super(context);
            this.palette = palette;
            ripplePaint.setStyle(Paint.Style.STROKE);
            for (int i = 0; i < 42; i++) {
                sparks.add(new Spark(random, palette.burstColors, true));
            }
        }

        void clearAll() {
            sparks.clear();
            ripples.clear();
            invalidate();
        }

        void setRunning(boolean running) {
            this.running = running;
            if (running) postInvalidateOnAnimation();
        }

        void spawnWideRainbowBurst(float x, float y, int count) {
            int[] colors = palette.burstColors;
            for (int r = 0; r < 5; r++) {
                int color = colors[(r + random.nextInt(colors.length)) % colors.length];
                ripples.add(new Ripple(x, y, 8f + r * 14f, color));
            }
            int allowed = Math.max(0, MAX_SPARKS - sparks.size());
            int spawnCount = Math.min(count, allowed);
            for (int i = 0; i < spawnCount; i++) {
                Spark s = new Spark(random, colors, false);
                double angle = random.nextDouble() * Math.PI * 2.0;
                float speed = 5.5f + random.nextFloat() * 19.5f;
                s.x = x;
                s.y = y;
                s.vx = (float) Math.cos(angle) * speed;
                s.vy = (float) Math.sin(angle) * speed;
                s.drag = 0.962f + random.nextFloat() * 0.022f;
                s.radius = 3.2f + random.nextFloat() * 8.5f;
                s.color = colors[random.nextInt(colors.length)];
                s.maxLife = 36 + random.nextInt(44);
                s.life = s.maxLife;
                sparks.add(s);
            }
            postInvalidateOnAnimation();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int w = Math.max(1, getWidth());
            int h = Math.max(1, getHeight());

            Iterator<Ripple> rIt = ripples.iterator();
            while (rIt.hasNext()) {
                Ripple r = rIt.next();
                r.radius += 16.5f;
                r.alpha -= 8;
                if (r.alpha <= 0) {
                    rIt.remove();
                    continue;
                }
                ripplePaint.setColor(r.color);
                ripplePaint.setAlpha(Math.max(0, Math.min(255, r.alpha)));
                ripplePaint.setStrokeWidth(4f);
                canvas.drawCircle(r.x, r.y, r.radius, ripplePaint);
            }

            Iterator<Spark> sIt = sparks.iterator();
            while (sIt.hasNext()) {
                Spark s = sIt.next();
                s.x += s.vx;
                s.y += s.vy;
                if (!s.ambient) {
                    s.vx *= s.drag;
                    s.vy *= s.drag;
                }
                s.life--;

                if (s.ambient) {
                    if (s.x < 0f) s.x = w;
                    if (s.x > w) s.x = 0f;
                    if (s.y < 0f) s.y = h;
                    if (s.y > h) s.y = 0f;
                    if (s.life <= 0) s.resetAmbient(random, palette.burstColors, w, h);
                } else if (s.life <= 0) {
                    sIt.remove();
                    continue;
                }

                int alpha = (int) (255f * (Math.max(0, s.life) / (float) Math.max(1, s.maxLife)));
                paint.setColor(s.color);
                paint.setAlpha(Math.max(0, Math.min(255, alpha)));
                canvas.drawCircle(s.x, s.y, s.radius, paint);
            }

            if (running) postInvalidateOnAnimation();
        }
    }

    private static final class Spark {
        float x, y, vx, vy, radius;
        float drag = 0.97f;
        int color, life, maxLife;
        boolean ambient;

        Spark(Random random, int[] palette, boolean ambient) {
            this.ambient = ambient;
            resetAmbient(random, palette, 1080, 1920);
        }

        void resetAmbient(Random random, int[] palette, int w, int h) {
            x = random.nextFloat() * Math.max(1, w);
            y = random.nextFloat() * Math.max(1, h);
            vx = (random.nextFloat() - 0.5f) * 2.2f;
            vy = -0.7f - random.nextFloat() * 1.6f;
            radius = 2.6f + random.nextFloat() * 5.0f;
            color = palette[random.nextInt(palette.length)];
            maxLife = 85 + random.nextInt(115);
            life = maxLife;
        }
    }

    private static final class Ripple {
        final float x, y;
        float radius;
        int alpha = 240;
        final int color;

        Ripple(float x, float y, float radius, int color) {
            this.x = x;
            this.y = y;
            this.radius = radius;
            this.color = color;
        }
    }
}

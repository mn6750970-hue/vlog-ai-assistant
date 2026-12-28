package com.vlogai.assistant;

import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.ClipDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

public class SplashActivity extends AppCompatActivity {

    private static final long SPLASH_DURATION_MS = 4000L;

    private static final int BG_WHITE = Color.parseColor("#FFFFFF");
    private static final int BG_GOLDEN_SOFT = Color.parseColor("#FBF5E6");
    private static final int BG_GOLDEN_CARD = Color.parseColor("#F3E3B3");
    private static final int GOLD_ACCENT = Color.parseColor("#B8860B");
    private static final int GOLD_BRIGHT = Color.parseColor("#D4AF37");
    private static final int TEXT_DARK = Color.parseColor("#1F1A11");
    private static final int TEXT_MUTED = Color.parseColor("#6E5D3B");

    private FrameLayout root;
    private SparkBackgroundView sparkView;
    private HaloRingView haloRingView;
    private TextView timerBadge;
    private TextView statusText;
    private ProgressBar progressBar;
    private CountDownTimer countDownTimer;
    private ValueAnimator shimmerAnimator;
    private ObjectAnimator pulseAnimator;

    private long remainingMs = SPLASH_DURATION_MS;
    private boolean timerPausedByUser = false;
    private boolean launchedNext = false;
    private boolean activityPaused = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        root = new FrameLayout(this);
        root.setBackgroundColor(BG_WHITE);

        sparkView = new SparkBackgroundView(this);
        root.addView(sparkView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        root.setOnTouchListener((v, event) -> {
            if (event.getAction() == MotionEvent.ACTION_DOWN && sparkView != null) {
                sparkView.spawnBurst(event.getX(), event.getY(), 18);
                triggerLightVibration(16L);
            }
            return false;
        });

        // Skip button (top-left)
        TextView skipBtn = new TextView(this);
        skipBtn.setText("Skip");
        skipBtn.setTextColor(TEXT_DARK);
        skipBtn.setTextSize(13f);
        skipBtn.setTypeface(Typeface.DEFAULT_BOLD);
        skipBtn.setPadding(28, 12, 28, 12);
        GradientDrawable skipBg = new GradientDrawable();
        skipBg.setShape(GradientDrawable.RECTANGLE);
        skipBg.setCornerRadius(36f);
        skipBg.setColor(BG_GOLDEN_SOFT);
        skipBg.setStroke(2, GOLD_BRIGHT);
        skipBtn.setBackground(skipBg);
        skipBtn.setOnClickListener(v -> openMainDashboard());

        FrameLayout.LayoutParams skipLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        skipLp.gravity = Gravity.TOP | Gravity.START;
        skipLp.setMargins(28, 48, 0, 0);
        root.addView(skipBtn, skipLp);

        // Countdown badge (top-right)
        timerBadge = new TextView(this);
        timerBadge.setText("4s");
        timerBadge.setTextColor(GOLD_ACCENT);
        timerBadge.setTextSize(15f);
        timerBadge.setTypeface(Typeface.DEFAULT_BOLD);
        timerBadge.setPadding(28, 12, 28, 12);

        GradientDrawable timerBg = new GradientDrawable();
        timerBg.setShape(GradientDrawable.RECTANGLE);
        timerBg.setCornerRadius(40f);
        timerBg.setColor(BG_GOLDEN_SOFT);
        timerBg.setStroke(2, GOLD_ACCENT);
        timerBadge.setBackground(timerBg);
        timerBadge.setOnClickListener(v -> toggleUserPause());

        FrameLayout.LayoutParams timerLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        timerLp.gravity = Gravity.TOP | Gravity.END;
        timerLp.setMargins(28, 48, 28, 0);
        root.addView(timerBadge, timerLp);

        // Center branding
        LinearLayout centerBox = new LinearLayout(this);
        centerBox.setOrientation(LinearLayout.VERTICAL);
        centerBox.setGravity(Gravity.CENTER);

        TextView vipChip = new TextView(this);
        vipChip.setText("APP MUSA");
        vipChip.setTextColor(TEXT_DARK);
        vipChip.setTextSize(11f);
        vipChip.setTypeface(Typeface.DEFAULT_BOLD);
        vipChip.setPadding(24, 8, 24, 8);
        GradientDrawable chipBg = new GradientDrawable();
        chipBg.setShape(GradientDrawable.RECTANGLE);
        chipBg.setCornerRadius(24f);
        chipBg.setColor(BG_GOLDEN_CARD);
        chipBg.setStroke(2, GOLD_BRIGHT);
        vipChip.setBackground(chipBg);
        LinearLayout.LayoutParams chipLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        chipLp.setMargins(0, 0, 0, 14);
        centerBox.addView(vipChip, chipLp);

        FrameLayout logoHolder = new FrameLayout(this);
        haloRingView = new HaloRingView(this);
        logoHolder.addView(haloRingView, new FrameLayout.LayoutParams(310, 310, Gravity.CENTER));

        TextView logoBadge = new TextView(this);
        logoBadge.setText("M");
        logoBadge.setTextColor(BG_WHITE);
        logoBadge.setTextSize(46f);
        logoBadge.setTypeface(Typeface.DEFAULT_BOLD);
        logoBadge.setGravity(Gravity.CENTER);

        GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setShape(GradientDrawable.OVAL);
        badgeBg.setColor(GOLD_ACCENT);
        badgeBg.setStroke(6, GOLD_BRIGHT);
        logoBadge.setBackground(badgeBg);
        logoHolder.addView(logoBadge, new FrameLayout.LayoutParams(216, 216, Gravity.CENTER));

        centerBox.addView(logoHolder, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView title = new TextView(this);
        title.setText("اے آئی موسیٰ");
        title.setTextColor(GOLD_ACCENT);
        title.setTextSize(36f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setPadding(0, 20, 0, 8);
        setupGoldShimmer(title);
        centerBox.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("White & Golden Edition");
        subtitle.setTextColor(TEXT_MUTED);
        subtitle.setTextSize(15f);
        subtitle.setTypeface(Typeface.DEFAULT_BOLD);
        centerBox.addView(subtitle);

        FrameLayout.LayoutParams centerLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        centerLp.gravity = Gravity.CENTER;
        root.addView(centerBox, centerLp);

        // Bottom progress
        LinearLayout bottomBox = new LinearLayout(this);
        bottomBox.setOrientation(LinearLayout.VERTICAL);
        bottomBox.setGravity(Gravity.CENTER);
        bottomBox.setPadding(64, 0, 64, 60);

        progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setMax(100);
        progressBar.setProgress(100);

        GradientDrawable track = new GradientDrawable();
        track.setCornerRadius(12f);
        track.setColor(BG_GOLDEN_SOFT);

        GradientDrawable fill = new GradientDrawable();
        fill.setCornerRadius(12f);
        fill.setColor(GOLD_ACCENT);

        ClipDrawable clip = new ClipDrawable(fill, Gravity.START, ClipDrawable.HORIZONTAL);
        LayerDrawable layer = new LayerDrawable(new Drawable[]{track, clip});
        layer.setId(0, android.R.id.background);
        layer.setId(1, android.R.id.progress);
        progressBar.setProgressDrawable(layer);
        bottomBox.addView(progressBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 14));

        statusText = new TextView(this);
        statusText.setText("Initializing AI Engine...");
        statusText.setTextColor(TEXT_MUTED);
        statusText.setTextSize(12f);
        statusText.setPadding(0, 14, 0, 4);
        bottomBox.addView(statusText);

        TextView buildTag = new TextView(this);
        buildTag.setText("Tap timer to pause • Tap Skip to enter");
        buildTag.setTextColor(TEXT_MUTED);
        buildTag.setTextSize(11f);
        bottomBox.addView(buildTag);

        FrameLayout.LayoutParams bottomLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bottomLp.gravity = Gravity.BOTTOM;
        root.addView(bottomBox, bottomLp);

        setContentView(root);
        triggerLightVibration(25L);

        pulseAnimator = ObjectAnimator.ofPropertyValuesHolder(
                centerBox,
                PropertyValuesHolder.ofFloat(View.SCALE_X, 0.96f, 1.04f),
                PropertyValuesHolder.ofFloat(View.SCALE_Y, 0.96f, 1.04f)
        );
        pulseAnimator.setDuration(950L);
        pulseAnimator.setRepeatCount(ObjectAnimator.INFINITE);
        pulseAnimator.setRepeatMode(ObjectAnimator.REVERSE);
        pulseAnimator.setInterpolator(new AccelerateDecelerateInterpolator());
        pulseAnimator.start();

        startCountdown(remainingMs);
    }

    private void toggleUserPause() {
        if (launchedNext) return;
        timerPausedByUser = !timerPausedByUser;
        if (timerPausedByUser) {
            if (countDownTimer != null) countDownTimer.cancel();
            statusText.setText("Paused — tap timer to resume");
            triggerLightVibration(18L);
        } else {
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

                if (millisUntilFinished > 2600L) {
                    statusText.setText("Initializing AI Engine...");
                } else if (millisUntilFinished > 1200L) {
                    statusText.setText("Loading Voice & Keys...");
                } else {
                    statusText.setText("Opening App Musa...");
                }
            }

            @Override
            public void onFinish() {
                remainingMs = 0L;
                timerBadge.setText("0s");
                progressBar.setProgress(0);
                openMainDashboard();
            }
        }.start();
    }

    private void setupGoldShimmer(TextView title) {
        title.post(() -> {
            float width = title.getPaint().measureText(title.getText().toString());
            if (width <= 0f) return;

            LinearGradient shader = new LinearGradient(
                    -width, 0f, 0f, 0f,
                    new int[]{
                            Color.parseColor("#8A6200"),
                            Color.parseColor("#D4AF37"),
                            Color.parseColor("#FBF5E6"),
                            Color.parseColor("#D4AF37"),
                            Color.parseColor("#8A6200")
                    },
                    new float[]{0f, 0.35f, 0.5f, 0.65f, 1f},
                    Shader.TileMode.CLAMP
            );
            Matrix matrix = new Matrix();
            shader.setLocalMatrix(matrix);
            title.getPaint().setShader(shader);

            shimmerAnimator = ValueAnimator.ofFloat(0f, width * 2.5f);
            shimmerAnimator.setDuration(1800L);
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
                vibrator.vibrate(ms);
            }
        } catch (Exception ignored) {
        }
    }

    private void openMainDashboard() {
        if (launchedNext || isFinishing()) return;
        launchedNext = true;

        if (countDownTimer != null) countDownTimer.cancel();

        Runnable launchAction = () -> {
            Intent intent = new Intent(SplashActivity.this, MainActivity.class);
            startActivity(intent);
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
            finish();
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
        if (shimmerAnimator != null) shimmerAnimator.pause();
        if (pulseAnimator != null) pulseAnimator.pause();
        if (sparkView != null) sparkView.setRunning(false);
        if (haloRingView != null) haloRingView.setRunning(false);
        super.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (activityPaused && !launchedNext && remainingMs > 0L) {
            activityPaused = false;
            if (sparkView != null) sparkView.setRunning(true);
            if (haloRingView != null) haloRingView.setRunning(true);
            if (shimmerAnimator != null && shimmerAnimator.isPaused()) shimmerAnimator.resume();
            if (pulseAnimator != null && pulseAnimator.isPaused()) pulseAnimator.resume();
            if (!timerPausedByUser) {
                startCountdown(remainingMs);
            }
        }
    }

    @Override
    protected void onDestroy() {
        if (countDownTimer != null) countDownTimer.cancel();
        if (shimmerAnimator != null) shimmerAnimator.cancel();
        if (pulseAnimator != null) pulseAnimator.cancel();
        if (sparkView != null) sparkView.setRunning(false);
        if (haloRingView != null) haloRingView.setRunning(false);
        super.onDestroy();
    }

    private static final class HaloRingView extends View {
        private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float outerAngle = 0f;
        private float innerAngle = 360f;
        private boolean running = true;

        HaloRingView(Context context) {
            super(context);
            ringPaint.setStyle(Paint.Style.STROKE);
        }

        void setRunning(boolean running) {
            this.running = running;
            if (running) {
                postInvalidateOnAnimation();
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float cx = getWidth() / 2f;
            float cy = getHeight() / 2f;
            float outerR = Math.min(cx, cy) - 10f;
            float innerR = outerR - 14f;

            ringPaint.setStrokeWidth(5f);
            ringPaint.setColor(Color.parseColor("#66D4AF37"));
            canvas.drawCircle(cx, cy, outerR, ringPaint);

            ringPaint.setColor(GOLD_ACCENT);
            canvas.drawArc(cx - outerR, cy - outerR, cx + outerR, cy + outerR,
                    outerAngle, 100f, false, ringPaint);

            ringPaint.setStrokeWidth(3.5f);
            ringPaint.setColor(Color.parseColor("#99B8860B"));
            canvas.drawArc(cx - innerR, cy - innerR, cx + innerR, cy + innerR,
                    innerAngle, 75f, false, ringPaint);

            outerAngle = (outerAngle + 4.5f) % 360f;
            innerAngle = (innerAngle - 6.0f + 360f) % 360f;

            if (running) {
                postInvalidateOnAnimation();
            }
        }
    }

    private static final class SparkBackgroundView extends View {

        private static final int[] PALETTE = {
                Color.parseColor("#D4AF37"),
                Color.parseColor("#B8860B"),
                Color.parseColor("#F3E3B3"),
                Color.parseColor("#E6C25F")
        };

        private final Random random = new Random();
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ripplePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final List<Spark> sparks = new ArrayList<>();
        private final List<Ripple> ripples = new ArrayList<>();
        private boolean running = true;

        SparkBackgroundView(Context context) {
            super(context);
            ripplePaint.setStyle(Paint.Style.STROKE);
            for (int i = 0; i < 24; i++) {
                sparks.add(new Spark(random, true));
            }
        }

        void setRunning(boolean running) {
            this.running = running;
            if (running) {
                postInvalidateOnAnimation();
            }
        }

        void spawnBurst(float x, float y, int count) {
            ripples.add(new Ripple(x, y, 16f, GOLD_ACCENT));
            for (int i = 0; i < count; i++) {
                Spark s = new Spark(random, false);
                double angle = random.nextDouble() * Math.PI * 2.0;
                float speed = 3.0f + random.nextFloat() * 7.5f;
                s.x = x;
                s.y = y;
                s.vx = (float) Math.cos(angle) * speed;
                s.vy = (float) Math.sin(angle) * speed;
                s.radius = 3.5f + random.nextFloat() * 6.5f;
                s.color = PALETTE[random.nextInt(PALETTE.length)];
                s.maxLife = 24 + random.nextInt(28);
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
                r.radius += 6.5f;
                r.alpha -= 10;
                if (r.alpha <= 0) {
                    rIt.remove();
                    continue;
                }
                ripplePaint.setColor(r.color);
                ripplePaint.setAlpha(Math.max(0, r.alpha));
                ripplePaint.setStrokeWidth(3f);
                canvas.drawCircle(r.x, r.y, r.radius, ripplePaint);
            }

            Iterator<Spark> sIt = sparks.iterator();
            while (sIt.hasNext()) {
                Spark s = sIt.next();
                if (!s.initialized) {
                    s.x = random.nextFloat() * w;
                    s.y = random.nextFloat() * h;
                    s.initialized = true;
                }
                s.x += s.vx;
                s.y += s.vy;
                if (s.ambient) {
                    if (s.x < 0) s.x = w;
                    if (s.x > w) s.x = 0;
                    if (s.y < 0) s.y = h;
                    if (s.y > h) s.y = 0;
                    paint.setColor(s.color);
                    paint.setAlpha(75);
                    canvas.drawCircle(s.x, s.y, s.radius, paint);
                } else {
                    s.life--;
                    if (s.life <= 0) {
                        sIt.remove();
                        continue;
                    }
                    int alpha = (int) ((s.life / (float) s.maxLife) * 180f);
                    paint.setColor(s.color);
                    paint.setAlpha(Math.max(0, Math.min(255, alpha)));
                    canvas.drawCircle(s.x, s.y, s.radius, paint);
                }
            }

            if (running) {
                postInvalidateOnAnimation();
            }
        }

        private static final class Spark {
            final boolean ambient;
            boolean initialized = false;
            float x, y, vx, vy, radius;
            int color, life, maxLife;

            Spark(Random random, boolean ambient) {
                this.ambient = ambient;
                this.vx = (random.nextFloat() - 0.5f) * 1.4f;
                this.vy = (random.nextFloat() - 0.5f) * 1.4f;
                this.radius = 2.5f + random.nextFloat() * 4.5f;
                this.color = PALETTE[random.nextInt(PALETTE.length)];
                this.maxLife = 30;
                this.life = 30;
            }
        }

        private static final class Ripple {
            final float x, y;
            final int color;
            float radius;
            int alpha = 180;

            Ripple(float x, float y, float radius, int color) {
                this.x = x;
                this.y = y;
                this.radius = radius;
                this.color = color;
            }
        }
    }
}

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

    private static final long SPLASH_DURATION_MS = 5000L;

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
        root.setBackgroundColor(Color.parseColor("#0A0D14"));

        // 1. چنگاریاں + ستارے + شوٹنگ اسٹارز + شاک ویوز + ٹیپ برسٹ
        sparkView = new SparkBackgroundView(this);
        root.addView(sparkView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        root.setOnTouchListener((v, event) -> {
            if (event.getAction() == MotionEvent.ACTION_DOWN && sparkView != null) {
                sparkView.spawnBurst(event.getX(), event.getY(), 20);
                triggerLightVibration(18L);
            }
            return false;
        });

        // 2. Skip بٹن (اوپر بائیں طرف)
        TextView skipBtn = new TextView(this);
        skipBtn.setText("Skip");
        skipBtn.setTextColor(Color.parseColor("#CBD5E1"));
        skipBtn.setTextSize(13f);
        skipBtn.setTypeface(Typeface.DEFAULT_BOLD);
        skipBtn.setPadding(24, 10, 24, 10);
        GradientDrawable skipBg = new GradientDrawable();
        skipBg.setShape(GradientDrawable.RECTANGLE);
        skipBg.setCornerRadius(36f);
        skipBg.setColor(Color.parseColor("#66121826"));
        skipBg.setStroke(1, Color.parseColor("#33FFFFFF"));
        skipBtn.setBackground(skipBg);
        skipBtn.setOnClickListener(v -> openMainDashboard());

        FrameLayout.LayoutParams skipLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        skipLp.gravity = Gravity.TOP | Gravity.START;
        skipLp.setMargins(28, 48, 0, 0);
        root.addView(skipBtn, skipLp);

        // 3. 5 سیکنڈ ٹائمر بیج (ٹیپ سے پاز/ریزیوم)
        timerBadge = new TextView(this);
        timerBadge.setText("5s");
        timerBadge.setTextColor(Color.parseColor("#FFD54F"));
        timerBadge.setTextSize(15f);
        timerBadge.setTypeface(Typeface.DEFAULT_BOLD);
        timerBadge.setPadding(28, 12, 28, 12);

        GradientDrawable timerBg = new GradientDrawable();
        timerBg.setShape(GradientDrawable.RECTANGLE);
        timerBg.setCornerRadius(40f);
        timerBg.setColor(Color.parseColor("#80121826"));
        timerBg.setStroke(2, Color.parseColor("#FFD54F"));
        timerBadge.setBackground(timerBg);
        timerBadge.setOnClickListener(v -> toggleUserPause());

        FrameLayout.LayoutParams timerLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        timerLp.gravity = Gravity.TOP | Gravity.END;
        timerLp.setMargins(28, 48, 28, 0);
        root.addView(timerBadge, timerLp);

        // 4. درمیانی VIP باکس
        LinearLayout centerBox = new LinearLayout(this);
        centerBox.setOrientation(LinearLayout.VERTICAL);
        centerBox.setGravity(Gravity.CENTER);

        TextView vipChip = new TextView(this);
        vipChip.setText("VIP EDITION");
        vipChip.setTextColor(Color.parseColor("#0A0D14"));
        vipChip.setTextSize(11f);
        vipChip.setTypeface(Typeface.DEFAULT_BOLD);
        vipChip.setPadding(20, 6, 20, 6);
        GradientDrawable chipBg = new GradientDrawable();
        chipBg.setShape(GradientDrawable.RECTANGLE);
        chipBg.setCornerRadius(24f);
        chipBg.setColor(Color.parseColor("#FFD54F"));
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
        logoBadge.setTextColor(Color.parseColor("#FFF8E1"));
        logoBadge.setTextSize(46f);
        logoBadge.setTypeface(Typeface.DEFAULT_BOLD);
        logoBadge.setGravity(Gravity.CENTER);

        GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setShape(GradientDrawable.OVAL);
        badgeBg.setColor(Color.parseColor("#1D4ED8"));
        badgeBg.setStroke(6, Color.parseColor("#FFD54F"));
        logoBadge.setBackground(badgeBg);
        logoHolder.addView(logoBadge, new FrameLayout.LayoutParams(216, 216, Gravity.CENTER));

        centerBox.addView(logoHolder, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView title = new TextView(this);
        title.setText("اے آئی موسیٰ");
        title.setTextColor(Color.parseColor("#FFD54F"));
        title.setTextSize(36f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setPadding(0, 20, 0, 8);
        title.setShadowLayer(18f, 0f, 0f, Color.parseColor("#FFB300"));
        setupGoldShimmer(title);
        centerBox.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("App Mousa • VIP AI");
        subtitle.setTextColor(Color.parseColor("#E6C25F"));
        subtitle.setTextSize(15f);
        subtitle.setTypeface(Typeface.DEFAULT_BOLD);
        centerBox.addView(subtitle);

        FrameLayout.LayoutParams centerLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        centerLp.gravity = Gravity.CENTER;
        root.addView(centerBox, centerLp);

        // 5. نیچے پروگریس بار، اسٹیٹس اور بلڈ ٹیگ
        LinearLayout bottomBox = new LinearLayout(this);
        bottomBox.setOrientation(LinearLayout.VERTICAL);
        bottomBox.setGravity(Gravity.CENTER);
        bottomBox.setPadding(64, 0, 64, 60);

        progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setMax(100);
        progressBar.setProgress(100);

        GradientDrawable track = new GradientDrawable();
        track.setCornerRadius(12f);
        track.setColor(Color.parseColor("#263042"));

        GradientDrawable fill = new GradientDrawable();
        fill.setCornerRadius(12f);
        fill.setColor(Color.parseColor("#FFD54F"));

        ClipDrawable clip = new ClipDrawable(fill, Gravity.START, ClipDrawable.HORIZONTAL);
        LayerDrawable layer = new LayerDrawable(new Drawable[]{track, clip});
        layer.setId(0, android.R.id.background);
        layer.setId(1, android.R.id.progress);
        progressBar.setProgressDrawable(layer);
        bottomBox.addView(progressBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 14));

        statusText = new TextView(this);
        statusText.setText("Initializing AI Engine...");
        statusText.setTextColor(Color.parseColor("#94A3B8"));
        statusText.setTextSize(12f);
        statusText.setPadding(0, 14, 0, 4);
        bottomBox.addView(statusText);

        TextView buildTag = new TextView(this);
        buildTag.setText("Build #23 • Main • Tap timer to pause");
        buildTag.setTextColor(Color.parseColor("#64748B"));
        buildTag.setTextSize(11f);
        bottomBox.addView(buildTag);

        FrameLayout.LayoutParams bottomLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bottomLp.gravity = Gravity.BOTTOM;
        root.addView(bottomBox, bottomLp);

        setContentView(root);
        triggerLightVibration(35L);

        pulseAnimator = ObjectAnimator.ofPropertyValuesHolder(
                centerBox,
                PropertyValuesHolder.ofFloat(View.SCALE_X, 0.94f, 1.05f),
                PropertyValuesHolder.ofFloat(View.SCALE_Y, 0.94f, 1.05f)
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
            triggerLightVibration(22L);
        } else {
            startCountdown(Math.max(500L, remainingMs));
            triggerLightVibration(22L);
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

                if (millisUntilFinished > 3300L) {
                    statusText.setText("Initializing AI Engine...");
                } else if (millisUntilFinished > 1600L) {
                    statusText.setText("Loading Voice & Keys...");
                } else {
                    statusText.setText("Almost Ready...");
                }
            }

            @Override
            public void onFinish() {
                remainingMs = 0L;
                timerBadge.setText("0s");
                progressBar.setProgress(0);
                statusText.setText("Opening App Mousa...");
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
                            Color.parseColor("#B8860B"),
                            Color.parseColor("#FFD54F"),
                            Color.parseColor("#FFF8DC"),
                            Color.parseColor("#FFD54F"),
                            Color.parseColor("#B8860B")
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
            Intent intent = new Intent(SplashActivity.this, AdminBackstageActivity.class);
            startActivity(intent);
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
            finish();
        };

        if (root != null) {
            root.animate().alpha(0f).setDuration(240L).withEndAction(launchAction).start();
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
            ringPaint.setColor(Color.parseColor("#44FFD54F"));
            canvas.drawCircle(cx, cy, outerR, ringPaint);

            ringPaint.setColor(Color.parseColor("#FFF3B0"));
            canvas.drawArc(cx - outerR, cy - outerR, cx + outerR, cy + outerR,
                    outerAngle, 100f, false, ringPaint);

            ringPaint.setStrokeWidth(3.5f);
            ringPaint.setColor(Color.parseColor("#6618FFFF"));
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
                Color.parseColor("#00E676"),
                Color.parseColor("#FFD600"),
                Color.parseColor("#2979FF"),
                Color.parseColor("#FF4081"),
                Color.parseColor("#FF9100"),
                Color.parseColor("#18FFFF")
        };

        private final Random random = new Random();
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ripplePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint meteorPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final List<Spark> sparks = new ArrayList<>();
        private final List<Star> stars = new ArrayList<>();
        private final List<Ripple> ripples = new ArrayList<>();
        private ShootingStar meteor;
        private int meteorCooldown = 45;
        private boolean running = true;

        SparkBackgroundView(Context context) {
            super(context);
            ripplePaint.setStyle(Paint.Style.STROKE);
            meteorPaint.setStrokeCap(Paint.Cap.ROUND);
            for (int i = 0; i < 48; i++) {
                sparks.add(new Spark(random, true));
            }
            for (int i = 0; i < 28; i++) {
                stars.add(new Star(random));
            }
        }

        void setRunning(boolean running) {
            this.running = running;
            if (running) {
                postInvalidateOnAnimation();
            }
        }

        void spawnBurst(float x, float y, int count) {
            ripples.add(new Ripple(x, y, 18f, Color.parseColor("#FFD54F")));
            ripples.add(new Ripple(x, y, 6f, Color.parseColor("#18FFFF")));

            for (int i = 0; i < count; i++) {
                Spark s = new Spark(random, false);
                double angle = random.nextDouble() * Math.PI * 2.0;
                float speed = 3.5f + random.nextFloat() * 8.5f;
                s.x = x;
                s.y = y;
                s.vx = (float) Math.cos(angle) * speed;
                s.vy = (float) Math.sin(angle) * speed;
                s.radius = 4f + random.nextFloat() * 8f;
                s.color = PALETTE[random.nextInt(PALETTE.length)];
                s.maxLife = 28 + random.nextInt(32);
                s.life = 0;
                s.alpha = 255;
                sparks.add(s);
            }
            if (sparks.size() > 130) {
                sparks.subList(0, sparks.size() - 130).clear();
            }
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;

            for (Star star : stars) {
                star.update(random);
                paint.setColor(Color.parseColor("#FFF8DC"));
                paint.setAlpha(star.alpha);
                canvas.drawCircle(star.x * w, star.y * h, star.radius, paint);
            }

            if (meteor == null) {
                meteorCooldown--;
                if (meteorCooldown <= 0) {
                    meteor = new ShootingStar(w, h, random);
                    meteorCooldown = 75 + random.nextInt(90);
                }
            } else {
                meteor.update();
                meteorPaint.setStrokeWidth(3.5f);
                meteorPaint.setColor(meteor.color);
                meteorPaint.setAlpha(meteor.alpha);
                canvas.drawLine(meteor.x, meteor.y,
                        meteor.x - meteor.dx * 7f, meteor.y - meteor.dy * 7f, meteorPaint);
                if (meteor.alpha <= 0 || meteor.x > w + 120 || meteor.y > h + 120) {
                    meteor = null;
                }
            }

            Iterator<Ripple> rIt = ripples.iterator();
            while (rIt.hasNext()) {
                Ripple r = rIt.next();
                r.update();
                if (r.alpha <= 0) {
                    rIt.remove();
                    continue;
                }
                ripplePaint.setStrokeWidth(3f);
                ripplePaint.setColor(r.color);
                ripplePaint.setAlpha(r.alpha);
                canvas.drawCircle(r.x, r.y, r.radius, ripplePaint);
            }

            for (Spark s : sparks) {
                s.update(w, h, random);
                paint.setColor(s.color);
                paint.setAlpha(s.alpha);
                canvas.drawCircle(s.x, s.y, s.radius, paint);
            }

            if (running) {
                postInvalidateOnAnimation();
            }
        }

        private static final class Ripple {
            final float x, y;
            float radius;
            int alpha = 210;
            final int color;

            Ripple(float x, float y, float startRadius, int color) {
                this.x = x;
                this.y = y;
                this.radius = startRadius;
                this.color = color;
            }

            void update() {
                radius += 6.5f;
                alpha -= 8;
            }
        }

        private static final class ShootingStar {
            float x, y;
            final float dx, dy;
            final int color;
            int alpha = 255;

            ShootingStar(int w, int h, Random rng) {
                x = rng.nextFloat() * w * 0.7f;
                y = rng.nextFloat() * h * 0.35f;
                float speed = 11f + rng.nextFloat() * 6f;
                dx = speed * 0.9f;
                dy = speed * 0.55f;
                color = rng.nextBoolean() ? Color.parseColor("#FFF3B0") : Color.parseColor("#18FFFF");
            }

            void update() {
                x += dx;
                y += dy;
                alpha -= 7;
            }
        }

        private static final class Star {
            final float x, y, radius;
            int alpha, delta;

            Star(Random rng) {
                x = rng.nextFloat();
                y = rng.nextFloat();
                radius = 1.5f + rng.nextFloat() * 2.5f;
                alpha = 40 + rng.nextInt(190);
                delta = rng.nextBoolean() ? 5 : -5;
            }

            void update(Random rng) {
                alpha += delta;
                if (alpha >= 230) {
                    alpha = 230;
                    delta = -(3 + rng.nextInt(6));
                } else if (alpha <= 35) {
                    alpha = 35;
                    delta = 3 + rng.nextInt(6);
                }
            }
        }

        private static final class Spark {
            float x, y, vx, vy, radius;
            int color, alpha, life, maxLife;

            Spark(Random rng, boolean randomStart) {
                reset(1080, 1920, rng, randomStart);
            }

            void reset(int w, int h, Random rng, boolean randomStart) {
                float cx = w / 2f;
                float cy = h / 2f;
                double angle = rng.nextDouble() * Math.PI * 2.0;
                float speed = 2.4f + rng.nextFloat() * 6.8f;

                if (randomStart) {
                    float dist = 40f + rng.nextFloat() * (Math.min(w, h) * 0.45f);
                    x = cx + (float) (Math.cos(angle) * dist);
                    y = cy + (float) (Math.sin(angle) * dist);
                } else {
                    x = cx + (float) (Math.cos(angle) * 28f);
                    y = cy + (float) (Math.sin(angle) * 28f);
                }

                vx = (float) Math.cos(angle) * speed;
                vy = (float) Math.sin(angle) * speed;
                radius = 4f + rng.nextFloat() * 9f;
                color = PALETTE[rng.nextInt(PALETTE.length)];
                maxLife = 35 + rng.nextInt(55);
                life = randomStart ? rng.nextInt(maxLife) : 0;
                alpha = 255;
            }

            void update(int w, int h, Random rng) {
                x += vx;
                y += vy;
                life++;
                float progress = (float) life / (float) maxLife;
                alpha = Math.max(0, (int) ((1f - progress) * 255f));

                if (life >= maxLife || x < -40 || x > w + 40 || y < -40 || y > h + 40) {
                    reset(w, h, rng, false);
                }
            }
        }
    }
}

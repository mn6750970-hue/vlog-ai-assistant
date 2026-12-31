package com.vlogai.assistant;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ComposeShader;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

public final class MusaOrbitBadgeHelper {

    public static final String WELCOME_TEXT = "Welcome to my app";

    private static final int MAROON_BG = Color.parseColor("#24070B");
    private static final int GOLD_STROKE = Color.parseColor("#E8C468");
    private static final int GOLD_BRIGHT = Color.parseColor("#FFE599");
    private static final int PURPLE_RAY = Color.parseColor("#C792FF");
    private static final int MINT_RAY = Color.parseColor("#A7F3C8");
    private static final int PINK_RAY = Color.parseColor("#FF85B3");

    private MusaOrbitBadgeHelper() {
    }

    public static View buildBrandOrbitBadge(Context context, String title, String subtitle) {
        FrameLayout wrapper = new FrameLayout(context);
        wrapper.setClipChildren(false);
        wrapper.setClipToPadding(false);
        wrapper.setPadding(dp(context, 4), dp(context, 4), dp(context, 4), dp(context, 4));

        // پس منظر کی شعاعیں اور ریڈیل گلو
        RaysBackdropView raysView = new RaysBackdropView(context);
        raysView.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));
        wrapper.addView(raysView);

        // مہرون + گولڈن پِل کنٹینر
        LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.HORIZONTAL);
        container.setGravity(Gravity.CENTER_VERTICAL);
        container.setPadding(dp(context, 12), dp(context, 7), dp(context, 14), dp(context, 7));

        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(context, 24));
        bg.setColor(MAROON_BG);
        bg.setStroke(dp(context, 2), GOLD_STROKE);
        container.setBackground(bg);

        // بائیں طرف چمکتا ستارہ
        TextView orbitStar = new TextView(context);
        orbitStar.setText("✦");
        orbitStar.setTextColor(GOLD_BRIGHT);
        orbitStar.setTextSize(16f);
        orbitStar.setGravity(Gravity.CENTER);
        orbitStar.setShadowLayer(12f, 0f, 0f, PINK_RAY);
        LinearLayout.LayoutParams starLp = new LinearLayout.LayoutParams(
                dp(context, 24), dp(context, 24));
        starLp.setMargins(0, 0, dp(context, 8), 0);
        orbitStar.setLayoutParams(starLp);
        container.addView(orbitStar);

        // ٹیکسٹ + شمر + اسپارکلز لیئر
        FrameLayout textStage = new FrameLayout(context);
        textStage.setClipChildren(false);
        textStage.setClipToPadding(false);
        textStage.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView titleView = new TextView(context);
        titleView.setTag("musa_brand_title");
        titleView.setText(WELCOME_TEXT);
        titleView.setGravity(Gravity.CENTER);
        titleView.setTextSize(15.5f);
        titleView.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD_ITALIC));
        titleView.setLetterSpacing(0.06f);
        titleView.setShadowLayer(8f, 0f, 2f, Color.parseColor("#4A0E19"));
        titleView.setSingleLine(true);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        textStage.addView(titleView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        SparkleOverlayView sparkles = new SparkleOverlayView(context);
        sparkles.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));
        textStage.addView(sparkles);

        container.addView(textStage);

        // دائیں طرف ہلکا سا آرائشی ایمبلم
        TextView rightSpark = new TextView(context);
        rightSpark.setText("✧");
        rightSpark.setTextColor(MINT_RAY);
        rightSpark.setTextSize(13f);
        rightSpark.setGravity(Gravity.CENTER);
        rightSpark.setShadowLayer(8f, 0f, 0f, PURPLE_RAY);
        LinearLayout.LayoutParams rightLp = new LinearLayout.LayoutParams(
                dp(context, 18), dp(context, 24));
        rightLp.setMargins(dp(context, 6), 0, 0, 0);
        rightSpark.setLayoutParams(rightLp);
        container.addView(rightSpark);

        wrapper.addView(container, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        // گریڈینٹ + شمر سویپ اینیمیشن
        titleView.post(() -> startShimmerGradient(titleView, orbitStar, rightSpark, bg, container));

        return wrapper;
    }

    private static void startShimmerGradient(TextView titleView,
                                             TextView leftStar,
                                             TextView rightStar,
                                             GradientDrawable pillBg,
                                             View container) {
        ValueAnimator shimmer = ValueAnimator.ofFloat(-0.6f, 1.6f);
        shimmer.setDuration(2600L);
        shimmer.setRepeatCount(ValueAnimator.INFINITE);
        shimmer.setInterpolator(new AccelerateDecelerateInterpolator());

        shimmer.addUpdateListener(anim -> {
            float progress = (float) anim.getAnimatedValue();
            float w = titleView.getPaint().measureText(WELCOME_TEXT);
            if (w <= 0f) w = Math.max(1f, titleView.getWidth());

            Shader baseGrad = new LinearGradient(
                    0f, 0f, w, 0f,
                    new int[]{PURPLE_RAY, MINT_RAY, PINK_RAY},
                    null,
                    Shader.TileMode.CLAMP
            );

            float sweepCenter = w * progress;
            float sweepRadius = Math.max(28f, w * 0.22f);
            Shader sweepGrad = new LinearGradient(
                    sweepCenter - sweepRadius, 0f,
                    sweepCenter + sweepRadius, 0f,
                    new int[]{
                            Color.TRANSPARENT,
                            Color.argb(190, 255, 248, 214),
                            Color.TRANSPARENT
                    },
                    null,
                    Shader.TileMode.CLAMP
            );

            titleView.getPaint().setShader(
                    new ComposeShader(baseGrad, sweepGrad, PorterDuff.Mode.SRC_OVER)
            );
            titleView.invalidate();

            float pulse = 0.72f + 0.28f * (float) Math.sin(progress * Math.PI);
            leftStar.setScaleX(pulse);
            leftStar.setScaleY(pulse);
            leftStar.setRotation(progress * 45f);
            rightStar.setAlpha(0.55f + 0.45f * (float) Math.cos(progress * Math.PI));

            int strokeAlpha = (int) (175 + 80 * Math.sin(progress * Math.PI));
            pillBg.setStroke(dp(container.getContext(), 2),
                    Color.argb(strokeAlpha, 232, 196, 104));
        });

        container.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View v) {
                if (!shimmer.isRunning()) shimmer.start();
            }

            @Override
            public void onViewDetachedFromWindow(View v) {
                shimmer.cancel();
            }
        });

        shimmer.start();
    }

    private static final class RaysBackdropView extends View {
        private final Paint rayPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF pillBounds = new RectF();
        private final ValueAnimator animator;
        private float phase = 0f;

        RaysBackdropView(Context context) {
            super(context);
            rayPaint.setStyle(Paint.Style.STROKE);
            rayPaint.setStrokeCap(Paint.Cap.ROUND);

            animator = ValueAnimator.ofFloat(0f, 1f);
            animator.setDuration(3600L);
            animator.setRepeatCount(ValueAnimator.INFINITE);
            animator.setInterpolator(new LinearInterpolator());
            animator.addUpdateListener(anim -> {
                phase = (float) anim.getAnimatedValue();
                invalidate();
            });
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            setLayerType(LAYER_TYPE_SOFTWARE, null);
            if (!animator.isRunning()) animator.start();
        }

        @Override
        protected void onDetachedFromWindow() {
            animator.cancel();
            super.onDetachedFromWindow();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth();
            float h = getHeight();
            if (w <= 0f || h <= 0f) return;

            float cx = w * 0.5f;
            float cy = h * 0.5f;
            float radius = Math.max(w, h) * 0.65f;

            RadialGradient glow = new RadialGradient(
                    cx, cy, radius,
                    new int[]{
                            Color.argb(125, 255, 196, 92),
                            Color.argb(80, 199, 146, 255),
                            Color.argb(0, 255, 133, 179)
                    },
                    new float[]{0f, 0.55f, 1f},
                    Shader.TileMode.CLAMP
            );
            glowPaint.setShader(glow);
            pillBounds.set(0f, 0f, w, h);
            canvas.drawRoundRect(pillBounds, h * 0.5f, h * 0.5f, glowPaint);

            int rayCount = 16;
            int[] rayColors = new int[]{
                    Color.argb(140, 255, 213, 107),
                    Color.argb(130, 199, 146, 255),
                    Color.argb(130, 167, 243, 200),
                    Color.argb(140, 255, 133, 179)
            };

            for (int i = 0; i < rayCount; i++) {
                double angle = (Math.PI * 2.0 * i / rayCount) + (phase * Math.PI * 2.0);
                float pulse = 0.65f + 0.35f * (float) Math.sin(phase * Math.PI * 2.0 + i);
                float innerR = Math.min(w, h) * 0.18f;
                float outerR = radius * (0.76f + 0.24f * pulse);

                float x1 = cx + (float) Math.cos(angle) * innerR;
                float y1 = cy + (float) Math.sin(angle) * innerR;
                float x2 = cx + (float) Math.cos(angle) * outerR;
                float y2 = cy + (float) Math.sin(angle) * outerR;

                rayPaint.setStrokeWidth(dp(getContext(), 1.4f + pulse * 1.8f));
                rayPaint.setColor(rayColors[i % rayColors.length]);
                canvas.drawLine(x1, y1, x2, y2, rayPaint);
            }
        }
    }

    private static final class SparkleOverlayView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final ValueAnimator animator;
        private float t = 0f;

        private static final float[][] POINTS = new float[][]{
                {0.12f, 0.28f}, {0.28f, 0.78f}, {0.46f, 0.22f},
                {0.64f, 0.76f}, {0.80f, 0.26f}, {0.92f, 0.68f}
        };

        SparkleOverlayView(Context context) {
            super(context);
            animator = ValueAnimator.ofFloat(0f, 1f);
            animator.setDuration(2200L);
            animator.setRepeatCount(ValueAnimator.INFINITE);
            animator.setInterpolator(new LinearInterpolator());
            animator.addUpdateListener(anim -> {
                t = (float) anim.getAnimatedValue();
                invalidate();
            });
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (!animator.isRunning()) animator.start();
        }

        @Override
        protected void onDetachedFromWindow() {
            animator.cancel();
            super.onDetachedFromWindow();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth();
            float h = getHeight();
            if (w <= 0f || h <= 0f) return;

            for (int i = 0; i < POINTS.length; i++) {
                float alphaWave = 0.5f + 0.5f * (float) Math.sin((t * Math.PI * 2.0) + i * 1.2f);
                int alpha = (int) (alphaWave * 190f);
                paint.setColor(i % 2 == 0
                        ? Color.argb(alpha, 255, 245, 200)
                        : Color.argb(alpha, 255, 160, 210));
                float r = dp(getContext(), 1.1f + alphaWave * 1.4f);
                canvas.drawCircle(w * POINTS[i][0], h * POINTS[i][1], r, paint);
            }
        }
    }

    private static int dp(Context context, float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}

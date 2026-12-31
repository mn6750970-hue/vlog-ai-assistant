package com.vlogai.assistant;

import android.animation.ValueAnimator;
import android.content.Context;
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
        final int pillHeight = dp(context, 34f);
        final int strokeWidthPx = Math.max(1, dp(context, 1.5f));

        FrameLayout wrapper = new FrameLayout(context) {
            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                int fixedHeightSpec = MeasureSpec.makeMeasureSpec(pillHeight, MeasureSpec.EXACTLY);
                super.onMeasure(widthMeasureSpec, fixedHeightSpec);
            }
        };
        wrapper.setClipChildren(true);
        wrapper.setClipToPadding(true);
        wrapper.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, pillHeight));

        RaysBackdropView raysView = new RaysBackdropView(context);
        raysView.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, pillHeight, Gravity.TOP));
        wrapper.addView(raysView);

        LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.HORIZONTAL);
        container.setGravity(Gravity.CENTER_VERTICAL);
        container.setPadding(dp(context, 10f), 0, dp(context, 12f), 0);

        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(pillHeight / 2f);
        bg.setColor(MAROON_BG);
        bg.setStroke(strokeWidthPx, GOLD_STROKE);
        container.setBackground(bg);

        TextView orbitStar = new TextView(context);
        orbitStar.setText("✦");
        orbitStar.setTextColor(GOLD_BRIGHT);
        orbitStar.setTextSize(12f);
        orbitStar.setGravity(Gravity.CENTER);
        orbitStar.setShadowLayer(6f, 0f, 0f, PINK_RAY);
        LinearLayout.LayoutParams starLp = new LinearLayout.LayoutParams(
                dp(context, 18f), pillHeight);
        starLp.setMargins(0, 0, dp(context, 4f), 0);
        orbitStar.setLayoutParams(starLp);
        container.addView(orbitStar);

        TextView titleView = new TextView(context);
        titleView.setTag("musa_brand_title");
        titleView.setText(WELCOME_TEXT);
        titleView.setTextColor(Color.WHITE);
        titleView.setGravity(Gravity.CENTER);
        titleView.setTextSize(12.5f);
        titleView.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD_ITALIC));
        titleView.setLetterSpacing(0.03f);
        titleView.setSingleLine(true);
        titleView.setMaxLines(1);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        titleView.setLayoutParams(new LinearLayout.LayoutParams(
                0, pillHeight, 1f));
        container.addView(titleView);

        wrapper.addView(container, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, pillHeight, Gravity.TOP));

        InnerRaysOverlayView innerRays = new InnerRaysOverlayView(context, pillHeight / 2f);
        innerRays.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, pillHeight, Gravity.TOP));
        wrapper.addView(innerRays);

        titleView.post(() -> attachTextShimmer(wrapper, titleView, orbitStar, bg, strokeWidthPx));

        return wrapper;
    }

    private static void attachTextShimmer(View owner,
                                          TextView titleView,
                                          TextView leftStar,
                                          GradientDrawable pillBg,
                                          int strokeWidthPx) {
        final Shader[] shaderRef = new Shader[1];
        final float[] lastWidth = new float[]{-1f};
        final Matrix matrix = new Matrix();

        ValueAnimator shimmer = ValueAnimator.ofFloat(-0.35f, 0.85f);
        shimmer.setDuration(2600L);
        shimmer.setRepeatCount(ValueAnimator.INFINITE);
        shimmer.setRepeatMode(ValueAnimator.REVERSE);
        shimmer.setInterpolator(new AccelerateDecelerateInterpolator());

        shimmer.addUpdateListener(anim -> {
            float progress = (float) anim.getAnimatedValue();
            float w = titleView.getWidth();
            if (w <= 0f) {
                w = titleView.getPaint().measureText(WELCOME_TEXT);
            }
            if (w <= 0f) return;

            if (shaderRef[0] == null || Math.abs(w - lastWidth[0]) > 2f) {
                lastWidth[0] = w;
                float gradSpan = w * 1.6f;
                shaderRef[0] = new LinearGradient(
                        0f, 0f, gradSpan, 0f,
                        new int[]{PURPLE_RAY, MINT_RAY, PINK_RAY, GOLD_BRIGHT, PURPLE_RAY},
                        new float[]{0f, 0.28f, 0.56f, 0.78f, 1f},
                        Shader.TileMode.CLAMP
                );
                titleView.getPaint().setShader(shaderRef[0]);
            }

            matrix.reset();
            matrix.setTranslate(w * progress, 0f);
            shaderRef[0].setLocalMatrix(matrix);
            titleView.invalidate();

            float pulse = 0.84f + 0.16f * (float) Math.sin(progress * Math.PI);
            leftStar.setScaleX(pulse);
            leftStar.setScaleY(pulse);

            int strokeAlpha = (int) (190 + 65 * Math.sin(progress * Math.PI));
            pillBg.setStroke(strokeWidthPx, Color.argb(strokeAlpha, 232, 196, 104));
        });

        owner.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View v) {
                if (!shimmer.isRunning()) shimmer.start();
            }

            @Override
            public void onViewDetachedFromWindow(View v) {
                shimmer.cancel();
            }
        });

        if (owner.isAttachedToWindow() && !shimmer.isRunning()) {
            shimmer.start();
        }
    }

    private static final class RaysBackdropView extends View {
        private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF pillBounds = new RectF();
        private final Matrix glowMatrix = new Matrix();
        private final ValueAnimator animator;
        private RadialGradient cachedGlow;
        private float cachedW = -1f;
        private float cachedH = -1f;
        private float phase = 0f;

        RaysBackdropView(Context context) {
            super(context);
            setClickable(false);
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
            float baseRadius = h * 0.85f;

            if (cachedGlow == null || Math.abs(w - cachedW) > 1f || Math.abs(h - cachedH) > 1f) {
                cachedW = w;
                cachedH = h;
                cachedGlow = new RadialGradient(
                        cx, cy, baseRadius,
                        new int[]{
                                Color.argb(100, 255, 196, 92),
                                Color.argb(50, 199, 146, 255),
                                Color.argb(0, 255, 133, 179)
                        },
                        new float[]{0f, 0.55f, 1f},
                        Shader.TileMode.CLAMP
                );
            }

            float scale = 0.88f + 0.16f * (float) Math.sin(phase * Math.PI * 2.0);
            glowMatrix.reset();
            glowMatrix.setScale(scale, scale, cx, cy);
            cachedGlow.setLocalMatrix(glowMatrix);

            glowPaint.setShader(cachedGlow);
            pillBounds.set(0f, 0f, w, h);
            canvas.drawRoundRect(pillBounds, h * 0.5f, h * 0.5f, glowPaint);
        }
    }

    private static final class InnerRaysOverlayView extends View {
        private final Paint rayPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path clipPath = new Path();
        private final RectF clipRect = new RectF();
        private final float radius;
        private final ValueAnimator animator;
        private float phase = 0f;

        InnerRaysOverlayView(Context context, float radius) {
            super(context);
            this.radius = radius;
            setClickable(false);
            rayPaint.setStyle(Paint.Style.STROKE);
            rayPaint.setStrokeCap(Paint.Cap.ROUND);

            animator = ValueAnimator.ofFloat(0f, 1f);
            animator.setDuration(3200L);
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

            float inset = dp(getContext(), 1.5f);
            clipRect.set(inset, inset, w - inset, h - inset);
            clipPath.reset();
            float corner = Math.max(0f, radius - inset);
            clipPath.addRoundRect(clipRect, corner, corner, Path.Direction.CW);

            int save = canvas.save();
            canvas.clipPath(clipPath);

            float cx = w * 0.5f;
            float cy = h * 0.5f;
            int rayCount = 10;
            int[] rayColors = new int[]{
                    Color.argb(55, 255, 213, 107),
                    Color.argb(48, 199, 146, 255),
                    Color.argb(48, 167, 243, 200),
                    Color.argb(55, 255, 133, 179)
            };

            for (int i = 0; i < rayCount; i++) {
                double angle = (Math.PI * 2.0 * i / rayCount) + (phase * Math.PI * 2.0);
                float pulse = 0.6f + 0.4f * (float) Math.sin(phase * Math.PI * 2.0 + i);
                float innerR = h * 0.08f;
                float outerR = radius * (0.85f * pulse);

                float x1 = cx + (float) Math.cos(angle) * innerR;
                float y1 = cy + (float) Math.sin(angle) * innerR;
                float x2 = cx + (float) Math.cos(angle) * outerR;
                float y2 = cy + (float) Math.sin(angle) * outerR;

                rayPaint.setStrokeWidth(dp(getContext(), 0.9f));
                rayPaint.setColor(rayColors[i % rayColors.length]);
                canvas.drawLine(x1, y1, x2, y2, rayPaint);
            }

            canvas.restoreToCount(save);
        }
    }

    private static int dp(Context context, float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}

package com.vlogai.assistant;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.SweepGradient;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.animation.Animation;
import android.view.animation.LinearInterpolator;
import android.view.animation.RotateAnimation;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

public final class MusaOrbitBadgeHelper {

    private MusaOrbitBadgeHelper() {
    }

    public static View buildBrandOrbitBadge(Context context, String brandText, int sizeDp) {
        int safeSizeDp = Math.max(28, sizeDp);
        int sizePx = dp(context, safeSizeDp);
        String safeBrand = TextUtils.isEmpty(brandText) ? "App Musa" : brandText.trim();

        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout stack = new LinearLayout(context);
        stack.setOrientation(LinearLayout.VERTICAL);
        stack.setGravity(Gravity.CENTER);

        TextView welcomeTop = new TextView(context);
        welcomeTop.setText("मूसा ऐप रूम में वेलकम");
        welcomeTop.setTextColor(Color.parseColor("#3B2504"));
        welcomeTop.setTextSize(9.5f);
        welcomeTop.setTypeface(Typeface.DEFAULT_BOLD);
        welcomeTop.setMaxLines(1);
        welcomeTop.setEllipsize(TextUtils.TruncateAt.END);
        welcomeTop.setGravity(Gravity.CENTER);
        welcomeTop.setPadding(0, 0, 0, dp(context, 2));
        stack.addView(welcomeTop);

        FrameLayout badgeContainer = new FrameLayout(context);
        badgeContainer.setLayoutParams(new LinearLayout.LayoutParams(sizePx, sizePx));

        GoldenRingView ringView = new GoldenRingView(context, dp(context, 3f));
        ringView.setLayoutParams(new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
        ));
        badgeContainer.addView(ringView);

        TextView innerLogo = new TextView(context);
        innerLogo.setText("M");
        innerLogo.setTextColor(Color.parseColor("#FFD54F"));
        innerLogo.setTextSize(safeSizeDp * 0.34f);
        innerLogo.setTypeface(Typeface.DEFAULT_BOLD);
        innerLogo.setGravity(Gravity.CENTER);

        int inset = Math.min(dp(context, 5), sizePx / 5);
        FrameLayout.LayoutParams logoLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
        );
        logoLp.setMargins(inset, inset, inset, inset);
        innerLogo.setLayoutParams(logoLp);

        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(Color.parseColor("#0F172A"));
        innerLogo.setBackground(circle);
        badgeContainer.addView(innerLogo);

        stack.addView(badgeContainer);
        row.addView(stack);

        TextView title = new TextView(context);
        title.setTag("musa_brand_title");
        title.setText(safeBrand + " ▾");
        title.setTextColor(Color.parseColor("#1E1603"));
        title.setTextSize(15f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setMaxLines(1);
        title.setEllipsize(TextUtils.TruncateAt.END);
        title.setPadding(dp(context, 8), dp(context, 10), 0, 0);
        row.addView(title);

        ringView.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View v) {
                startOrbitAnimation(v);
            }

            @Override
            public void onViewDetachedFromWindow(View v) {
                v.clearAnimation();
            }
        });

        startOrbitAnimation(ringView);
        return row;
    }

    public static void startOrbitAnimation(View ringView) {
        if (ringView == null) return;
        ringView.clearAnimation();
        RotateAnimation rotate = new RotateAnimation(
                0f, 360f,
                Animation.RELATIVE_TO_SELF, 0.5f,
                Animation.RELATIVE_TO_SELF, 0.5f
        );
        rotate.setDuration(2600L);
        rotate.setRepeatCount(Animation.INFINITE);
        rotate.setInterpolator(new LinearInterpolator());
        ringView.startAnimation(rotate);
    }

    private static final class GoldenRingView extends View {
        private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF bounds = new RectF();
        private final float strokeWidth;
        private boolean shaderReady = false;

        GoldenRingView(Context context, float strokeWidth) {
            super(context);
            this.strokeWidth = Math.max(1f, strokeWidth);
            ringPaint.setStyle(Paint.Style.STROKE);
            ringPaint.setStrokeWidth(this.strokeWidth);
            ringPaint.setStrokeCap(Paint.Cap.ROUND);
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            if (w <= 0 || h <= 0) {
                shaderReady = false;
                return;
            }
            float pad = strokeWidth / 2f + 1f;
            bounds.set(pad, pad, w - pad, h - pad);

            int[] colors = new int[]{
                    Color.parseColor("#FFF3B0"),
                    Color.parseColor("#FFD54F"),
                    Color.parseColor("#D4AF37"),
                    Color.parseColor("#8A6116"),
                    Color.parseColor("#FFD54F")
            };
            ringPaint.setShader(new SweepGradient(w / 2f, h / 2f, colors, null));
            shaderReady = true;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            if (!shaderReady) return;
            canvas.drawArc(bounds, 0f, 360f, false, ringPaint);
        }
    }

    private static int dp(Context context, float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}

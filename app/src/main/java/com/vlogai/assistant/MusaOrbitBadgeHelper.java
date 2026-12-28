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
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

public final class MusaOrbitBadgeHelper {

    private MusaOrbitBadgeHelper() {
    }

    public static View buildBrandOrbitBadge(Context context, String title, String subtitle) {
        final float density = context.getResources().getDisplayMetrics().density;

        LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.HORIZONTAL);
        container.setGravity(Gravity.CENTER_VERTICAL);

        int badgeSize = Math.round(42f * density);
        FrameLayout badgeFrame = new FrameLayout(context);
        LinearLayout.LayoutParams badgeParams = new LinearLayout.LayoutParams(badgeSize, badgeSize);
        badgeParams.rightMargin = Math.round(10f * density);
        badgeFrame.setLayoutParams(badgeParams);

        View orbitRing = new View(context) {
            private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final RectF oval = new RectF();

            @Override
            protected void onDraw(Canvas canvas) {
                super.onDraw(canvas);
                float pad = 2.5f * density;
                oval.set(pad, pad, getWidth() - pad, getHeight() - pad);

                int[] colors = new int[]{
                        Color.parseColor("#FFF2A6"),
                        Color.parseColor("#D4AF37"),
                        Color.parseColor("#6E4B07"),
                        Color.parseColor("#F7D768"),
                        Color.parseColor("#FFF2A6")
                };
                SweepGradient sweep = new SweepGradient(
                        getWidth() / 2f,
                        getHeight() / 2f,
                        colors,
                        null
                );
                ringPaint.setStyle(Paint.Style.STROKE);
                ringPaint.setStrokeWidth(2.4f * density);
                ringPaint.setShader(sweep);
                canvas.drawOval(oval, ringPaint);
            }
        };
        orbitRing.setLayoutParams(new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
        ));

        RotateAnimation rotate = new RotateAnimation(
                0f, 360f,
                Animation.RELATIVE_TO_SELF, 0.5f,
                Animation.RELATIVE_TO_SELF, 0.5f
        );
        rotate.setDuration(4200L);
        rotate.setRepeatCount(Animation.INFINITE);
        rotate.setInterpolator(new LinearInterpolator());
        orbitRing.startAnimation(rotate);

        int innerSize = Math.round(34f * density);
        FrameLayout coreDisc = new FrameLayout(context);
        FrameLayout.LayoutParams coreParams = new FrameLayout.LayoutParams(
                innerSize,
                innerSize,
                Gravity.CENTER
        );
        coreDisc.setLayoutParams(coreParams);

        GradientDrawable discBg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{
                        Color.parseColor("#2A1F08"),
                        Color.parseColor("#141006")
                }
        );
        discBg.setShape(GradientDrawable.OVAL);
        discBg.setStroke(Math.round(1.2f * density), Color.parseColor("#E6C35C"));
        coreDisc.setBackground(discBg);

        TextView letterView = new TextView(context);
        letterView.setText("M");
        letterView.setTextColor(Color.parseColor("#FFE48F"));
        letterView.setTextSize(16f);
        letterView.setTypeface(Typeface.DEFAULT_BOLD);
        letterView.setGravity(Gravity.CENTER);
        coreDisc.addView(letterView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
        ));

        ImageView sparkDot = new ImageView(context);
        int dotSize = Math.round(6f * density);
        GradientDrawable dotBg = new GradientDrawable();
        dotBg.setShape(GradientDrawable.OVAL);
        dotBg.setColor(Color.parseColor("#FFF4B8"));
        sparkDot.setBackground(dotBg);
        FrameLayout.LayoutParams dotParams = new FrameLayout.LayoutParams(
                dotSize,
                dotSize,
                Gravity.TOP | Gravity.END
        );
        dotParams.topMargin = Math.round(1f * density);
        dotParams.rightMargin = Math.round(3f * density);
        sparkDot.setLayoutParams(dotParams);

        badgeFrame.addView(orbitRing);
        badgeFrame.addView(coreDisc);
        badgeFrame.addView(sparkDot);

        LinearLayout textCol = new LinearLayout(context);
        textCol.setOrientation(LinearLayout.VERTICAL);
        textCol.setGravity(Gravity.CENTER_VERTICAL);

        TextView titleView = new TextView(context);
        titleView.setText(TextUtils.isEmpty(title) ? "Musa" : title);
        titleView.setTextColor(Color.parseColor("#FFF1B8"));
        titleView.setTextSize(16f);
        titleView.setTypeface(Typeface.DEFAULT_BOLD);
        titleView.setSingleLine(true);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        textCol.addView(titleView);

        if (!TextUtils.isEmpty(subtitle)) {
            TextView subView = new TextView(context);
            subView.setText(subtitle);
            subView.setTextColor(Color.parseColor("#EBD28A"));
            subView.setTextSize(11f);
            subView.setSingleLine(true);
            subView.setEllipsize(TextUtils.TruncateAt.END);
            textCol.addView(subView);
        }

        container.addView(badgeFrame);
        container.addView(textCol);
        return container;
    }
}

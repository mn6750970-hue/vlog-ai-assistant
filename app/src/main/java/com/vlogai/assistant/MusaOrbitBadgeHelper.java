package com.vlogai.assistant;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

public final class TopBarSettingsHelper {

    public interface Callback {
        void onOpenSettings();
        void onOpenAdminBackstage();
    }

    private TopBarSettingsHelper() {
    }

    public static View createTopBar(Activity activity, Callback callback) {
        Context context = activity;
        float d = context.getResources().getDisplayMetrics().density;

        LinearLayout bar = new LinearLayout(context);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(
                Math.round(14f * d),
                Math.round(10f * d),
                Math.round(14f * d),
                Math.round(10f * d)
        );

        GradientDrawable barBg = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{
                        Color.parseColor("#CC161106"),
                        Color.parseColor("#00161106")
                }
        );
        bar.setBackground(barBg);

        View brandBadge = MusaOrbitBadgeHelper.buildBrandOrbitBadge(
                context,
                "Musa",
                "Voice & AI Room"
        );
        LinearLayout.LayoutParams badgeParams = new LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.WRAP_CONTENT,
                1f
        );
        brandBadge.setLayoutParams(badgeParams);
        bar.addView(brandBadge);

        TextView adminBtn = createPillButton(context, "Admin", d);
        adminBtn.setOnClickListener(v -> {
            if (callback != null) {
                callback.onOpenAdminBackstage();
            }
        });
        bar.addView(adminBtn);

        FrameLayout spacer = new FrameLayout(context);
        spacer.setLayoutParams(new LinearLayout.LayoutParams(Math.round(8f * d), 1));
        bar.addView(spacer);

        TextView settingsBtn = createPillButton(context, "Settings", d);
        settingsBtn.setOnClickListener(v -> {
            if (callback != null) {
                callback.onOpenSettings();
            }
        });
        bar.addView(settingsBtn);

        return bar;
    }

    private static TextView createPillButton(Context context, String label, float d) {
        TextView btn = new TextView(context);
        btn.setText(label);
        btn.setTextColor(Color.parseColor("#FFF0B3"));
        btn.setTextSize(12f);
        btn.setGravity(Gravity.CENTER);
        btn.setPadding(
                Math.round(12f * d),
                Math.round(6f * d),
                Math.round(12f * d),
                Math.round(6f * d)
        );

        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(999f * d);
        bg.setColor(Color.parseColor("#33FFE082"));
        bg.setStroke(Math.max(1, Math.round(1f * d)), Color.parseColor("#99E6C35C"));
        btn.setBackground(bg);
        return btn;
    }
}

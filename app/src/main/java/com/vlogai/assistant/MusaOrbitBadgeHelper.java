package com.vlogai.assistant;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

public final class MusaOrbitBadgeHelper {

    private MusaOrbitBadgeHelper() {
    }

    public static View buildBrandOrbitBadge(Context context, String title, String subtitle) {
        LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.HORIZONTAL);
        container.setGravity(Gravity.CENTER_VERTICAL);
        container.setPadding(dp(context, 10), dp(context, 6), dp(context, 12), dp(context, 6));

        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(context, 20));
        bg.setColor(Color.parseColor("#0F172A"));
        bg.setStroke(dp(context, 1), Color.parseColor("#334155"));
        container.setBackground(bg);

        TextView orbitDot = new TextView(context);
        orbitDot.setText("◎");
        orbitDot.setTextColor(Color.parseColor("#FFD54F"));
        orbitDot.setTextSize(15f);
        orbitDot.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(
                dp(context, 24), dp(context, 24));
        dotLp.setMargins(0, 0, dp(context, 8), 0);
        orbitDot.setLayoutParams(dotLp);
        container.addView(orbitDot);

        LinearLayout textCol = new LinearLayout(context);
        textCol.setOrientation(LinearLayout.VERTICAL);
        textCol.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView titleView = new TextView(context);
        titleView.setTag("musa_brand_title");
        titleView.setText(title);
        titleView.setTextColor(Color.parseColor("#FFFFFF"));
        titleView.setTextSize(14f);
        titleView.setTypeface(Typeface.DEFAULT_BOLD);
        titleView.setSingleLine(true);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        textCol.addView(titleView);

        if (!TextUtils.isEmpty(subtitle)) {
            TextView subView = new TextView(context);
            subView.setText(subtitle);
            subView.setTextColor(Color.parseColor("#94A3B8"));
            subView.setTextSize(11f);
            subView.setSingleLine(true);
            subView.setEllipsize(TextUtils.TruncateAt.END);
            textCol.addView(subView);
        }

        container.addView(textCol);
        return container;
    }

    private static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}

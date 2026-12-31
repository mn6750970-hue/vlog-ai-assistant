package com.vlogai.assistant;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import com.google.android.material.bottomsheet.BottomSheetDialog;

public final class TopBarSettingsHelper {

    public static final String PREFS_NAME = "app_mousa_prefs";
    public static final String KEY_GEMINI_1 = "gemini_key_1";
    public static final String KEY_GEMINI_2 = "gemini_key_2";
    public static final String KEY_GEMINI_3 = "gemini_key_3";
    public static final String KEY_GEMINI_4 = "gemini_key_4";
    public static final String KEY_PROXY_URL = "proxy_url";
    public static final String KEY_AUTO_LOG = "auto_log_enabled";
    public static final String KEY_TTS_ENABLED = "tts_enabled";
    public static final String KEY_MODE = "active_mode";

    public static final String WELCOME_PILL_TEXT = "Welcome to my app";

    public interface TopBarListener {
        void onMenuClicked();
        void onNewChatClicked();
        void onModeChanged(String mode);
        void onSettingsSaved();
        void onOpenSection(String sectionKey);
    }

    private TopBarSettingsHelper() {
    }

    public static LinearLayout buildTopBar(Activity activity,
                                           String titleText,
                                           View extraRightView,
                                           TopBarListener listener) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(activity, 12), dp(activity, 8), dp(activity, 12), dp(activity, 8));

        TextView menuBtn = makeCircleButton(activity, "=");
        menuBtn.setOnClickListener(v -> {
            if (listener != null) listener.onMenuClicked();
        });
        row.addView(menuBtn);

        SharedPreferences prefs = activity.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);

        View brandBadge = MusaOrbitBadgeHelper.buildBrandOrbitBadge(
                activity,
                WELCOME_PILL_TEXT,
                ""
        );
        brandBadge.setTag("musa_brand_badge");
        applyWelcomeStyleToBadge(activity, brandBadge, WELCOME_PILL_TEXT);

        LinearLayout.LayoutParams brandLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        brandLp.setMargins(dp(activity, 8), 0, dp(activity, 8), 0);
        brandBadge.setLayoutParams(brandLp);

        brandBadge.setOnClickListener(v -> {
            String current = prefs.getString(KEY_MODE, "Auto");
            String nextMode = "Auto".equals(current)
                    ? "Voice Pro"
                    : ("Voice Pro".equals(current) ? "Studio" : "Auto");
            prefs.edit().putString(KEY_MODE, nextMode).apply();

            applyWelcomeStyleToBadge(activity, brandBadge, WELCOME_PILL_TEXT);
            if (listener != null) listener.onModeChanged(nextMode);
            Toast.makeText(activity, "Mode: " + nextMode, Toast.LENGTH_SHORT).show();
        });
        row.addView(brandBadge);

        LinearLayout rightPill = new LinearLayout(activity);
        rightPill.setOrientation(LinearLayout.HORIZONTAL);
        rightPill.setGravity(Gravity.CENTER_VERTICAL);
        rightPill.setPadding(dp(activity, 4), dp(activity, 3), dp(activity, 4), dp(activity, 3));
        GradientDrawable pillBg = new GradientDrawable();
        pillBg.setCornerRadius(dp(activity, 24));
        pillBg.setColor(Color.parseColor("#FFFFFF"));
        pillBg.setStroke(dp(activity, 1), Color.parseColor("#E2E8F0"));
        rightPill.setBackground(pillBg);

        TextView editBtn = new TextView(activity);
        editBtn.setText("✎");
        editBtn.setTextColor(Color.parseColor("#0F172A"));
        editBtn.setTextSize(17f);
        editBtn.setGravity(Gravity.CENTER);
        editBtn.setLayoutParams(new LinearLayout.LayoutParams(dp(activity, 36), dp(activity, 36)));
        editBtn.setOnClickListener(v -> {
            if (listener != null) listener.onNewChatClicked();
        });
        rightPill.addView(editBtn);

        TextView moreBtn = new TextView(activity);
        moreBtn.setText("•••");
        moreBtn.setTextColor(Color.parseColor("#0F172A"));
        moreBtn.setTextSize(13f);
        moreBtn.setTypeface(Typeface.DEFAULT_BOLD);
        moreBtn.setGravity(Gravity.CENTER);
        moreBtn.setLayoutParams(new LinearLayout.LayoutParams(dp(activity, 40), dp(activity, 36)));
        moreBtn.setOnClickListener(v -> showSettingsSheet(activity, listener));
        rightPill.addView(moreBtn);

        row.addView(rightPill);

        if (extraRightView != null) {
            row.addView(extraRightView);
        }

        return row;
    }

    private static void applyWelcomeStyleToBadge(Activity activity, View badge, String welcomeText) {
        if (badge == null) return;

        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(activity, 24));
        bg.setColor(Color.parseColor("#24070B"));
        bg.setStroke(dp(activity, 2), Color.parseColor("#E8C468"));
        badge.setBackground(bg);

        TextView titleTv = findBrandTitleView(badge);
        if (titleTv != null) {
            titleTv.setText(welcomeText);
            titleTv.setGravity(Gravity.CENTER);
            titleTv.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD_ITALIC));
            titleTv.setLetterSpacing(0.06f);
            titleTv.setShadowLayer(6f, 0f, 2f, Color.parseColor("#000000"));
            titleTv.setSingleLine(true);
            titleTv.setEllipsize(TextUtils.TruncateAt.END);

            titleTv.post(() -> {
                float width = titleTv.getPaint().measureText(welcomeText);
                if (width <= 0f) width = Math.max(1f, titleTv.getWidth());
                Shader shader = new LinearGradient(
                        0f, 0f, width, 0f,
                        new int[]{
                                Color.parseColor("#B57BFF"),
                                Color.parseColor("#9CF6BE"),
                                Color.parseColor("#FF77A8")
                        },
                        null,
                        Shader.TileMode.CLAMP
                );
                titleTv.getPaint().setShader(shader);
                titleTv.invalidate();
            });
        }

        View subView = badge.findViewWithTag("musa_brand_subtitle");
        if (subView != null) {
            subView.setVisibility(View.GONE);
        }
    }

    private static TextView findBrandTitleView(View root) {
        if (root == null) return null;
        View tagged = root.findViewWithTag("musa_brand_title");
        if (tagged instanceof TextView) {
            return (TextView) tagged;
        }
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView found = findBrandTitleView(group.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }

    private static TextView makeCircleButton(Activity activity, String label) {
        TextView btn = new TextView(activity);
        btn.setText(label);
        btn.setTextColor(Color.parseColor("#0F172A"));
        btn.setTextSize(19f);
        btn.setTypeface(Typeface.DEFAULT_BOLD);
        btn.setGravity(Gravity.CENTER);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(Color.parseColor("#FFFFFF"));
        bg.setStroke(dp(activity, 1), Color.parseColor("#E2E8F0"));
        btn.setBackground(bg);
        btn.setLayoutParams(new LinearLayout.LayoutParams(dp(activity, 42), dp(activity, 42)));
        return btn;
    }

    public static void showSettingsSheet(Activity activity, TopBarListener listener) {
        SharedPreferences prefs = activity.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        BottomSheetDialog dialog = new BottomSheetDialog(activity);

        ScrollView scroll = new ScrollView(activity);
        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(activity, 20), dp(activity, 18), dp(activity, 20), dp(activity, 28));
        box.setBackgroundColor(Color.parseColor("#0F172A"));

        TextView heading = new TextView(activity);
        heading.setText("App Musa Settings");
        heading.setTextColor(Color.parseColor("#FFD54F"));
        heading.setTextSize(20f);
        heading.setTypeface(Typeface.DEFAULT_BOLD);
        box.addView(heading);

        TextView subHeading = new TextView(activity);
        subHeading.setText("API keys, proxy, voice TTS & workspace shortcuts");
        subHeading.setTextColor(Color.parseColor("#94A3B8"));
        subHeading.setTextSize(13f);
        subHeading.setPadding(0, dp(activity, 4), 0, dp(activity, 14));
        box.addView(subHeading);

        EditText key1 = addLabeledInput(activity, box,
                "Gemini API Key #1", "Primary model key for main answers",
                prefs.getString(KEY_GEMINI_1, ""));
        EditText key2 = addLabeledInput(activity, box,
                "Gemini API Key #2", "First fallback key on rate limit",
                prefs.getString(KEY_GEMINI_2, ""));
        EditText key3 = addLabeledInput(activity, box,
                "Gemini API Key #3", "Secondary backup key for rotation",
                prefs.getString(KEY_GEMINI_3, ""));
        EditText key4 = addLabeledInput(activity, box,
                "Gemini API Key #4", "Reserve key for uninterrupted sessions",
                prefs.getString(KEY_GEMINI_4, ""));

        EditText proxyInput = addLabeledInput(activity, box,
                "Proxy / Endpoint URL", "Optional custom API gateway or reverse proxy",
                prefs.getString(KEY_PROXY_URL, ""));

        Switch autoLogSwitch = addLabeledSwitch(activity, box,
                "Auto-Log", "Save prompts, replies & attachments automatically",
                prefs.getBoolean(KEY_AUTO_LOG, true));

        Switch ttsSwitch = addLabeledSwitch(activity, box,
                "Auto Voice (TTS)", "Read App Musa replies aloud automatically",
                prefs.getBoolean(KEY_TTS_ENABLED, true));

        addSectionButton(activity, box, "Library & Notebooks",
                "Samples, saved notes & JSONL dataset exports", () -> {
                    dialog.dismiss();
                    if (listener != null) listener.onOpenSection("library");
                });
        addSectionButton(activity, box, "Sync & Audit Log",
                "Backend sync status & activity history", () -> {
                    dialog.dismiss();
                    if (listener != null) listener.onOpenSection("audit_log");
                });
        addSectionButton(activity, box, "Profile & Custom Prompt",
                "Persona rules, voice tone & system prompt", () -> {
                    dialog.dismiss();
                    if (listener != null) listener.onOpenSection("profile");
                });

        Button saveBtn = new Button(activity);
        saveBtn.setText("Save Settings");
        saveBtn.setTextColor(Color.parseColor("#0F172A"));
        saveBtn.setTypeface(Typeface.DEFAULT_BOLD);
        GradientDrawable saveBg = new GradientDrawable();
        saveBg.setCornerRadius(dp(activity, 16));
        saveBg.setColor(Color.parseColor("#FFD54F"));
        saveBtn.setBackground(saveBg);
        LinearLayout.LayoutParams saveLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        saveLp.setMargins(0, dp(activity, 20), 0, 0);
        saveBtn.setLayoutParams(saveLp);

        saveBtn.setOnClickListener(v -> {
            prefs.edit()
                    .putString(KEY_GEMINI_1, key1.getText().toString().trim())
                    .putString(KEY_GEMINI_2, key2.getText().toString().trim())
                    .putString(KEY_GEMINI_3, key3.getText().toString().trim())
                    .putString(KEY_GEMINI_4, key4.getText().toString().trim())
                    .putString(KEY_PROXY_URL, proxyInput.getText().toString().trim())
                    .putBoolean(KEY_AUTO_LOG, autoLogSwitch.isChecked())
                    .putBoolean(KEY_TTS_ENABLED, ttsSwitch.isChecked())
                    .apply();
            Toast.makeText(activity, "App Musa settings saved", Toast.LENGTH_SHORT).show();
            if (listener != null) listener.onSettingsSaved();
            dialog.dismiss();
        });
        box.addView(saveBtn);

        scroll.addView(box);
        dialog.setContentView(scroll);
        dialog.show();
    }

    private static EditText addLabeledInput(Activity activity, LinearLayout parent,
                                          String label, String desc, String initial) {
        TextView lbl = new TextView(activity);
        lbl.setText(label);
        lbl.setTextColor(Color.parseColor("#F8FAFC"));
        lbl.setTextSize(14f);
        lbl.setTypeface(Typeface.DEFAULT_BOLD);
        lbl.setPadding(0, dp(activity, 10), 0, dp(activity, 2));
        parent.addView(lbl);

        TextView sub = new TextView(activity);
        sub.setText(desc);
        sub.setTextColor(Color.parseColor("#94A3B8"));
        sub.setTextSize(12f);
        sub.setPadding(0, 0, 0, dp(activity, 4));
        parent.addView(sub);

        EditText input = new EditText(activity);
        input.setText(initial);
        input.setHint(TextUtils.isEmpty(initial) ? "Enter " + label : null);
        input.setHintTextColor(Color.parseColor("#64748B"));
        input.setTextColor(Color.parseColor("#FFFFFF"));
        input.setTextSize(14f);
        input.setSingleLine(true);
        input.setPadding(dp(activity, 14), dp(activity, 11), dp(activity, 14), dp(activity, 11));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(activity, 12));
        bg.setColor(Color.parseColor("#1E293B"));
        bg.setStroke(dp(activity, 1), Color.parseColor("#334155"));
        input.setBackground(bg);
        parent.addView(input);
        return input;
    }

    private static Switch addLabeledSwitch(Activity activity, LinearLayout parent,
                                           String label, String desc, boolean checked) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(activity, 12), 0, dp(activity, 4));

        LinearLayout textCol = new LinearLayout(activity);
        textCol.setOrientation(LinearLayout.VERTICAL);
        textCol.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView lbl = new TextView(activity);
        lbl.setText(label);
        lbl.setTextColor(Color.parseColor("#F8FAFC"));
        lbl.setTextSize(14f);
        lbl.setTypeface(Typeface.DEFAULT_BOLD);
        textCol.addView(lbl);

        TextView sub = new TextView(activity);
        sub.setText(desc);
        sub.setTextColor(Color.parseColor("#94A3B8"));
        sub.setTextSize(12f);
        textCol.addView(sub);

        row.addView(textCol);

        Switch sw = new Switch(activity);
        sw.setChecked(checked);
        row.addView(sw);

        parent.addView(row);
        return sw;
    }

    private static void addSectionButton(Activity activity, LinearLayout parent,
                                         String title, String desc, Runnable onClick) {
        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(activity, 14), dp(activity, 12), dp(activity, 14), dp(activity, 12));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(activity, 12));
        bg.setColor(Color.parseColor("#1E293B"));
        card.setBackground(bg);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(activity, 10), 0, 0);
        card.setLayoutParams(lp);

        TextView t = new TextView(activity);
        t.setText(title);
        t.setTextColor(Color.parseColor("#FFD54F"));
        t.setTextSize(15f);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        card.addView(t);

        TextView d = new TextView(activity);
        d.setText(desc);
        d.setTextColor(Color.parseColor("#94A3B8"));
        d.setTextSize(12f);
        card.addView(d);

        card.setOnClickListener(v -> onClick.run());
        parent.addView(card);
    }

    private static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}

package com.vlogai.assistant;

import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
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

import java.util.List;

public final class GoldenControlPanel {

    public static final String PREFS_NAME = LiveAppEngine.PREFS_NAME;
    public static final String ACCESS_KEY_MASTER = "MUSA-2026-77";
    public static final String KEY_ACCESS_UNLOCKED = "musa_access_unlocked";
    public static final String KEY_API_1 = "musa_api_key_1";
    public static final String KEY_API_2 = "musa_api_key_2";
    public static final String KEY_API_3 = "musa_api_key_3";
    public static final String KEY_API_4 = "musa_api_key_4";
    public static final String KEY_PROXY_URL = "musa_proxy_url";
    public static final String KEY_AUTO_LOG = "musa_auto_log";
    public static final String KEY_AUTO_VOICE = "musa_auto_voice";
    public static final String KEY_SYSTEM_PROMPT = "musa_system_prompt";
    public static final String KEY_THEME = "musa_golden_theme";
    public static final String KEY_AUDIT_LOG = "musa_audit_log";
    public static final String KEY_LIBRARY_NOTES = "musa_library_notes";

    public static final String KEY_SPLASH_BADGE = "musa_splash_badge";
    public static final String KEY_SPLASH_TITLE = "musa_splash_title";
    public static final String KEY_SPLASH_SUBTITLE = "musa_splash_subtitle";
    public static final String KEY_HEADER_BRAND = "musa_header_brand";
    public static final String KEY_COMPOSER_HINT = "musa_composer_hint";
    public static final String KEY_SEND_LABEL = "musa_send_label";

    public static final String[] GOLDEN_THEMES = {
            "Bronze Gold", "Cyan & Gold", "Rose Amber", "Emerald Gold",
            "Solar Fire", "Royal Violet", "Glacier Neon", "Champagne Dusk"
    };

    public interface Callbacks {
        void onSettingsApplied();
        void onThemeChanged(String themeName);
        String getHistoryExport();
        void onClearHistory();
    }

    private GoldenControlPanel() {
    }

    public static void open(Context ctx, SharedPreferences prefs, Callbacks callbacks) {
        boolean unlocked = prefs.getBoolean(KEY_ACCESS_UNLOCKED, false)
                && ACCESS_KEY_MASTER.equals(prefs.getString(KEY_API_1, ""));
        if (!unlocked) {
            showGateDialog(ctx, prefs, callbacks);
        } else {
            showFullPanel(ctx, prefs, callbacks);
        }
    }

    private static void showGateDialog(Context ctx, SharedPreferences prefs, Callbacks callbacks) {
        EditText input = new EditText(ctx);
        input.setHint("اپنی کی ڈالیں (مثال: MUSA-2026-77)");
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        input.setPadding(32, 24, 32, 24);

        new AlertDialog.Builder(ctx)
                .setTitle("ایکسیس کی درکار ہے")
                .setMessage("ایک بار درست کی ڈال کر فکس کریں؛ اس کے بعد پینل کھلے گا۔")
                .setView(input)
                .setPositiveButton("ان لاک کریں", (d, w) -> {
                    String entered = input.getText().toString().trim();
                    if (!ACCESS_KEY_MASTER.equals(entered)) {
                        Toast.makeText(ctx, "کی درست نہیں ہے", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    prefs.edit()
                            .putString(KEY_API_1, entered)
                            .putBoolean(KEY_ACCESS_UNLOCKED, true)
                            .apply();
                    appendAudit(prefs, "Panel unlocked with master key");
                    showFullPanel(ctx, prefs, callbacks);
                })
                .setNegativeButton("بند کریں", null)
                .show();
    }

    private static void showFullPanel(Context ctx, SharedPreferences prefs, Callbacks callbacks) {
        int bgDark = Color.parseColor("#0B1020");
        int cardDark = Color.parseColor("#161E33");
        int gold = Color.parseColor("#F4C430");
        int textLight = Color.parseColor("#F3F5FA");
        int textMuted = Color.parseColor("#9AA6BF");

        ScrollView scroll = new ScrollView(ctx);
        scroll.setBackgroundColor(bgDark);

        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(28, 28, 28, 36);
        scroll.addView(root);

        TextView heading = new TextView(ctx);
        heading.setText("اے آئی کنٹرول پینل");
        heading.setTextColor(gold);
        heading.setTextSize(19f);
        heading.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(heading);

        EditText key1 = addField(ctx, root, "Gemini API Key #1", "Primary / Master key", prefs.getString(KEY_API_1, ""), cardDark, textLight, textMuted);
        EditText key2 = addField(ctx, root, "Gemini API Key #2", "First fallback key", prefs.getString(KEY_API_2, ""), cardDark, textLight, textMuted);
        EditText key3 = addField(ctx, root, "Gemini API Key #3", "Secondary backup key", prefs.getString(KEY_API_3, ""), cardDark, textLight, textMuted);
        EditText key4 = addField(ctx, root, "Gemini API Key #4", "Reserve key", prefs.getString(KEY_API_4, ""), cardDark, textLight, textMuted);
        EditText proxy = addField(ctx, root, "Proxy / Endpoint URL", "Optional custom API gateway", prefs.getString(KEY_PROXY_URL, ""), cardDark, textLight, textMuted);

        EditText splashBadge = addField(ctx, root, "Splash Badge", "اسپلش کے بیچ کا حرف (M / AI)", prefs.getString(KEY_SPLASH_BADGE, "AI"), cardDark, textLight, textMuted);
        EditText splashTitle = addField(ctx, root, "Splash Title", "اوپن ہوتے وقت عنوان", prefs.getString(KEY_SPLASH_TITLE, "اے آئی"), cardDark, textLight, textMuted);
        EditText splashSub = addField(ctx, root, "Splash Subtitle", "عنوان کے نیچے لائن", prefs.getString(KEY_SPLASH_SUBTITLE, "Live Assistant"), cardDark, textLight, textMuted);
        EditText headerBrand = addField(ctx, root, "Header Brand", "ٹاپ بار کا نام", prefs.getString(KEY_HEADER_BRAND, "اے آئی"), cardDark, textLight, textMuted);
        EditText composerHint = addField(ctx, root, "Input Hint", "نیچے والے باکس کا ہنٹ", prefs.getString(KEY_COMPOSER_HINT, "اے آئی سے پوچھیں یا بولیں..."), cardDark, textLight, textMuted);
        EditText sendLabel = addField(ctx, root, "Send Button Text", "بھیجنے والے بٹن کا نام", prefs.getString(KEY_SEND_LABEL, "Send"), cardDark, textLight, textMuted);

        Switch autoLogSw = new Switch(ctx);
        autoLogSw.setChecked(prefs.getBoolean(KEY_AUTO_LOG, true));
        root.addView(makeSwitchRow(ctx, "Auto-Log", "Save prompts, replies & attachments", autoLogSw, textLight, textMuted));

        Switch autoVoiceSw = new Switch(ctx);
        autoVoiceSw.setChecked(prefs.getBoolean(KEY_AUTO_VOICE, false));
        root.addView(makeSwitchRow(ctx, "Auto Voice (TTS)", "Read replies aloud automatically", autoVoiceSw, textLight, textMuted));

        root.addView(makeActionCard(ctx, "Musa Golden Themes",
                "Active: " + prefs.getString(KEY_THEME, "Bronze Gold"), cardDark, textLight, textMuted,
                () -> showThemePicker(ctx, prefs, callbacks)));

        root.addView(makeActionCard(ctx, "Animation Engine",
                prefs.getString(LiveAppEngine.KEY_ANIM_STYLE, "Pulse") + " • " + prefs.getString(LiveAppEngine.KEY_ANIM_SPEED, "Normal"),
                cardDark, textLight, textMuted, () -> showAnimationPicker(ctx, prefs, callbacks)));

        root.addView(makeActionCard(ctx, "Live Tools Manager",
                "نیا فنکشن شامل کریں یا پرانے آن/آف کریں", cardDark, textLight, textMuted,
                () -> showToolsManager(ctx, prefs, callbacks)));

        root.addView(makeActionCard(ctx, "Import / Export JSON Preset",
                "تھیم، اینیمیشن اور ٹولز کا بیک اپ / پیسٹ", cardDark, textLight, textMuted,
                () -> showPresetDialog(ctx, prefs, callbacks)));

        root.addView(makeActionCard(ctx, "Library & Notebooks",
                "Saved notes & chat export", cardDark, textLight, textMuted,
                () -> showEditorDialog(ctx, "Library & Notebooks", KEY_LIBRARY_NOTES, prefs, callbacks != null ? callbacks.getHistoryExport() : "")));

        root.addView(makeActionCard(ctx, "Sync & Audit Log",
                "Activity history", cardDark, textLight, textMuted,
                () -> new AlertDialog.Builder(ctx)
                        .setTitle("Sync & Audit Log")
                        .setMessage(prefs.getString(KEY_AUDIT_LOG, "No logs yet."))
                        .setPositiveButton("Clear Log", (d, w) -> prefs.edit().remove(KEY_AUDIT_LOG).apply())
                        .setNegativeButton("Close", null)
                        .show()));

        root.addView(makeActionCard(ctx, "Profile & Custom Prompt",
                "System prompt & persona", cardDark, textLight, textMuted,
                () -> showEditorDialog(ctx, "Profile & Custom Prompt", KEY_SYSTEM_PROMPT, prefs, "")));

        Button saveBtn = new Button(ctx);
        saveBtn.setText("SAVE SETTINGS");
        saveBtn.setAllCaps(true);
        saveBtn.setTextColor(bgDark);
        saveBtn.setTypeface(Typeface.DEFAULT_BOLD);
        saveBtn.setBackground(pill(gold, 28f));
        LinearLayout.LayoutParams saveLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 112);
        saveLp.topMargin = 24;
        root.addView(saveBtn, saveLp);

        Button lockBtn = new Button(ctx);
        lockBtn.setText("LOCK PANEL");
        lockBtn.setAllCaps(true);
        lockBtn.setTextColor(textLight);
        lockBtn.setBackground(pill(cardDark, 24f));
        LinearLayout.LayoutParams lockLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 96);
        lockLp.topMargin = 14;
        root.addView(lockBtn, lockLp);

        AlertDialog dialog = new AlertDialog.Builder(ctx).setView(scroll).create();

        saveBtn.setOnClickListener(v -> {
            String k1 = key1.getText().toString().trim();
            if (k1.isEmpty()) k1 = ACCESS_KEY_MASTER;
            prefs.edit()
                    .putString(KEY_API_1, k1)
                    .putString(KEY_API_2, key2.getText().toString().trim())
                    .putString(KEY_API_3, key3.getText().toString().trim())
                    .putString(KEY_API_4, key4.getText().toString().trim())
                    .putString(KEY_PROXY_URL, proxy.getText().toString().trim())
                    .putString(KEY_SPLASH_BADGE, splashBadge.getText().toString().trim().isEmpty() ? "AI" : splashBadge.getText().toString().trim())
                    .putString(KEY_SPLASH_TITLE, splashTitle.getText().toString().trim())
                    .putString(KEY_SPLASH_SUBTITLE, splashSub.getText().toString().trim())
                    .putString(KEY_HEADER_BRAND, headerBrand.getText().toString().trim().isEmpty() ? "اے آئی" : headerBrand.getText().toString().trim())
                    .putString(KEY_COMPOSER_HINT, composerHint.getText().toString().trim())
                    .putString(KEY_SEND_LABEL, sendLabel.getText().toString().trim().isEmpty() ? "Send" : sendLabel.getText().toString().trim())
                    .putBoolean(KEY_AUTO_LOG, autoLogSw.isChecked())
                    .putBoolean(KEY_AUTO_VOICE, autoVoiceSw.isChecked())
                    .apply();
            appendAudit(prefs, "Settings saved");
            Toast.makeText(ctx, "سیٹنگز محفوظ ہو گئیں", Toast.LENGTH_SHORT).show();
            if (callbacks != null) callbacks.onSettingsApplied();
            dialog.dismiss();
        });

        lockBtn.setOnClickListener(v -> {
            prefs.edit().putBoolean(KEY_ACCESS_UNLOCKED, false).apply();
            Toast.makeText(ctx, "پینل لاک ہو گیا", Toast.LENGTH_SHORT).show();
            dialog.dismiss();
        });

        dialog.show();
    }

    private static void showToolsManager(Context ctx, SharedPreferences prefs, Callbacks callbacks) {
        List<LiveAppEngine.ToolSpec> tools = LiveAppEngine.loadTools(prefs);
        String[] labels = new String[tools.size() + 1];
        labels[0] = "+ نیا فنکشن شامل کریں";
        for (int i = 0; i < tools.size(); i++) {
            LiveAppEngine.ToolSpec t = tools.get(i);
            labels[i + 1] = (t.enabled ? "[ON] " : "[OFF] ") + t.title + " (" + t.mode + ")";
        }

        new AlertDialog.Builder(ctx)
                .setTitle("Live Tools Manager")
                .setItems(labels, (d, which) -> {
                    if (which == 0) {
                        showAddToolDialog(ctx, prefs, callbacks);
                    } else {
                        LiveAppEngine.ToolSpec chosen = tools.get(which - 1);
                        LiveAppEngine.toggleTool(prefs, chosen.id);
                        appendAudit(prefs, "Toggled tool: " + chosen.title);
                        if (callbacks != null) callbacks.onSettingsApplied();
                        showToolsManager(ctx, prefs, callbacks);
                    }
                })
                .setNegativeButton("بند کریں", null)
                .show();
    }

    private static void showAddToolDialog(Context ctx, SharedPreferences prefs, Callbacks callbacks) {
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(24, 16, 24, 16);

        EditText titleEd = new EditText(ctx);
        titleEd.setHint("فنکشن کا نام");
        box.addView(titleEd);

        EditText subEd = new EditText(ctx);
        subEd.setHint("مختصر تفصیل");
        box.addView(subEd);

        EditText promptEd = new EditText(ctx);
        promptEd.setHint("پرامپٹ ٹیمپلیٹ");
        box.addView(promptEd);

        EditText modeEd = new EditText(ctx);
        modeEd.setHint("موڈ (Auto / Fast / Deep)");
        modeEd.setText("Auto");
        box.addView(modeEd);

        new AlertDialog.Builder(ctx)
                .setTitle("نیا فنکشن")
                .setView(box)
                .setPositiveButton("شامل کریں", (d, w) -> {
                    String title = titleEd.getText().toString().trim();
                    if (title.isEmpty()) return;
                    LiveAppEngine.ToolSpec spec = new LiveAppEngine.ToolSpec(
                            "tool_" + System.currentTimeMillis(),
                            ToolIconsDrawable.TOOL_SETTINGS,
                            title,
                            subEd.getText().toString().trim(),
                            promptEd.getText().toString(),
                            modeEd.getText().toString().trim().isEmpty() ? "Auto" : modeEd.getText().toString().trim(),
                            true
                    );
                    LiveAppEngine.addOrUpdateTool(prefs, spec);
                    appendAudit(prefs, "Added tool: " + title);
                    if (callbacks != null) callbacks.onSettingsApplied();
                })
                .setNegativeButton("کینسل", null)
                .show();
    }

    private static void showAnimationPicker(Context ctx, SharedPreferences prefs, Callbacks callbacks) {
        new AlertDialog.Builder(ctx)
                .setTitle("Animation Style")
                .setItems(LiveAppEngine.ANIM_STYLES, (d, which) -> {
                    String style = LiveAppEngine.ANIM_STYLES[which];
                    prefs.edit().putString(LiveAppEngine.KEY_ANIM_STYLE, style).apply();
                    new AlertDialog.Builder(ctx)
                            .setTitle("Animation Speed")
                            .setItems(LiveAppEngine.ANIM_SPEEDS, (d2, w2) -> {
                                String speed = LiveAppEngine.ANIM_SPEEDS[w2];
                                prefs.edit().putString(LiveAppEngine.KEY_ANIM_SPEED, speed).apply();
                                appendAudit(prefs, "Animation: " + style + " / " + speed);
                                if (callbacks != null) callbacks.onSettingsApplied();
                            })
                            .show();
                })
                .show();
    }

    private static void showPresetDialog(Context ctx, SharedPreferences prefs, Callbacks callbacks) {
        EditText ed = new EditText(ctx);
        ed.setText(LiveAppEngine.exportPresetJson(prefs));
        ed.setMinLines(6);
        ed.setPadding(24, 20, 24, 20);
        new AlertDialog.Builder(ctx)
                .setTitle("JSON Preset (Import / Export)")
                .setView(ed)
                .setPositiveButton("Import & Apply", (d, w) -> {
                    boolean ok = LiveAppEngine.importPresetJson(prefs, ed.getText().toString());
                    Toast.makeText(ctx, ok ? "پری سیٹ لاگو ہو گیا" : "غلط JSON", Toast.LENGTH_SHORT).show();
                    if (ok && callbacks != null) callbacks.onSettingsApplied();
                })
                .setNegativeButton("Close", null)
                .show();
    }

    private static void showThemePicker(Context ctx, SharedPreferences prefs, Callbacks callbacks) {
        new AlertDialog.Builder(ctx)
                .setTitle("Musa Golden Themes")
                .setItems(GOLDEN_THEMES, (d, which) -> {
                    String chosen = GOLDEN_THEMES[which];
                    prefs.edit().putString(KEY_THEME, chosen).apply();
                    appendAudit(prefs, "Theme: " + chosen);
                    if (callbacks != null) callbacks.onThemeChanged(chosen);
                })
                .show();
    }

    private static void showEditorDialog(Context ctx, String title, String key, SharedPreferences prefs, String fallbackSeed) {
        EditText ed = new EditText(ctx);
        String current = prefs.getString(key, "");
        ed.setText(current.isEmpty() ? fallbackSeed : current);
        ed.setMinLines(4);
        ed.setPadding(24, 20, 24, 20);
        new AlertDialog.Builder(ctx)
                .setTitle(title)
                .setView(ed)
                .setPositiveButton("Save", (d, w) -> {
                    prefs.edit().putString(key, ed.getText().toString()).apply();
                    appendAudit(prefs, "Updated " + title);
                    Toast.makeText(ctx, "محفوظ ہو گیا", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    public static String resolveActiveApiKey(SharedPreferences prefs) {
        String[] keys = {
                prefs.getString(KEY_API_2, ""),
                prefs.getString(KEY_API_3, ""),
                prefs.getString(KEY_API_4, ""),
                prefs.getString(KEY_API_1, "")
        };
        for (String k : keys) {
            if (k != null && !k.trim().isEmpty() && !ACCESS_KEY_MASTER.equals(k.trim())) {
                return k.trim();
            }
        }
        return "";
    }

    public static void appendAudit(SharedPreferences prefs, String entry) {
        String prev = prefs.getString(KEY_AUDIT_LOG, "");
        String next = (prev.isEmpty() ? "" : prev + "\n") + "• " + entry;
        prefs.edit().putString(KEY_AUDIT_LOG, next).apply();
    }

    private static EditText addField(Context ctx, LinearLayout root, String title, String sub,
                                     String value, int cardBg, int textLight, int textMuted) {
        TextView t = new TextView(ctx);
        t.setText(title);
        t.setTextColor(textLight);
        t.setTextSize(14f);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tLp.topMargin = 14;
        root.addView(t, tLp);

        TextView s = new TextView(ctx);
        s.setText(sub);
        s.setTextColor(textMuted);
        s.setTextSize(12f);
        root.addView(s);

        EditText ed = new EditText(ctx);
        ed.setHint("Enter " + title);
        ed.setText(value);
        ed.setTextColor(textLight);
        ed.setHintTextColor(textMuted);
        ed.setBackground(pill(cardBg, 22f));
        ed.setPadding(24, 18, 24, 18);
        LinearLayout.LayoutParams eLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        eLp.topMargin = 6;
        root.addView(ed, eLp);
        return ed;
    }

    private static View makeSwitchRow(Context ctx, String title, String sub, Switch sw, int textLight, int textMuted) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(4, 18, 4, 6);

        LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(ctx);
        t.setText(title);
        t.setTextColor(textLight);
        t.setTextSize(15f);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        col.addView(t);

        TextView s = new TextView(ctx);
        s.setText(sub);
        s.setTextColor(textMuted);
        s.setTextSize(12f);
        col.addView(s);

        row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(sw);
        return row;
    }

    private static View makeActionCard(Context ctx, String title, String sub, int bg, int textLight, int textMuted, Runnable onClick) {
        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(24, 18, 24, 18);
        card.setBackground(pill(bg, 24f));
        card.setOnClickListener(v -> onClick.run());

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = 12;
        card.setLayoutParams(lp);

        TextView t = new TextView(ctx);
        t.setText(title);
        t.setTextColor(textLight);
        t.setTextSize(15f);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        card.addView(t);

        TextView s = new TextView(ctx);
        s.setText(sub);
        s.setTextColor(textMuted);
        s.setTextSize(12f);
        card.addView(s);
        return card;
    }

    private static GradientDrawable pill(int color, float radius) {
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.RECTANGLE);
        gd.setCornerRadius(radius);
        gd.setColor(color);
        return gd;
    }
}

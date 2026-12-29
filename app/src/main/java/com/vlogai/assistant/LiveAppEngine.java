package com.vlogai.assistant;

import android.animation.ObjectAnimator;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.view.View;
import android.view.animation.AccelerateDecelerateInterpolator;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public final class LiveAppEngine {

    public static final String PREFS_NAME = "musa_golden_prefs";
    public static final String KEY_CUSTOM_TOOLS_JSON = "musa_custom_tools_json";
    public static final String KEY_ANIM_STYLE = "musa_anim_style";
    public static final String KEY_ANIM_SPEED = "musa_anim_speed";
    public static final String KEY_PRIMARY_COLOR = "musa_primary_color";
    public static final String KEY_BG_COLOR = "musa_bg_color";
    public static final String KEY_BUBBLE_COLOR = "musa_bubble_color";

    public static final String[] ANIM_STYLES = {"Pulse", "Aurora", "Burst", "None"};
    public static final String[] ANIM_SPEEDS = {"Slow", "Normal", "Fast"};

    public static final class ToolSpec {
        public final String id;
        public final String iconKey;
        public final String title;
        public final String subtitle;
        public final String promptTemplate;
        public final String mode;
        public final boolean enabled;

        public ToolSpec(String id, String iconKey, String title, String subtitle,
                        String promptTemplate, String mode, boolean enabled) {
            this.id = id;
            this.iconKey = iconKey;
            this.title = title;
            this.subtitle = subtitle;
            this.promptTemplate = promptTemplate;
            this.mode = mode;
            this.enabled = enabled;
        }
    }

    public static final class ThemePalette {
        public final int bg;
        public final int card;
        public final int accent;
        public final int text;

        public ThemePalette(int bg, int card, int accent, int text) {
            this.bg = bg;
            this.card = card;
            this.accent = accent;
            this.text = text;
        }
    }

    private LiveAppEngine() {
    }

    private static List<ToolSpec> defaultTools() {
        List<ToolSpec> list = new ArrayList<>();
        list.add(new ToolSpec("img", ToolIconsDrawable.TOOL_CREATE_IMAGES, "Create images", "Visualise and edit", "تصویر بنائیں: ", "Deep", true));
        list.add(new ToolSpec("vid", ToolIconsDrawable.TOOL_VIDEO, "Video", "Generate with Veo", "ویڈیو اسکرپٹ بنائیں: ", "Deep", true));
        list.add(new ToolSpec("mus", ToolIconsDrawable.TOOL_MUSIC, "Create music", "Make audio tracks", "آڈیو آئیڈیا بنائیں: ", "Fast", true));
        list.add(new ToolSpec("cvs", ToolIconsDrawable.TOOL_CANVAS, "Canvas", "Code, write or slides", "کوڈ تیار کریں: ", "Deep", true));
        list.add(new ToolSpec("res", ToolIconsDrawable.TOOL_RESEARCH, "Deep Research", "Detailed reports", "تفصیلی رپورٹ دیں: ", "Deep", true));
        list.add(new ToolSpec("lrn", ToolIconsDrawable.TOOL_LEARNING, "Guided Learning", "Step-by-step help", "مرحلہ وار سمجھائیں: ", "Auto", true));
        return list;
    }

    public static List<ToolSpec> loadTools(SharedPreferences prefs) {
        String raw = prefs.getString(KEY_CUSTOM_TOOLS_JSON, "");
        if (raw == null || raw.trim().isEmpty()) {
            return defaultTools();
        }
        List<ToolSpec> list = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                list.add(new ToolSpec(
                        o.optString("id", "t_" + i),
                        o.optString("icon", ToolIconsDrawable.TOOL_SETTINGS),
                        o.optString("title", "Custom Tool"),
                        o.optString("subtitle", "Live action"),
                        o.optString("prompt", ""),
                        o.optString("mode", "Auto"),
                        o.optBoolean("enabled", true)
                ));
            }
        } catch (Throwable ignored) {
            return defaultTools();
        }
        return list.isEmpty() ? defaultTools() : list;
    }

    public static void addOrUpdateTool(SharedPreferences prefs, ToolSpec spec) {
        List<ToolSpec> current = loadTools(prefs);
        List<ToolSpec> updated = new ArrayList<>();
        boolean replaced = false;
        for (ToolSpec t : current) {
            if (t.id.equals(spec.id)) {
                updated.add(spec);
                replaced = true;
            } else {
                updated.add(t);
            }
        }
        if (!replaced) updated.add(spec);
        saveTools(prefs, updated);
    }

    public static void toggleTool(SharedPreferences prefs, String id) {
        List<ToolSpec> current = loadTools(prefs);
        List<ToolSpec> updated = new ArrayList<>();
        for (ToolSpec t : current) {
            if (t.id.equals(id)) {
                updated.add(new ToolSpec(t.id, t.iconKey, t.title, t.subtitle, t.promptTemplate, t.mode, !t.enabled));
            } else {
                updated.add(t);
            }
        }
        saveTools(prefs, updated);
    }

    public static void saveTools(SharedPreferences prefs, List<ToolSpec> tools) {
        JSONArray arr = new JSONArray();
        for (ToolSpec t : tools) {
            try {
                JSONObject o = new JSONObject();
                o.put("id", t.id);
                o.put("icon", t.iconKey);
                o.put("title", t.title);
                o.put("subtitle", t.subtitle);
                o.put("prompt", t.promptTemplate);
                o.put("mode", t.mode);
                o.put("enabled", t.enabled);
                arr.put(o);
            } catch (Throwable ignored) {
            }
        }
        prefs.edit().putString(KEY_CUSTOM_TOOLS_JSON, arr.toString()).apply();
    }

    public static String exportPresetJson(SharedPreferences prefs) {
        try {
            JSONObject root = new JSONObject();
            root.put("theme", prefs.getString(GoldenControlPanel.KEY_THEME, "Bronze Gold"));
            root.put("animStyle", prefs.getString(KEY_ANIM_STYLE, "Pulse"));
            root.put("animSpeed", prefs.getString(KEY_ANIM_SPEED, "Normal"));
            root.put("splashBadge", prefs.getString(GoldenControlPanel.KEY_SPLASH_BADGE, "AI"));
            root.put("headerBrand", prefs.getString(GoldenControlPanel.KEY_HEADER_BRAND, "اے آئی"));
            String toolsRaw = prefs.getString(KEY_CUSTOM_TOOLS_JSON, "");
            root.put("tools", toolsRaw == null || toolsRaw.trim().isEmpty() ? new JSONArray() : new JSONArray(toolsRaw));
            return root.toString(2);
        } catch (Throwable e) {
            return "{}";
        }
    }

    public static boolean importPresetJson(SharedPreferences prefs, String rawJson) {
        try {
            JSONObject root = new JSONObject(rawJson.trim());
            SharedPreferences.Editor ed = prefs.edit();
            if (root.has("theme")) ed.putString(GoldenControlPanel.KEY_THEME, root.optString("theme", "Bronze Gold"));
            if (root.has("animStyle")) ed.putString(KEY_ANIM_STYLE, root.optString("animStyle", "Pulse"));
            if (root.has("animSpeed")) ed.putString(KEY_ANIM_SPEED, root.optString("animSpeed", "Normal"));
            if (root.has("splashBadge")) ed.putString(GoldenControlPanel.KEY_SPLASH_BADGE, root.optString("splashBadge", "AI"));
            if (root.has("headerBrand")) ed.putString(GoldenControlPanel.KEY_HEADER_BRAND, root.optString("headerBrand", "اے آئی"));
            if (root.has("tools")) {
                JSONArray toolsArr = root.optJSONArray("tools");
                if (toolsArr != null) ed.putString(KEY_CUSTOM_TOOLS_JSON, toolsArr.toString());
            }
            ed.apply();
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static ThemePalette resolvePalette(SharedPreferences prefs) {
        String theme = prefs.getString(GoldenControlPanel.KEY_THEME, "Bronze Gold");
        int bg = parseSafe(prefs.getString(KEY_BG_COLOR, ""), Color.parseColor("#FAF8F2"));
        int accent = parseSafe(prefs.getString(KEY_PRIMARY_COLOR, ""), Color.parseColor("#B8860B"));
        int card = parseSafe(prefs.getString(KEY_BUBBLE_COLOR, ""), Color.parseColor("#FBF5E6"));

        switch (theme) {
            case "Cyan & Gold":
                return new ThemePalette(Color.parseColor("#0A1622"), Color.parseColor("#13293D"), Color.parseColor("#D4AF37"), Color.WHITE);
            case "Emerald Gold":
                return new ThemePalette(Color.parseColor("#0B1B16"), Color.parseColor("#143329"), Color.parseColor("#E5B84B"), Color.WHITE);
            case "Royal Violet":
                return new ThemePalette(Color.parseColor("#140D24"), Color.parseColor("#241740"), Color.parseColor("#F4C430"), Color.WHITE);
            case "Solar Fire":
                return new ThemePalette(Color.parseColor("#21110A"), Color.parseColor("#381C11"), Color.parseColor("#FF9E2C"), Color.WHITE);
            case "Rose Amber":
                return new ThemePalette(Color.parseColor("#241117"), Color.parseColor("#3B1B25"), Color.parseColor("#F2B880"), Color.WHITE);
            case "Glacier Neon":
                return new ThemePalette(Color.parseColor("#071921"), Color.parseColor("#113140"), Color.parseColor("#5CE1E6"), Color.WHITE);
            case "Champagne Dusk":
                return new ThemePalette(Color.parseColor("#1D1815"), Color.parseColor("#332A24"), Color.parseColor("#E6C280"), Color.WHITE);
            default:
                return new ThemePalette(bg, card, accent, Color.parseColor("#1F1A11"));
        }
    }

    public static void playEntryAnimation(Context ctx, SharedPreferences prefs, View target) {
        String style = prefs.getString(KEY_ANIM_STYLE, "Pulse");
        String speed = prefs.getString(KEY_ANIM_SPEED, "Normal");
        long duration = "Fast".equals(speed) ? 180L : ("Slow".equals(speed) ? 650L : 340L);

        if ("None".equals(style)) {
            target.setAlpha(1f);
            return;
        }
        if ("Burst".equals(style)) {
            target.setScaleX(0.86f);
            target.setScaleY(0.86f);
            target.setAlpha(0.2f);
            target.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(duration)
                    .setInterpolator(new AccelerateDecelerateInterpolator()).start();
            return;
        }
        target.setTranslationY(28f);
        target.setAlpha(0.15f);
        target.animate().translationY(0f).alpha(1f).setDuration(duration)
                .setInterpolator(new AccelerateDecelerateInterpolator()).start();
        if ("Aurora".equals(style)) {
            ObjectAnimator pulse = ObjectAnimator.ofFloat(target, "alpha", 0.85f, 1f);
            pulse.setDuration(duration * 2);
            pulse.start();
        }
    }

    private static int parseSafe(String hex, int fallback) {
        try {
            if (hex != null && !hex.trim().isEmpty()) return Color.parseColor(hex.trim());
        } catch (Throwable ignored) {
        }
        return fallback;
    }
}

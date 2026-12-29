package com.vlogai.assistant;

import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class GoldenControlPanel {

    public static final String ACCESS_KEY_MASTER = "MASTER";

    // Keys & Endpoints
    public static final String KEY_PROXY_URL = "proxy_url";
    public static final String KEY_GEMINI_API_KEY = "gemini_api_key";
    public static final String KEY_MUSA_GEMINI_MODEL = "musa_gemini_model";
    public static final String KEY_MUSA_PROXY_URL = "musa_proxy_url";
    public static final String KEY_ACTIVE_MODEL = "active_model";
    public static final String KEY_LANG_HINT = "lang_hint";
    public static final String KEY_ACTIVE_MODE = "active_mode";

    // UI Labels, Branding & Controls
    public static final String KEY_SEND_LABEL = "send_label";
    public static final String KEY_PANEL_LABEL = "panel_label";
    public static final String KEY_LIVE_LABEL = "live_label";
    public static final String KEY_HINT_LABEL = "hint_label";
    public static final String KEY_COMPOSER_HINT = "composer_hint";
    public static final String KEY_HEADER_BRAND = "header_brand";
    public static final String KEY_SPLASH_BADGE = "splash_badge";
    public static final String KEY_THEME = "theme";
    public static final String KEY_AUTO_VOICE = "auto_voice";
    public static final String KEY_VOICE_CLEAN = "voice_clean_output";
    public static final String KEY_DIRECT_MODE = "direct_mode";
    public static final String KEY_CACHE_ENABLED = "cache_enabled";
    public static final String KEY_STREAM_ENABLED = "stream_enabled";
    public static final String KEY_AUTO_RETRY = "auto_retry";

    public static class Callbacks {
        public void onSettingsApplied() {
        }

        public void onThemeChanged(String themeName) {
        }

        public String getHistoryExport() {
            return "";
        }

        public void onClearHistory() {
        }
    }

    private GoldenControlPanel() {
    }

    public static SharedPreferences getPrefs(Context context) {
        if (context == null) return null;
        return context.getSharedPreferences(LiveAppEngine.PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static void open(Context context, SharedPreferences prefs, Callbacks callbacks) {
        if (context == null) return;
        SharedPreferences targetPrefs = prefs != null ? prefs : getPrefs(context);
        if (targetPrefs == null) return;

        ScrollView scroll = new ScrollView(context);
        LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (16 * context.getResources().getDisplayMetrics().density);
        container.setPadding(pad, pad, pad, pad);

        EditText keyInput = new EditText(context);
        keyInput.setHint("Gemini API Key (AIza...)");
        String currentKey = AdminConfigClient.getPrimaryApiKey(context);
        if (TextUtils.isEmpty(currentKey)) {
            currentKey = resolveActiveApiKey(targetPrefs);
        }
        keyInput.setText(currentKey);
        container.addView(keyInput);

        EditText proxyInput = new EditText(context);
        proxyInput.setHint("Proxy URL (optional)");
        String currentProxy = AdminConfigClient.getProxyUrl(context);
        if (TextUtils.isEmpty(currentProxy)) {
            currentProxy = resolveProxyUrl(targetPrefs);
        }
        proxyInput.setText(currentProxy);
        container.addView(proxyInput);

        EditText modelInput = new EditText(context);
        modelInput.setHint("Model (e.g. " + AdminConfigClient.DEFAULT_MODEL + ")");
        modelInput.setText(resolveActiveModel(context, targetPrefs));
        container.addView(modelInput);

        EditText themeInput = new EditText(context);
        themeInput.setHint("Theme");
        themeInput.setText(targetPrefs.getString(KEY_THEME, "Bronze Gold"));
        container.addView(themeInput);

        EditText brandInput = new EditText(context);
        brandInput.setHint("Header Brand");
        brandInput.setText(targetPrefs.getString(KEY_HEADER_BRAND, "اے آئی"));
        container.addView(brandInput);

        EditText hintInput = new EditText(context);
        hintInput.setHint("Composer Hint");
        hintInput.setText(targetPrefs.getString(KEY_COMPOSER_HINT, "اے آئی سے پوچھیں..."));
        container.addView(hintInput);

        scroll.addView(container);

        new AlertDialog.Builder(context)
                .setTitle("Golden Control Panel")
                .setView(scroll)
                .setPositiveButton("Save", (dialog, which) -> {
                    String apiKey = keyInput.getText() != null ? keyInput.getText().toString().trim() : "";
                    String proxy = proxyInput.getText() != null ? proxyInput.getText().toString().trim() : "";
                    String model = modelInput.getText() != null ? modelInput.getText().toString().trim() : "";
                    String theme = themeInput.getText() != null ? themeInput.getText().toString().trim() : "";
                    String brand = brandInput.getText() != null ? brandInput.getText().toString().trim() : "";
                    String hint = hintInput.getText() != null ? hintInput.getText().toString().trim() : "";

                    SharedPreferences.Editor ed = targetPrefs.edit();
                    if (!TextUtils.isEmpty(apiKey) && !ACCESS_KEY_MASTER.equalsIgnoreCase(apiKey)) {
                        ed.putString(KEY_GEMINI_API_KEY, apiKey);
                        AdminConfigClient.setPrimaryApiKey(context, apiKey);
                    }
                    ed.putString(KEY_PROXY_URL, proxy);
                    ed.putString(KEY_MUSA_PROXY_URL, proxy);
                    AdminConfigClient.setProxyUrl(context, proxy);

                    if (!TextUtils.isEmpty(model)) {
                        String cleanModel = model.replaceFirst("^models/", "");
                        ed.putString(KEY_MUSA_GEMINI_MODEL, cleanModel);
                        ed.putString(KEY_ACTIVE_MODEL, cleanModel);
                        AdminConfigClient.setModelName(context, cleanModel);
                    }
                    if (!TextUtils.isEmpty(theme)) {
                        ed.putString(KEY_THEME, theme);
                    }
                    if (!TextUtils.isEmpty(brand)) {
                        ed.putString(KEY_HEADER_BRAND, brand);
                    }
                    if (!TextUtils.isEmpty(hint)) {
                        ed.putString(KEY_COMPOSER_HINT, hint);
                    }
                    ed.apply();

                    try {
                        GeminiClient.linkApiKeyNow(context, apiKey, proxy);
                    } catch (Throwable ignored) {
                    }

                    if (callbacks != null) {
                        if (!TextUtils.isEmpty(theme)) {
                            callbacks.onThemeChanged(theme);
                        }
                        callbacks.onSettingsApplied();
                    }
                    Toast.makeText(context, "Saved", Toast.LENGTH_SHORT).show();
                })
                .setNeutralButton("Clear History", (dialog, which) -> {
                    if (callbacks != null) {
                        callbacks.onClearHistory();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    public static String resolveActiveApiKey(SharedPreferences prefs) {
        if (prefs == null) return "";
        String[] candidates = new String[]{
                KEY_GEMINI_API_KEY,
                "api_key",
                "gemini_key",
                "musa_api_key"
        };
        for (String k : candidates) {
            try {
                String val = prefs.getString(k, "");
                if (!TextUtils.isEmpty(val)) {
                    String clean = val.trim();
                    if (!ACCESS_KEY_MASTER.equalsIgnoreCase(clean)) {
                        return clean;
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        return "";
    }

    public static List<String> collectAllApiKeys(SharedPreferences prefs) {
        List<String> keys = new ArrayList<>();
        if (prefs == null) return keys;

        addUnique(keys, resolveActiveApiKey(prefs));

        try {
            Map<String, ?> all = prefs.getAll();
            if (all != null) {
                for (Map.Entry<String, ?> entry : all.entrySet()) {
                    String name = entry.getKey() != null ? entry.getKey().toLowerCase(Locale.ROOT) : "";
                    Object val = entry.getValue();
                    if (val instanceof String && (name.contains("key") || name.contains("api") || name.contains("gemini"))) {
                        String clean = ((String) val).trim();
                        if (!ACCESS_KEY_MASTER.equalsIgnoreCase(clean) && clean.startsWith("AIza") && clean.length() >= 25) {
                            addUnique(keys, clean);
                        }
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return keys;
    }

    public static String resolveProxyUrl(SharedPreferences prefs) {
        if (prefs == null) return "";
        try {
            String proxy = prefs.getString(KEY_PROXY_URL, "");
            if (!TextUtils.isEmpty(proxy)) return proxy.trim();
            String musaProxy = prefs.getString(KEY_MUSA_PROXY_URL, "");
            if (!TextUtils.isEmpty(musaProxy)) return musaProxy.trim();
        } catch (Throwable ignored) {
        }
        return "";
    }

    public static String resolveActiveModel(SharedPreferences prefs) {
        return resolveActiveModel(null, prefs);
    }

    public static String resolveActiveModel(Context context, SharedPreferences prefs) {
        if (context != null) {
            String adminModel = AdminConfigClient.getModelName(context);
            if (!TextUtils.isEmpty(adminModel)) {
                return adminModel.replaceFirst("^models/", "");
            }
        }
        if (prefs != null) {
            try {
                String m = prefs.getString(KEY_MUSA_GEMINI_MODEL, "");
                if (!TextUtils.isEmpty(m)) return m.trim().replaceFirst("^models/", "");
                m = prefs.getString(KEY_ACTIVE_MODEL, "");
                if (!TextUtils.isEmpty(m)) return m.trim().replaceFirst("^models/", "");
            } catch (Throwable ignored) {
            }
        }
        return AdminConfigClient.DEFAULT_MODEL;
    }

    public static void saveApiKeyAndProxy(Context context, String apiKey, String proxyUrl) {
        SharedPreferences prefs = getPrefs(context);
        if (prefs == null) return;
        SharedPreferences.Editor editor = prefs.edit();
        if (apiKey != null && !apiKey.trim().isEmpty()) {
            String clean = apiKey.trim();
            if (!ACCESS_KEY_MASTER.equalsIgnoreCase(clean)) {
                editor.putString(KEY_GEMINI_API_KEY, clean);
                AdminConfigClient.setPrimaryApiKey(context, clean);
            }
        } else {
            editor.remove(KEY_GEMINI_API_KEY);
        }
        if (proxyUrl != null) {
            String p = proxyUrl.trim();
            editor.putString(KEY_PROXY_URL, p);
            editor.putString(KEY_MUSA_PROXY_URL, p);
            AdminConfigClient.setProxyUrl(context, p);
        }
        editor.apply();
    }

    public static String getLabel(SharedPreferences prefs, String key, String fallback) {
        if (prefs == null) return fallback;
        try {
            String v = prefs.getString(key, fallback);
            return TextUtils.isEmpty(v) ? fallback : v.trim();
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    public static boolean getBool(SharedPreferences prefs, String key, boolean fallback) {
        if (prefs == null) return fallback;
        try {
            return prefs.getBoolean(key, fallback);
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    private static void addUnique(List<String> list, String value) {
        if (value == null) return;
        String clean = value.trim();
        if (!clean.isEmpty() && !list.contains(clean)) {
            list.add(clean);
        }
    }
}

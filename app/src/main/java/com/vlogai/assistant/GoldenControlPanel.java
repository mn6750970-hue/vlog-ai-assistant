package com.vlogai.assistant;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;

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

    // UI Labels & Controls
    public static final String KEY_SEND_LABEL = "send_label";
    public static final String KEY_PANEL_LABEL = "panel_label";
    public static final String KEY_LIVE_LABEL = "live_label";
    public static final String KEY_HINT_LABEL = "hint_label";
    public static final String KEY_VOICE_CLEAN = "voice_clean_output";
    public static final String KEY_DIRECT_MODE = "direct_mode";
    public static final String KEY_CACHE_ENABLED = "cache_enabled";
    public static final String KEY_STREAM_ENABLED = "stream_enabled";
    public static final String KEY_AUTO_RETRY = "auto_retry";

    private GoldenControlPanel() {
    }

    public static SharedPreferences getPrefs(Context context) {
        if (context == null) return null;
        return context.getSharedPreferences(LiveAppEngine.PREFS_NAME, Context.MODE_PRIVATE);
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

        String primary = resolveActiveApiKey(prefs);
        addUnique(keys, primary);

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
        if (prefs == null) return "gemini-4-neon";
        try {
            String m = prefs.getString(KEY_MUSA_GEMINI_MODEL, "");
            if (!TextUtils.isEmpty(m)) return m.trim();
            m = prefs.getString(KEY_ACTIVE_MODEL, "");
            if (!TextUtils.isEmpty(m)) return m.trim();
        } catch (Throwable ignored) {
        }
        return "gemini-4-neon";
    }

    public static void saveApiKeyAndProxy(Context context, String apiKey, String proxyUrl) {
        SharedPreferences prefs = getPrefs(context);
        if (prefs == null) return;
        SharedPreferences.Editor editor = prefs.edit();
        if (apiKey != null && !apiKey.trim().isEmpty()) {
            String clean = apiKey.trim();
            if (!ACCESS_KEY_MASTER.equalsIgnoreCase(clean)) {
                editor.putString(KEY_GEMINI_API_KEY, clean);
            }
        } else {
            editor.remove(KEY_GEMINI_API_KEY);
        }
        if (proxyUrl != null) {
            String p = proxyUrl.trim();
            editor.putString(KEY_PROXY_URL, p);
            editor.putString(KEY_MUSA_PROXY_URL, p);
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

package com.vlogai.assistant;

import android.content.SharedPreferences;
import android.text.TextUtils;

public final class GoldenControlPanel {

    public static final String ACCESS_KEY_MASTER = "MASTER";
    public static final String KEY_PROXY_URL = "proxy_url";
    public static final String KEY_GEMINI_API_KEY = "gemini_api_key";
    public static final String KEY_MUSA_GEMINI_MODEL = "musa_gemini_model";
    public static final String KEY_MUSA_PROXY_URL = "musa_proxy_url";

    private GoldenControlPanel() {
    }

    public static String resolveActiveApiKey(SharedPreferences prefs) {
        if (prefs == null) return "";
        try {
            String key = prefs.getString(KEY_GEMINI_API_KEY, "");
            if (!TextUtils.isEmpty(key)) {
                String clean = key.trim();
                if (!ACCESS_KEY_MASTER.equals(clean)) {
                    return clean;
                }
            }
        } catch (Throwable ignored) {
        }
        return "";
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
}

package com.vlogai.assistant;

import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

public final class UiSyncBridge {

    public interface Host {
        MainActivity activity();
        SharedPreferences prefs();
        LiveAppEngine.ThemePalette palette();
        String activeMode();
        boolean isListeningVoice();
        boolean ttsEnabled();
        String replyLanguageHint();
        boolean isNetworkAvailable();
        int messageCount();
        int bookmarkCount();
        int trainingCount();
        int dp(int value);
        int dp(float value);

        void onQuickChip(String label);
        void onOpenToolsSheet();
        void onOpenPanel();
        void onToggleMic();
        void onSend();
        void onToggleLive();
        void onSpeakLastReply();
        void onClearAttachment();
        void onDraftChanged(String text);
        void onComposerHeightChanged();
    }

    private static final int BG_WHITE = Color.parseColor("#FFFFFF");
    private static final int BG_GOLDEN_SOFT = Color.parseColor("#FBF5E6");
    private static final int BG_GOLDEN_CARD = Color.parseColor("#F3E3B3");
    private static final int GOLD_ACCENT = Color.parseColor("#B8860B");
    private static final int GOLD_BORDER = Color.parseColor("#D4AF37");
    private static final int TEXT_DARK = Color.parseColor("#1F1A11");
    private static final int TEXT_MUTED = Color.parseColor("#6E5D3B");

    public static final String[] QUICK_CHIPS = {
            "Summarize", "Translate", "CodeFix", "UrduReply",
            "Retry", "Search", "Bookmarks", "Export", "Lang", "Stats", "Panel"
    };

    private UiSyncBridge() {}

    public static View buildQuickChipsBar(Host host) {
        MainActivity act = host.activity();
        HorizontalScrollView hsv = new HorizontalScrollView(act);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout.LayoutParams hsvLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hsvLp.bottomMargin = host.dp(6);
        hsv.setLayoutParams(hsvLp);

        LinearLayout row = new LinearLayout(act);
        row.setOrientation(LinearLayout.HORIZONTAL);

        for (String label : QUICK_CHIPS) {
            TextView chip = new TextView(act);
            chip.setText(label);
            chip.setTextColor(TEXT_DARK);
            chip.setTextSize(11f);
            chip.setPadding(host.dp(10), host.dp(5), host.dp(10), host.dp(5));

            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(host.dp(14));
            bg.setColor(BG_GOLDEN_SOFT);
            bg.setStroke(host.dp(1), GOLD_BORDER);
            chip.setBackground(bg);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = host.dp(6);
            chip.setLayoutParams(lp);

            chip.setOnClickListener(v -> host.onQuickChip(label));
            row.addView(chip);
        }

        hsv.addView(row);
        return hsv;
    }

    public static TextView buildAttachmentChip(Host host) {
        MainActivity act = host.activity();
        TextView chip = new TextView(act);
        chip.setVisibility(View.GONE);
        chip.setTextColor(TEXT_DARK);
        chip.setTextSize(12f);
        chip.setPadding(host.dp(12), host.dp(6), host.dp(12), host.dp(6));

        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(host.dp(14));
        bg.setColor(BG_GOLDEN_CARD);
        bg.setStroke(host.dp(1), GOLD_BORDER);
        chip.setBackground(bg);

        chip.setOnClickListener(v -> host.onClearAttachment());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(host.dp(4), 0, host.dp(4), host.dp(6));
        chip.setLayoutParams(lp);
        return chip;
    }

    public static final class ComposerRefs {
        public final LinearLayout card;
        public final TextView statusText;
        public final TextView panelPill;
        public final EditText promptInput;
        public final ImageView plusBtn;
        public final ImageView micBtn;
        public final Button sendBtn;
        public final Button liveBtn;

        public ComposerRefs(LinearLayout card, TextView statusText, TextView panelPill,
                            EditText promptInput, ImageView plusBtn, ImageView micBtn,
                            Button sendBtn, Button liveBtn) {
            this.card = card;
            this.statusText = statusText;
            this.panelPill = panelPill;
            this.promptInput = promptInput;
            this.plusBtn = plusBtn;
            this.micBtn = micBtn;
            this.sendBtn = sendBtn;
            this.liveBtn = liveBtn;
        }
    }

    public static ComposerRefs buildComposerCard(Host host, String savedDraft) {
        MainActivity act = host.activity();
        SharedPreferences prefs = host.prefs();
        LiveAppEngine.ThemePalette palette = host.palette();
        int accent = (palette != null) ? palette.accent : GOLD_ACCENT;

        LinearLayout card = new LinearLayout(act);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(host.dp(14), host.dp(10), host.dp(14), host.dp(12));
        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setCornerRadius(host.dp(28));
        cardBg.setColor(BG_WHITE);
        cardBg.setStroke(host.dp(1), GOLD_BORDER);
        card.setBackground(cardBg);

        LinearLayout statusStrip = new LinearLayout(act);
        statusStrip.setOrientation(LinearLayout.HORIZONTAL);
        statusStrip.setGravity(Gravity.CENTER_VERTICAL);
        statusStrip.setPadding(host.dp(2), host.dp(2), host.dp(2), host.dp(8));

        TextView statusText = new TextView(act);
        statusText.setTextSize(12f);
        statusText.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        statusStrip.addView(statusText);

        TextView panelPill = new TextView(act);
        panelPill.setText("Panel");
        panelPill.setTextColor(TEXT_DARK);
        panelPill.setTextSize(12f);
        panelPill.setTypeface(Typeface.DEFAULT_BOLD);
        panelPill.setPadding(host.dp(12), host.dp(5), host.dp(12), host.dp(5));
        GradientDrawable pBg = new GradientDrawable();
        pBg.setCornerRadius(host.dp(16));
        pBg.setColor(BG_GOLDEN_SOFT);
        pBg.setStroke(host.dp(1), GOLD_BORDER);
        panelPill.setBackground(pBg);
        panelPill.setOnClickListener(v -> host.onOpenPanel());
        statusStrip.addView(panelPill);
        card.addView(statusStrip);

        View divider = new View(act);
        divider.setBackgroundColor(BG_GOLDEN_CARD);
        LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, host.dp(1));
        divLp.bottomMargin = host.dp(6);
        divider.setLayoutParams(divLp);
        card.addView(divider);

        EditText promptInput = new EditText(act);
        promptInput.setHint(prefs != null
                ? prefs.getString(GoldenControlPanel.KEY_COMPOSER_HINT, "اے آئی سے پوچھیں...")
                : "اے آئی سے پوچھیں...");
        promptInput.setTextColor(TEXT_DARK);
        promptInput.setHintTextColor(TEXT_MUTED);
        promptInput.setBackground(null);
        promptInput.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        promptInput.setSingleLine(false);
        promptInput.setMinLines(1);
        promptInput.setMaxLines(6);
        promptInput.setVerticalScrollBarEnabled(true);
        promptInput.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        promptInput.setTextSize(15f);
        promptInput.setPadding(host.dp(4), host.dp(8), host.dp(4), host.dp(10));
        promptInput.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        if (!TextUtils.isEmpty(savedDraft)) {
            promptInput.setText(savedDraft);
            promptInput.setSelection(savedDraft.length());
        }
        promptInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                host.onDraftChanged(s.toString());
                host.onComposerHeightChanged();
            }
        });
        card.addView(promptInput);

        LinearLayout actionRow = new LinearLayout(act);
        actionRow.setOrientation(LinearLayout.HORIZONTAL);
        actionRow.setGravity(Gravity.CENTER_VERTICAL);
        actionRow.setPadding(0, host.dp(6), 0, 0);

        ImageView plusBtn = makeComposerIcon(host, null, "Add", BG_GOLDEN_SOFT, TEXT_DARK);
        plusBtn.setImageDrawable(new Drawable() {
            @Override
            public void draw(@NonNull Canvas c) {
                Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
                p.setColor(TEXT_DARK);
                p.setStrokeWidth(host.dp(2.4f));
                p.setStrokeCap(Paint.Cap.ROUND);
                float cx = getBounds().exactCenterX();
                float cy = getBounds().exactCenterY();
                float arm = host.dp(7.5f);
                c.drawLine(cx - arm, cy, cx + arm, cy, p);
                c.drawLine(cx, cy - arm, cx, cy + arm, p);
            }
            @Override public void setAlpha(int a) {}
            @Override public void setColorFilter(@Nullable ColorFilter cf) {}
            @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
        });
        plusBtn.setOnClickListener(v -> host.onOpenToolsSheet());
        actionRow.addView(plusBtn);

        View spacer = new View(act);
        spacer.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));
        actionRow.addView(spacer);

        ImageView micBtn = makeComposerIcon(host, ToolIconsDrawable.TOOL_AVATAR, "Mic", BG_GOLDEN_SOFT, TEXT_DARK);
        micBtn.setOnClickListener(v -> host.onToggleMic());
        actionRow.addView(micBtn);

        String sendLabel = prefs != null
                ? prefs.getString(GoldenControlPanel.KEY_SEND_LABEL, "Send")
                : "Send";
        Button sendBtn = makeRoundBtn(host, sendLabel, accent, BG_WHITE);
        sendBtn.setOnClickListener(v -> host.onSend());
        actionRow.addView(sendBtn);

        Button liveBtn = makeRoundBtn(host,
                host.ttsEnabled() ? "Live" : "Mute",
                BG_GOLDEN_CARD, accent);
        liveBtn.setOnClickListener(v -> host.onToggleLive());
        liveBtn.setOnLongClickListener(v -> {
            host.onSpeakLastReply();
            return true;
        });
        actionRow.addView(liveBtn);

        card.addView(actionRow);

        ComposerRefs refs = new ComposerRefs(card, statusText, panelPill, promptInput, plusBtn, micBtn, sendBtn, liveBtn);
        refreshStatus(host, refs);
        return refs;
    }

    public static void applyLiveState(Host host, ComposerRefs refs) {
        if (refs == null) return;
        SharedPreferences prefs = host.prefs();
        LiveAppEngine.ThemePalette palette = host.palette();
        int accent = (palette != null) ? palette.accent : GOLD_ACCENT;

        if (refs.promptInput != null) {
            String hint = prefs != null
                    ? prefs.getString(GoldenControlPanel.KEY_COMPOSER_HINT, "اے آئی سے پوچھیں...")
                    : "اے آئی سے پوچھیں...";
            refs.promptInput.setHint(hint);
        }
        if (refs.sendBtn != null) {
            String sendLabel = prefs != null
                    ? prefs.getString(GoldenControlPanel.KEY_SEND_LABEL, "Send")
                    : "Send";
            refs.sendBtn.setText(sendLabel);
            GradientDrawable sBg = new GradientDrawable();
            sBg.setCornerRadius(host.dp(20));
            sBg.setColor(accent);
            sBg.setStroke(host.dp(1), GOLD_BORDER);
            refs.sendBtn.setBackground(sBg);
        }
        if (refs.liveBtn != null) {
            refs.liveBtn.setText(host.ttsEnabled() ? "Live" : "Mute");
            refs.liveBtn.setTextColor(accent);
        }
        refreshStatus(host, refs);
    }

    public static void refreshStatus(Host host, ComposerRefs refs) {
        if (refs == null || refs.statusText == null) return;
        if (host.isListeningVoice()) {
            refs.statusText.setText("سن رہا ہے... بولیں (دوبارہ مائیک دبائیں تو Stop)");
            refs.statusText.setTextColor(GOLD_ACCENT);
            return;
        }
        MainActivity act = host.activity();
        boolean hasKey = AdminConfigClient.hasValidKey(act);
        String proxy = AdminConfigClient.getProxyUrl(act);
        String model = AdminConfigClient.getModelName(act);
        boolean hasProxy = !TextUtils.isEmpty(proxy);
        refs.statusText.setTextColor(TEXT_MUTED);
        refs.statusText.setText("اے آئی • " + host.activeMode()
                + (TextUtils.isEmpty(model) ? "" : " • " + model)
                + (hasKey ? " • Ready" : " • Key Needed")
                + (hasProxy ? " • Proxy" : ""));
    }

    public static String buildStatsText(Host host) {
        MainActivity act = host.activity();
        boolean hasKey = AdminConfigClient.hasValidKey(act);
        String proxy = AdminConfigClient.getProxyUrl(act);
        String model = AdminConfigClient.getModelName(act);
        boolean hasProxy = !TextUtils.isEmpty(proxy);
        return "Mode: " + host.activeMode()
                + " | Model: " + (TextUtils.isEmpty(model) ? AdminConfigClient.DEFAULT_MODEL : model)
                + " | Net: " + (host.isNetworkAvailable() ? "Online" : "Offline")
                + " | API: " + (hasKey ? "Ready" : "Missing")
                + " | Proxy: " + (hasProxy ? "On" : "Off")
                + " | Messages: " + host.messageCount()
                + " | Bookmarks: " + host.bookmarkCount()
                + " | Training: " + host.trainingCount()
                + " | Lang: " + host.replyLanguageHint();
    }

    private static ImageView makeComposerIcon(Host host, String iconKey, String desc, int bg, int tint) {
        ImageView iv = new ImageView(host.activity());
        iv.setContentDescription(desc);
        iv.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        iv.setPadding(host.dp(10), host.dp(10), host.dp(10), host.dp(10));
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.OVAL);
        gd.setColor(bg);
        gd.setStroke(host.dp(1), GOLD_BORDER);
        iv.setBackground(gd);
        if (iconKey != null) {
            try {
                iv.setImageDrawable(ToolIconsDrawable.forTool(host.activity(), iconKey, tint));
            } catch (Throwable ignored) {
            }
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(host.dp(44), host.dp(44));
        lp.leftMargin = host.dp(6);
        iv.setLayoutParams(lp);
        return iv;
    }

    private static Button makeRoundBtn(Host host, String text, int bg, int textColor) {
        Button b = new Button(host.activity());
        b.setText(text);
        b.setAllCaps(false);
        b.setTextColor(textColor);
        b.setTextSize(12f);
        b.setMinimumWidth(0);
        b.setMinimumHeight(0);
        b.setPadding(host.dp(10), host.dp(8), host.dp(10), host.dp(8));
        GradientDrawable gd = new GradientDrawable();
        gd.setCornerRadius(host.dp(20));
        gd.setColor(bg);
        gd.setStroke(host.dp(1), GOLD_BORDER);
        b.setBackground(gd);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, host.dp(42));
        lp.leftMargin = host.dp(4);
        b.setLayoutParams(lp);
        return b;
    }
}

package com.vlogai.assistant;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.speech.tts.TextToSpeech;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;

public final class MusaVoiceHelper {

    private TextToSpeech tts;
    private boolean ready = false;
    private String lastSpokenText = "";

    public MusaVoiceHelper(Context context) {
        tts = new TextToSpeech(context.getApplicationContext(), status -> {
            if (status == TextToSpeech.SUCCESS) {
                int res = tts.setLanguage(new Locale("ur", "PK"));
                if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                    tts.setLanguage(Locale.getDefault());
                }
                ready = true;
            }
        });
    }

    public boolean isTtsEnabled(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(
                TopBarSettingsHelper.PREFS_NAME, Context.MODE_PRIVATE);
        return prefs.getBoolean(TopBarSettingsHelper.KEY_TTS_ENABLED, true);
    }

    public void speak(Context context, String text) {
        if (TextUtils.isEmpty(text)) return;
        lastSpokenText = text.trim();

        if (!ready || tts == null) {
            Toast.makeText(context, "Voice engine loading...", Toast.LENGTH_SHORT).show();
            return;
        }
        tts.stop();
        tts.speak(lastSpokenText, TextToSpeech.QUEUE_FLUSH, null, "musa_utterance");
    }

    public void speakLastOrToggle(Context context) {
        if (tts != null && tts.isSpeaking()) {
            tts.stop();
            Toast.makeText(context, "Stopped speaking", Toast.LENGTH_SHORT).show();
            return;
        }
        if (TextUtils.isEmpty(lastSpokenText)) {
            Toast.makeText(context, "No text to read yet", Toast.LENGTH_SHORT).show();
            return;
        }
        speak(context, lastSpokenText);
    }

    public void stop() {
        if (tts != null) {
            tts.stop();
        }
    }

    public void shutdown() {
        if (tts != null) {
            tts.stop();
            tts.shutdown();
            tts = null;
        }
    }

    public View buildTopSpeakerButton(Activity activity) {
        TextView btn = new TextView(activity);
        btn.setText("🔊");
        btn.setTextSize(16f);
        btn.setGravity(Gravity.CENTER);

        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(Color.parseColor("#FFFFFF"));
        bg.setStroke(dp(activity, 1), Color.parseColor("#E2E8F0"));
        btn.setBackground(bg);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(activity, 40), dp(activity, 40));
        lp.leftMargin = dp(activity, 6);
        btn.setLayoutParams(lp);

        btn.setOnClickListener(v -> speakLastOrToggle(activity));
        btn.setOnLongClickListener(v -> {
            stop();
            Toast.makeText(activity, "Voice muted", Toast.LENGTH_SHORT).show();
            return true;
        });
        return btn;
    }

    public View buildMessageCardWithSpeakButton(Activity activity, String senderLabel, String messageText) {
        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(activity, 14), dp(activity, 12), dp(activity, 14), dp(activity, 10));

        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(activity, 18));
        bg.setColor(Color.parseColor("#FFFFFF"));
        bg.setStroke(dp(activity, 1), Color.parseColor("#E2E8F0"));
        card.setBackground(bg);

        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cardLp.bottomMargin = dp(activity, 10);
        card.setLayoutParams(cardLp);

        if (!TextUtils.isEmpty(senderLabel)) {
            TextView lbl = new TextView(activity);
            lbl.setText(senderLabel);
            lbl.setTextColor(Color.parseColor("#64748B"));
            lbl.setTextSize(12f);
            lbl.setTypeface(Typeface.DEFAULT_BOLD);
            card.addView(lbl);
        }

        TextView msgTv = new TextView(activity);
        msgTv.setText(messageText);
        msgTv.setTextColor(Color.parseColor("#0F172A"));
        msgTv.setTextSize(15f);
        msgTv.setPadding(0, dp(activity, 4), 0, dp(activity, 8));
        card.addView(msgTv);

        LinearLayout footer = new LinearLayout(activity);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);

        TextView speakChip = new TextView(activity);
        speakChip.setText("🔊 Speak");
        speakChip.setTextColor(Color.parseColor("#0F172A"));
        speakChip.setTextSize(12f);
        speakChip.setTypeface(Typeface.DEFAULT_BOLD);
        speakChip.setPadding(dp(activity, 12), dp(activity, 6), dp(activity, 12), dp(activity, 6));

        GradientDrawable chipBg = new GradientDrawable();
        chipBg.setCornerRadius(dp(activity, 16));
        chipBg.setColor(Color.parseColor("#DBEAFE"));
        speakChip.setBackground(chipBg);

        speakChip.setOnClickListener(v -> speak(activity, messageText));
        footer.addView(speakChip);
        card.addView(footer);

        return card;
    }

    private int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}

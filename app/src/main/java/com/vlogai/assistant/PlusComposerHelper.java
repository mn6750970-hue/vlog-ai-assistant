package com.vlogai.assistant;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.provider.MediaStore;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.google.android.material.bottomsheet.BottomSheetDialog;

public final class PlusComposerHelper {

    public static final int REQ_PICK_IMAGE = 9101;
    public static final int REQ_PICK_VIDEO = 9102;
    public static final int REQ_CAPTURE_IMAGE = 9103;
    public static final int REQ_RECORD_AUDIO = 9104;

    public interface ComposerListener {
        void onSendPrompt(String text, Uri attachmentUri, String mimeType);
        void onMicClicked();
        void onLiveVoiceClicked();
        void onToolSelected(String toolKey);
    }

    private Uri pendingUri;
    private String pendingMime;
    private EditText currentInput;

    public View buildBottomPillBar(Activity activity, ComposerListener listener) {
        LinearLayout pill = new LinearLayout(activity);
        pill.setOrientation(LinearLayout.HORIZONTAL);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        pill.setPadding(dp(activity, 12), dp(activity, 6), dp(activity, 8), dp(activity, 6));

        GradientDrawable pillBg = new GradientDrawable();
        pillBg.setShape(GradientDrawable.RECTANGLE);
        pillBg.setCornerRadius(dp(activity, 34));
        pillBg.setColor(Color.parseColor("#FFFFFF"));
        pillBg.setStroke(dp(activity, 1), Color.parseColor("#E2E8F0"));
        pill.setBackground(pillBg);

        TextView plusBtn = new TextView(activity);
        plusBtn.setText("+");
        plusBtn.setTextColor(Color.parseColor("#0F172A"));
        plusBtn.setTextSize(26f);
        plusBtn.setGravity(Gravity.CENTER);
        plusBtn.setLayoutParams(new LinearLayout.LayoutParams(dp(activity, 44), dp(activity, 44)));
        plusBtn.setOnClickListener(v -> showPlusSheet(activity, listener));
        pill.addView(plusBtn);

        EditText input = new EditText(activity);
        currentInput = input;
        input.setHint("Ask App Musa...");
        input.setHintTextColor(Color.parseColor("#64748B"));
        input.setTextColor(Color.parseColor("#0F172A"));
        input.setTextSize(15f);
        input.setBackground(null);
        input.setMaxLines(3);
        LinearLayout.LayoutParams inputLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        inputLp.setMargins(dp(activity, 6), 0, dp(activity, 6), 0);
        pill.addView(input, inputLp);

        ImageButton micBtn = new ImageButton(activity);
        micBtn.setImageResource(android.R.drawable.ic_btn_speak_now);
        micBtn.setBackground(null);
        micBtn.setContentDescription("Speak");
        micBtn.setLayoutParams(new LinearLayout.LayoutParams(dp(activity, 40), dp(activity, 40)));
        micBtn.setOnClickListener(v -> {
            if (listener != null) listener.onMicClicked();
        });
        pill.addView(micBtn);

        TextView voiceBtn = new TextView(activity);
        voiceBtn.setText("▶");
        voiceBtn.setTextColor(Color.parseColor("#0F172A"));
        voiceBtn.setTextSize(15f);
        voiceBtn.setGravity(Gravity.CENTER);
        GradientDrawable voiceBg = new GradientDrawable();
        voiceBg.setShape(GradientDrawable.OVAL);
        voiceBg.setColor(Color.parseColor("#DBEAFE"));
        voiceBtn.setBackground(voiceBg);
        LinearLayout.LayoutParams voiceLp = new LinearLayout.LayoutParams(dp(activity, 44), dp(activity, 44));
        voiceLp.setMargins(dp(activity, 4), 0, 0, 0);
        voiceBtn.setLayoutParams(voiceLp);
        voiceBtn.setOnClickListener(v -> {
            String typed = input.getText() != null ? input.getText().toString().trim() : "";
            if (!TextUtils.isEmpty(typed) || pendingUri != null) {
                String promptToSend = TextUtils.isEmpty(typed) ? "Analyze attached media" : typed;
                if (listener != null) listener.onSendPrompt(promptToSend, pendingUri, pendingMime);
                input.setText("");
                clearAttachment();
            } else if (listener != null) {
                listener.onLiveVoiceClicked();
            }
        });
        pill.addView(voiceBtn);

        return pill;
    }

    public void setInputText(String text) {
        if (currentInput != null) {
            currentInput.setText(text);
        }
    }

    public void showPlusSheet(Activity activity, ComposerListener listener) {
        BottomSheetDialog dialog = new BottomSheetDialog(activity);

        ScrollView scroll = new ScrollView(activity);
        LinearLayout container = new LinearLayout(activity);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(dp(activity, 18), dp(activity, 14), dp(activity, 18), dp(activity, 24));
        container.setBackgroundColor(Color.parseColor("#FFFFFF"));

        View handle = new View(activity);
        GradientDrawable handleBg = new GradientDrawable();
        handleBg.setCornerRadius(dp(activity, 8));
        handleBg.setColor(Color.parseColor("#CBD5E1"));
        handle.setBackground(handleBg);
        LinearLayout.LayoutParams handleLp = new LinearLayout.LayoutParams(dp(activity, 48), dp(activity, 5));
        handleLp.gravity = Gravity.CENTER_HORIZONTAL;
        handleLp.setMargins(0, 0, 0, dp(activity, 14));
        container.addView(handle, handleLp);

        LinearLayout topRow = new LinearLayout(activity);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setWeightSum(3f);

        topRow.addView(makeTopCard(activity, "🖼", "Photos", () -> {
            dialog.dismiss();
            openGallery(activity, "image/*", REQ_PICK_IMAGE);
        }));
        topRow.addView(makeTopCard(activity, "📷", "Camera", () -> {
            dialog.dismiss();
            openCamera(activity);
        }));
        topRow.addView(makeTopCard(activity, "🙂", "Avatar", () -> {
            dialog.dismiss();
            if (listener != null) listener.onToolSelected("avatar");
        }));
        container.addView(topRow);

        container.addView(makeActionRow(activity, "✨", "Create images",
                "Visualise and edit", null, () -> {
                    dialog.dismiss();
                    if (listener != null) listener.onToolSelected("create_images");
                }));
        container.addView(makeActionRow(activity, "🎬", "Video",
                "Upload video from gallery", "Gallery", () -> {
                    dialog.dismiss();
                    openGallery(activity, "video/*", REQ_PICK_VIDEO);
                }));
        container.addView(makeActionRow(activity, "🎙", "Audio recording",
                "Record voice note to send", "Record", () -> {
                    dialog.dismiss();
                    openAudioRecorder(activity);
                }));
        container.addView(makeActionRow(activity, "🎵", "Create music",
                "Make audio tracks", null, () -> {
                    dialog.dismiss();
                    if (listener != null) listener.onToolSelected("create_music");
                }));
        container.addView(makeActionRow(activity, "📋", "Canvas",
                "Workspace & drafts", null, () -> {
                    dialog.dismiss();
                    if (listener != null) listener.onToolSelected("canvas");
                }));

        scroll.addView(container);
        dialog.setContentView(scroll);
        dialog.show();
    }

    private View makeTopCard(Activity activity, String emoji, String label, Runnable onClick) {
        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER);
        card.setPadding(dp(activity, 8), dp(activity, 18), dp(activity, 8), dp(activity, 18));

        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(activity, 20));
        bg.setColor(Color.parseColor("#F1F5F9"));
        card.setBackground(bg);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMargins(dp(activity, 4), 0, dp(activity, 4), dp(activity, 12));
        card.setLayoutParams(lp);

        TextView icon = new TextView(activity);
        icon.setText(emoji);
        icon.setTextSize(24f);
        icon.setGravity(Gravity.CENTER);
        card.addView(icon);

        TextView title = new TextView(activity);
        title.setText(label);
        title.setTextColor(Color.parseColor("#0F172A"));
        title.setTextSize(14f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setPadding(0, dp(activity, 6), 0, 0);
        card.addView(title);

        card.setOnClickListener(v -> onClick.run());
        return card;
    }

    private View makeActionRow(Activity activity, String emoji, String title,
                               String subtitle, String badge, Runnable onClick) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(activity, 8), dp(activity, 13), dp(activity, 8), dp(activity, 13));

        TextView icon = new TextView(activity);
        icon.setText(emoji);
        icon.setTextSize(20f);
        icon.setLayoutParams(new LinearLayout.LayoutParams(dp(activity, 38), ViewGroup.LayoutParams.WRAP_CONTENT));
        row.addView(icon);

        LinearLayout textCol = new LinearLayout(activity);
        textCol.setOrientation(LinearLayout.VERTICAL);
        textCol.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView titleTv = new TextView(activity);
        titleTv.setText(title);
        titleTv.setTextColor(Color.parseColor("#0F172A"));
        titleTv.setTextSize(16f);
        titleTv.setTypeface(Typeface.DEFAULT_BOLD);
        textCol.addView(titleTv);

        TextView subTv = new TextView(activity);
        subTv.setText(subtitle);
        subTv.setTextColor(Color.parseColor("#64748B"));
        subTv.setTextSize(12.5f);
        textCol.addView(subTv);
        row.addView(textCol);

        if (!TextUtils.isEmpty(badge)) {
            TextView pill = new TextView(activity);
            pill.setText(badge);
            pill.setTextColor(Color.parseColor("#0F172A"));
            pill.setTextSize(12f);
            pill.setPadding(dp(activity, 12), dp(activity, 6), dp(activity, 12), dp(activity, 6));
            GradientDrawable pillBg = new GradientDrawable();
            pillBg.setCornerRadius(dp(activity, 16));
            pillBg.setColor(Color.parseColor("#F1F5F9"));
            pill.setBackground(pillBg);
            row.addView(pill);
        }

        row.setOnClickListener(v -> onClick.run());
        return row;
    }

    public void openGallery(Activity activity, String mime, int requestCode) {
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.setType(mime);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        activity.startActivityForResult(Intent.createChooser(intent, "Select file"), requestCode);
    }

    public void openCamera(Activity activity) {
        Intent intent = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
        if (intent.resolveActivity(activity.getPackageManager()) != null) {
            activity.startActivityForResult(intent, REQ_CAPTURE_IMAGE);
        } else {
            openGallery(activity, "image/*", REQ_PICK_IMAGE);
        }
    }

    public void openAudioRecorder(Activity activity) {
        Intent intent = new Intent(MediaStore.Audio.Media.RECORD_SOUND_ACTION);
        if (intent.resolveActivity(activity.getPackageManager()) != null) {
            activity.startActivityForResult(intent, REQ_RECORD_AUDIO);
        } else {
            openGallery(activity, "audio/*", REQ_RECORD_AUDIO);
        }
    }

    public boolean handleActivityResult(int requestCode, int resultCode, Intent data) {
        if (resultCode != Activity.RESULT_OK || data == null) return false;
        Uri uri = data.getData();
        if (uri == null) return false;

        pendingUri = uri;
        if (requestCode == REQ_PICK_IMAGE || requestCode == REQ_CAPTURE_IMAGE) {
            pendingMime = "image/*";
        } else if (requestCode == REQ_PICK_VIDEO) {
            pendingMime = "video/*";
        } else if (requestCode == REQ_RECORD_AUDIO) {
            pendingMime = "audio/*";
        } else {
            pendingMime = "*/*";
        }
        return true;
    }

    public Uri getPendingUri() {
        return pendingUri;
    }

    public String getPendingMime() {
        return pendingMime;
    }

    public void clearAttachment() {
        pendingUri = null;
        pendingMime = null;
    }

    private static int dp(Activity activity, int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }
}

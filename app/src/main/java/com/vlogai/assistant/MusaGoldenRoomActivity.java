package com.vlogai.assistant;

import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

public class MusaGoldenRoomActivity extends AppCompatActivity {

    private PlusComposerHelper plusComposerHelper;
    private MusaVoiceHelper musaVoiceHelper;
    private MusaConversationHelper conversationHelper;
    private LinearLayout contentCol;
    private ScrollView scrollArea;
    private TextView tvStatusBanner;

    private final TopBarSettingsHelper.TopBarListener topBarListener =
            new TopBarSettingsHelper.TopBarListener() {
                @Override
                public void onMenuClicked() {
                    TopBarSettingsHelper.showSettingsSheet(MusaGoldenRoomActivity.this, this);
                }

                @Override
                public void onNewChatClicked() {
                    contentCol.removeAllViews();
                    contentCol.addView(tvStatusBanner);
                    tvStatusBanner.setText("New App Musa session started");
                    Toast.makeText(MusaGoldenRoomActivity.this, "New chat ready", Toast.LENGTH_SHORT).show();
                }

                @Override
                public void onModeChanged(String mode) {
                    tvStatusBanner.setText("Active mode: " + mode);
                }

                @Override
                public void onSettingsSaved() {
                    tvStatusBanner.setText("Settings saved • Ready");
                }

                @Override
                public void onOpenSection(String sectionKey) {
                    tvStatusBanner.setText("Opened section: " + sectionKey);
                }
            };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        requestWindowFeature(Window.FEATURE_NO_TITLE);
        if (getSupportActionBar() != null) {
            getSupportActionBar().hide();
        }
        enableFullScreenGoldenWindow();

        plusComposerHelper = new PlusComposerHelper();
        musaVoiceHelper = new MusaVoiceHelper(this);
        conversationHelper = new MusaConversationHelper();

        FrameLayout root = new FrameLayout(this);
        root.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));
        root.setBackground(createFullScreenGoldenBackground());

        scrollArea = new ScrollView(this);
        FrameLayout.LayoutParams scrollLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        );
        scrollLp.topMargin = dp(92);
        scrollLp.bottomMargin = dp(94);
        scrollArea.setLayoutParams(scrollLp);

        contentCol = new LinearLayout(this);
        contentCol.setOrientation(LinearLayout.VERTICAL);
        contentCol.setPadding(dp(14), dp(12), dp(14), dp(20));

        tvStatusBanner = new TextView(this);
        tvStatusBanner.setText("App Musa ready • Tap ••• for Settings or 🎤 to speak");
        tvStatusBanner.setTextColor(Color.parseColor("#1E1603"));
        tvStatusBanner.setTextSize(13.5f);
        tvStatusBanner.setGravity(Gravity.CENTER);
        tvStatusBanner.setPadding(dp(12), dp(14), dp(12), dp(14));
        GradientDrawable bannerBg = new GradientDrawable();
        bannerBg.setCornerRadius(dp(16));
        bannerBg.setColor(Color.parseColor("#88FFF8DC"));
        tvStatusBanner.setBackground(bannerBg);
        contentCol.addView(tvStatusBanner);

        scrollArea.addView(contentCol);
        root.addView(scrollArea);

        View topSpeakerBtn = musaVoiceHelper.buildTopSpeakerButton(this);
        LinearLayout topBar = TopBarSettingsHelper.buildTopBar(
                this,
                "App Musa",
                topSpeakerBtn,
                topBarListener
        );
        FrameLayout.LayoutParams topLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        topLp.gravity = Gravity.TOP;
        topLp.topMargin = dp(8);
        root.addView(topBar, topLp);

        View bottomBar = plusComposerHelper.buildBottomPillBar(
                this,
                new PlusComposerHelper.ComposerListener() {
                    @Override
                    public void onSendPrompt(String text, Uri attachmentUri, String mimeType) {
                        String promptWithMedia = text;
                        if (attachmentUri != null) {
                            promptWithMedia = text + " [Attached " + mimeType + ": " + attachmentUri + "]";
                        }
                        submitPrompt(promptWithMedia);
                    }

                    @Override
                    public void onMicClicked() {
                        conversationHelper.startSpeechToText(MusaGoldenRoomActivity.this);
                    }

                    @Override
                    public void onLiveVoiceClicked() {
                        conversationHelper.startSpeechToText(MusaGoldenRoomActivity.this);
                    }

                    @Override
                    public void onToolSelected(String toolKey) {
                        tvStatusBanner.setText("Selected tool: " + toolKey);
                    }
                }
        );
        FrameLayout.LayoutParams bottomLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        bottomLp.gravity = Gravity.BOTTOM;
        bottomLp.leftMargin = dp(12);
        bottomLp.rightMargin = dp(12);
        bottomLp.bottomMargin = dp(16);
        root.addView(bottomBar, bottomLp);

        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            int topInset = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top;
            int bottomInset = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom;
            topLp.topMargin = dp(8) + topInset;
            bottomLp.bottomMargin = dp(16) + bottomInset;
            scrollLp.topMargin = dp(84) + topInset;
            scrollLp.bottomMargin = dp(86) + bottomInset;
            topBar.setLayoutParams(topLp);
            bottomBar.setLayoutParams(bottomLp);
            scrollArea.setLayoutParams(scrollLp);
            return insets;
        });

        setContentView(root);
    }

    private void enableFullScreenGoldenWindow() {
        Window window = getWindow();
        WindowCompat.setDecorFitsSystemWindows(window, false);
        window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        window.setStatusBarColor(Color.TRANSPARENT);
        window.setNavigationBarColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.setNavigationBarContrastEnforced(false);
        }
        WindowInsetsControllerCompat controller =
                WindowCompat.getInsetsController(window, window.getDecorView());
        if (controller != null) {
            controller.setAppearanceLightStatusBars(true);
            controller.setAppearanceLightNavigationBars(true);
        }
    }

    private GradientDrawable createFullScreenGoldenBackground() {
        int[] goldenColors = new int[]{
                Color.parseColor("#FFF3B0"),
                Color.parseColor("#F5D061"),
                Color.parseColor("#D4AF37"),
                Color.parseColor("#A67C1E")
        };
        GradientDrawable bg = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                goldenColors
        );
        bg.setCornerRadius(0f);
        return bg;
    }

    private void submitPrompt(String userPrompt) {
        tvStatusBanner.setText("App Musa is thinking...");
        contentCol.addView(musaVoiceHelper.buildMessageCardWithSpeakButton(this, "You", userPrompt));
        scrollToBottom();

        conversationHelper.askGeminiWithFallback(
                this,
                userPrompt,
                new MusaConversationHelper.ReplyCallback() {
                    @Override
                    public void onReplyReady(String replyText) {
                        tvStatusBanner.setText("App Musa replied • Tap 🔊 Speak under message");
                        contentCol.addView(musaVoiceHelper.buildMessageCardWithSpeakButton(
                                MusaGoldenRoomActivity.this, "App Musa", replyText));
                        if (musaVoiceHelper.isTtsEnabled(MusaGoldenRoomActivity.this)) {
                            musaVoiceHelper.speak(MusaGoldenRoomActivity.this, replyText);
                        }
                        scrollToBottom();
                    }

                    @Override
                    public void onReplyError(String errorMessage) {
                        tvStatusBanner.setText("Error: " + errorMessage);
                        contentCol.addView(musaVoiceHelper.buildMessageCardWithSpeakButton(
                                MusaGoldenRoomActivity.this, "System", errorMessage));
                        scrollToBottom();
                    }
                }
        );
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);

        String spoken = conversationHelper.extractSpokenText(requestCode, resultCode, data);
        if (spoken != null && !spoken.isEmpty()) {
            plusComposerHelper.setInputText(spoken);
            submitPrompt(spoken);
            return;
        }

        if (plusComposerHelper.handleActivityResult(requestCode, resultCode, data)) {
            Uri uri = plusComposerHelper.getPendingUri();
            String mime = plusComposerHelper.getPendingMime();
            tvStatusBanner.setText("Attached (" + mime + ") • Tap ▶ to send");
        }
    }

    private void scrollToBottom() {
        scrollArea.post(() -> scrollArea.fullScroll(View.FOCUS_DOWN));
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (conversationHelper != null) conversationHelper.shutdown();
        if (musaVoiceHelper != null) musaVoiceHelper.shutdown();
    }

    private int dp(int value) {
        float density = getResources().getDisplayMetrics().density;
        return Math.round(value * density);
    }
}

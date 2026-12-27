package com.vlogai.assistant;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;
import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;

public class ScreenHelperService extends Service {

    public static final String ACTION_START = "com.vlogai.assistant.action.START_HELPER";
    public static final String ACTION_STOP = "com.vlogai.assistant.action.STOP_HELPER";
    public static final String ACTION_STATUS = "com.vlogai.assistant.action.HELPER_STATUS";
    public static final String EXTRA_STATUS_TEXT = "status_text";

    private static final String CHANNEL_ID = "vlog_ai_helper_channel";
    private static final int NOTIFICATION_ID = 1001;

    private boolean isRunning = false;

    @Override
    public void onCreate() {
        super.onCreate();
        createNotificationChannel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent != null ? intent.getAction() : ACTION_START;

        if (ACTION_STOP.equals(action)) {
            stopHelper();
            return START_NOT_STICKY;
        }

        startHelper();
        return START_STICKY;
    }

    private void startHelper() {
        Notification notification = buildNotification("Foreground helper service running");

        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                resolveForegroundServiceType()
            );
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }

        isRunning = true;
        sendStatusUpdate("Service running");
    }

    private int resolveForegroundServiceType() {
        int type = ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC;
        if (Build.VERSION.SDK_INT >= 34) {
            type |= ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE;
            type |= ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION;
        }
        return type;
    }

    private void stopHelper() {
        isRunning = false;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE);
        } else {
            stopForeground(true);
        }
        sendStatusUpdate("Service stopped");
        stopSelf();
    }

    private Notification buildNotification(String contentText) {
        Intent openIntent = new Intent(this, MainActivity.class);
        openIntent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        int pendingFlags = PendingIntent.FLAG_UPDATE_CURRENT
            | (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M ? PendingIntent.FLAG_IMMUTABLE : 0);

        PendingIntent openPendingIntent = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            pendingFlags
        );

        Intent stopIntent = new Intent(this, ScreenHelperService.class);
        stopIntent.setAction(ACTION_STOP);
        PendingIntent stopPendingIntent = PendingIntent.getService(
            this,
            1,
            stopIntent,
            pendingFlags
        );

        return new NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Vlog AI Assistant")
            .setContentText(contentText)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentIntent(openPendingIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", stopPendingIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build();
    }

    private void sendStatusUpdate(String statusText) {
        Intent statusIntent = new Intent(ACTION_STATUS);
        statusIntent.setPackage(getPackageName());
        statusIntent.putExtra(EXTRA_STATUS_TEXT, statusText);
        sendBroadcast(statusIntent);
    }

    @Override
    public void onDestroy() {
        isRunning = false;
        super.onDestroy();
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID,
                "Vlog AI Helper",
                NotificationManager.IMPORTANCE_LOW
            );
            channel.setDescription("Keepalive notification for Vlog AI Assistant");
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) {
                manager.createNotificationChannel(channel);
            }
        }
    }
}

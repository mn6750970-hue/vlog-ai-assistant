package com.vlogai.assistant;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

public final class ToolIconsDrawable {

    public static final String TOOL_PHOTOS = "photos";
    public static final String TOOL_CAMERA = "camera";
    public static final String TOOL_AVATAR = "avatar";
    public static final String TOOL_CREATE_IMAGES = "images";
    public static final String TOOL_VIDEO = "video";
    public static final String TOOL_MUSIC = "music";
    public static final String TOOL_CANVAS = "canvas";
    public static final String TOOL_RESEARCH = "research";
    public static final String TOOL_LEARNING = "learning";
    public static final String TOOL_SETTINGS = "settings";

    private ToolIconsDrawable() {
    }

    public static Drawable forTool(Context context, String toolKey) {
        return forTool(context, toolKey, Color.parseColor("#B8860B"));
    }

    public static Drawable forTool(Context context, String toolKey, int color) {
        return new IconDrawable(toolKey, color);
    }

    private static final class IconDrawable extends Drawable {
        private final String key;
        private final int color;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        IconDrawable(String key, int color) {
            this.key = key;
            this.color = color;
            paint.setColor(color);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
        }

        @Override
        public void draw(@NonNull Canvas canvas) {
            Rect b = getBounds();
            float s = Math.min(b.width(), b.height());
            if (s <= 0f) return;

            float cx = b.exactCenterX();
            float cy = b.exactCenterY();
            float u = s / 24f;
            paint.setColor(color);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(2f, 2.1f * u));

            switch (key) {
                case TOOL_CAMERA:
                    drawCamera(canvas, cx, cy, u);
                    break;
                case TOOL_AVATAR:
                    drawAvatar(canvas, cx, cy, u);
                    break;
                case TOOL_CREATE_IMAGES:
                    drawCreateImages(canvas, cx, cy, u);
                    break;
                case TOOL_VIDEO:
                    drawVideo(canvas, cx, cy, u);
                    break;
                case TOOL_MUSIC:
                    drawMusic(canvas, cx, cy, u);
                    break;
                case TOOL_CANVAS:
                    drawCanvas(canvas, cx, cy, u);
                    break;
                case TOOL_RESEARCH:
                    drawResearch(canvas, cx, cy, u);
                    break;
                case TOOL_LEARNING:
                    drawLearning(canvas, cx, cy, u);
                    break;
                case TOOL_SETTINGS:
                    drawSettings(canvas, cx, cy, u);
                    break;
                case TOOL_PHOTOS:
                default:
                    drawPhotos(canvas, cx, cy, u);
                    break;
            }
        }

        private void drawPhotos(Canvas c, float cx, float cy, float u) {
            RectF frame = new RectF(cx - 8f * u, cy - 7f * u, cx + 8f * u, cy + 8f * u);
            c.drawRoundRect(frame, 2.5f * u, 2.5f * u, paint);
            Path hills = new Path();
            hills.moveTo(cx - 6f * u, cy + 5.5f * u);
            hills.lineTo(cx - 2f * u, cy + 0.5f * u);
            hills.lineTo(cx + 1.5f * u, cy + 4f * u);
            hills.lineTo(cx + 4.5f * u, cy + 1f * u);
            hills.lineTo(cx + 6.5f * u, cy + 5.5f * u);
            c.drawPath(hills, paint);
            c.drawLine(cx + 6.5f * u, cy - 10f * u, cx + 6.5f * u, cy - 5.5f * u, paint);
            c.drawLine(cx + 4.25f * u, cy - 7.75f * u, cx + 8.75f * u, cy - 7.75f * u, paint);
        }

        private void drawCamera(Canvas c, float cx, float cy, float u) {
            RectF body = new RectF(cx - 9.5f * u, cy - 5.5f * u, cx + 9.5f * u, cy + 7.5f * u);
            c.drawRoundRect(body, 2.5f * u, 2.5f * u, paint);
            Path top = new Path();
            top.moveTo(cx - 4f * u, cy - 5.5f * u);
            top.lineTo(cx - 2.3f * u, cy - 8.5f * u);
            top.lineTo(cx + 2.3f * u, cy - 8.5f * u);
            top.lineTo(cx + 4f * u, cy - 5.5f * u);
            c.drawPath(top, paint);
            c.drawCircle(cx, cy + 1f * u, 3.6f * u, paint);
        }

        private void drawAvatar(Canvas c, float cx, float cy, float u) {
            c.drawCircle(cx, cy, 8.8f * u, paint);
            paint.setStyle(Paint.Style.FILL);
            c.drawCircle(cx - 3.2f * u, cy - 2.2f * u, 1.3f * u, paint);
            c.drawCircle(cx + 3.2f * u, cy - 2.2f * u, 1.3f * u, paint);
            paint.setStyle(Paint.Style.STROKE);
            RectF smile = new RectF(cx - 4.8f * u, cy - 0.5f * u, cx + 4.8f * u, cy + 5.2f * u);
            c.drawArc(smile, 15f, 150f, false, paint);
        }

        private void drawCreateImages(Canvas c, float cx, float cy, float u) {
            RectF frame = new RectF(cx - 8.5f * u, cy - 8.5f * u, cx + 8.5f * u, cy + 8.5f * u);
            c.drawRoundRect(frame, 2.4f * u, 2.4f * u, paint);
            Path wave = new Path();
            wave.moveTo(cx - 6.5f * u, cy + 4.5f * u);
            wave.lineTo(cx - 2f * u, cy - 1.5f * u);
            wave.lineTo(cx + 1.5f * u, cy + 2.5f * u);
            wave.lineTo(cx + 5.5f * u, cy - 3.5f * u);
            c.drawPath(wave, paint);
        }

        private void drawVideo(Canvas c, float cx, float cy, float u) {
            RectF box = new RectF(cx - 9f * u, cy - 7.5f * u, cx + 9f * u, cy + 7.5f * u);
            c.drawRoundRect(box, 2.2f * u, 2.2f * u, paint);
            c.drawLine(cx - 9f * u, cy - 2.5f * u, cx + 9f * u, cy - 2.5f * u, paint);
            c.drawLine(cx - 3.5f * u, cy - 7.5f * u, cx - 1f * u, cy - 2.5f * u, paint);
            c.drawLine(cx + 2.5f * u, cy - 7.5f * u, cx + 5f * u, cy - 2.5f * u, paint);
        }

        private void drawMusic(Canvas c, float cx, float cy, float u) {
            Path stem = new Path();
            stem.moveTo(cx - 3f * u, cy + 5.5f * u);
            stem.lineTo(cx - 3f * u, cy - 6.5f * u);
            stem.lineTo(cx + 6.5f * u, cy - 8.5f * u);
            stem.lineTo(cx + 6.5f * u, cy + 3.5f * u);
            c.drawPath(stem, paint);
            c.drawCircle(cx - 5.2f * u, cy + 5.5f * u, 2.6f * u, paint);
            c.drawCircle(cx + 4.3f * u, cy + 3.5f * u, 2.6f * u, paint);
        }

        private void drawCanvas(Canvas c, float cx, float cy, float u) {
            RectF back = new RectF(cx - 4.5f * u, cy - 9f * u, cx + 8.5f * u, cy + 4f * u);
            c.drawRoundRect(back, 2f * u, 2f * u, paint);
            RectF front = new RectF(cx - 8.5f * u, cy - 4f * u, cx + 4.5f * u, cy + 9f * u);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.WHITE);
            c.drawRoundRect(front, 2f * u, 2f * u, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setColor(color);
            c.drawRoundRect(front, 2f * u, 2f * u, paint);
            c.drawLine(cx - 2f * u, cy - 0.5f * u, cx - 2f * u, cy + 5.5f * u, paint);
            c.drawLine(cx - 5f * u, cy + 2.5f * u, cx + 1f * u, cy + 2.5f * u, paint);
        }

        private void drawResearch(Canvas c, float cx, float cy, float u) {
            c.drawCircle(cx - 2.6f * u, cy - 2.2f * u, 4.2f * u, paint);
            c.drawCircle(cx + 2.6f * u, cy - 2.2f * u, 4.2f * u, paint);
            c.drawCircle(cx, cy + 2.8f * u, 4.2f * u, paint);
        }

        private void drawLearning(Canvas c, float cx, float cy, float u) {
            RectF left = new RectF(cx - 9f * u, cy - 6.5f * u, cx, cy + 7.5f * u);
            RectF right = new RectF(cx, cy - 6.5f * u, cx + 9f * u, cy + 7.5f * u);
            c.drawRoundRect(left, 1.8f * u, 1.8f * u, paint);
            c.drawRoundRect(right, 1.8f * u, 1.8f * u, paint);
        }

        private void drawSettings(Canvas c, float cx, float cy, float u) {
            c.drawCircle(cx, cy, 6.2f * u, paint);
            c.drawCircle(cx, cy, 2.2f * u, paint);
            for (int i = 0; i < 6; i++) {
                double rad = Math.toRadians(i * 60.0);
                float x1 = cx + (float) Math.cos(rad) * 6.5f * u;
                float y1 = cy + (float) Math.sin(rad) * 6.5f * u;
                float x2 = cx + (float) Math.cos(rad) * 9.5f * u;
                float y2 = cy + (float) Math.sin(rad) * 9.5f * u;
                c.drawLine(x1, y1, x2, y2, paint);
            }
        }

        @Override
        public void setAlpha(int alpha) {
            paint.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(@Nullable ColorFilter colorFilter) {
            paint.setColorFilter(colorFilter);
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }
}

package com.vlogai.assistant;

import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.LinearInterpolator;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;

public final class MusaGoldenOverlayHelper {

    public static final String[] PALETTE_NAMES = new String[]{
            "Bronze Gold",
            "Cyan & Gold",
            "Rose Amber",
            "Emerald Gold",
            "Solar Fire",
            "Royal Violet",
            "Glacier Neon",
            "Champagne Dusk"
    };

    private static final int[][] PALETTES = new int[][]{
            new int[]{0xFFFFD54F, 0xFFFF9100, 0xFFFFF3B0, 0xFFD4AF37, 0xFF8A5A00},
            new int[]{0xFF00E5FF, 0xFFFFD54F, 0xFF2979FF, 0xFFFFF3B0, 0xFF00B0FF},
            new int[]{0xFFFF4081, 0xFFFFD54F, 0xFFE040FB, 0xFFFF9100, 0xFFFF80AB},
            new int[]{0xFF00E676, 0xFFFFD54F, 0xFF1DE9B6, 0xFFFFB300, 0xFF00BFA5},
            new int[]{0xFFFF3D00, 0xFFFFD54F, 0xFFFF9100, 0xFFFFEA00, 0xFFD50000},
            new int[]{0xFFB388FF, 0xFFFFD54F, 0xFF7C4DFF, 0xFFE1BEE7, 0xFF4A148C},
            new int[]{0xFF18FFFF, 0xFF64FFDA, 0xFF40C4FF, 0xFFFFE57F, 0xFF00838F},
            new int[]{0xFFFFAB91, 0xFFFFD54F, 0xFFFF7043, 0xFFFFF8E1, 0xFF6D4C41}
    };

    private static final String PREFS_NAME = "musa_golden_prefs";
    private static final String KEY_PALETTE_INDEX = "active_palette_index";
    private static final String KEY_AUTO_CYCLE = "auto_cycle_enabled";
    private static final String KEY_SPARKS_ENABLED = "touch_sparks_enabled";

    private static final String TAG_OVERLAY = "musa_orbit_border_overlay";
    private static final String TAG_SHIMMER = "musa_golden_shimmer_overlay";
    private static final String TAG_SPARKS = "musa_touch_sparks_overlay";
    private static final int TAG_GESTURE_KEY = 0x7F0A0001;

    private static final WeakHashMap<View, ValueAnimator> BG_ANIMATORS = new WeakHashMap<>();
    private static final WeakHashMap<View, ValueAnimator> PILL_STROKE_ANIMATORS = new WeakHashMap<>();
    private static final WeakHashMap<View, ObjectAnimator> PILL_PULSE_ANIMATORS = new WeakHashMap<>();
    private static final Set<Application> HOOKED_APPS =
            Collections.newSetFromMap(new WeakHashMap<>());
    private static final Set<ViewGroup> WATCHED_CONTAINERS =
            Collections.newSetFromMap(new WeakHashMap<>());
    private static final Set<View> BOUND_TARGETS =
            Collections.newSetFromMap(new WeakHashMap<>());
    private static final Set<String> REGISTERED_MODULE_CLASSES =
            Collections.synchronizedSet(new LinkedHashSet<>());
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());

    private static int activePaletteIndex = 0;
    private static boolean paletteLoaded = false;

    static {
        REGISTERED_MODULE_CLASSES.add("com.vlogai.assistant.MusaAutoHook");
        REGISTERED_MODULE_CLASSES.add("com.vlogai.assistant.TopBarSettingsHelper");
        REGISTERED_MODULE_CLASSES.add("com.vlogai.assistant.MusaThemeBridge");
    }

    private MusaGoldenOverlayHelper() {
    }

    public static void registerModuleClass(String fqcn) {
        if (fqcn != null && !fqcn.trim().isEmpty()) {
            REGISTERED_MODULE_CLASSES.add(fqcn.trim());
        }
    }

    public static void bindTarget(View target) {
        if (target == null) return;
        BOUND_TARGETS.add(target);
        applyThemeToBoundTarget(target);
    }

    public static void autoLinkKnownModules(Context context, View rootView) {
        if (context == null) return;
        int[] palette = PALETTES[activePaletteIndex];
        String paletteName = getActivePaletteName();

        List<String> snapshot;
        synchronized (REGISTERED_MODULE_CLASSES) {
            snapshot = new ArrayList<>(REGISTERED_MODULE_CLASSES);
        }

        for (String className : snapshot) {
            try {
                Class<?> clazz = Class.forName(className);
                if (context instanceof Activity) {
                    invokeIfPresent(clazz, "attachToActivity",
                            new Class<?>[]{Activity.class},
                            new Object[]{context});
                }
                if (rootView != null) {
                    invokeIfPresent(clazz, "applyMusaTheme",
                            new Class<?>[]{Context.class, View.class, int[].class, String.class},
                            new Object[]{context, rootView, palette, paletteName});
                }
                invokeIfPresent(clazz, "syncTheme",
                        new Class<?>[]{int.class, String.class},
                        new Object[]{palette[0], paletteName});
                invokeIfPresent(clazz, "setPalette",
                        new Class<?>[]{int[].class},
                        new Object[]{palette});
            } catch (Throwable ignored) {
            }
        }
    }

    private static void invokeIfPresent(Class<?> clazz, String methodName, Class<?>[] types, Object[] args) {
        try {
            Method m = clazz.getDeclaredMethod(methodName, types);
            if (!Modifier.isStatic(m.getModifiers())) return;
            m.setAccessible(true);
            m.invoke(null, args);
        } catch (Throwable ignored) {
        }
    }

    public static void enableAutoDiscovery(Application app) {
        if (app == null || HOOKED_APPS.contains(app)) return;
        HOOKED_APPS.add(app);
        ensurePaletteLoaded(app);

        app.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override
            public void onActivityCreated(@NonNull Activity activity, @Nullable Bundle savedInstanceState) {
                MAIN_HANDLER.post(() -> attachToActivity(activity));
            }

            @Override
            public void onActivityStarted(@NonNull Activity activity) {
            }

            @Override
            public void onActivityResumed(@NonNull Activity activity) {
                View root = activity.findViewById(android.R.id.content);
                if (root != null) {
                    attachAll(activity, root);
                    setPaused(root, false);
                    watchAllContainers(root);
                    autoLinkKnownModules(activity, root);
                }
            }

            @Override
            public void onActivityPaused(@NonNull Activity activity) {
                View root = activity.findViewById(android.R.id.content);
                if (root != null) {
                    setPaused(root, true);
                }
            }

            @Override
            public void onActivityStopped(@NonNull Activity activity) {
            }

            @Override
            public void onActivitySaveInstanceState(@NonNull Activity activity, @NonNull Bundle outState) {
            }

            @Override
            public void onActivityDestroyed(@NonNull Activity activity) {
                View root = activity.findViewById(android.R.id.content);
                if (root != null) {
                    detachAll(root);
                }
            }
        });
    }

    public static void attachToActivity(Activity activity) {
        if (activity == null) return;
        if (activity.getApplication() != null) {
            enableAutoDiscovery(activity.getApplication());
        }
        ensurePaletteLoaded(activity);
        View root = activity.findViewById(android.R.id.content);
        if (root != null) {
            attachAll(activity, root);
            enableGestureControls(activity, root);
            watchAllContainers(root);
            autoLinkKnownModules(activity, root);
        }
    }

    public static void attachAll(Context context, View rootView) {
        if (context == null || rootView == null) return;
        ensurePaletteLoaded(context);
        animateBackground(rootView, activePaletteIndex);
        attachShimmerSweep(context, rootView);
        applyPillBlink(rootView, activePaletteIndex);
        attachOrbitBorder(context, rootView);
        attachTouchSparks(context, rootView);
        syncComposerDock(rootView);
        watchAllContainers(rootView);
        syncBoundTargets();
    }

    public static void detachAll(View rootView) {
        if (rootView == null) return;
        ValueAnimator bgAnim = BG_ANIMATORS.remove(rootView);
        if (bgAnim != null) bgAnim.cancel();

        View pill = findMusaPillContainer(rootView);
        if (pill != null) {
            ValueAnimator sAnim = PILL_STROKE_ANIMATORS.remove(pill);
            if (sAnim != null) sAnim.cancel();
            ObjectAnimator pAnim = PILL_PULSE_ANIMATORS.remove(pill);
            if (pAnim != null) pAnim.cancel();
        }

        if (rootView instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) rootView;
            removeByTag(vg, TAG_OVERLAY);
            removeByTag(vg, TAG_SHIMMER);
            removeByTag(vg, TAG_SPARKS);
        }
    }

    private static void removeByTag(ViewGroup vg, String tag) {
        View v = vg.findViewWithTag(tag);
        if (v != null) vg.removeView(v);
    }

    public static void setPaused(View rootView, boolean paused) {
        if (!(rootView instanceof ViewGroup)) return;
        ViewGroup vg = (ViewGroup) rootView;

        ValueAnimator bgAnim = BG_ANIMATORS.get(rootView);
        if (bgAnim != null) {
            if (paused && bgAnim.isRunning()) bgAnim.pause();
            else if (!paused && bgAnim.isPaused()) bgAnim.resume();
        }

        View pill = findMusaPillContainer(rootView);
        if (pill != null) {
            ValueAnimator sAnim = PILL_STROKE_ANIMATORS.get(pill);
            if (sAnim != null) {
                if (paused && sAnim.isRunning()) sAnim.pause();
                else if (!paused && sAnim.isPaused()) sAnim.resume();
            }
            ObjectAnimator pAnim = PILL_PULSE_ANIMATORS.get(pill);
            if (pAnim != null) {
                if (paused && pAnim.isRunning()) pAnim.pause();
                else if (!paused && pAnim.isPaused()) pAnim.resume();
            }
        }

        View border = vg.findViewWithTag(TAG_OVERLAY);
        if (border instanceof OrbitBorderOverlayView) {
            ((OrbitBorderOverlayView) border).setAnimationPaused(paused);
        }
        View shimmer = vg.findViewWithTag(TAG_SHIMMER);
        if (shimmer instanceof ShimmerSweepView) {
            ((ShimmerSweepView) shimmer).setAnimationPaused(paused);
        }
        View sparks = vg.findViewWithTag(TAG_SPARKS);
        if (sparks instanceof TouchSparkOverlayView) {
            ((TouchSparkOverlayView) sparks).setAnimationPaused(paused);
        }
    }

    public static void nextPalette(View rootView) {
        applyPaletteByIndex(rootView, (activePaletteIndex + 1) % PALETTES.length);
        showPaletteToast(rootView);
    }

    public static void previousPalette(View rootView) {
        int prev = (activePaletteIndex - 1 + PALETTES.length) % PALETTES.length;
        applyPaletteByIndex(rootView, prev);
        showPaletteToast(rootView);
    }

    public static void applyPaletteByIndex(View rootView, int index) {
        if (index < 0 || index >= PALETTES.length) return;
        activePaletteIndex = index;
        if (rootView == null) return;

        Context ctx = rootView.getContext();
        savePaletteIndex(ctx, activePaletteIndex);
        animateBackground(rootView, activePaletteIndex);
        applyPillBlink(rootView, activePaletteIndex);
        syncComposerDock(rootView);
        syncBoundTargets();
        autoLinkKnownModules(ctx, rootView);

        if (rootView instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) rootView;
            View border = vg.findViewWithTag(TAG_OVERLAY);
            if (border instanceof OrbitBorderOverlayView) {
                ((OrbitBorderOverlayView) border).setPaletteIndex(activePaletteIndex);
            }
            View shimmer = vg.findViewWithTag(TAG_SHIMMER);
            if (shimmer instanceof ShimmerSweepView) {
                ((ShimmerSweepView) shimmer).setAccentColor(PALETTES[activePaletteIndex][0]);
            }
            View sparks = vg.findViewWithTag(TAG_SPARKS);
            if (sparks instanceof TouchSparkOverlayView) {
                ((TouchSparkOverlayView) sparks).setAccentColor(PALETTES[activePaletteIndex][0]);
            }
            syncBubblesRecursive(vg);
        }
    }

    private static void syncBoundTargets() {
        for (View target : BOUND_TARGETS) {
            if (target != null) {
                applyThemeToBoundTarget(target);
            }
        }
    }

    private static void applyThemeToBoundTarget(View target) {
        int[] p = PALETTES[activePaletteIndex];
        int stroke = applyTimeOfDayTint(p[0]);
        int fill = blendColors(0xFF160E04, p[4], 0.30f);
        Drawable bg = target.getBackground();
        if (bg instanceof GradientDrawable) {
            GradientDrawable gd = (GradientDrawable) bg.mutate();
            gd.setColor(fill);
            gd.setStroke(2, stroke);
        }
        if (target instanceof TextView) {
            ((TextView) target).setTextColor(p[2]);
        }
    }

    public static void showPalettePickerDialog(Activity activity) {
        if (activity == null) return;
        ensurePaletteLoaded(activity);
        View root = activity.findViewById(android.R.id.content);
        SharedPreferences prefs = activity.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        boolean autoCycle = prefs.getBoolean(KEY_AUTO_CYCLE, true);
        boolean sparks = prefs.getBoolean(KEY_SPARKS_ENABLED, true);

        String[] items = new String[PALETTE_NAMES.length + 2];
        System.arraycopy(PALETTE_NAMES, 0, items, 0, PALETTE_NAMES.length);
        items[PALETTE_NAMES.length] = "Auto Cycle: " + (autoCycle ? "ON (Toggle)" : "OFF (Toggle)");
        items[PALETTE_NAMES.length + 1] = "Touch Sparks: " + (sparks ? "ON (Toggle)" : "OFF (Toggle)");

        new AlertDialog.Builder(activity)
                .setTitle("Musa Golden Themes")
                .setItems(items, (dialog, which) -> {
                    if (which < PALETTE_NAMES.length) {
                        applyPaletteByIndex(root, which);
                        showPaletteToast(root);
                    } else if (which == PALETTE_NAMES.length) {
                        setAutoCycleEnabled(root, !autoCycle);
                    } else {
                        setTouchSparksEnabled(root, !sparks);
                    }
                })
                .show();
    }

    public static void setAutoCycleEnabled(View rootView, boolean enabled) {
        if (rootView == null) return;
        SharedPreferences prefs = rootView.getContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit().putBoolean(KEY_AUTO_CYCLE, enabled).apply();

        if (!(rootView instanceof ViewGroup)) return;
        View border = ((ViewGroup) rootView).findViewWithTag(TAG_OVERLAY);
        if (border instanceof OrbitBorderOverlayView) {
            ((OrbitBorderOverlayView) border).setAutoCycleEnabled(enabled);
        }
        Toast.makeText(
                rootView.getContext(),
                "Auto Cycle: " + (enabled ? "ON" : "OFF"),
                Toast.LENGTH_SHORT
        ).show();
    }

    public static void setTouchSparksEnabled(View rootView, boolean enabled) {
        if (rootView == null) return;
        SharedPreferences prefs = rootView.getContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit().putBoolean(KEY_SPARKS_ENABLED, enabled).apply();

        if (!(rootView instanceof ViewGroup)) return;
        View sparks = ((ViewGroup) rootView).findViewWithTag(TAG_SPARKS);
        if (sparks instanceof TouchSparkOverlayView) {
            ((TouchSparkOverlayView) sparks).setEnabledSparks(enabled);
        }
        Toast.makeText(
                rootView.getContext(),
                "Touch Sparks: " + (enabled ? "ON" : "OFF"),
                Toast.LENGTH_SHORT
        ).show();
    }

    public static String getActivePaletteName() {
        return PALETTE_NAMES[activePaletteIndex];
    }

    public static int shiftHue(int color, float deltaDegrees) {
        float[] hsv = new float[3];
        Color.colorToHSV(color, hsv);
        hsv[0] = (hsv[0] + deltaDegrees) % 360f;
        if (hsv[0] < 0f) hsv[0] += 360f;
        return Color.HSVToColor(Color.alpha(color), hsv);
    }

    public static int blendColors(int colorA, int colorB, float ratio) {
        float t = Math.max(0f, Math.min(1f, ratio));
        int a = Color.alpha(colorA) + Math.round((Color.alpha(colorB) - Color.alpha(colorA)) * t);
        int r = Color.red(colorA) + Math.round((Color.red(colorB) - Color.red(colorA)) * t);
        int g = Color.green(colorA) + Math.round((Color.green(colorB) - Color.green(colorA)) * t);
        int b = Color.blue(colorA) + Math.round((Color.blue(colorB) - Color.blue(colorA)) * t);
        return Color.argb(a, r, g, b);
    }

    public static int applyTimeOfDayTint(int baseColor) {
        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        if (hour >= 6 && hour < 17) {
            return blendColors(baseColor, 0xFFFFE082, 0.14f);
        } else if (hour >= 17 && hour < 21) {
            return blendColors(baseColor, 0xFFFF9100, 0.22f);
        }
        return blendColors(baseColor, 0xFF1A237E, 0.18f);
    }

    public static void watchAllContainers(View rootView) {
        if (!(rootView instanceof ViewGroup)) return;
        scanContainersRecursive((ViewGroup) rootView);
    }

    private static void scanContainersRecursive(ViewGroup group) {
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child instanceof ViewGroup) {
                ViewGroup vg = (ViewGroup) child;
                if (looksLikeDynamicList(vg) && !WATCHED_CONTAINERS.contains(vg)) {
                    WATCHED_CONTAINERS.add(vg);
                    syncBubbleColors(vg);
                    vg.setOnHierarchyChangeListener(new ViewGroup.OnHierarchyChangeListener() {
                        @Override
                        public void onChildViewAdded(View parent, View addedChild) {
                            bindTarget(addedChild);
                            vg.post(() -> syncBubbleColors(vg));
                        }

                        @Override
                        public void onChildViewRemoved(View parent, View removedChild) {
                        }
                    });
                }
                scanContainersRecursive(vg);
            }
        }
    }

    private static boolean looksLikeDynamicList(ViewGroup vg) {
        if (vg instanceof LinearLayout && ((LinearLayout) vg).getOrientation() == LinearLayout.VERTICAL) {
            if (vg.getChildCount() >= 1 && vg.getChildAt(0) instanceof TextView) {
                return true;
            }
        }
        return false;
    }

    public static void syncBubbleColors(ViewGroup chatContainer) {
        if (chatContainer == null) return;
        int[] palette = PALETTES[activePaletteIndex];
        int strokeColor = applyTimeOfDayTint(palette[0]);
        int userBg = blendColors(0xFF1A1105, palette[3], 0.20f);
        int botBg = blendColors(0xFF120B03, palette[4], 0.28f);

        for (int i = 0; i < chatContainer.getChildCount(); i++) {
            View child = chatContainer.getChildAt(i);
            if (!(child instanceof TextView)) continue;
            TextView tv = (TextView) child;
            Drawable bg = tv.getBackground();
            if (bg instanceof GradientDrawable) {
                GradientDrawable gd = (GradientDrawable) bg.mutate();
                String txt = tv.getText() != null ? tv.getText().toString() : "";
                gd.setColor(txt.startsWith("You:") ? userBg : botBg);
                gd.setStroke(2, strokeColor);
            }
            tv.setTextColor(0xFFFFF3B0);
        }
    }

    private static void syncBubblesRecursive(ViewGroup group) {
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child instanceof ViewGroup) {
                ViewGroup vg = (ViewGroup) child;
                if (vg.getChildCount() > 0 && vg.getChildAt(0) instanceof TextView) {
                    syncBubbleColors(vg);
                }
                syncBubblesRecursive(vg);
            }
        }
    }

    private static void syncComposerDock(View rootView) {
        if (!(rootView instanceof ViewGroup)) return;
        int[] palette = PALETTES[activePaletteIndex];
        int borderCol = applyTimeOfDayTint(palette[0]);
        int dockBg = blendColors(0xFF160E04, palette[4], 0.30f);
        tintComposerViews((ViewGroup) rootView, dockBg, borderCol, palette[2]);
    }

    private static void tintComposerViews(ViewGroup group, int dockBg, int borderCol, int accentText) {
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child instanceof EditText) {
                EditText et = (EditText) child;
                et.setTextColor(0xFFFFF8E1);
                et.setHintTextColor(blendColors(0xFFD4AF37, accentText, 0.35f));
            } else if (child instanceof Button) {
                Button btn = (Button) child;
                Drawable bg = btn.getBackground();
                if (bg instanceof GradientDrawable) {
                    GradientDrawable gd = (GradientDrawable) bg.mutate();
                    gd.setStroke(2, borderCol);
                }
            } else if (child instanceof ViewGroup) {
                ViewGroup vg = (ViewGroup) child;
                Drawable bg = vg.getBackground();
                if (bg instanceof GradientDrawable && vg.getChildCount() >= 3) {
                    GradientDrawable gd = (GradientDrawable) bg.mutate();
                    gd.setColor(dockBg);
                    gd.setStroke(3, borderCol);
                }
                tintComposerViews(vg, dockBg, borderCol, accentText);
            }
        }
    }

    private static void enableGestureControls(Context context, View rootView) {
        Object existing = rootView.getTag(TAG_GESTURE_KEY);
        if (existing != null) return;
        rootView.setTag(TAG_GESTURE_KEY, Boolean.TRUE);

        final long[] tapTimes = new long[3];
        final int[] tapCount = new int[]{0};

        GestureDetector detector = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDoubleTap(MotionEvent e) {
                nextPalette(rootView);
                return true;
            }
        });

        rootView.setOnTouchListener((v, event) -> {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                long now = SystemClock.uptimeMillis();
                if (tapCount[0] == 0 || now - tapTimes[tapCount[0] - 1] > 450L) {
                    tapCount[0] = 0;
                }
                tapTimes[tapCount[0]++] = now;
                if (tapCount[0] == 3) {
                    tapCount[0] = 0;
                    SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
                    boolean nextCycle = !prefs.getBoolean(KEY_AUTO_CYCLE, true);
                    setAutoCycleEnabled(rootView, nextCycle);
                }

                if (rootView instanceof ViewGroup) {
                    View sparks = ((ViewGroup) rootView).findViewWithTag(TAG_SPARKS);
                    if (sparks instanceof TouchSparkOverlayView) {
                        ((TouchSparkOverlayView) sparks).spawnSpark(event.getX(), event.getY());
                    }
                }
            }
            detector.onTouchEvent(event);
            return false;
        });
    }

    private static void showPaletteToast(View rootView) {
        if (rootView == null || rootView.getContext() == null) return;
        Toast.makeText(
                rootView.getContext(),
                "Theme: " + getActivePaletteName(),
                Toast.LENGTH_SHORT
        ).show();
    }

    private static void ensurePaletteLoaded(Context context) {
        if (paletteLoaded || context == null) return;
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        int saved = prefs.getInt(KEY_PALETTE_INDEX, 0);
        if (saved >= 0 && saved < PALETTES.length) {
            activePaletteIndex = saved;
        }
        paletteLoaded = true;
    }

    private static void savePaletteIndex(Context context, int index) {
        if (context == null) return;
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit().putInt(KEY_PALETTE_INDEX, index).apply();
    }

    private static void animateBackground(View rootView, int paletteIdx) {
        ValueAnimator existing = BG_ANIMATORS.remove(rootView);
        if (existing != null) existing.cancel();

        int[] p = PALETTES[paletteIdx];
        int darkBase = applyTimeOfDayTint(0xFF0B0702);
        int midLow = blendColors(darkBase, p[4], 0.55f);
        int midHigh = blendColors(darkBase, p[1], 0.42f);

        GradientDrawable bgGrad = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{darkBase, midLow, 0xFF120B03}
        );
        rootView.setBackground(bgGrad);

        ValueAnimator anim = ValueAnimator.ofFloat(0f, 1f);
        anim.setDuration(2800L);
        anim.setRepeatCount(ValueAnimator.INFINITE);
        anim.setRepeatMode(ValueAnimator.REVERSE);
        anim.addUpdateListener(a -> {
            float f = (float) a.getAnimatedValue();
            float hueDrift = (float) (Math.sin(f * Math.PI) * 14.0);
            int animatedMid = blendColors(midLow, shiftHue(midHigh, hueDrift), f);
            bgGrad.setColors(new int[]{darkBase, animatedMid, 0xFF1A1105});
        });
        BG_ANIMATORS.put(rootView, anim);
        anim.start();
    }

    private static void attachShimmerSweep(Context context, View rootView) {
        if (!(rootView instanceof ViewGroup)) return;
        ViewGroup vg = (ViewGroup) rootView;
        View existing = vg.findViewWithTag(TAG_SHIMMER);
        if (existing instanceof ShimmerSweepView) {
            ((ShimmerSweepView) existing).setAccentColor(PALETTES[activePaletteIndex][0]);
            return;
        }

        ShimmerSweepView shimmer = new ShimmerSweepView(context);
        shimmer.setTag(TAG_SHIMMER);
        shimmer.setClickable(false);
        shimmer.setFocusable(false);
        shimmer.setAccentColor(PALETTES[activePaletteIndex][0]);

        ViewGroup.LayoutParams lp = new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        );
        vg.addView(shimmer, 0, lp);
    }

    private static void attachTouchSparks(Context context, View rootView) {
        if (!(rootView instanceof ViewGroup)) return;
        ViewGroup vg = (ViewGroup) rootView;
        View existing = vg.findViewWithTag(TAG_SPARKS);
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        boolean enabled = prefs.getBoolean(KEY_SPARKS_ENABLED, true);

        if (existing instanceof TouchSparkOverlayView) {
            TouchSparkOverlayView view = (TouchSparkOverlayView) existing;
            view.setAccentColor(PALETTES[activePaletteIndex][0]);
            view.setEnabledSparks(enabled);
            view.bringToFront();
            return;
        }

        TouchSparkOverlayView sparks = new TouchSparkOverlayView(context);
        sparks.setTag(TAG_SPARKS);
        sparks.setClickable(false);
        sparks.setFocusable(false);
        sparks.setAccentColor(PALETTES[activePaletteIndex][0]);
        sparks.setEnabledSparks(enabled);

        ViewGroup.LayoutParams lp = new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        );
        vg.addView(sparks, lp);
        sparks.bringToFront();
    }

    private static void applyPillBlink(View rootView, int paletteIdx) {
        View pill = findMusaPillContainer(rootView);
        if (pill == null) return;

        ValueAnimator oldStroke = PILL_STROKE_ANIMATORS.remove(pill);
        if (oldStroke != null) oldStroke.cancel();
        ObjectAnimator oldPulse = PILL_PULSE_ANIMATORS.remove(pill);
        if (oldPulse != null) oldPulse.cancel();

        final int[] colors = PALETTES[paletteIdx];

        GradientDrawable pillBg = new GradientDrawable();
        pillBg.setShape(GradientDrawable.RECTANGLE);
        pillBg.setCornerRadius(999f);
        pillBg.setOrientation(GradientDrawable.Orientation.LEFT_RIGHT);
        pillBg.setColors(new int[]{
                blendColors(0xFF1A1105, colors[4], 0.35f),
                blendColors(0xFF3B2408, colors[3], 0.30f),
                blendColors(0xFF1A1105, colors[4], 0.35f)
        });
        pillBg.setStroke(6, colors[0]);
        pill.setBackground(pillBg);

        if (pill instanceof ViewGroup) {
            tintChildren((ViewGroup) pill, colors);
        }

        ValueAnimator strokeAnim = ValueAnimator.ofFloat(0f, colors.length - 1);
        strokeAnim.setDuration(2000L);
        strokeAnim.setRepeatCount(ValueAnimator.INFINITE);
        strokeAnim.setRepeatMode(ValueAnimator.RESTART);
        strokeAnim.setInterpolator(new LinearInterpolator());
        strokeAnim.addUpdateListener(anim -> {
            float pos = (float) anim.getAnimatedValue();
            int i1 = (int) Math.floor(pos) % colors.length;
            int i2 = (i1 + 1) % colors.length;
            float frac = pos - (float) Math.floor(pos);
            pillBg.setStroke(6, blendColors(colors[i1], colors[i2], frac));
        });
        PILL_STROKE_ANIMATORS.put(pill, strokeAnim);
        strokeAnim.start();

        ObjectAnimator pulse = ObjectAnimator.ofPropertyValuesHolder(
                pill,
                PropertyValuesHolder.ofFloat(View.ALPHA, 1.0f, 0.78f, 1.0f),
                PropertyValuesHolder.ofFloat(View.SCALE_X, 1.0f, 1.02f, 1.0f),
                PropertyValuesHolder.ofFloat(View.SCALE_Y, 1.0f, 1.02f, 1.0f)
        );
        pulse.setDuration(1150L);
        pulse.setRepeatCount(ValueAnimator.INFINITE);
        pulse.setRepeatMode(ValueAnimator.REVERSE);
        PILL_PULSE_ANIMATORS.put(pill, pulse);
        pulse.start();
    }

    private static View findMusaPillContainer(View v) {
        if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                View child = vg.getChildAt(i);
                if (child instanceof TextView) {
                    CharSequence t = ((TextView) child).getText();
                    if (t != null && (t.toString().contains("App Musa")
                            || t.toString().contains("Voice & AI Room")
                            || t.toString().contains("موسی"))) {
                        return vg;
                    }
                }
            }
            for (int i = 0; i < vg.getChildCount(); i++) {
                View found = findMusaPillContainer(vg.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }

    private static void tintChildren(ViewGroup group, int[] colors) {
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child instanceof TextView) {
                TextView tv = (TextView) child;
                String txt = tv.getText() != null ? tv.getText().toString() : "";
                if (txt.contains("Voice & AI Room")) {
                    tv.setTextColor(colors[3]);
                } else {
                    tv.setTextColor(colors[2]);
                    tv.setShadowLayer(14f, 0f, 0f, colors[1]);
                }
            } else if (child instanceof ViewGroup) {
                tintChildren((ViewGroup) child, colors);
            }
        }
    }

    private static void attachOrbitBorder(Context context, View rootView) {
        if (!(rootView instanceof ViewGroup)) return;
        ViewGroup vg = (ViewGroup) rootView;
        View existing = vg.findViewWithTag(TAG_OVERLAY);
        if (existing != null) {
            existing.bringToFront();
            return;
        }

        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        boolean autoCycle = prefs.getBoolean(KEY_AUTO_CYCLE, true);

        OrbitBorderOverlayView overlay = new OrbitBorderOverlayView(context);
        overlay.setTag(TAG_OVERLAY);
        overlay.setClickable(false);
        overlay.setFocusable(false);
        overlay.setPaletteIndex(activePaletteIndex);
        overlay.setAutoCycleEnabled(autoCycle);

        ViewGroup.LayoutParams lp = new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        );
        vg.addView(overlay, lp);
        overlay.bringToFront();
    }

    private static final class TouchSparkOverlayView extends View {
        private static final class Spark {
            final float x;
            final float y;
            final long bornMs;
            Spark(float x, float y, long bornMs) {
                this.x = x;
                this.y = y;
                this.bornMs = bornMs;
            }
        }

        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final List<Spark> sparks = new ArrayList<>();
        private int accentColor = 0xFFFFD54F;
        private boolean enabledSparks = true;
        private boolean paused = false;
        private boolean attached = false;

        TouchSparkOverlayView(Context context) {
            super(context);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(4f);
        }

        void setAccentColor(int color) {
            this.accentColor = color;
        }

        void setEnabledSparks(boolean enabled) {
            this.enabledSparks = enabled;
            if (!enabled) sparks.clear();
            postInvalidateOnAnimation();
        }

        void setAnimationPaused(boolean paused) {
            this.paused = paused;
            if (!paused && attached) postInvalidateOnAnimation();
        }

        void spawnSpark(float x, float y) {
            if (!enabledSparks || paused) return;
            sparks.add(new Spark(x, y, SystemClock.uptimeMillis()));
            postInvalidateOnAnimation();
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            attached = true;
        }

        @Override
        protected void onDetachedFromWindow() {
            attached = false;
            sparks.clear();
            super.onDetachedFromWindow();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            if (!enabledSparks || sparks.isEmpty()) return;

            long now = SystemClock.uptimeMillis();
            boolean active = false;
            Iterator<Spark> it = sparks.iterator();
            while (it.hasNext()) {
                Spark s = it.next();
                float t = (now - s.bornMs) / 550f;
                if (t >= 1f) {
                    it.remove();
                    continue;
                }
                active = true;
                float radius = 16f + t * 88f;
                int alpha = (int) ((1f - t) * 165f);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(4f * (1f - t * 0.6f));
                paint.setColor(Color.argb(alpha, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)));
                canvas.drawCircle(s.x, s.y, radius, paint);

                RadialGradient glow = new RadialGradient(
                        s.x, s.y, Math.max(8f, radius * 0.5f),
                        Color.argb((int) (alpha * 0.45f), Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)),
                        0x00000000,
                        Shader.TileMode.CLAMP
                );
                paint.setStyle(Paint.Style.FILL);
                paint.setShader(glow);
                canvas.drawCircle(s.x, s.y, radius * 0.6f, paint);
                paint.setShader(null);
            }

            if (active && attached && !paused) {
                postInvalidateOnAnimation();
            }
        }
    }

    private static final class ShimmerSweepView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Matrix matrix = new Matrix();
        private int accentColor = 0xFFFFD54F;
        private float progress = 0f;
        private boolean paused = false;
        private boolean attached = false;

        ShimmerSweepView(Context context) {
            super(context);
        }

        void setAccentColor(int color) {
            this.accentColor = color;
            postInvalidateOnAnimation();
        }

        void setAnimationPaused(boolean paused) {
            this.paused = paused;
            if (!paused && attached) postInvalidateOnAnimation();
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            attached = true;
            postInvalidateOnAnimation();
        }

        @Override
        protected void onDetachedFromWindow() {
            attached = false;
            super.onDetachedFromWindow();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;

            int glow = Color.argb(36, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor));
            LinearGradient grad = new LinearGradient(
                    0f, 0f, w, h,
                    new int[]{0x00000000, glow, 0x00000000},
                    new float[]{0.2f, 0.5f, 0.8f},
                    Shader.TileMode.CLAMP
            );
            float dx = (progress * 2f - 1f) * w * 0.65f;
            matrix.reset();
            matrix.setTranslate(dx, dx * 0.35f);
            grad.setLocalMatrix(matrix);
            paint.setShader(grad);
            canvas.drawRect(0f, 0f, w, h, paint);

            progress = (progress + 0.0035f) % 1f;
            if (attached && !paused) postInvalidateOnAnimation();
        }
    }

    private static final class OrbitBorderOverlayView extends View {

        private static final long CYCLE_INTERVAL_MS = 30_000L;

        private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint cornerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path roundRectPath = new Path();
        private final RectF rectF = new RectF();
        private long startTimeMs = SystemClock.uptimeMillis();
        private int currentIndex = 0;
        private boolean autoCycle = true;
        private float phase = 0f;
        private boolean attached = false;
        private boolean paused = false;

        OrbitBorderOverlayView(Context context) {
            super(context);
            borderPaint.setStyle(Paint.Style.STROKE);
            borderPaint.setStrokeCap(Paint.Cap.ROUND);
            borderPaint.setStrokeJoin(Paint.Join.ROUND);
            cornerPaint.setStyle(Paint.Style.FILL);
        }

        void setPaletteIndex(int index) {
            currentIndex = Math.max(0, Math.min(PALETTES.length - 1, index));
            activePaletteIndex = currentIndex;
            startTimeMs = SystemClock.uptimeMillis();
            postInvalidateOnAnimation();
        }

        void setAutoCycleEnabled(boolean enabled) {
            this.autoCycle = enabled;
            postInvalidateOnAnimation();
        }

        void setAnimationPaused(boolean paused) {
            this.paused = paused;
            if (!paused && attached) postInvalidateOnAnimation();
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            attached = true;
            postInvalidateOnAnimation();
        }

        @Override
        protected void onDetachedFromWindow() {
            attached = false;
            super.onDetachedFromWindow();
        }

        private int[] getBlendedPalette(long elapsed) {
            int i1 = currentIndex;
            int i2 = (i1 + 1) % PALETTES.length;
            float blend = 0f;

            if (autoCycle) {
                long slot = elapsed / CYCLE_INTERVAL_MS;
                long intoSlot = elapsed % CYCLE_INTERVAL_MS;
                i1 = (currentIndex + (int) slot) % PALETTES.length;
                i2 = (i1 + 1) % PALETTES.length;
                activePaletteIndex = i1;

                long transitionStart = CYCLE_INTERVAL_MS - 2500L;
                if (intoSlot >= transitionStart) {
                    blend = (intoSlot - transitionStart) / 2500f;
                }
            }

            int[] a = PALETTES[i1];
            int[] b = PALETTES[i2];
            int[] out = new int[a.length];
            float hueWave = (float) (Math.sin(elapsed * 0.0012) * 8.0);
            for (int i = 0; i < a.length; i++) {
                int c = blendColors(a[i], b[i], blend);
                out[i] = shiftHue(c, hueWave);
            }
            return out;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;

            long elapsed = SystemClock.uptimeMillis() - startTimeMs;
            int[] palette = getBlendedPalette(elapsed);

            double blinkWave = 0.55 + 0.45 * Math.sin(elapsed * 0.0065);
            int alpha = (int) (135 + 120 * blinkWave);

            float strokeWidth = 10f;
            float inset = strokeWidth * 0.65f;
            float radius = Math.min(44f, Math.min(w, h) * 0.05f);
            rectF.set(inset, inset, w - inset, h - inset);
            roundRectPath.reset();
            roundRectPath.addRoundRect(rectF, radius, radius, Path.Direction.CW);

            SweepGradient sweep = new SweepGradient(w / 2f, h / 2f, palette, null);
            Matrix matrix = new Matrix();
            matrix.setRotate((phase * 360f) % 360f, w / 2f, h / 2f);
            sweep.setLocalMatrix(matrix);

            borderPaint.setShader(sweep);
            borderPaint.setStrokeWidth(strokeWidth * 2.1f);
            borderPaint.setAlpha((int) (alpha * 0.30f));
            canvas.drawPath(roundRectPath, borderPaint);

            borderPaint.setStrokeWidth(strokeWidth);
            borderPaint.setAlpha(alpha);
            canvas.drawPath(roundRectPath, borderPaint);

            float cornerRadius = (float) (8f + 7f * blinkWave);
            float[][] corners = new float[][]{
                    {inset + 6f, inset + 6f},
                    {w - inset - 6f, inset + 6f},
                    {w - inset - 6f, h - inset - 6f},
                    {inset + 6f, h - inset - 6f}
            };
            for (int i = 0; i < corners.length; i++) {
                cornerPaint.setColor(palette[i % palette.length]);
                cornerPaint.setAlpha(alpha);
                canvas.drawCircle(corners[i][0], corners[i][1], cornerRadius, cornerPaint);
            }

            phase = (phase + 0.0045f) % 1f;
            if (attached && !paused) postInvalidateOnAnimation();
        }
    }
}

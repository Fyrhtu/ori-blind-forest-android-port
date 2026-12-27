/* ThorDualScreenManager - shows ThorCompanionPresentation on a secondary display when the launcher toggle is on.
 * Safe no-op on single-screen devices, when the toggle is off, or if the display cannot host a Presentation.
 * GPL-3.0-or-later. */
package com.oriport.android;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.hardware.display.DisplayManager;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Display;
import android.view.WindowManager;

public final class ThorDualScreenManager implements DisplayManager.DisplayListener {
    public static final String PREFS = "oriport";
    public static final String KEY_ENABLED = "thor_dual_screen";

    final Activity activity;
    final Handler main = new Handler(Looper.getMainLooper());
    DisplayManager displays;
    ThorCompanionPresentation presentation;
    boolean listening, resumed;

    public ThorDualScreenManager(Activity activity) {
        this.activity = activity;
    }

    public static boolean isEnabled(Context context) {
        try {
            SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            return p.getBoolean(KEY_ENABLED, true);
        } catch (Throwable t) {
            return true;
        }
    }

    public static void setEnabled(Context context, boolean on) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_ENABLED, on).apply();
    }

    public void onCreate() {
        try {
            displays = (DisplayManager) activity.getSystemService(Context.DISPLAY_SERVICE);
        } catch (Throwable t) {
            Log.w("OriPort", "Thor companion: no DisplayManager", t);
        }
    }

    public void onResume() {
        resumed = true;
        startListening();
        attach();
    }

    public void onPause() {
        resumed = false;
        dismiss();
        stopListening();
    }

    public void onDestroy() {
        resumed = false;
        dismiss();
        stopListening();
        displays = null;
    }

    void startListening() {
        if (listening || displays == null) return;
        try {
            displays.registerDisplayListener(this, main);
            listening = true;
        } catch (Throwable t) {
            Log.w("OriPort", "Thor companion: DisplayListener failed", t);
        }
    }

    void stopListening() {
        if (!listening || displays == null) return;
        try { displays.unregisterDisplayListener(this); } catch (Throwable ignored) { }
        listening = false;
    }

    void attach() {
        if (!resumed || activity.isFinishing()) return;
        if (!isEnabled(activity)) { dismiss(); return; }
        Display display = findSecondary();
        if (display == null) { dismiss(); return; }
        if (presentation != null && presentation.getDisplay() != null
                && presentation.getDisplay().getDisplayId() == display.getDisplayId()
                && presentation.isShowing()) return;
        dismiss();
        try {
            presentation = new ThorCompanionPresentation(activity, display);
            presentation.show();
        } catch (WindowManager.InvalidDisplayException e) {
            Log.w("OriPort", "Thor companion: display gone", e);
            presentation = null;
        } catch (Throwable t) {
            Log.w("OriPort", "Thor companion: could not show", t);
            presentation = null;
        }
    }

    void dismiss() {
        if (presentation == null) return;
        try { presentation.dismiss(); } catch (Throwable ignored) { }
        presentation = null;
        ThorCompanionBridge.setListener(null);
    }

    Display findSecondary() {
        if (displays == null) return null;
        try {
            Display[] presented = displays.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION);
            Display pick = firstUsable(presented);
            if (pick != null) return pick;
            return firstUsable(displays.getDisplays());
        } catch (Throwable t) {
            Log.w("OriPort", "Thor companion: display query failed", t);
            return null;
        }
    }

    Display firstUsable(Display[] all) {
        if (all == null) return null;
        int self = activity.getWindowManager().getDefaultDisplay().getDisplayId();
        for (Display d : all) {
            if (d == null || d.getDisplayId() == self || d.getDisplayId() == Display.DEFAULT_DISPLAY) continue;
            if (d.getState() != Display.STATE_ON) continue;
            return d;
        }
        return null;
    }

    @Override public void onDisplayAdded(int displayId) { if (resumed) attach(); }
    @Override public void onDisplayRemoved(int displayId) {
        if (presentation != null && presentation.getDisplay() != null
                && presentation.getDisplay().getDisplayId() == displayId) dismiss();
        if (resumed) attach();
    }
    @Override public void onDisplayChanged(int displayId) { if (resumed) attach(); }
}

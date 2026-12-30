package io.github.krotname.splittimezone;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

/** Serializes the selection listener and the single wireless pairing operation. */
final class Control {
    interface Listener { void render(String result, boolean busy); }
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static Listener listener;
    private static String result = "";
    private static boolean busy;

    static void clear() { result = ""; }

    // Service callbacks and activity attachment are serialized on the main looper.
    static void wirelessChanged(String state) {
        if (busy) return;
        result = state;
        if (listener != null) listener.render(state, false);
    }

    static void attach(Listener view) {
        listener = view;
        view.render(WirelessService.started ? WirelessService.state : result, busy);
    }

    static void detach(Listener view) {
        if (listener == view) listener = null;
    }

    /** Pairs locally over the Android Wireless debugging API (no privileged shell). */
    static void pair(Context app, String portAndCode) {
        if (busy) return;
        busy = true;
        if (listener != null) listener.render("", true);
        new Thread(() -> {
            String response;
            try {
                String[] parts = portAndCode.split(" ", -1);
                if (parts.length != 2 || !OnDevice.pairLocal(app, WirelessRules.port(parts[0]), parts[1]))
                    response = "pair-error";
                else {
                    SharedPreferences prefs = app.getSharedPreferences("MainActivity", 0);
                    response = prefs.edit().putBoolean("paired", true).commit() ? "paired" : "pair-error";
                }
            } catch (Exception | LinkageError e) {
                response = "pair-error " + OnDevice.reason(e);
            }
            String snapshot = response;
            main.post(() -> {
                result = snapshot;
                busy = false;
                if (listener != null) listener.render(snapshot, false);
            });
        }, "pairing").start();
    }
}

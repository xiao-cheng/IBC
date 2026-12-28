// This file is part of IBC (quantshop fork, branch 'quantshop').
// Copyright (C) 2026 xiao-cheng
// Licensed under the GNU General Public License v3 (see LICENSE.txt), like the rest of IBC.

package ibcalpha.ibc;

import java.awt.Frame;
import java.awt.Window;
import java.awt.event.WindowEvent;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.HashSet;
import java.util.concurrent.TimeUnit;
import javax.swing.JFrame;

/**
 * Quantshop fork patches for unattended Gateway on a Linux desktop (Xwayland / mutter).
 *
 * 1. HideExitSessionWarning=yes: Gateway shows an "Exit Session Setting" countdown frame for the
 *    five minutes before the daily auto-restart (and re-shows it about every 30 seconds). Nobody
 *    needs to click it: the restart is driven by Gateway's own countdown thread, not by the frame.
 *    This handler hides the frame the first time Gateway shows it and takes it out of the countdown's
 *    listener set, so Gateway never shows it again (hiding alone made it flash every 30 seconds).
 *    The restart still happens on time.
 *
 * 2. ReleaseHiddenLoginFrame=yes: after login, Gateway hides its login frame with setVisible(false),
 *    but under Xwayland the native window sometimes stays mapped: a dead, non-interactive copy of
 *    the login screen stays on the desktop forever (IBC issue #253). After login completes, this
 *    releases the native window of any Gateway login frame that Java already considers hidden
 *    (Component.removeNotify, which sends no window events, so Gateway's own listeners are not
 *    triggered). If Gateway shows the frame again later (re-login), Java recreates the native window.
 *
 * Both settings default to 'no', so the fork behaves exactly like upstream unless enabled.
 */
final class QsWindowTidy {

    private QsWindowTidy() {}

    static boolean hideExitSessionWarning() {
        return Settings.settings().getBoolean("HideExitSessionWarning", false);
    }

    static boolean releaseHiddenLoginFrame() {
        return Settings.settings().getBoolean("ReleaseHiddenLoginFrame", false);
    }

    /** Called from LoginManager when the login state becomes LOGGED_IN. */
    static void loginCompleted() {
        if (!releaseHiddenLoginFrame() || !SessionManager.isGateway()) return;
        // Gateway hides the login frame shortly after the splash frame closes; check a few times.
        for (int delay : new int[] {2, 10, 30, 120}) {
            MyScheduledExecutorService.getInstance().schedule(
                    () -> GuiDeferredExecutor.instance().execute(QsWindowTidy::releaseStaleLoginFrames),
                    delay, TimeUnit.SECONDS);
        }
    }

    private static void releaseStaleLoginFrames() {
        if (LoginManager.loginManager().getLoginState() != LoginManager.LoginState.LOGGED_IN) return;
        JFrame known = LoginManager.loginManager().getLoginFrame();
        for (Window w : Window.getWindows()) {
            if (!(w instanceof JFrame)) continue;
            boolean isLoginFrame = (w == known) || looksLikeGatewayLoginFrame(w);
            if (!isLoginFrame) continue;
            if (w.isVisible() || !w.isDisplayable()) continue;   // shown on purpose, or already released
            Utils.logToConsole("Releasing native window of hidden login frame: " + ((Frame) w).getTitle());
            w.removeNotify();
        }
    }

    private static boolean looksLikeGatewayLoginFrame(Window w) {
        return (SwingUtils.titleContains(w, "IBKR Gateway") || SwingUtils.titleContains(w, "IB Gateway"))
                && (SwingUtils.findButton(w, "Login") != null
                    || SwingUtils.findButton(w, "Log In") != null
                    || SwingUtils.findButton(w, "Paper Log In") != null);
    }

    /**
     * The frame holds a reference to the countdown (a Runnable), which keeps a HashSet of the listeners
     * it shows and raises every 30 seconds. Remove the frame from that set. Matched by type, not by name,
     * because Gateway's names are obfuscated and change between versions. The countdown locks on the set.
     */
    static boolean detachFromCountdown(Window frame) {
        boolean removed = false;
        try {
            for (Field ref : frame.getClass().getDeclaredFields()) {
                if (Modifier.isStatic(ref.getModifiers()) || !Runnable.class.isAssignableFrom(ref.getType())) continue;
                ref.setAccessible(true);
                Object countdown = ref.get(frame);
                if (countdown == null) continue;
                for (Field f : countdown.getClass().getDeclaredFields()) {
                    if (Modifier.isStatic(f.getModifiers()) || f.getType() != HashSet.class) continue;
                    f.setAccessible(true);
                    HashSet<?> listeners = (HashSet<?>) f.get(countdown);
                    if (listeners == null) continue;
                    synchronized (listeners) {
                        removed |= listeners.remove(frame);
                    }
                }
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            Utils.logToConsole("Exit Session Setting: " + e);
        }
        return removed;
    }

    /** Window handler for Gateway's "Exit Session Setting" pre-restart countdown frame. */
    static final class ExitSessionWarningHandler implements WindowHandler {
        private Window warningFrame;
        private boolean logged;
        private boolean detached;

        @Override
        public boolean filterEvent(Window window, int eventId) {
            return eventId == WindowEvent.WINDOW_OPENED || eventId == WindowEvent.WINDOW_ACTIVATED;
        }

        @Override
        public void handleWindow(Window window, int eventID) {
            if (!hideExitSessionWarning()) return;
            if (!window.isVisible()) return;
            if (!logged) {
                Utils.logToConsole("Hiding Exit Session Setting countdown (the auto-restart still proceeds)");
                logged = true;
            }
            window.setVisible(false);
            if (!detached) {
                detached = detachFromCountdown(window);
                Utils.logToConsole(detached
                        ? "Exit Session Setting countdown will not be shown again"
                        : "Exit Session Setting countdown could not be detached; hiding it each time instead");
            }
        }

        @Override
        public boolean recogniseWindow(Window window) {
            if (!(window instanceof JFrame)) return false;
            // The title is only set the first time it is shown; keep a reference for later showings.
            if (window == warningFrame) return true;
            if (SwingUtils.titleContains(window, "Exit Session Setting")) {
                warningFrame = window;
                return true;
            }
            return false;
        }
    }
}

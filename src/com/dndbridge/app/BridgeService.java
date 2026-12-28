package com.dndbridge.app;

import android.app.Notification;
import android.app.NotificationManager;
import android.content.ComponentName;
import android.os.Bundle;
import android.os.Parcelable;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

/** Watches WhatsApp only. While DND is on, passes chosen people on as this app's own alerts. */
public class BridgeService extends NotificationListenerService {
    private final Rules.Seen seen = new Rules.Seen();
    private String ringingKey;

    @Override public void onListenerConnected() {
        Store.log(this, "Connected");
        Alerts.channels(this);
        try {
            StatusBarNotification[] all = getActiveNotifications();
            if (all == null) return;
            long now = System.currentTimeMillis();
            for (StatusBarNotification s : all) handle(s, now - s.getPostTime() < 15000);
        } catch (Exception e) {
            Store.log(this, "Start error: " + e);
        }
    }

    // Added in Android 7, so not in the older build SDK.
    public void onListenerDisconnected() {
        try {
            NotificationListenerService.class.getMethod("requestRebind", ComponentName.class)
                    .invoke(null, new ComponentName(this, BridgeService.class));
        } catch (Exception ignored) { }
    }

    @Override public void onNotificationPosted(StatusBarNotification s, RankingMap map) {
        try {
            if (getPackageName().equals(s.getPackageName())) checkOwn(s, map);
            else handle(s, true);
        } catch (Exception e) {
            Store.log(this, "Error: " + e);
        }
    }

    @Override public void onNotificationRemoved(StatusBarNotification s) {
        if (!isWhatsApp(s)) return;
        if (s.getKey().equals(ringingKey)) stopRinging();
        else Alerts.nm(this).cancel(s.getKey(), 1);
    }

    /** Android tells listeners whether DND held a notification back, so record it for our own alerts. */
    private void checkOwn(StatusBarNotification s, RankingMap map) {
        if (!dndOn()) return;
        Ranking r = new Ranking();
        if (map == null || !map.getRanking(s.getKey(), r)) return;
        Store.log(this, r.matchesInterruptionFilter() ? "  DND let the alert through"
                : "  DND BLOCKED the alert: add DND Bridge under DND > App notifications");
    }

    private static boolean isWhatsApp(StatusBarNotification s) {
        return s != null && ("com.whatsapp".equals(s.getPackageName()) || "com.whatsapp.w4b".equals(s.getPackageName()));
    }

    private void stopRinging() {
        ringingKey = null;
        Alerts.stopCall(this);
    }

    private boolean dndOn() {
        int f = ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).getCurrentInterruptionFilter();
        return f == NotificationManager.INTERRUPTION_FILTER_PRIORITY || f == NotificationManager.INTERRUPTION_FILTER_ALARMS
                || f == NotificationManager.INTERRUPTION_FILTER_NONE;
    }

    private void handle(StatusBarNotification s, boolean mayAlert) {
        if (!isWhatsApp(s)) return;
        Notification n = s.getNotification();
        Bundle x = n.extras;
        int callType = x.getInt("android.callType", 0);
        CharSequence title = x.getCharSequence(Notification.EXTRA_TITLE);
        CharSequence text = x.getCharSequence(Notification.EXTRA_TEXT);
        if (Notification.CATEGORY_CALL.equals(n.category) || callType != 0) call(s, n, x, callType, title, text, mayAlert);
        else message(s, n, x, title, text, mayAlert);
    }

    private void call(StatusBarNotification s, Notification n, Bundle x, int callType,
                      CharSequence title, CharSequence text, boolean mayAlert) {
        int count = n.actions == null ? 0 : n.actions.length;
        if (!Rules.isIncomingCall(n.category, callType, n.fullScreenIntent != null, count)) {
            if (ringingKey != null) stopRinging(); // answered, or now an ongoing call
            return;
        }
        if (s.getKey().equals(ringingKey)) return; // same call, already ringing
        String person = personName(x);
        String who = Rules.match(Store.allowed(this), person, title, text);
        String shown = who != null ? who : Rules.display(person != null ? person : title);
        if (!mayAlert) return;
        if (who == null) { Store.log(this, "Call, " + shown + ": not on your list"); return; }
        if (!dndOn()) { Store.log(this, "Call, " + who + ": DND off, left to WhatsApp"); return; }
        ringingKey = s.getKey();
        if (Alerts.call(this, who, "Incoming WhatsApp call", n.contentIntent != null ? n.contentIntent : n.fullScreenIntent, n.actions))
            Store.log(this, "Call, " + who + ": ALERT SENT, " + Alerts.soundState(this));
    }

    private void message(StatusBarNotification s, Notification n, Bundle x,
                         CharSequence title, CharSequence text, boolean mayAlert) {
        if ((n.flags & Notification.FLAG_GROUP_SUMMARY) != 0) return;
        if ((n.flags & Notification.FLAG_ONGOING_EVENT) != 0) return;
        Parcelable[] msgs = x.getParcelableArray("android.messages");
        boolean chat = (msgs != null && msgs.length > 0) || Notification.CATEGORY_MESSAGE.equals(n.category);
        if (!chat) return; // backups, missed-call notices and so on
        if (Rules.isGroup(x.getBoolean("android.isGroupConversation", false), shortcut(n))) return;

        long time = n.when;
        int count = 0;
        if (msgs != null && msgs.length > 0 && msgs[msgs.length - 1] instanceof Bundle) {
            Bundle last = (Bundle) msgs[msgs.length - 1];
            time = last.getLong("time", time);
            CharSequence t = last.getCharSequence("text");
            if (t != null) text = t;
            count = msgs.length;
        }
        String name = Rules.display(title);
        Store.addSeen(this, name);
        boolean fresh = seen.isNew(s.getKey(), time, count + "|" + (text == null ? 0 : text.toString().hashCode()));
        if (!fresh || !mayAlert) return;

        String who = Rules.match(Store.allowed(this), name);
        if (who == null) { Store.log(this, "Message, " + name + ": not on your list"); return; }
        if (!dndOn()) { Store.log(this, "Message, " + who + ": DND off, left to WhatsApp"); return; }
        if (Alerts.message(this, s.getKey(), who, text == null ? "New WhatsApp message" : text, n.contentIntent))
            Store.log(this, "Message, " + who + ": ALERT SENT, " + Alerts.soundState(this));
    }

    private static String personName(Bundle x) {
        try {
            Object p = x.getParcelable("android.callPerson");
            Object name = p == null ? null : p.getClass().getMethod("getName").invoke(p);
            return name == null ? null : name.toString();
        } catch (Exception e) {
            return null;
        }
    }

    private static String shortcut(Notification n) {
        try {
            return (String) Notification.class.getMethod("getShortcutId").invoke(n);
        } catch (Exception e) {
            return null;
        }
    }
}

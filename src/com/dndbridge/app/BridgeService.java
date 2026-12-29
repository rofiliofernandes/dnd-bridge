package com.dndbridge.app;

import android.app.Notification;
import android.app.NotificationManager;
import android.content.ComponentName;
import android.content.Context;
import android.os.Bundle;
import android.os.Parcelable;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import java.util.Collections;
import java.util.Locale;

/** Watches WhatsApp only. While DND is on, passes chosen people on as this app's own alerts. */
public class BridgeService extends NotificationListenerService {
    private final Rules.Seen seen = new Rules.Seen();
    private String ringingKey;
    private long ringingSince;
    // The current or just-ended call from someone on the list, to tell answered calls from missed ones.
    private String callWho, callKind;
    private long callTime, callGone;
    private boolean starting;
    static boolean connected;

    /** Asks Android to reconnect the service, for example after an app update. */
    static void reconnect(Context c) {
        try {
            NotificationListenerService.class.getMethod("requestRebind", ComponentName.class)
                    .invoke(null, new ComponentName(c, BridgeService.class));
        } catch (Exception ignored) { }
    }

    @Override public void onListenerConnected() {
        connected = true;
        stopRinging(); // a call may have ended while disconnected
        Store.forgetOthers(this);
        Store.log(this, "Connected");
        Alerts.channels(this);
        try {
            StatusBarNotification[] all = getActiveNotifications();
            if (all == null) return;
            long now = System.currentTimeMillis();
            starting = true;
            for (StatusBarNotification s : all) {
                try { // one odd notification must not stop the rest
                    handle(s, now - s.getPostTime() < 15000);
                } catch (Exception e) {
                    Store.log(this, "Start error: " + e);
                }
            }
        } catch (Exception e) {
            Store.log(this, "Start error: " + e);
        } finally {
            starting = false;
        }
    }

    // Added in Android 7, so not in the older build SDK.
    public void onListenerDisconnected() {
        connected = false;
        reconnect(this);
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
        if (s.getKey().equals(ringingKey)) {
            stopRinging();
            callGone = System.currentTimeMillis();
        }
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
        boolean sameCall = s.getKey().equals(ringingKey);
        if (!Rules.isIncomingCall(n.category, callType, x.get("android.answerIntent") != null, n.fullScreenIntent != null, text)) {
            // Answered, or an ongoing call. Ignore it if it is about somebody else's call.
            long gone = System.currentTimeMillis() - callGone;
            boolean about = callWho != null && (ringingKey != null || gone < 3000)
                    && (sameCall || ringingKey == null || Rules.match(Collections.singleton(callWho), personName(x), title, text) != null);
            if (about) {
                Store.updateCall(this, callTime, callWho, callKind + ", answered");
                callWho = null;
            }
            if (sameCall || about) stopRinging();
            return;
        }
        // An update to the call that is already ringing, not a new one.
        if (sameCall && System.currentTimeMillis() - ringingSince < 90000) return;
        String person = personName(x);
        String who = Rules.match(Store.allowed(this), person, title, text);
        if (!mayAlert) return;
        if (who == null) { Store.log(this, "Call from someone not on your list"); return; }
        ringingKey = s.getKey();
        ringingSince = System.currentTimeMillis();
        callWho = who;
        callTime = ringingSince;
        callKind = text != null && text.toString().toLowerCase(Locale.ROOT).contains("video") ? "Video call" : "Voice call";
        // Reconnecting in the middle of a call shows the same call again: keep its entry.
        long last = starting ? Store.history(this, true).newest(who) : 0;
        if (last > callTime - 20000) callTime = last;
        else Store.record(this, true, callTime, who, callKind + ", not answered");
        if (!dndOn()) { Store.log(this, "Call, " + who + ": DND off, left to WhatsApp"); return; }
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

        String name = Rules.display(title);
        String who = Rules.match(Store.allowed(this), name);
        if (who != null) record(who, msgs, text, n.when);

        long time = n.when;
        int count = 0;
        if (msgs != null && msgs.length > 0 && msgs[msgs.length - 1] instanceof Bundle) {
            Bundle last = (Bundle) msgs[msgs.length - 1];
            time = last.getLong("time", time);
            CharSequence t = last.getCharSequence("text");
            if (t != null) text = t;
            count = msgs.length;
            if (ownReply(msgs)) return;
        }
        boolean fresh = seen.isNew(s.getKey(), time, count, text == null ? "" : text.toString());
        if (!fresh || !mayAlert) return;

        if (who == null) { Store.log(this, "Message from someone not on your list"); return; }
        if (!dndOn()) { Store.log(this, "Message, " + who + ": DND off, left to WhatsApp"); return; }
        if (Alerts.message(this, s.getKey(), who, text == null ? "New WhatsApp message" : text.toString(), n.contentIntent))
            Store.log(this, "Message, " + who + ": ALERT SENT, " + Alerts.soundState(this));
    }

    /** Saves every message in the notification that is not saved yet, so none is lost when several arrive together. */
    private void record(String who, Parcelable[] msgs, CharSequence text, long when) {
        if (!Store.keeps(this, false)) return;
        if (msgs == null || msgs.length == 0) {
            if (text != null) Store.record(this, false, when, who, text.toString());
            return;
        }
        boolean named = false;
        for (Parcelable m : msgs) named |= hasSender(m);
        for (Parcelable m : msgs) {
            if (!(m instanceof Bundle) || (named && !hasSender(m))) continue; // your own reply
            CharSequence t = ((Bundle) m).getCharSequence("text");
            if (t == null || t.toString().equals("This message was deleted")) continue;
            Store.record(this, false, ((Bundle) m).getLong("time", when), who, t.toString());
        }
    }

    /** Android leaves the sender out of your own replies, but only trust that if other messages have one. */
    private static boolean ownReply(Parcelable[] msgs) {
        if (hasSender(msgs[msgs.length - 1])) return false;
        for (Parcelable m : msgs) if (hasSender(m)) return true;
        return false;
    }

    private static boolean hasSender(Parcelable m) {
        return m instanceof Bundle && (((Bundle) m).get("sender") != null || ((Bundle) m).get("sender_person") != null);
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

package com.dndbridge.app;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.RemoteInput;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.RingtoneManager;
import android.net.Uri;

/** Posts this app's own alerts. Android 8+ calls use reflection because the build SDK is older. */
final class Alerts {
    static NotificationManager nm(Context c) { return (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE); }

    static int stream(Context c) { return Store.useAlarm(c) ? AudioManager.STREAM_ALARM : AudioManager.STREAM_NOTIFICATION; }

    /** Android fixes a channel's sound once it exists, so each volume choice has its own pair of channels. */
    private static String id(Context c, boolean call) {
        return (call ? "calls_v2_" : "messages_v2_") + (Store.useAlarm(c) ? "alarm" : "notification");
    }

    static void channels(Context c) {
        boolean alarm = Store.useAlarm(c);
        String other = alarm ? "notification" : "alarm";
        for (String old : new String[]{"messages_v1", "calls_v1", "messages_v2_" + other, "calls_v2_" + other}) {
            try {
                NotificationManager.class.getMethod("deleteNotificationChannel", String.class).invoke(nm(c), old);
            } catch (Exception ignored) { }
        }
        channel(c, id(c, false), "WhatsApp messages from chosen people", RingtoneManager.TYPE_NOTIFICATION, alarm, new long[]{0, 250, 150, 250});
        channel(c, id(c, true), "WhatsApp calls from chosen people", RingtoneManager.TYPE_RINGTONE, alarm, new long[]{0, 900, 700, 900, 700});
    }

    private static void channel(Context c, String id, String name, int tone, boolean alarm, long[] vib) {
        // Re-creating a channel without DND permission can wipe the permission, so leave a good one alone.
        if (bypassesDnd(c, id)) return;
        try {
            Class<?> k = Class.forName("android.app.NotificationChannel");
            Object ch = k.getConstructor(String.class, CharSequence.class, int.class).newInstance(id, name, 4 /* HIGH */);
            Uri uri = RingtoneManager.getActualDefaultRingtoneUri(c, tone);
            if (uri == null) uri = RingtoneManager.getValidRingtoneUri(c); // the phone's own tone is set to Silent
            AudioAttributes aa = new AudioAttributes.Builder()
                    .setUsage(alarm ? AudioAttributes.USAGE_ALARM : AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build();
            k.getMethod("setSound", Uri.class, AudioAttributes.class).invoke(ch, uri, aa);
            k.getMethod("enableVibration", boolean.class).invoke(ch, true);
            k.getMethod("setVibrationPattern", long[].class).invoke(ch, (Object) vib);
            // Android honours this once the app has notification access; before that it is ignored.
            k.getMethod("setBypassDnd", boolean.class).invoke(ch, true);
            NotificationManager.class.getMethod("createNotificationChannel", k).invoke(nm(c), ch);
        } catch (Exception e) {
            Store.log(c, "Channel error: " + e);
        }
    }

    private static boolean bypassesDnd(Context c, String id) {
        try {
            Object ch = NotificationManager.class.getMethod("getNotificationChannel", String.class).invoke(nm(c), id);
            return ch != null && (Boolean) ch.getClass().getMethod("canBypassDnd").invoke(ch);
        } catch (Exception e) {
            return false;
        }
    }

    static boolean allowedInDnd(Context c) { return bypassesDnd(c, id(c, false)) && bypassesDnd(c, id(c, true)); }

    /** One line that explains why an alert could be silent. */
    static String soundState(Context c) {
        AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        int st = stream(c), vol = am.getStreamVolume(st);
        // The phone's sound mode is not shown: while DND is on, Android always reports it as silent.
        return (Store.useAlarm(c) ? "alarm" : "notification") + " volume " + vol + "/" + am.getStreamMaxVolume(st)
                + (vol == 0 ? " (NO SOUND: raise it, or switch the phone from silent or vibrate to Sound)" : "")
                + ", DND pass " + (allowedInDnd(c) ? "yes" : "NO");
    }

    private static Notification.Builder builder(Context c, String channel) throws Exception {
        return Notification.Builder.class.getConstructor(Context.class, String.class).newInstance(c, channel);
    }

    private static PendingIntent open(Context c, PendingIntent original) {
        if (original != null) return original;
        return PendingIntent.getActivity(c, 0, new Intent(c, MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    static boolean message(Context c, String tag, String who, CharSequence text, PendingIntent tap) {
        try {
            channels(c);
            Notification n = builder(c, id(c, false)).setSmallIcon(R.drawable.ic_bell).setColor(0xFF1F8F63)
                    .setContentTitle(who).setContentText(text)
                    .setStyle(new Notification.BigTextStyle().bigText(text))
                    .setCategory(Notification.CATEGORY_MESSAGE).setVisibility(Notification.VISIBILITY_PRIVATE)
                    .setAutoCancel(true).setContentIntent(open(c, tap)).build();
            nm(c).notify(tag, 1, n);
            return true;
        } catch (Exception e) {
            Store.log(c, "Alert error: " + e);
            return false;
        }
    }

    static boolean call(Context c, String who, CharSequence text, PendingIntent tap, Notification.Action[] actions) {
        try {
            channels(c);
            Notification.Builder b = builder(c, id(c, true)).setSmallIcon(R.drawable.ic_bell).setColor(0xFF1F8F63)
                    .setContentTitle(who).setContentText(text)
                    .setCategory(Notification.CATEGORY_CALL).setVisibility(Notification.VISIBILITY_PRIVATE)
                    .setAutoCancel(true).setContentIntent(open(c, tap));
            Notification.Builder.class.getMethod("setTimeoutAfter", long.class).invoke(b, 60000L);
            PendingIntent stop = PendingIntent.getBroadcast(c, 1, new Intent(c, StopReceiver.class),
                    PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            b.addAction(new Notification.Action.Builder(R.drawable.ic_bell, "Silence", stop).build());
            int added = 0;
            if (actions != null) for (Notification.Action a : actions) {
                if (a == null || a.actionIntent == null || a.title == null || added >= 2) continue;
                RemoteInput[] ri = a.getRemoteInputs();
                if (ri != null && ri.length > 0) continue;
                b.addAction(new Notification.Action.Builder(R.drawable.ic_bell, a.title.toString(), a.actionIntent).build());
                added++;
            }
            Notification n = b.build();
            n.flags |= Notification.FLAG_INSISTENT; // repeat the ringtone until it is cancelled
            nm(c).notify("call", 2, n);
            return true;
        } catch (Exception e) {
            Store.log(c, "Alert error: " + e);
            return false;
        }
    }

    static void stopCall(Context c) { nm(c).cancel("call", 2); }
}

package com.dndbridge.app;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.RemoteInput;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.RingtoneManager;
import android.net.Uri;

/** Posts this app's own alerts. Android 8+ calls use reflection because the build SDK is older. */
final class Alerts {
    static final String MSG = "messages_v1", CALL = "calls_v1";

    static NotificationManager nm(Context c) { return (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE); }

    static void channels(Context c) {
        channel(c, MSG, "WhatsApp messages from chosen people", RingtoneManager.TYPE_NOTIFICATION, new long[]{0, 250, 150, 250});
        channel(c, CALL, "WhatsApp calls from chosen people", RingtoneManager.TYPE_RINGTONE, new long[]{0, 900, 700, 900, 700});
    }

    private static void channel(Context c, String id, String name, int tone, long[] vib) {
        try {
            Class<?> k = Class.forName("android.app.NotificationChannel");
            Object ch = k.getConstructor(String.class, CharSequence.class, int.class).newInstance(id, name, 4 /* HIGH */);
            Uri uri = RingtoneManager.getActualDefaultRingtoneUri(c, tone);
            if (uri == null) uri = RingtoneManager.getDefaultUri(tone);
            // Alarm usage: DND's "Alarms" exception lets it be heard, at alarm volume.
            AudioAttributes aa = new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build();
            k.getMethod("setSound", Uri.class, AudioAttributes.class).invoke(ch, uri, aa);
            k.getMethod("enableVibration", boolean.class).invoke(ch, true);
            k.getMethod("setVibrationPattern", long[].class).invoke(ch, (Object) vib);
            NotificationManager.class.getMethod("createNotificationChannel", k).invoke(nm(c), ch);
        } catch (Exception e) {
            Store.log(c, "Channel error: " + e);
        }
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
            Notification n = builder(c, MSG).setSmallIcon(R.drawable.ic_bell).setColor(0xFF1F8F63)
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
            Notification.Builder b = builder(c, CALL).setSmallIcon(R.drawable.ic_bell).setColor(0xFF1F8F63)
                    .setContentTitle(who).setContentText(text)
                    .setCategory(Notification.CATEGORY_CALL).setVisibility(Notification.VISIBILITY_PRIVATE)
                    .setOnlyAlertOnce(true).setAutoCancel(true).setContentIntent(open(c, tap));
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

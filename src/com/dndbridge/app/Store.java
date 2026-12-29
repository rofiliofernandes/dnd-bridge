package com.dndbridge.app;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.File;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

final class Store {
    private static SharedPreferences p(Context c) { return c.getSharedPreferences("bridge", Context.MODE_PRIVATE); }

    static Set<String> allowed(Context c) { return new HashSet<String>(p(c).getStringSet("allowed", new HashSet<String>())); }

    /** True: use alarm volume. False (default): use notification volume, which Samsung's volume panel shows. */
    static boolean useAlarm(Context c) { return p(c).getBoolean("alarm", false); }
    static void setUseAlarm(Context c, boolean on) { p(c).edit().putBoolean("alarm", on).apply(); }

    static void add(Context c, String name) {
        Set<String> s = allowed(c);
        drop(s, name);
        s.add(name);
        save(c, s);
    }

    static void remove(Context c, String name) {
        Set<String> s = allowed(c);
        drop(s, name);
        save(c, s);
        try {
            history(c, false).removePerson(name);
            history(c, true).removePerson(name);
            changed();
        } catch (IOException e) {
            log(c, "History error: " + e);
        }
    }

    static void rename(Context c, String from, String to) {
        Set<String> s = allowed(c);
        drop(s, from);
        drop(s, to);
        s.add(to);
        save(c, s);
        try {
            history(c, false).rename(from, to);
            history(c, true).rename(from, to);
            changed();
        } catch (IOException e) {
            log(c, "History error: " + e);
        }
    }

    // History is off until you turn it on. Messages and calls are separate lists with separate switches.
    private static History messages, calls;

    static History history(Context c, boolean forCalls) {
        if (messages == null) messages = new History(file(c, "messages.tsv"));
        if (calls == null) calls = new History(file(c, "calls.tsv"));
        return forCalls ? calls : messages;
    }

    /** This folder is left out of backups and of copies to a new phone. Version 1.6 used the ordinary one. */
    private static File file(Context c, String name) {
        File now = new File(c.getNoBackupFilesDir(), name), before = new File(c.getFilesDir(), name);
        if (before.exists() && (now.exists() ? !before.delete() : !before.renameTo(now))) log(c, "Could not move history");
        return now;
    }

    /** The open history screen, if any, so it can redraw when something changes. */
    static Runnable onHistoryChange;

    private static void changed() { if (onHistoryChange != null) onHistoryChange.run(); }

    private static String k(boolean forCalls) { return forCalls ? "keepCalls" : "keepMessages"; }

    static boolean keeps(Context c, boolean forCalls) { return p(c).getBoolean(k(forCalls), false); }

    static void setKeeps(Context c, boolean forCalls, boolean on) {
        p(c).edit().putBoolean(k(forCalls), on).putLong(k(forCalls) + "Since", System.currentTimeMillis()).apply();
    }

    static void clearHistory(Context c, boolean forCalls) {
        // WhatsApp repeats old messages in its notifications, so remember when you cleared them.
        p(c).edit().putLong(k(forCalls) + "Since", System.currentTimeMillis()).apply();
        try {
            history(c, forCalls).clear();
            changed();
        } catch (IOException e) {
            log(c, "History error: " + e);
        }
    }

    static void record(Context c, boolean forCalls, long time, String who, String text) {
        if (!keeps(c, forCalls) || time < p(c).getLong(k(forCalls) + "Since", 0)) return;
        try {
            if (history(c, forCalls).add(time, who, text)) changed();
        } catch (IOException e) {
            log(c, "History error: " + e);
        }
    }

    static void updateCall(Context c, long time, String who, String text) {
        try {
            history(c, true).setText(time, who, text);
            changed();
        } catch (IOException e) {
            log(c, "History error: " + e);
        }
    }

    private static void drop(Set<String> s, String name) {
        for (String old; (old = Rules.match(s, name)) != null; ) s.remove(old);
    }

    private static void save(Context c, Set<String> s) { p(c).edit().putStringSet("allowed", s).apply(); }

    /** Only the people you added. */
    static List<String> people(Context c) {
        List<String> l = new ArrayList<String>(allowed(c));
        Collections.sort(l, String.CASE_INSENSITIVE_ORDER);
        return l;
    }

    /** Versions up to 1.4 also kept the names of other people who messaged. Delete them once. */
    static void forgetOthers(Context c) {
        if (p(c).contains("seen")) p(c).edit().remove("seen").remove("log").apply();
    }

    /** Activity log. Results only: no message text, and no names you have not added. */
    static void log(Context c, String line) {
        String now = new SimpleDateFormat("HH:mm:ss", Locale.ROOT).format(new Date());
        String[] old = log(c).split("\n");
        StringBuilder b = new StringBuilder(now + "  " + line);
        for (int i = 0; i < old.length && i < 24; i++) if (!old[i].isEmpty()) b.append('\n').append(old[i]);
        p(c).edit().putString("log", b.toString()).apply();
    }
    static String log(Context c) { return p(c).getString("log", ""); }
}

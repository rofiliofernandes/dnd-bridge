package com.dndbridge.app;

import android.content.Context;
import android.content.SharedPreferences;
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
    }

    static void rename(Context c, String from, String to) {
        Set<String> s = allowed(c);
        drop(s, from);
        drop(s, to);
        s.add(to);
        save(c, s);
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

    /** Activity log. Results only: never message text, or names you have not added. */
    static void log(Context c, String line) {
        String now = new SimpleDateFormat("HH:mm:ss", Locale.ROOT).format(new Date());
        String[] old = log(c).split("\n");
        StringBuilder b = new StringBuilder(now + "  " + line);
        for (int i = 0; i < old.length && i < 24; i++) if (!old[i].isEmpty()) b.append('\n').append(old[i]);
        p(c).edit().putString("log", b.toString()).apply();
    }
    static String log(Context c) { return p(c).getString("log", ""); }
}

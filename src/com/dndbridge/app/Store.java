package com.dndbridge.app;

import android.content.Context;
import android.content.SharedPreferences;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;

final class Store {
    private static SharedPreferences p(Context c) { return c.getSharedPreferences("bridge", Context.MODE_PRIVATE); }

    static Set<String> allowed(Context c) { return new HashSet<String>(p(c).getStringSet("allowed", new HashSet<String>())); }
    static Set<String> seen(Context c) { return new HashSet<String>(p(c).getStringSet("seen", new HashSet<String>())); }

    /** True: use alarm volume. False (default): use notification volume, which Samsung's volume panel shows. */
    static boolean useAlarm(Context c) { return p(c).getBoolean("alarm", false); }
    static void setUseAlarm(Context c, boolean on) { p(c).edit().putBoolean("alarm", on).apply(); }

    static void setAllowed(Context c, String name, boolean on) {
        Set<String> s = allowed(c);
        drop(s, name);
        if (on) s.add(name);
        p(c).edit().putStringSet("allowed", s).apply();
    }

    private static void drop(Set<String> s, String name) {
        for (String old; (old = Rules.match(s, name)) != null; ) s.remove(old);
    }

    static void remove(Context c, String name) {
        Set<String> a = allowed(c), s = seen(c);
        drop(a, name);
        drop(s, name);
        p(c).edit().putStringSet("allowed", a).putStringSet("seen", s).apply();
    }

    /** Keeps the tick as it was. */
    static void rename(Context c, String from, String to) {
        boolean on = Rules.match(allowed(c), from) != null || Rules.match(allowed(c), to) != null;
        remove(c, from);
        remove(c, to);
        if (on) setAllowed(c, to, true);
        addSeen(c, to);
    }

    static void addSeen(Context c, String name) {
        Set<String> s = seen(c);
        if (name.isEmpty() || name.equals("WhatsApp") || name.equals("WhatsApp Business") || Rules.match(s, name) != null || s.size() >= 60) return;
        s.add(name);
        p(c).edit().putStringSet("seen", s).apply();
    }

    static List<String> people(Context c) {
        TreeSet<String> all = new TreeSet<String>(String.CASE_INSENSITIVE_ORDER);
        all.addAll(allowed(c));
        for (String s : seen(c)) if (Rules.match(all, s) == null) all.add(s);
        return new ArrayList<String>(all);
    }

    /** Activity log. Names and results only, never message text. */
    static void log(Context c, String line) {
        String now = new SimpleDateFormat("HH:mm:ss", Locale.ROOT).format(new Date());
        String[] old = log(c).split("\n");
        StringBuilder b = new StringBuilder(now + "  " + line);
        for (int i = 0; i < old.length && i < 24; i++) if (!old[i].isEmpty()) b.append('\n').append(old[i]);
        p(c).edit().putString("log", b.toString()).apply();
    }
    static String log(Context c) { return p(c).getString("log", ""); }
}

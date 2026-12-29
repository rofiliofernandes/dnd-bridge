package com.dndbridge.app;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;

/** One saved list, either messages or calls, in the app's private storage. No Android classes, so it can be tested. */
final class History {
    static final int MAX = 2000;

    static final class Entry {
        final long time; String who; String text;
        Entry(long time, String who, String text) { this.time = time; this.who = who; this.text = text; }
    }

    private final File file;
    private final List<Entry> list = new ArrayList<Entry>();

    History(File file) {
        this.file = file;
        if (!file.exists()) return;
        try {
            BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(file), "UTF-8"));
            for (String l; (l = r.readLine()) != null; ) {
                String[] p = l.split("\t", 3);
                if (p.length < 3) continue; // a line cut short by a crash
                try {
                    list.add(new Entry(Long.parseLong(p[0]), unescape(p[1]), unescape(p[2])));
                } catch (NumberFormatException ignored) { }
            }
            r.close();
        } catch (IOException ignored) { }
    }

    List<Entry> all() { return list; }

    /** Returns false if this exact entry is already saved. */
    boolean add(long time, String who, String text) throws IOException {
        for (int i = list.size() - 1; i >= 0; i--) {
            Entry e = list.get(i);
            if (e.time == time && e.who.equals(who) && e.text.equals(text)) return false;
        }
        int at = list.size();
        while (at > 0 && list.get(at - 1).time > time) at--;
        list.add(at, new Entry(time, who, text));
        while (list.size() > MAX) list.remove(0);
        save();
        return true;
    }

    void setText(long time, String who, String text) throws IOException {
        for (Entry e : list) if (e.time == time && e.who.equals(who)) e.text = text;
        save();
    }

    /** The time of this person's newest entry, or 0. */
    long newest(String who) {
        for (int i = list.size() - 1; i >= 0; i--) if (list.get(i).who.equals(who)) return list.get(i).time;
        return 0;
    }

    boolean has(String who) {
        for (Entry e : list) if (Rules.key(e.who).equals(Rules.key(who))) return true;
        return false;
    }

    void rename(String from, String to) throws IOException {
        for (Entry e : list) if (Rules.key(e.who).equals(Rules.key(from))) e.who = to;
        save();
    }

    void removePerson(String who) throws IOException {
        for (int i = list.size() - 1; i >= 0; i--) if (Rules.key(list.get(i).who).equals(Rules.key(who))) list.remove(i);
        save();
    }

    void clear() throws IOException {
        list.clear();
        save();
    }

    private void save() throws IOException {
        StringBuilder b = new StringBuilder();
        for (Entry e : list) b.append(e.time).append('\t').append(escape(e.who)).append('\t').append(escape(e.text)).append('\n');
        File tmp = new File(file.getPath() + ".tmp");
        FileOutputStream o = new FileOutputStream(tmp);
        try {
            o.write(b.toString().getBytes("UTF-8"));
            o.getFD().sync();
        } finally {
            o.close();
        }
        if (!tmp.renameTo(file)) throw new IOException("could not save history");
    }

    private static String escape(String s) {
        return s.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n").replace("\r", "\\r");
    }

    private static String unescape(String s) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c != '\\' || i + 1 == s.length()) { b.append(c); continue; }
            char n = s.charAt(++i);
            b.append(n == 't' ? '\t' : n == 'n' ? '\n' : n == 'r' ? '\r' : n);
        }
        return b.toString();
    }
}

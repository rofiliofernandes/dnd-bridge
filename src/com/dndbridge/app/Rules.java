package com.dndbridge.app;

import java.text.Normalizer;
import java.util.Collection;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Pure decision logic, with no Android classes, so it can be tested on a computer. */
final class Rules {
    static final int CALL_INCOMING = 1;

    /** Display form: drops invisible direction marks and WhatsApp's "(3 messages)" suffix. */
    static String display(CharSequence raw) {
        if (raw == null) return "";
        String s = raw.toString().replaceAll("[\\u200B-\\u200F\\u202A-\\u202E\\u2060-\\u2069\\uFEFF]", "");
        s = s.replaceAll("[\\s\\u00A0]+", " ").trim();
        return s.replaceAll("\\s*\\(\\d+[^)]*\\)$", "").trim();
    }

    static String key(CharSequence raw) {
        return Normalizer.normalize(display(raw), Normalizer.Form.NFKC).toLowerCase(Locale.ROOT);
    }

    /** Returns the allowed name that exactly matches one of the candidates, or null. */
    static String match(Collection<String> allowed, CharSequence... candidates) {
        for (CharSequence c : candidates) {
            String k = key(c);
            if (k.isEmpty()) continue;
            for (String a : allowed) if (key(a).equals(k)) return a;
        }
        return null;
    }

    static boolean isGroup(boolean groupFlag, String shortcutId) {
        return groupFlag || (shortcutId != null && shortcutId.endsWith("@g.us"));
    }

    /** callType is Android's CallStyle value: 1 incoming, 2 ongoing, 3 screening, 0 unknown. */
    static boolean isIncomingCall(String category, int callType, boolean fullScreen, int actions) {
        if (callType != 0) return callType == CALL_INCOMING;
        return "call".equals(category) && fullScreen && actions >= 2;
    }

    /** WhatsApp re-posts old chats whenever any chat changes, so only newer messages count. */
    static final class Seen {
        private final Map<String, Long> time = new HashMap<String, Long>();
        private final Map<String, String> sig = new HashMap<String, String>();

        boolean isNew(String key, long t, String signature) {
            Long oldT = time.get(key);
            String oldS = sig.get(key);
            if (oldT != null && (t < oldT || (t == oldT && signature.equals(oldS)))) return false;
            time.put(key, t);
            sig.put(key, signature);
            return true;
        }
    }
}

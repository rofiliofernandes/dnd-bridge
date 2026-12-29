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
        String s = raw.toString().replaceAll("[\\u200B\\u200E\\u200F\\u202A-\\u202E\\u2060-\\u2069\\uFEFF]", "");
        s = s.replaceAll("[\\s\\u00A0]+", " ").trim();
        return s.replaceAll("\\s*\\(\\d+ (new )?messages?\\)$", "").trim();
    }

    /** Comparison form: ignores capitals and spaces, so "MOM" and "M O M" are the same person. */
    static String key(CharSequence raw) {
        // Joiners and emoji style marks must stay in the displayed name, but may differ between apps.
        String s = Normalizer.normalize(display(raw), Normalizer.Form.NFKC).toLowerCase(Locale.ROOT)
                .replaceAll("[ \\u200C\\u200D\\uFE0E\\uFE0F]", "");
        // Phone numbers: +1 555-123-4567 and +15551234567 are the same.
        return s.matches("\\+?[\\d().\\u2010-\\u2015-]{7,}") ? s.replaceAll("[^+\\d]", "") : s;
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
    static boolean isIncomingCall(String category, int callType, boolean canAnswer, boolean fullScreen, CharSequence text) {
        if (callType != 0) return callType == CALL_INCOMING;
        if (!"call".equals(category)) return false;
        return canAnswer || fullScreen || (text != null && text.toString().toLowerCase(Locale.ROOT).contains("incoming"));
    }

    /** WhatsApp re-posts old chats whenever any chat changes, so only newer messages count. */
    static final class Seen {
        private static final class Last { long time; int count; String text; }
        private final Map<String, Last> last = new HashMap<String, Last>();

        boolean isNew(String key, long time, int count, String text) {
            Last o = last.get(key);
            // Same time counts only if a message was added; an edited or deleted one is not new.
            boolean fresh = o == null || time > o.time || (time == o.time && count > o.count && !text.equals(o.text));
            if (o != null && time < o.time) return false;
            Last n = new Last();
            n.time = time; n.count = count; n.text = text;
            last.put(key, n);
            return fresh;
        }
    }
}

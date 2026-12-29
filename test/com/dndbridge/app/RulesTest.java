package com.dndbridge.app;
import java.util.Arrays;
import java.util.List;
public class RulesTest {
    static int n;
    static void ok(boolean b, String m) { n++; if (!b) throw new AssertionError(m); }
    public static void main(String[] a) {
        ok(Rules.match(Arrays.asList("MOM"), "M O M") != null, "spaces ignored");
        List<String> al = Arrays.asList("Test Person", "+44 7000 000000");
        ok("Test Person".equals(Rules.match(al, "\u200Etest  person (3 messages)")), "suffix/case");
        ok(Rules.match(al, "Test") == null, "partial must not match");
        ok(Rules.match(al, "Family: Test Person") == null, "group title must not match");
        ok(Rules.match(al, "\u202A+44\u00A07000\u00A0000000\u202C") != null, "number");
        ok(Rules.match(al, null, "", "Test Person") != null, "null safe");
        ok(Rules.match(Arrays.asList("Mom"), "Mom (2nd number)") == null, "a different contact with brackets");
        ok(Rules.isIncomingCall("call", 1, false, false, null), "incoming");
        ok(!Rules.isIncomingCall("call", 2, true, true, null), "ongoing");
        ok(Rules.isIncomingCall("call", 0, false, true, null), "old style incoming");
        ok(Rules.isIncomingCall("call", 0, false, false, "Incoming voice call"), "incoming by text");
        ok(!Rules.isIncomingCall("call", 0, false, false, "Calling"), "outgoing");
        ok(Rules.match(Arrays.asList("+1 555-123-4567"), "+15551234567") != null, "number formatting ignored");
        ok(Rules.match(Arrays.asList("Zoe \u2764"), "Zoe \u2764\uFE0F") != null, "emoji style ignored");
        ok(Rules.display("\uD83D\uDC68\u200D\uD83D\uDC69").length() == 5, "joined emoji kept");
        ok(Rules.isGroup(false, "123@g.us") && !Rules.isGroup(false, "123@s.whatsapp.net"), "group id");
        Rules.Seen s = new Rules.Seen();
        ok(s.isNew("k", 10, 1, "a"), "first"); ok(!s.isNew("k", 10, 1, "a"), "repost");
        ok(s.isNew("k", 10, 2, "b"), "same second"); ok(!s.isNew("k", 9, 1, "c"), "older");
        ok(!s.isNew("k", 10, 2, "deleted"), "deleted text"); ok(s.isNew("k", 11, 3, "b"), "newer");
        System.out.println(n + " checks passed");
    }
}

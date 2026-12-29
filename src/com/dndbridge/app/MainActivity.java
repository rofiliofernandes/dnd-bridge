package com.dndbridge.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.provider.ContactsContract;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import java.util.List;

public class MainActivity extends Activity implements SharedPreferences.OnSharedPreferenceChangeListener {
    private static final int GREEN = 0xFF5FD3A5, AMBER = 0xFFFFC46B, SOFT = 0xFFAEB8B5, CARD = 0xFF1C2122;
    private static final int PICK = 7;
    private final Handler handler = new Handler();
    private LinearLayout setup, people, history, volume;
    private TextView status, log;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Store.forgetOthers(this);
        Alerts.channels(this);
        LinearLayout root = column();
        root.setPadding(dp(18), dp(20), dp(18), dp(40));
        root.addView(text("DND Bridge", 28, Color.WHITE, true));
        status = text("", 16, AMBER, false);
        root.addView(status);

        people = card(root, "Who can get through");
        history = card(root, "History");
        setup = card(root, "Set up");
        volume = card(root, "Volume");

        LinearLayout test = card(root, "Test");
        test.addView(text("Turn DND on, tap a button, then lock the phone. It sounds after 5 seconds.", 14, SOFT, false));
        test.addView(button("Test a message", new View.OnClickListener() {
            @Override public void onClick(View v) { test(false); }
        }));
        test.addView(button("Test a call", new View.OnClickListener() {
            @Override public void onClick(View v) { test(true); }
        }));

        LinearLayout act = card(root, "Recent activity");
        log = text("", 13, SOFT, false);
        log.setTypeface(Typeface.MONOSPACE);
        log.setTextIsSelectable(true);
        act.addView(log);

        ScrollView scroll = new ScrollView(this);
        scroll.setFitsSystemWindows(true);
        scroll.setFillViewport(true);
        scroll.addView(root);
        setContentView(scroll);
    }

    @Override protected void onResume() {
        super.onResume();
        getSharedPreferences("bridge", MODE_PRIVATE).registerOnSharedPreferenceChangeListener(this);
        refresh();
    }

    @Override protected void onPause() {
        getSharedPreferences("bridge", MODE_PRIVATE).unregisterOnSharedPreferenceChangeListener(this);
        super.onPause();
    }

    @Override public void onSharedPreferenceChanged(SharedPreferences p, String key) {
        if ("log".equals(key)) showLog();
    }

    @Override public void onRequestPermissionsResult(int code, String[] perms, int[] results) { refresh(); }

    private void test(final boolean call) {
        Toast.makeText(this, "Sounds in 5 seconds", Toast.LENGTH_SHORT).show();
        handler.postDelayed(new Runnable() {
            @Override public void run() {
                Store.log(getApplicationContext(), (call ? "Test call" : "Test message") + ": " + Alerts.soundState(getApplicationContext()));
                if (call) Alerts.call(getApplicationContext(), "Test call", "This is what a call sounds like", null, null);
                else Alerts.message(getApplicationContext(), "test", "Test message", "This is what a message sounds like", null);
            }
        }, 5000);
    }

    private void refresh() {
        Alerts.channels(this); // picks up the DND pass as soon as notification access is on
        boolean listener = listenerOn(), notify = notificationsOn(), dnd = Alerts.allowedInDnd(this);
        setup.removeViews(1, setup.getChildCount() - 1);
        step(listener ? "\u2713  Can see WhatsApp notifications" : "Let it see WhatsApp notifications", listener,
                "Turn on DND Bridge in the list that opens. It ignores every app except WhatsApp and has no internet access.",
                "Open notification access", new View.OnClickListener() {
                    @Override public void onClick(View v) { open(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")); }
                });
        step(notify ? "\u2713  Can show its own alerts" : "Let it show its own alerts", notify, "", "Allow notifications",
                new View.OnClickListener() {
                    @Override public void onClick(View v) { askNotifications(); }
                });
        step(dnd ? "\u2713  Allowed in Do not disturb" : "Allow it in Do not disturb", dnd,
                "App notifications: add DND Bridge, and remove WhatsApp.",
                "Open Do not disturb", new View.OnClickListener() {
                    @Override public void onClick(View v) { open(new Intent("android.settings.ZEN_MODE_SETTINGS")); }
                });
        step("Keep it running", false, "Battery: choose Unrestricted.", "Open app info", new View.OnClickListener() {
            @Override public void onClick(View v) { appInfo(); }
        });
        if (listener && !BridgeService.connected) BridgeService.reconnect(this);
        showPeople();
        showHistory();
        showVolume();
        showLog();
    }

    private void showVolume() {
        volume.removeViews(1, volume.getChildCount() - 1);
        final AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
        final int stream = Alerts.stream(this);
        final TextView level = text(Alerts.soundState(this), 14, SOFT, false);
        volume.addView(level);
        SeekBar bar = new SeekBar(this);
        bar.setMax(am.getStreamMaxVolume(stream));
        bar.setProgress(am.getStreamVolume(stream));
        bar.setPadding(dp(16), dp(14), dp(16), dp(14));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int v, boolean user) {
                if (!user) return;
                try {
                    am.setStreamVolume(stream, v, 0);
                } catch (SecurityException e) {
                    Toast.makeText(MainActivity.this, "Turn DND off to change this", Toast.LENGTH_SHORT).show();
                }
                level.setText(Alerts.soundState(MainActivity.this));
            }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { }
        });
        volume.addView(bar);
        CheckBox alarm = new CheckBox(this);
        alarm.setText("Use alarm volume instead");
        alarm.setTextSize(16);
        alarm.setTextColor(Color.WHITE);
        alarm.setMinHeight(dp(48));
        alarm.setChecked(Store.useAlarm(this));
        alarm.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton v, boolean on) {
                Store.setUseAlarm(MainActivity.this, on);
                Alerts.channels(MainActivity.this);
                volume.post(new Runnable() { @Override public void run() { showVolume(); } });
            }
        });
        volume.addView(alarm);
        volume.addView(text("Alarm volume also works when the phone is on silent or vibrate. Keep Alarms on under DND > Alarms and sounds.", 14, SOFT, false));
    }

    private void showStatus() {
        int n = Store.allowed(this).size();
        boolean ok = listenerOn() && notificationsOn() && n > 0;
        status.setTextColor(ok ? GREEN : AMBER);
        status.setText(!listenerOn() ? "Not ready: notification access is off"
                : !notificationsOn() ? "Not ready: its own notifications are off"
                : n == 0 ? "Not ready: add at least one person"
                : "On for " + n + (n == 1 ? " person" : " people") + ", only while DND is on");
    }

    private void askRemove(final String name) {
        if (!Store.history(this, false).has(name) && !Store.history(this, true).has(name)) {
            Store.remove(this, name);
            showPeople();
            return;
        }
        new AlertDialog.Builder(this).setTitle("Remove " + name + "?")
                .setMessage("Their saved messages and calls in DND Bridge are deleted too.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Remove", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        Store.remove(MainActivity.this, name);
                        showPeople();
                        showHistory();
                    }
                }).show();
    }

    private void showHistory() {
        history.removeViews(1, history.getChildCount() - 1);
        history.addView(text("Only for people on your list, with DND on or off. Saved only on this phone.", 14, SOFT, false));
        historyRow(false, "Keep messages", "View messages");
        historyRow(true, "Keep calls", "View calls");
    }

    private void historyRow(final boolean calls, String keep, String view) {
        CheckBox box = new CheckBox(this);
        box.setText(keep);
        box.setTextSize(17);
        box.setTextColor(Color.WHITE);
        box.setMinHeight(dp(48));
        box.setChecked(Store.keeps(this, calls));
        box.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton v, boolean on) {
                Store.setKeeps(MainActivity.this, calls, on);
                if (!on && !Store.history(MainActivity.this, calls).all().isEmpty()) askDelete(calls);
            }
        });
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(box, new LinearLayout.LayoutParams(0, -2, 1));
        row.addView(link("View", view, new View.OnClickListener() {
            @Override public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, HistoryActivity.class).putExtra(HistoryActivity.CALLS, calls));
            }
        }));
        history.addView(row);
    }

    private void askDelete(final boolean calls) {
        new AlertDialog.Builder(this).setTitle(calls ? "Call history is off" : "Message history is off")
                .setMessage("Nothing new is saved. Delete what is already saved?")
                .setNegativeButton("Keep it", null)
                .setPositiveButton("Delete", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) { Store.clearHistory(MainActivity.this, calls); }
                }).show();
    }

    private void showPeople() {
        people.removeViews(1, people.getChildCount() - 1);
        people.addView(button("Add a contact", new View.OnClickListener() {
            @Override public void onClick(View v) { pickContact(); }
        }));
        TextView type = link("Type a name instead", "Type a name instead", new View.OnClickListener() {
            @Override public void onClick(View v) { nameDialog(null); }
        });
        people.addView(type, new LinearLayout.LayoutParams(-1, -2));
        List<String> all = Store.people(this);
        if (all.isEmpty()) people.addView(text("Nobody yet.", 15, SOFT, false));
        for (final String name : all) {
            TextView who = text(name, 17, Color.WHITE, false);
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(dp(52));
            row.addView(who, new LinearLayout.LayoutParams(0, -2, 1));
            row.addView(link("Edit", "Edit " + name, new View.OnClickListener() {
                @Override public void onClick(View v) { nameDialog(name); }
            }));
            row.addView(link("Remove", "Remove " + name, new View.OnClickListener() {
                @Override public void onClick(View v) {
                    askRemove(name);
                }
            }));
            people.addView(row);
        }
        showStatus();
    }

    /** Opens the phone's own contact list. The app gets only the contact you tap, so it needs no contacts permission. */
    private void pickContact() {
        try {
            startActivityForResult(new Intent(Intent.ACTION_PICK, ContactsContract.Contacts.CONTENT_URI), PICK);
        } catch (Exception e) {
            nameDialog(null);
        }
    }

    @Override protected void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code, result, data);
        if (code != PICK || result != RESULT_OK || data == null || data.getData() == null) return;
        String name = "";
        try {
            Cursor c = getContentResolver().query(data.getData(), new String[]{ContactsContract.Contacts.DISPLAY_NAME}, null, null, null);
            if (c != null) {
                if (c.moveToFirst()) name = Rules.display(c.getString(0));
                c.close();
            }
        } catch (Exception ignored) { }
        if (name.isEmpty()) {
            Toast.makeText(this, "Could not read that contact. Type the name instead.", Toast.LENGTH_LONG).show();
            nameDialog(null);
            return;
        }
        Store.add(this, name);
        showPeople();
        Toast.makeText(this, name + " can get through", Toast.LENGTH_SHORT).show();
    }

    /** Edits a name, or adds one when old is null. */
    private void nameDialog(final String old) {
        final EditText field = new EditText(this);
        field.setSingleLine(true);
        field.setHint("Name as WhatsApp shows it");
        if (old != null) field.setText(old);
        field.setSelection(field.length());
        LinearLayout box = column();
        box.setPadding(dp(22), dp(8), dp(22), 0);
        box.addView(field);
        new AlertDialog.Builder(this).setTitle(old == null ? "Add a name" : "Edit name").setView(box)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        String to = Rules.display(field.getText());
                        if (to.isEmpty() || to.equals(old)) return;
                        if (old == null) Store.add(MainActivity.this, to);
                        else Store.rename(MainActivity.this, old, to);
                        showPeople();
                    }
                }).show();
    }

    private TextView link(String s, String spoken, View.OnClickListener l) {
        TextView t = text(s, 15, GREEN, true);
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(dp(48));
        t.setPadding(dp(10), 0, dp(10), 0);
        t.setContentDescription(spoken);
        t.setOnClickListener(l);
        return t;
    }

    private void showLog() {
        String s = Store.log(this);
        log.setText(s.isEmpty() ? "Nothing yet." : s);
    }

    private boolean listenerOn() {
        String s = Settings.Secure.getString(getContentResolver(), "enabled_notification_listeners");
        return s != null && s.contains(getPackageName() + "/");
    }

    private boolean notificationsOn() {
        try {
            return (Boolean) android.app.NotificationManager.class.getMethod("areNotificationsEnabled").invoke(Alerts.nm(this));
        } catch (Exception e) {
            return true;
        }
    }

    private void askNotifications() {
        String perm = "android.permission.POST_NOTIFICATIONS";
        SharedPreferences p = getPreferences(MODE_PRIVATE);
        boolean asked = p.getBoolean("asked", false);
        if (android.os.Build.VERSION.SDK_INT >= 33 && (!asked || shouldShowRequestPermissionRationale(perm))) {
            p.edit().putBoolean("asked", true).apply();
            requestPermissions(new String[]{perm}, 1);
        } else {
            open(new Intent("android.settings.APP_NOTIFICATION_SETTINGS").putExtra("android.provider.extra.APP_PACKAGE", getPackageName()));
        }
    }

    private void appInfo() {
        open(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())));
    }

    private void open(Intent i) {
        try {
            startActivity(i);
        } catch (Exception e) {
            Toast.makeText(this, "Open it from the Settings app instead", Toast.LENGTH_LONG).show();
            startActivity(new Intent(Settings.ACTION_SETTINGS));
        }
    }

    private void step(String title, boolean done, String help, String action, View.OnClickListener l) {
        TextView t = text(title, 17, done ? GREEN : Color.WHITE, true);
        t.setPadding(0, dp(12), 0, 0);
        setup.addView(t);
        if (done) return;
        if (!help.isEmpty()) setup.addView(text(help, 14, SOFT, false));
        setup.addView(button(action, l));
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private LinearLayout card(LinearLayout root, String title) {
        LinearLayout l = column();
        GradientDrawable g = new GradientDrawable();
        g.setColor(CARD);
        g.setCornerRadius(dp(18));
        l.setBackground(g);
        l.setPadding(dp(18), dp(16), dp(18), dp(16));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(16);
        root.addView(l, lp);
        l.addView(text(title, 19, Color.WHITE, true));
        return l;
    }

    private TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setLineSpacing(0, 1.15f);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private Button button(String s, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(16);
        b.setTextColor(0xFF101314);
        b.setGravity(Gravity.CENTER);
        b.setStateListAnimator(null);
        GradientDrawable g = new GradientDrawable();
        g.setColor(GREEN);
        g.setCornerRadius(dp(24));
        b.setBackground(g);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(48));
        lp.topMargin = dp(10);
        b.setLayoutParams(lp);
        b.setOnClickListener(l);
        return b;
    }
}

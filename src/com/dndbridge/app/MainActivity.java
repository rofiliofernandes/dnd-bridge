package com.dndbridge.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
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
import java.util.Set;

public class MainActivity extends Activity implements SharedPreferences.OnSharedPreferenceChangeListener {
    private static final int GREEN = 0xFF5FD3A5, AMBER = 0xFFFFC46B, SOFT = 0xFFAEB8B5, CARD = 0xFF1C2122;
    private final Handler handler = new Handler();
    private LinearLayout setup, people, volume;
    private TextView status, log;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Alerts.channels(this);
        LinearLayout root = column();
        root.setPadding(dp(18), dp(20), dp(18), dp(40));
        root.addView(text("DND Bridge", 28, Color.WHITE, true));
        status = text("", 16, AMBER, false);
        root.addView(status);

        setup = card(root, "1. Set up");
        people = card(root, "2. Who can get through");
        LinearLayout add = card(root, "Someone missing?");
        add.addView(text("Type the name exactly as WhatsApp shows it.", 14, SOFT, false));
        final EditText input = new EditText(this);
        input.setHint("Name in WhatsApp");
        input.setSingleLine(true);
        input.setTextColor(Color.WHITE);
        input.setHintTextColor(0xFF7F8A87);
        add.addView(input);
        add.addView(button("Add this person", new View.OnClickListener() {
            @Override public void onClick(View v) {
                String name = Rules.display(input.getText());
                if (name.isEmpty()) return;
                Store.setAllowed(MainActivity.this, name, true);
                input.setText("");
                refresh();
            }
        }));

        volume = card(root, "3. Volume");

        LinearLayout test = card(root, "4. Test");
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
        else if ("seen".equals(key)) showPeople();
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
                : n == 0 ? "Not ready: choose at least one person"
                : "On for " + n + (n == 1 ? " person" : " people") + ", only while DND is on");
    }

    private void showPeople() {
        people.removeViews(1, people.getChildCount() - 1);
        List<String> all = Store.people(this);
        Set<String> allowed = Store.allowed(this);
        if (all.isEmpty()) people.addView(text("People appear here once they message you on WhatsApp.", 14, SOFT, false));
        else people.addView(text("Someone you remove comes back unticked if they message you again.", 14, SOFT, false));
        for (final String name : all) {
            CheckBox c = new CheckBox(this);
            c.setText(name);
            c.setTextSize(17);
            c.setTextColor(Color.WHITE);
            c.setMinHeight(dp(48));
            c.setChecked(allowed.contains(name));
            c.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override public void onCheckedChanged(CompoundButton v, boolean on) {
                    Store.setAllowed(MainActivity.this, name, on);
                    Store.addSeen(MainActivity.this, name);
                    showStatus();
                }
            });
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.addView(c, new LinearLayout.LayoutParams(0, -2, 1));
            row.addView(link("Edit", "Edit " + name, new View.OnClickListener() {
                @Override public void onClick(View v) { edit(name); }
            }));
            row.addView(link("Remove", "Remove " + name, new View.OnClickListener() {
                @Override public void onClick(View v) {
                    Store.remove(MainActivity.this, name);
                    showPeople();
                }
            }));
            people.addView(row);
        }
        showStatus();
    }

    private void edit(final String name) {
        final EditText field = new EditText(this);
        field.setSingleLine(true);
        field.setText(name);
        field.setSelection(field.length());
        LinearLayout box = column();
        box.setPadding(dp(22), dp(8), dp(22), 0);
        box.addView(field);
        new AlertDialog.Builder(this).setTitle("Edit name").setView(box)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        String to = Rules.display(field.getText());
                        if (to.isEmpty() || to.equals(name)) return;
                        Store.rename(MainActivity.this, name, to);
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

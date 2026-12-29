package com.dndbridge.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.format.DateUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

/** Shows the saved messages or the saved calls, newest first. */
public class HistoryActivity extends Activity {
    static final String CALLS = "calls";
    private boolean calls;
    private BaseAdapter adapter;
    // A copy, because a new message can change the saved list while this screen is drawing.
    private final List<History.Entry> shown = new ArrayList<History.Entry>();

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        try { // Android 13+: keep messages out of the recent-apps preview.
            Activity.class.getMethod("setRecentsScreenshotEnabled", boolean.class).invoke(this, false);
        } catch (Exception ignored) { }
        calls = getIntent().getBooleanExtra(CALLS, false);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setFitsSystemWindows(true);

        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(10), dp(12), dp(10), dp(8));
        TextView back = text("Back", 15, 0xFF5FD3A5, true);
        back.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { finish(); } });
        TextView title = text(calls ? "Calls" : "Messages", 22, Color.WHITE, true);
        title.setGravity(Gravity.CENTER);
        TextView clear = text("Clear", 15, 0xFF5FD3A5, true);
        clear.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { askClear(); } });
        head.addView(back);
        head.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        head.addView(clear);
        root.addView(head);

        final TextView empty = text("Nothing saved yet.", 15, 0xFFAEB8B5, false);
        empty.setGravity(Gravity.CENTER);
        ListView list = new ListView(this);
        list.setDividerHeight(0);
        adapter = new BaseAdapter() {
            @Override public int getCount() { return shown.size(); }
            @Override public Object getItem(int i) { return shown.get(shown.size() - 1 - i); }
            @Override public long getItemId(int i) { return i; }
            @Override public boolean areAllItemsEnabled() { return false; }
            @Override public boolean isEnabled(int i) { return false; }
            @Override public View getView(int i, View old, ViewGroup parent) {
                LinearLayout row = (LinearLayout) old;
                if (row == null) {
                    row = new LinearLayout(HistoryActivity.this);
                    row.setOrientation(LinearLayout.VERTICAL);
                    row.setPadding(dp(8), dp(4), dp(8), dp(8));
                    row.addView(text("", 16, 0xFF5FD3A5, true));
                    row.addView(text("", 16, Color.WHITE, false));
                    row.addView(text("", 13, 0xFFAEB8B5, false));
                    for (int k = 0; k < 3; k++) {
                        TextView t = (TextView) row.getChildAt(k);
                        t.setMinHeight(0);
                        t.setPadding(dp(12), dp(1), dp(12), dp(1));
                    }
                }
                History.Entry e = (History.Entry) getItem(i);
                ((TextView) row.getChildAt(0)).setText(e.who);
                ((TextView) row.getChildAt(1)).setText(e.text);
                ((TextView) row.getChildAt(2)).setText(DateUtils.formatDateTime(HistoryActivity.this, e.time,
                        DateUtils.FORMAT_SHOW_WEEKDAY | DateUtils.FORMAT_SHOW_DATE | DateUtils.FORMAT_SHOW_TIME | DateUtils.FORMAT_ABBREV_ALL));
                return row;
            }
        };
        list.setAdapter(adapter);
        root.addView(empty, new LinearLayout.LayoutParams(-1, -2));
        root.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
        list.setEmptyView(empty);
        setContentView(root);
    }

    private void reload() {
        shown.clear();
        shown.addAll(Store.history(this, calls).all());
        adapter.notifyDataSetChanged();
    }

    @Override protected void onResume() {
        super.onResume();
        Store.onHistoryChange = new Runnable() { @Override public void run() { reload(); } };
        reload();
    }

    @Override protected void onPause() {
        Store.onHistoryChange = null;
        super.onPause();
    }

    private void askClear() {
        if (adapter.getCount() == 0) return;
        new AlertDialog.Builder(this).setTitle(calls ? "Delete all saved calls?" : "Delete all saved messages?")
                .setMessage("This only deletes the copy in DND Bridge. WhatsApp is not changed.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        Store.clearHistory(HistoryActivity.this, calls);
                        reload();
                    }
                }).show();
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setMinHeight(dp(48));
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setPadding(dp(12), 0, dp(12), 0);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }
}

package ke.kigo.rill.export;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.provider.Telephony;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;

/**
 * A one-off tool for building Rill's parsers: lists everyone who has sent you SMS, ticks the banks,
 * M-PESA and investment platforms, and saves every message from the ticked senders as JSON Lines
 * to a file you choose. Nothing leaves the phone unless you send the file yourself.
 */
public final class ExportActivity extends Activity {
    private static final int SMS_REQUEST = 1;
    private static final int SAVE_REQUEST = 2;
    /** Senders ticked to start with: M-PESA, I&M, SBM, Etica and Equity, however they spell it. */
    private static final String[] SUGGESTED = {"mpesa", "m-pesa", "mshwari", "m-shwari", "fuliza",
        "iandm", "i&m", "imbank", "i_m", "sbm", "etica", "equity", "eazzy"};

    private final Map<String, Sender> senders = new HashMap<>();
    private final Map<String, CheckBox> boxes = new HashMap<>();
    private LinearLayout root;
    private TextView status;
    private boolean asked;

    private static final class Sender {
        final String address;
        int count;
        long first = Long.MAX_VALUE, last;
        Sender(String address) { this.address = address; }
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Color.BLACK);
        getWindow().setNavigationBarColor(Color.BLACK);
    }

    @Override protected void onResume() {
        super.onResume();
        if (checkSelfPermission(Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED) {
            if (senders.isEmpty()) scan();
        } else {
            askScreen();
        }
    }

    private LinearLayout page() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.BLACK);
        scroll.setFitsSystemWindows(true);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(24), dp(20), dp(32));
        scroll.addView(root);
        setContentView(scroll);
        text("Rill SMS export", 26, Color.WHITE);
        return root;
    }

    private void askScreen() {
        page();
        text("Saves your messages from M-PESA, banks and investment platforms to a file, so Rill's "
                + "parsers can be built from every kind of message they send. It reads your SMS only when "
                + "you tap Save, has no internet access, and the file goes only where you put it.", 15, 0xffb0b0b5);
        gap(16);
        button("Allow SMS access", true, () -> {
            asked = true;
            requestPermissions(new String[]{Manifest.permission.READ_SMS}, SMS_REQUEST);
        });
        if (asked) {
            gap(20);
            text("Android blocked it?", 17, Color.WHITE);
            text("Apps installed from a file need one extra step: open App info, tap ⋮ (top right), then "
                    + "\"Allow restricted settings\". Come back here and tap Allow SMS access again.", 15, 0xffb0b0b5);
            gap(10);
            button("Open App info", false, () -> startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", getPackageName(), null))));
        }
    }

    @Override public void onRequestPermissionsResult(int request, String[] permissions, int[] grants) {
        if (request != SMS_REQUEST) return;
        if (grants.length > 0 && grants[0] == PackageManager.PERMISSION_GRANTED) scan();
        else askScreen();
    }

    /** Counts messages per sender. Only addresses and dates are read here, not message text. */
    private void scan() {
        page();
        status = text("Reading your inbox…", 15, 0xffb0b0b5);
        new Thread(() -> {
            Map<String, Sender> found = new HashMap<>();
            try (Cursor rows = getContentResolver().query(Telephony.Sms.CONTENT_URI,
                    new String[]{Telephony.Sms.ADDRESS, Telephony.Sms.DATE}, null, null, null)) {
                while (rows != null && rows.moveToNext()) {
                    String address = rows.getString(0);
                    if (address == null || address.isEmpty()) address = "(no sender)";
                    Sender sender = found.computeIfAbsent(address, Sender::new);
                    long date = rows.getLong(1);
                    sender.count++;
                    sender.first = Math.min(sender.first, date);
                    sender.last = Math.max(sender.last, date);
                }
            } catch (RuntimeException failed) {
                runOnUiThread(() -> status.setText("Couldn't read the inbox: " + failed.getMessage()));
                return;
            }
            runOnUiThread(() -> { senders.clear(); senders.putAll(found); list(); });
        }, "scan").start();
    }

    private static boolean suggested(String address) {
        String lower = address.toLowerCase(Locale.ROOT);
        for (String hint : SUGGESTED) if (lower.contains(hint)) return true;
        return false;
    }

    private void list() {
        page();
        int total = 0;
        for (Sender sender : senders.values()) total += sender.count;
        text(total + " messages from " + senders.size() + " senders. The ones that look like M-PESA, I&M, SBM, "
                + "Etica and Equity are ticked. Tick any others they send from (a short code, a different "
                + "spelling), then Save.", 15, 0xffb0b0b5);
        gap(14);
        LinearLayout actions = new LinearLayout(this);
        root.addView(actions);
        Button suggestedOnly = smallButton("Suggested only", () -> { for (Map.Entry<String, CheckBox> box : boxes.entrySet()) box.getValue().setChecked(suggested(box.getKey())); updateStatus(); });
        Button none = smallButton("None", () -> { for (CheckBox box : boxes.values()) box.setChecked(false); updateStatus(); });
        actions.addView(suggestedOnly);
        actions.addView(none);
        gap(10);
        status = text("", 15, 0xff4fd18b);
        gap(6);
        button("Save export…", true, this::chooseFile);
        gap(18);

        List<Sender> sorted = new ArrayList<>(senders.values());
        // Ticked senders first, then the busiest.
        sorted.sort((a, b) -> {
            int rank = Boolean.compare(suggested(b.address), suggested(a.address));
            return rank != 0 ? rank : Integer.compare(b.count, a.count);
        });
        SimpleDateFormat day = new SimpleDateFormat("d MMM yyyy", Locale.ENGLISH);
        boxes.clear();
        for (Sender sender : sorted) {
            CheckBox box = new CheckBox(this);
            box.setText(sender.address + "\n" + sender.count + (sender.count == 1 ? " message" : " messages")
                    + " · " + day.format(new Date(sender.first)) + " to " + day.format(new Date(sender.last)));
            box.setTextColor(Color.WHITE);
            box.setTextSize(15);
            box.setPadding(dp(8), dp(10), 0, dp(10));
            box.setChecked(suggested(sender.address));
            box.setOnCheckedChangeListener((view, checked) -> updateStatus());
            root.addView(box);
            boxes.put(sender.address, box);
        }
        updateStatus();
    }

    private Set<String> chosen() {
        Set<String> result = new LinkedHashSet<>();
        for (Map.Entry<String, CheckBox> box : boxes.entrySet()) if (box.getValue().isChecked()) result.add(box.getKey());
        return result;
    }

    private void updateStatus() {
        int messages = 0;
        Set<String> picked = chosen();
        for (String address : picked) messages += senders.get(address).count;
        status.setText(picked.isEmpty() ? "Nothing ticked yet." : messages + " messages from " + picked.size()
                + (picked.size() == 1 ? " sender" : " senders") + " will be saved.");
    }

    private void chooseFile() {
        if (chosen().isEmpty()) { status.setText("Tick at least one sender."); return; }
        String stamp = new SimpleDateFormat("yyyy-MM-dd-HHmm", Locale.ENGLISH).format(new Date());
        Intent save = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("application/octet-stream").putExtra(Intent.EXTRA_TITLE, "rill-sms-" + stamp + ".jsonl");
        startActivityForResult(save, SAVE_REQUEST);
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        if (request != SAVE_REQUEST || result != RESULT_OK || data == null || data.getData() == null) return;
        Uri target = data.getData();
        Set<String> picked = chosen();
        status.setText("Saving…");
        new Thread(() -> {
            String outcome;
            try {
                int written = write(target, picked);
                outcome = "Saved " + written + " messages. Send the file across, then delete it from the phone.";
            } catch (IOException | JSONException | RuntimeException failed) {
                outcome = "Couldn't save: " + failed.getMessage();
            }
            String shown = outcome;
            runOnUiThread(() -> status.setText(shown));
        }, "export").start();
    }

    /** One JSON object per line: a header describing the export, then every message, oldest first. */
    private int write(Uri target, Set<String> picked) throws IOException, JSONException {
        SimpleDateFormat iso = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.ENGLISH);
        iso.setTimeZone(TimeZone.getDefault());
        int written = 0;
        try (OutputStream stream = getContentResolver().openOutputStream(target, "wt");
             BufferedWriter out = new BufferedWriter(new OutputStreamWriter(stream, StandardCharsets.UTF_8));
             Cursor rows = getContentResolver().query(Telephony.Sms.CONTENT_URI, null, null, null, Telephony.Sms.DATE + " ASC")) {
            JSONObject header = new JSONObject()
                    .put("export", "rill-sms").put("version", 1)
                    .put("exported_at", iso.format(new Date()))
                    .put("timezone", TimeZone.getDefault().getID())
                    .put("android", Build.VERSION.SDK_INT)
                    .put("senders", new org.json.JSONArray(picked));
            out.write(header.toString());
            out.write('\n');
            if (rows == null) return 0;
            String[] columns = rows.getColumnNames();
            int addressColumn = rows.getColumnIndex(Telephony.Sms.ADDRESS);
            int dateColumn = rows.getColumnIndex(Telephony.Sms.DATE);
            while (rows.moveToNext()) {
                String address = rows.getString(addressColumn);
                if (address == null || address.isEmpty()) address = "(no sender)";
                if (!picked.contains(address)) continue;
                JSONObject message = new JSONObject();
                // Every column the phone keeps, so nothing about a message's shape is lost.
                for (int i = 0; i < columns.length; i++) {
                    switch (rows.getType(i)) {
                        case Cursor.FIELD_TYPE_INTEGER -> message.put(columns[i], rows.getLong(i));
                        case Cursor.FIELD_TYPE_FLOAT -> message.put(columns[i], rows.getDouble(i));
                        case Cursor.FIELD_TYPE_STRING -> message.put(columns[i], rows.getString(i));
                        default -> { }
                    }
                }
                message.put("date_local", iso.format(new Date(rows.getLong(dateColumn))));
                out.write(message.toString());
                out.write('\n');
                written++;
            }
        }
        return written;
    }

    // ------------------------------------------------------------------ small view kit

    private TextView text(String value, int sp, int color) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(sp);
        view.setTextColor(color);
        view.setPadding(0, dp(4), 0, dp(4));
        root.addView(view);
        return view;
    }

    private void button(String label, boolean primary, Runnable onClick) {
        Button button = new Button(this);
        button.setText(label);
        button.setAllCaps(false);
        button.setTextSize(16);
        button.setTextColor(primary ? Color.BLACK : Color.WHITE);
        button.setBackground(pill(primary ? Color.WHITE : 0xff2a2a2d));
        button.setOnClickListener(view -> onClick.run());
        root.addView(button, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52)));
    }

    private Button smallButton(String label, Runnable onClick) {
        Button button = new Button(this);
        button.setText(label);
        button.setAllCaps(false);
        button.setTextColor(Color.WHITE);
        button.setBackground(pill(0xff2a2a2d));
        button.setGravity(Gravity.CENTER);
        button.setOnClickListener(view -> onClick.run());
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(42));
        params.setMarginEnd(dp(8));
        button.setLayoutParams(params);
        button.setPadding(dp(18), 0, dp(18), 0);
        return button;
    }

    private GradientDrawable pill(int color) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(26));
        return shape;
    }

    private void gap(int size) {
        root.addView(new View(this), new LinearLayout.LayoutParams(1, dp(size)));
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }
}

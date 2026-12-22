// SPDX-License-Identifier: GPL-3.0-or-later
package com.gcurtis79.gridiron;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanResult;
import android.bluetooth.le.ScanSettings;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelUuid;
import android.provider.Settings;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@SuppressLint({"MissingPermission", "SetTextI18n"}) // ready() checks permissions first.
public class MainActivity extends Activity implements Link.Listener {
    private static final int ASK_PERMISSION = 1, ASK_BLUETOOTH = 2;
    private static final int STORE_HOLD_MS = 600, NAME_HOLD_MS = 1600, NAME_LENGTH = 12;
    private static final String PRESET_HELP = "Hold to store the target. Hold longer to name it.";
    private static final int SCAN_MS = 20000, SEND_DELAY_MS = 400;

    private static final String SAFETY =
            "• A soldering iron can burn you or start a fire. Never leave it powered and unattended.\n\n"
            + "• Turning the heat off here lowers the iron's target below room temperature. It is not a power "
            + "switch, and the tip stays hot for several minutes. Unplug the iron when you finish.\n\n"
            + "• Bluetooth can drop, and readings can be late or wrong. Always trust the iron's own screen "
            + "and controls over this app.\n\n"
            + "• Before you raise the temperature or turn the heat on, check that the iron is in its stand "
            + "or in your hand.";
    private static final String ABOUT =
            "Controls Bluetooth soldering irons that run IronOS.\n\n"
            + "This is an independent community app. It does not belong to, and is not run or endorsed by, "
            + "the makers of the iron or its firmware.\n\n"
            + "Thanks to Ralim and the IronOS contributors for the firmware and its open documentation.\n\n"
            + "OPEN SOURCE\nFree software under the GNU GPL, version 3 or later. It comes with no warranty. "
            + "Source: github.com/gcurtis79/Grid-Iron\n\n"
            + "PRIVACY\nThe app has no internet access, no ads and no tracking. Your presets and the "
            + "address of your iron stay on this phone.";

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Map<Integer, Integer> values = new HashMap<>();
    /** Changes the user made that have not been sent yet. */
    private final Map<Integer, Runnable> unsent = new HashMap<>();
    private final Map<Integer, Runnable> rows = new HashMap<>();
    private final Map<String, BluetoothDevice> found = new HashMap<>();
    private final TextView[] stats = new TextView[6];
    private final TextView[] presets = new TextView[3];
    private TextView presetHint, firmwareLabel;

    private SharedPreferences prefs;
    private Link link;
    private BluetoothDevice device;
    private BluetoothLeScanner scanner;
    private boolean demo, connected, reached, resume;
    private Iron.Live last;
    /** The last target chosen on screen, so rounding between units does not change what is shown. */
    private int chosen, chosenRaw = -1;

    private LinearLayout connectPage, mainPage, controlPage, settingsList, devices;
    private ScrollView controlScroll, settingsScroll;
    private TextView status, scanButton, banner, setLabel, unitButton, saveButton, tabControl, tabSettings, title;
    private GaugeView gauge;
    private GraphView graph;

    // ---------- Screens ----------

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("app", MODE_PRIVATE);
        FrameLayout root = new FrameLayout(this);
        root.setBackground(new Neon.Floor(this));
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            v.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                    insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            return insets;
        });
        buildConnectPage();
        buildMainPage();
        root.addView(connectPage);
        root.addView(mainPage);
        setContentView(root);
        showPage(false);
        if (!prefs.getBoolean("safety1", false)) {
            new AlertDialog.Builder(this).setTitle("Before you start").setMessage(SAFETY).setCancelable(false)
                    .setPositiveButton("I understand", (d, w) -> prefs.edit().putBoolean("safety1", true).apply())
                    .show();
        }
        if (getIntent().getBooleanExtra("demo", false)) {
            startDemo();
            showTab(getIntent().getBooleanExtra("settings", false));
        } else if (prefs.contains("iron")) {
            resume = true;
        }
    }

    private int dp(float v) { return Math.round(Neon.dp(this, v)); }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private static LinearLayout.LayoutParams wide(int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = top;
        return p;
    }

    private LinearLayout.LayoutParams share() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
        p.setMargins(dp(3), 0, dp(3), 0);
        return p;
    }

    private void buildConnectPage() {
        connectPage = column();
        connectPage.setPadding(dp(24), dp(56), dp(24), dp(24));
        TextView name = Neon.text(this, "GRID IRON", 36, Neon.WHITE);
        name.setLetterSpacing(.18f);
        name.setShadowLayer(dp(14), 0, 0, Neon.CYAN);
        connectPage.addView(name);
        connectPage.addView(Neon.text(this, "For Bluetooth irons running IronOS", 16, Neon.DIM), wide(dp(4)));
        status = Neon.text(this, "", 16, Neon.WHITE);
        connectPage.addView(status, wide(dp(40)));
        scanButton = Neon.button(this, "Find my iron", Neon.CYAN, v -> {
            if (link != null) disconnect("");
            else startScan();
        });
        connectPage.addView(scanButton, wide(dp(16)));
        devices = column();
        connectPage.addView(devices, wide(dp(8)));
        connectPage.addView(Neon.button(this, "Try the demo", Neon.DIM, v -> startDemo()), wide(dp(8)));
        TextView about = Neon.text(this, "About and safety", 14, Neon.DIM);
        about.setPadding(0, dp(16), dp(16), dp(16));
        about.setOnClickListener(v -> new AlertDialog.Builder(this).setTitle("Grid Iron")
                .setMessage(ABOUT + "\n\nSAFETY\n" + SAFETY).setPositiveButton("Close", null)
                .setNeutralButton("Source code", (d, w) -> openSource()).show());
        connectPage.addView(about, new LinearLayout.LayoutParams(-2, -2));
    }

    private void buildMainPage() {
        mainPage = column();
        mainPage.setPadding(dp(14), dp(8), dp(14), 0);

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        // The hardware and firmware that the iron reports.
        LinearLayout about = column();
        title = Neon.heading(this, "");
        firmwareLabel = Neon.text(this, "", 12, Neon.DIM);
        for (TextView t : new TextView[] {title, firmwareLabel}) {
            t.setSingleLine();
            t.setEllipsize(TextUtils.TruncateAt.END);
            about.addView(t);
        }
        top.addView(about, new LinearLayout.LayoutParams(0, -2, 1));
        unitButton = Neon.button(this, "°C", Neon.CYAN, v -> {
            prefs.edit().putBoolean("showF", !shownF()).apply();
            chosenRaw = -1;
            graph.clear();
            refresh();
        });
        top.addView(unitButton, new LinearLayout.LayoutParams(dp(64), -2));
        TextView leave = Neon.text(this, "Disconnect", 14, Neon.DIM);
        leave.setPadding(dp(16), dp(14), dp(4), dp(14));
        leave.setOnClickListener(v -> disconnect(""));
        top.addView(leave);
        mainPage.addView(top);

        banner = Neon.text(this, "", 14, Neon.ORANGE);
        banner.setPadding(dp(14), dp(12), dp(14), dp(12));
        banner.setBackground(new Neon.Panel(this, Neon.ORANGE));
        mainPage.addView(banner);

        buildControlPage();
        controlScroll = new ScrollView(this);
        controlScroll.addView(controlPage);
        mainPage.addView(controlScroll, new LinearLayout.LayoutParams(-1, 0, 1));

        settingsList = column();
        settingsList.setPadding(0, 0, 0, dp(12));
        settingsScroll = new ScrollView(this);
        settingsScroll.addView(settingsList);
        mainPage.addView(settingsScroll, new LinearLayout.LayoutParams(-1, 0, 1));

        saveButton = Neon.button(this, "Save to iron", Neon.ORANGE, v -> save());
        mainPage.addView(saveButton, wide(dp(6)));

        LinearLayout tabs = new LinearLayout(this);
        tabControl = Neon.button(this, "Control", Neon.CYAN, v -> showTab(false));
        tabSettings = Neon.button(this, "Settings", Neon.CYAN, v -> showTab(true));
        tabs.addView(tabControl, share());
        tabs.addView(tabSettings, share());
        LinearLayout.LayoutParams p = wide(dp(6));
        p.bottomMargin = dp(8);
        mainPage.addView(tabs, p);
        showTab(false);
    }

    private void buildControlPage() {
        controlPage = column();
        controlPage.setGravity(Gravity.CENTER_HORIZONTAL);
        gauge = new GaugeView(this);
        gauge.setOnClickListener(v -> toggleHeat());
        controlPage.addView(gauge, new LinearLayout.LayoutParams(-2, -2));

        LinearLayout set = new LinearLayout(this);
        set.setGravity(Gravity.CENTER_VERTICAL);
        set.addView(stepButton("−10", "Lower target by 10", () -> bump(-10)), share());
        set.addView(stepButton("−1", "Lower target by 1", () -> bump(-1)), share());
        setLabel = Neon.text(this, "", 24, Neon.WHITE);
        setLabel.setGravity(Gravity.CENTER);
        setLabel.setMinHeight(dp(50));
        setLabel.setOnClickListener(v -> typeTarget());
        set.addView(setLabel, new LinearLayout.LayoutParams(0, -2, 1.7f));
        set.addView(stepButton("+1", "Raise target by 1", () -> bump(1)), share());
        set.addView(stepButton("+10", "Raise target by 10", () -> bump(10)), share());
        controlPage.addView(set, wide(0));

        LinearLayout row = new LinearLayout(this);
        for (int i = 0; i < 3; i++) {
            int n = i;
            presets[i] = Neon.button(this, "", Neon.ORANGE, v -> setTarget(preset(n)));
            presets[i].setOnTouchListener(new PresetHold(n));
            presets[i].setAccessibilityDelegate(presetActions(n));
            presets[i].setPadding(dp(4), dp(6), dp(4), dp(6));
            LinearLayout.LayoutParams cell = share();
            cell.height = -1; // Keep all three level when only some have names.
            row.addView(presets[i], cell);
        }
        controlPage.addView(row, wide(dp(6)));
        presetHint = Neon.text(this, PRESET_HELP, 12, Neon.DIM);
        controlPage.addView(presetHint, new LinearLayout.LayoutParams(-2, -2));

        String[] names = {"Power", "Input", "Source", "Handle", "Tip", "Still for"};
        LinearLayout line = null;
        for (int i = 0; i < 6; i++) {
            if (i % 3 == 0) {
                line = new LinearLayout(this);
                controlPage.addView(line, wide(dp(8)));
            }
            LinearLayout cell = column();
            cell.setPadding(dp(8), 0, 0, 0);
            cell.addView(Neon.text(this, names[i], 12, Neon.DIM));
            stats[i] = Neon.text(this, "–", 18, Neon.WHITE);
            cell.addView(stats[i]);
            line.addView(cell, share());
        }
        graph = new GraphView(this);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(110));
        p.setMargins(0, dp(10), 0, dp(6));
        controlPage.addView(graph, p);
    }

    /** A button that repeats while held. */
    private TextView stepButton(String text, String description, Runnable action) {
        TextView b = Neon.button(this, text, Neon.CYAN, v -> action.run());
        b.setContentDescription(description);
        b.setOnLongClickListener(v -> {
            Runnable repeat = new Runnable() {
                @Override public void run() {
                    if (!v.isPressed() || link == null) return;
                    action.run();
                    handler.postDelayed(this, 110);
                }
            };
            repeat.run();
            return true;
        });
        return b;
    }

    private void showPage(boolean main) {
        connected = main;
        connectPage.setVisibility(main ? View.GONE : View.VISIBLE);
        mainPage.setVisibility(main ? View.VISIBLE : View.GONE);
        if (main) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }

    private void showTab(boolean settings) {
        controlScroll.setVisibility(settings ? View.GONE : View.VISIBLE);
        settingsScroll.setVisibility(settings ? View.VISIBLE : View.GONE);
        Neon.recolor(tabControl, settings ? Neon.DIM : Neon.CYAN);
        Neon.recolor(tabSettings, settings ? Neon.CYAN : Neon.DIM);
    }

    private void buildSettings() {
        settingsList.removeAllViews();
        rows.clear();
        for (int g = 0; g < Iron.GROUPS.length; g++) {
            boolean headed = false;
            for (Iron.Def d : Iron.DEFS[g]) {
                if (!link.has(d.index)) continue; // This firmware does not offer it.
                if (!headed) {
                    settingsList.addView(Neon.heading(this, Iron.GROUPS[g]), wide(dp(18)));
                    headed = true;
                }
                addRow(d);
            }
        }
    }

    private void addRow(Iron.Def d) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(Neon.text(this, d.label, 15, Neon.WHITE), new LinearLayout.LayoutParams(0, -2, 1));
        if (d.options != null) {
            TextView choice = Neon.button(this, "", Neon.CYAN, v -> step(d, 1));
            choice.setTextSize(14);
            row.addView(choice, new LinearLayout.LayoutParams(dp(132), -2));
            rows.put(d.index, () -> {
                String now = values.containsKey(d.index) ? show(d) : "…";
                choice.setText(now);
                choice.setContentDescription(d.label + ", " + now);
                Neon.recolor(choice, now.equals("Off") ? Neon.DIM : Neon.CYAN);
            });
        } else {
            row.addView(stepButton("−", "Lower " + d.label, () -> step(d, -1)),
                    new LinearLayout.LayoutParams(dp(50), -2));
            TextView number = Neon.text(this, "", 15, Neon.CYAN);
            number.setGravity(Gravity.CENTER);
            row.addView(number, new LinearLayout.LayoutParams(dp(76), -2));
            row.addView(stepButton("+", "Raise " + d.label, () -> step(d, 1)),
                    new LinearLayout.LayoutParams(dp(50), -2));
            rows.put(d.index, () -> number.setText(
                    values.containsKey(d.index) ? show(d) : "…"));
        }
        settingsList.addView(row, wide(dp(4)));
        rows.get(d.index).run();
    }

    // ---------- Changing values ----------

    private int value(int index) {
        Integer v = values.get(index);
        return v == null ? 0 : v;
    }

    /** The iron's own unit. Everything in values, and everything sent, uses it. */
    private boolean fahrenheit() { return value(Iron.UNIT_F) == 1; }

    /** The unit on this screen. It follows the iron until the user picks one. */
    private boolean shownF() { return prefs.getBoolean("showF", fahrenheit()); }

    private int shown(int raw) { return Iron.convert(raw, fahrenheit(), shownF()); }

    private int shownTarget() { return target() == chosenRaw ? chosen : shown(target()); }

    private String show(Iron.Def d) {
        int v = value(d.index);
        return d.show(d.fmt == Iron.Fmt.TEMP && v != 0 ? shown(v) : v, shownF());
    }

    private boolean readOnly() { return value(Iron.BLE_MODE) == 2; }

    private String presetKey(int n) { return "preset" + n + (shownF() ? "f" : "c"); }

    private int preset(int n) {
        int[] c = {300, 330, 360}, f = {570, 630, 680};
        return prefs.getInt(presetKey(n), (shownF() ? f : c)[n]);
    }

    private String presetName(int n) { return prefs.getString("presetName" + n, ""); }

    /** Stores the target in a preset, in both units so its name always matches its temperature. */
    private boolean storePreset(int n) {
        if (link == null || !values.containsKey(Iron.SET_TEMP)) return false;
        int t = shownTarget();
        boolean f = shownF();
        prefs.edit().putInt("preset" + n + (f ? "f" : "c"), t)
                .putInt("preset" + n + (f ? "c" : "f"), Iron.convert(t, f, !f)).apply();
        refresh();
        return true;
    }

    private void namePreset(int n) {
        if (isFinishing()) return;
        EditText input = new EditText(this);
        input.setSingleLine();
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setImeOptions(EditorInfo.IME_ACTION_DONE);
        input.setFilters(new InputFilter[] {new InputFilter.LengthFilter(NAME_LENGTH)});
        input.setHint("Up to " + NAME_LENGTH + " characters");
        input.setText(presetName(n));
        input.selectAll();
        FrameLayout box = new FrameLayout(this);
        box.setPadding(dp(20), dp(8), dp(20), 0);
        box.addView(input);
        Runnable save = () -> {
            prefs.edit().putString("presetName" + n, input.getText().toString().trim()).apply();
            refresh();
        };
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Button label")
                .setMessage(preset(n) + "° is stored. Leave this empty for no label.")
                .setView(box)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", (d, w) -> save.run()).create();
        input.setOnEditorActionListener((v, action, event) -> {
            // Only the keyboard's Done key or a real Enter key saves.
            boolean enter = event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER;
            if (action != EditorInfo.IME_ACTION_DONE && !enter) return false;
            if (dialog.isShowing()) {
                save.run();
                dialog.dismiss();
            }
            return true;
        });
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        dialog.show();
        input.requestFocus();
    }

    private final Runnable resetHint = () -> {
        presetHint.setText(PRESET_HELP);
        presetHint.setTextColor(Neon.DIM);
    };

    private void hint(String text) {
        presetHint.setText(text);
        presetHint.setTextColor(Neon.ORANGE);
        handler.removeCallbacks(resetHint);
        handler.postDelayed(resetHint, 3000);
    }

    /**
     * Tap to select, hold to store the target, hold longer to store and name it. One buzz means the
     * target is stored, and two mean it is time to let go. The label box opens on release.
     */
    private final class PresetHold implements View.OnTouchListener {
        private int n; // Not final, because the timers below refer to it.
        private boolean stored, naming;
        private View view;

        private final Runnable store = () -> {
            stored = storePreset(n);
            if (!stored) return;
            view.getParent().requestDisallowInterceptTouchEvent(true); // A drifting finger must not scroll now.
            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            hint("Stored " + preset(n) + "°. Let go, or keep holding to name it.");
        };
        private final Runnable name = () -> {
            if (!stored) return;
            naming = true;
            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            handler.postDelayed(() -> view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS), 130);
            hint("Let go to name it.");
        };

        PresetHold(int n) { this.n = n; }

        @Override public boolean onTouch(View v, MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    view = v;
                    stored = naming = false;
                    v.setPressed(true);
                    handler.postDelayed(store, STORE_HOLD_MS);
                    handler.postDelayed(name, NAME_HOLD_MS);
                    return true;
                case MotionEvent.ACTION_MOVE:
                    boolean inside = e.getX() >= 0 && e.getY() >= 0 && e.getX() < v.getWidth() && e.getY() < v.getHeight();
                    if (!inside && !stored) stop(v); // Sliding off before anything happened cancels.
                    return true;
                case MotionEvent.ACTION_UP:
                    boolean tap = v.isPressed() && !stored;
                    stop(v);
                    if (naming) namePreset(n);
                    else if (tap) v.performClick();
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    stop(v);
                    return true;
                default:
                    return true;
            }
        }

        private void stop(View v) {
            v.setPressed(false);
            handler.removeCallbacks(store);
            handler.removeCallbacks(name);
        }
    }

    /** Screen readers cannot time a hold, so they get storing and naming as separate actions. */
    private View.AccessibilityDelegate presetActions(int n) {
        return new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View v, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(v, info);
                info.setClassName("android.widget.Button");
                info.addAction(new AccessibilityNodeInfo.AccessibilityAction(
                        AccessibilityNodeInfo.ACTION_LONG_CLICK, "Store the current target"));
                info.addAction(new AccessibilityNodeInfo.AccessibilityAction(
                        R.id.name_preset, "Store the current target and name it"));
            }

            @Override public boolean performAccessibilityAction(View v, int action, Bundle args) {
                if (action != AccessibilityNodeInfo.ACTION_LONG_CLICK && action != R.id.name_preset) {
                    return super.performAccessibilityAction(v, action, args);
                }
                if (!storePreset(n)) return false;
                if (action == R.id.name_preset) namePreset(n);
                else toast("Stored " + preset(n) + "°");
                return true;
            }
        };
    }

    private void bump(int by) {
        if (!values.containsKey(Iron.SET_TEMP)) return;
        int before = target();
        // One degree on screen can round to no change on the iron, so move by its own degree instead.
        if (rawTarget(shownTarget() + by) == before) setRawTarget(before + Integer.signum(by));
        else setTarget(shownTarget() + by);
    }

    private boolean off() {
        return values.containsKey(Iron.SET_TEMP) && Iron.isOff(value(Iron.SET_TEMP), fahrenheit());
    }

    /** The working temperature: the iron's target, or the one to return to while the heat is off. */
    private int target() {
        if (!off()) return value(Iron.SET_TEMP);
        int t = prefs.getInt("return", 0);
        boolean f = fahrenheit(), was = prefs.getBoolean("returnF", false);
        if (t == 0) return rawTarget(preset(1));
        return Iron.convert(t, was, f);
    }

    private void keepTarget(int t) {
        prefs.edit().putInt("return", t).putBoolean("returnF", fahrenheit()).apply();
    }

    private void toggleHeat() {
        if (link == null || last == null || !values.containsKey(Iron.SET_TEMP)) return;
        if (readOnly()) {
            toast("The iron's Bluetooth is set to read-only");
            return;
        }
        switch (Iron.tap(last.mode, off())) {
            case TURN_OFF:
                keepTarget(value(Iron.SET_TEMP));
                sendTarget(Iron.minTemp(fahrenheit()));
                handler.removeCallbacks(checkOff);
                handler.postDelayed(checkOff, 4000);
                break;
            case TURN_ON:
                sendTarget(target());
                break;
            case RESTORE_ONLY:
                sendTarget(target());
                toast("Target restored. Press the front button on the iron to start heating.");
                break;
            case START_ON_IRON:
                toast("Press the front button on the iron to start heating.");
                break;
            case PROFILE:
                toast("A profile is running. Stop it on the iron.");
                break;
        }
    }

    /** Sends a target straight away, without offering to save it. */
    private void sendTarget(int t) {
        handler.removeCallbacks(checkOff);
        Runnable old = unsent.remove(Iron.SET_TEMP);
        if (old != null) handler.removeCallbacks(old);
        values.put(Iron.SET_TEMP, t);
        reached = false;
        gauge.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        link.writeNow(Iron.SET_TEMP, t);
        refresh();
    }

    /** Never leave the user believing the heat is off unless the iron itself has said so. */
    private final Runnable checkOff = () -> {
        if (isFinishing() || confirmedOff()) return;
        new AlertDialog.Builder(this)
                .setTitle("Heater may still be on")
                .setMessage("The iron did not confirm that it switched off. Turn it off on the iron itself.")
                .setPositiveButton("OK", null).show();
    };

    private boolean confirmedOff() { return last != null && Iron.isOff(last.setpoint, fahrenheit()); }

    /** Turns a temperature on screen into one the iron accepts, in its own unit. */
    private int rawTarget(int t) { return limit(Iron.convert(t, shownF(), fahrenheit())); }

    private int limit(int raw) {
        int top = Iron.maxTemp(fahrenheit());
        if (last != null && last.maxC > 0) top = Math.min(top, Iron.toUnit(last.maxC, fahrenheit()));
        return Iron.clamp(raw, Iron.minHeat(fahrenheit()), top);
    }

    private void setTarget(int t) {
        chosenRaw = rawTarget(t);
        // When a limit applied, show the limit and not what was typed.
        chosen = Math.abs(shown(chosenRaw) - t) <= 1 ? t : shown(chosenRaw);
        setRawTarget(chosenRaw);
    }

    private void setRawTarget(int raw) {
        int t = limit(raw);
        if (off()) {
            // Choosing a temperature does not switch the heat back on. Only the gauge does.
            keepTarget(t);
            refresh();
        } else {
            change(Iron.SET_TEMP, t);
        }
    }

    private void typeTarget() {
        if (link == null || readOnly()) return;
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setText(String.valueOf(shownTarget()));
        input.selectAll();
        boolean unit = shownF();
        new AlertDialog.Builder(this)
                .setTitle("Target temperature (" + (unit ? "°F" : "°C") + ")")
                .setView(input)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Set", (d, w) -> {
                    if (unit != shownF()) return;
                    try {
                        setTarget(Integer.parseInt(input.getText().toString()));
                    } catch (NumberFormatException e) {
                        toast("Enter a number");
                    }
                }).show();
    }

    private void step(Iron.Def d, int dir) {
        if (!values.containsKey(d.index)) return;
        int v = value(d.index);
        change(d.index, d.fmt == Iron.Fmt.TEMP
                ? Iron.stepTemp(d, v, dir, fahrenheit(), shownF()) : d.next(v, dir, fahrenheit()));
    }

    /** Shows a change at once, and sends it after a short pause so quick taps become one write. */
    private void change(int index, int v) {
        if (link == null || v == value(index)) return;
        if (readOnly()) {
            toast("The iron's Bluetooth is set to read-only");
            return;
        }
        values.put(index, v);
        if (index == Iron.SET_TEMP) reached = false;
        Runnable old = unsent.remove(index);
        if (old != null) handler.removeCallbacks(old);
        Runnable send = () -> {
            unsent.remove(index);
            if (link != null) link.write(index, v);
        };
        unsent.put(index, send);
        handler.postDelayed(send, SEND_DELAY_MS);
        saveButton.setVisibility(View.VISIBLE);
        refresh();
    }

    private void save() {
        if (off()) {
            toast("Turn the heat back on before saving, or the iron would store the off temperature.");
            return;
        }
        for (Runnable r : unsent.values().toArray(new Runnable[0])) {
            handler.removeCallbacks(r);
            r.run();
        }
        if (link != null) link.save();
    }

    private void refresh() {
        int set = shownTarget();
        unitButton.setText(shownF() ? "°F" : "°C");
        unitButton.setContentDescription("Showing " + (shownF() ? "Fahrenheit" : "Celsius") + ". Tap to switch");
        setLabel.setText("Set " + set + "°");
        setLabel.setTextColor(off() ? Neon.DIM : Neon.WHITE);
        setLabel.setContentDescription("Target " + set + " degrees. Tap to type a number");
        for (int i = 0; i < 3; i++) {
            presets[i].setText(Neon.named(presetName(i), preset(i) + "°"));
            Neon.recolor(presets[i], rawTarget(preset(i)) == target() ? Neon.ORANGE : Neon.DIM);
        }
        for (Runnable r : rows.values()) r.run();
        banner.setText("The iron's Bluetooth is read-only. To make changes here, set Bluetooth to + in the iron's Advanced menu.");
        banner.setVisibility(readOnly() ? View.VISIBLE : View.GONE);
        if (last != null) {
            showGauge();
        }
    }

    private void showGauge() {
        boolean f = shownF(), hot = last.tipC >= 50;
        String mode = last.modeName(), hint = "";
        switch (Iron.tap(last.mode, off())) {
            case TURN_OFF: hint = "Tap to turn off"; break;
            case TURN_ON: hint = "Tap to turn on"; break;
            case RESTORE_ONLY: hint = "Tap to restore " + shownTarget() + "°"; break;
            case START_ON_IRON: hint = "Start it on the iron"; break;
            default: break;
        }
        if (off()) mode = !confirmedOff() ? "SWITCHING OFF" : hot ? "OFF, STILL HOT" : "HEATER OFF";
        gauge.show(Iron.toUnit(last.tipC, f), shownTarget(), Iron.toUnit(last.maxC, f),
                off() ? hot : last.heating(), f, mode, hint);
    }

    // ---------- From the iron ----------

    @Override public void onStatus(String text) {
        if (connected) showPage(false);
        status.setText(text);
    }

    @Override public void onReady(String hardware, String firmware) {
        title.setText(hardware.toUpperCase(Locale.ROOT));
        firmwareLabel.setText(firmware.isEmpty() ? "Firmware unknown" : firmware);
        graph.clear();
        reached = false;
        saveButton.setVisibility(View.GONE);
        buildSettings();
        showPage(true);
        refresh();
        if (device != null) prefs.edit().putString("iron", device.getAddress()).apply();
    }

    @Override public void onLive(Iron.Live l) {
        last = l;
        boolean f = shownF();
        int tip = Iron.toUnit(l.tipC, f), set = shown(value(Iron.SET_TEMP));
        stats[0].setText(String.format(Locale.ROOT, "%.1f W", l.watts));
        stats[1].setText(String.format(Locale.ROOT, "%.1f V", l.volts));
        stats[2].setText(l.sourceName());
        stats[3].setText(Iron.toUnit(Math.round(l.handleC), f) + "°");
        stats[4].setText(String.format(Locale.ROOT, "%.1f Ω", l.ohms));
        int still = (int) Math.max(0, l.uptime - l.lastMove);
        stats[5].setText(still < 60 ? still + " s" : still / 60 + " min");
        graph.add(tip, set, Iron.toUnit(l.maxC, f));
        showGauge();
        if (l.mode == 1 && !off() && !reached && Math.abs(tip - set) <= 5) {
            reached = true;
            gauge.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        } else if (l.mode != 1) {
            reached = false;
        }
    }

    @Override public void onSetting(int index, int v) {
        if (unsent.containsKey(index)) return;
        Integer old = values.put(index, v);
        if (old != null && old == v) return;
        if (index == Iron.UNIT_F && old != null) {
            // The iron switched between C and F. Drop unsent temperatures: they are in the old unit.
            for (int t : new int[] {Iron.SET_TEMP, Iron.SLEEP_TEMP, Iron.BOOST_TEMP}) {
                Runnable r = unsent.remove(t);
                if (r != null) handler.removeCallbacks(r);
                if (link != null) link.read(t);
            }
            graph.clear();
        }
        if (connected) refresh();
    }

    @Override public void onWriteFailed(int index) {
        toast(index == Iron.SAVE ? "The iron did not save" : "The iron refused that change");
    }

    @Override public void onSaved() {
        saveButton.setVisibility(View.GONE);
        toast("Saved to iron");
    }

    @Override public void onClosed(String reason) { disconnect(reason); }

    // ---------- Connecting ----------

    private void drop() {
        stopScan();
        for (Runnable r : unsent.values()) handler.removeCallbacks(r);
        unsent.clear();
        if (link != null) link.close();
        link = null;
        last = null;
        values.clear();
    }

    private void disconnect(String reason) {
        drop();
        demo = false;
        resume = false;
        status.setText(reason.isEmpty() ? "Plug in your iron, then tap Find my iron." : reason);
        scanButton.setText("Find my iron");
        devices.removeAllViews();
        showPage(false);
    }

    private void startDemo() {
        drop();
        demo = true;
        device = null;
        link = new DemoLink(this);
    }

    private void connect(BluetoothDevice d) {
        drop();
        demo = false;
        device = d;
        devices.removeAllViews();
        scanButton.setText("Cancel");
        link = new BleLink(this, d, this);
    }

    private BluetoothAdapter adapter() {
        BluetoothManager m = getSystemService(BluetoothManager.class);
        return m == null ? null : m.getAdapter();
    }

    private String[] permissions() {
        return Build.VERSION.SDK_INT >= 31
                ? new String[] {Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT}
                : new String[] {Manifest.permission.ACCESS_FINE_LOCATION};
    }

    private boolean allowed() {
        for (String p : permissions()) {
            if (checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) return false;
        }
        return true;
    }

    /** True when scanning can start. Otherwise asks for whatever is missing. */
    private boolean ready() {
        if (adapter() == null) {
            status.setText("This phone has no Bluetooth. You can still try the demo.");
            return false;
        }
        if (!allowed()) {
            requestPermissions(permissions(), ASK_PERMISSION);
            return false;
        }
        if (!adapter().isEnabled()) {
            startActivityForResult(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE), ASK_BLUETOOTH);
            return false;
        }
        LocationManager lm = getSystemService(LocationManager.class);
        if (Build.VERSION.SDK_INT >= 28 && Build.VERSION.SDK_INT < 31 && lm != null && !lm.isLocationEnabled()) {
            status.setText("Turn on Location. This version of Android needs it to find Bluetooth devices.");
            return false;
        }
        return true;
    }

    private void startScan() {
        if (!ready()) return;
        stopScan();
        found.clear();
        devices.removeAllViews();
        scanner = adapter().getBluetoothLeScanner();
        if (scanner == null) return;
        status.setText("Searching…");
        scanButton.setText("Search again");
        scanner.startScan(null, new ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), scan);
        handler.postDelayed(scanEnd, SCAN_MS);
    }

    private final Runnable scanEnd = () -> {
        stopScan();
        if (found.isEmpty()) {
            status.setText("No iron found. Check that your iron has Bluetooth and is plugged in, that Bluetooth is on in its Advanced menu, "
                    + "and that no other app is connected to it.");
        }
    };

    private void stopScan() {
        handler.removeCallbacks(scanEnd);
        if (scanner != null && allowed() && adapter() != null && adapter().isEnabled()) scanner.stopScan(scan);
        scanner = null;
    }

    private final ScanCallback scan = new ScanCallback() {
        @Override public void onScanResult(int type, ScanResult r) {
            if (scanner == null || r.getScanRecord() == null) return;
            List<ParcelUuid> ids = r.getScanRecord().getServiceUuids();
            String name = r.getScanRecord().getDeviceName();
            boolean iron = ids != null && ids.contains(new ParcelUuid(Iron.SVC_BULK));
            BluetoothDevice d = r.getDevice();
            if (!iron || found.put(d.getAddress(), d) != null) return;
            status.setText("Tap your iron to connect.");
            devices.addView(Neon.button(MainActivity.this, name == null ? d.getAddress() : name,
                    Neon.ORANGE, v -> connect(d)), wide(dp(8)));
        }

        @Override public void onScanFailed(int error) {
            stopScan();
            status.setText("The search could not start (error " + error + "). Turn Bluetooth off and on, then try again.");
        }
    };

    @Override public void onRequestPermissionsResult(int code, String[] names, int[] results) {
        if (code != ASK_PERMISSION) return;
        if (allowed()) {
            startScan();
        } else {
            status.setText("The app needs this permission to find your iron.");
            if (!shouldShowRequestPermissionRationale(permissions()[0])) {
                new AlertDialog.Builder(this)
                        .setMessage("Allow the permission in Android's settings to find your iron.")
                        .setNegativeButton("Not now", null)
                        .setPositiveButton("Open settings", (d, w) -> startActivity(new Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", getPackageName(), null)))).show();
            }
        }
    }

    @Override protected void onActivityResult(int code, int result, Intent data) {
        if (code == ASK_BLUETOOTH && result == RESULT_OK) startScan();
    }

    @Override protected void onStart() {
        super.onStart();
        if (link != null) return;
        String address = prefs.getString("iron", null);
        BluetoothAdapter a = adapter();
        if (resume && address != null && allowed() && a != null && a.isEnabled()) {
            connect(a.getRemoteDevice(address));
        } else {
            status.setText("Plug in your iron, then tap Find my iron.");
        }
        resume = false;
    }

    @Override protected void onStop() {
        super.onStop();
        // Free the iron while the app is in the background, and return to it afterwards.
        if (link != null && !demo) {
            for (Runnable r : unsent.values().toArray(new Runnable[0])) r.run();
            drop();
            resume = true;
            showPage(false);
        }
    }

    @Override protected void onDestroy() {
        drop();
        super.onDestroy();
    }

    private void openSource() {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/gcurtis79/Grid-Iron")));
        } catch (ActivityNotFoundException e) {
            toast("No web browser found");
        }
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }
}

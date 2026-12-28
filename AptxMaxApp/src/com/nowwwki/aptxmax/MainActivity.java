package com.nowwwki.aptxmax;

import android.app.Activity;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.ServiceConnection;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;
import android.text.Spannable;
import android.text.SpannableStringBuilder;
import android.text.style.ForegroundColorSpan;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import rikka.shizuku.Shizuku;

public final class MainActivity extends Activity {
    private static final int REQUEST_SHIZUKU = 991;
    private static final String DESCRIPTOR = "com.nowwwki.aptxmax.AptxUserService";
    private static final int TRANSACTION_APPLY_MAX = IBinder.FIRST_CALL_TRANSACTION;
    private static final int TRANSACTION_CHECK_STATUS = IBinder.FIRST_CALL_TRANSACTION + 1;
    private static final int TRANSACTION_SET_AUTO = IBinder.FIRST_CALL_TRANSACTION + 2;
    private static final String PREFS = "aptx";
    private static final String PREF_AUTO = "auto_apply";

    private TextView stateView;
    private TextView logView;
    private Button actionButton;
    private Button checkButton;
    private Button clearButton;
    private Switch autoSwitch;
    private SharedPreferences prefs;

    private final BroadcastReceiver btReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            updateState();
            maybeAutoConnect();
        }
    };

    private IBinder userService;
    private Shizuku.UserServiceArgs serviceArgs;
    private int pendingTransaction;
    private boolean didAutoCheck;
    private boolean pendingAutoArm;

    private final Shizuku.OnBinderReceivedListener binderReceivedListener =
            new Shizuku.OnBinderReceivedListener() {
                @Override
                public void onBinderReceived() {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            updateState();
                        }
                    });
                }
            };

    private final Shizuku.OnRequestPermissionResultListener permissionResultListener =
            new Shizuku.OnRequestPermissionResultListener() {
                @Override
                public void onRequestPermissionResult(int requestCode, int grantResult) {
                    if (requestCode != REQUEST_SHIZUKU) {
                        return;
                    }
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            updateState();
                            if (grantResult == PackageManager.PERMISSION_GRANTED) {
                                appendLog(getString(R.string.perm_granted));
                                if (pendingAutoArm) {
                                    pendingAutoArm = false;
                                    ensureReady(TRANSACTION_SET_AUTO);
                                }
                            } else {
                                appendLog(getString(R.string.perm_denied));
                            }
                        }
                    });
                }
            };

    private final ServiceConnection connection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder service) {
            userService = service;
            final int transaction = pendingTransaction;
            pendingTransaction = 0;
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    setBusy(false);
                    appendLog(getString(R.string.svc_connected));
                    updateState();
                    sendSetAuto(prefs.getBoolean(PREF_AUTO, false));
                    if (transaction != 0 && transaction != TRANSACTION_SET_AUTO) {
                        runRemote(transaction);
                    }
                }
            });
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            userService = null;
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    appendLog(getString(R.string.svc_disconnected));
                    updateState();
                }
            });
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        buildUi();

        Shizuku.addBinderReceivedListenerSticky(binderReceivedListener);
        Shizuku.addRequestPermissionResultListener(permissionResultListener);
        registerReceiver(btReceiver,
                new IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED),
                Context.RECEIVER_NOT_EXPORTED);
        updateState();
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateState();
        maybeAutoConnect();
    }

    // Connect the shell service as soon as it makes sense: Shizuku ready and
    // Bluetooth on. Nothing is started while Bluetooth is off (lean).
    private void maybeAutoConnect() {
        if (userService != null && userService.isBinderAlive()) {
            return;
        }
        if (!isShizukuRunning() || !hasShizukuPermission() || !isBluetoothOn()) {
            return;
        }
        if (!didAutoCheck) {
            didAutoCheck = true;
            // First time: bind and show the current codec.
            ensureReady(TRANSACTION_CHECK_STATUS);
        } else {
            // Already shown once: just (re)bind silently; the dot turns green.
            bindUserService(0);
        }
    }

    @Override
    protected void onDestroy() {
        Shizuku.removeBinderReceivedListener(binderReceivedListener);
        Shizuku.removeRequestPermissionResultListener(permissionResultListener);
        try {
            unregisterReceiver(btReceiver);
        } catch (Throwable ignored) {
        }
        super.onDestroy();
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(20), dp(20), dp(20));
        root.setBackgroundColor(getColor(R.color.bg_root));

        TextView title = new TextView(this);
        title.setText(getString(R.string.app_name));
        title.setTextSize(28);
        title.setTextColor(getColor(R.color.text_title));
        title.setGravity(Gravity.START);
        title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        root.addView(title, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        stateView = new TextView(this);
        stateView.setTextSize(15);
        stateView.setTextColor(getColor(R.color.text_secondary));
        stateView.setPadding(0, dp(10), 0, dp(16));
        root.addView(stateView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        actionButton = new Button(this);
        actionButton.setText(getString(R.string.btn_enable_best));
        actionButton.setAllCaps(false);
        actionButton.setTextSize(17);
        actionButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                if (!ensureReady(TRANSACTION_APPLY_MAX)) {
                    return;
                }
                runRemote(TRANSACTION_APPLY_MAX);
            }
        });
        root.addView(actionButton, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(54)));

        checkButton = new Button(this);
        checkButton.setText(getString(R.string.btn_check));
        checkButton.setAllCaps(false);
        checkButton.setTextSize(16);
        checkButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                if (!ensureReady(TRANSACTION_CHECK_STATUS)) {
                    return;
                }
                runRemote(TRANSACTION_CHECK_STATUS);
            }
        });
        LinearLayout.LayoutParams checkParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(50));
        checkParams.topMargin = dp(10);
        root.addView(checkButton, checkParams);

        autoSwitch = new Switch(this);
        autoSwitch.setText(getString(R.string.auto_apply));
        autoSwitch.setTextSize(15);
        autoSwitch.setTextColor(getColor(R.color.text_secondary));
        autoSwitch.setChecked(prefs.getBoolean(PREF_AUTO, false));
        autoSwitch.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton button, boolean checked) {
                onAutoToggle(checked);
            }
        });
        LinearLayout.LayoutParams autoParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        autoParams.topMargin = dp(14);
        root.addView(autoSwitch, autoParams);

        clearButton = new Button(this);
        clearButton.setText(getString(R.string.btn_clear_log));
        clearButton.setAllCaps(false);
        clearButton.setTextSize(14);
        clearButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                logView.setText(getString(R.string.log_intro));
            }
        });
        LinearLayout.LayoutParams clearParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(46));
        clearParams.topMargin = dp(14);
        root.addView(clearButton, clearParams);

        logView = new TextView(this);
        logView.setTextSize(13);
        logView.setTextColor(getColor(R.color.text_log));
        logView.setPadding(dp(12), dp(12), dp(12), dp(12));
        logView.setText(getString(R.string.log_intro));
        logView.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View view) {
                copyLog();
                return true;
            }
        });

        ScrollView scrollView = new ScrollView(this);
        GradientDrawable logBg = new GradientDrawable();
        logBg.setColor(getColor(R.color.bg_card));
        logBg.setCornerRadius(dp(16));
        scrollView.setBackground(logBg);
        scrollView.setClipToOutline(true);
        scrollView.addView(logView);
        LinearLayout.LayoutParams logParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        logParams.topMargin = dp(16);
        root.addView(scrollView, logParams);

        setContentView(root);
    }

    private void onAutoToggle(boolean enabled) {
        prefs.edit().putBoolean(PREF_AUTO, enabled).apply();
        if (userService != null && userService.isBinderAlive()) {
            sendSetAuto(enabled);
            return;
        }
        if (enabled) {
            if (!isShizukuRunning()) {
                appendLog(getString(R.string.shizuku_not_running));
                openShizukuManager();
                return;
            }
            if (!hasShizukuPermission()) {
                pendingAutoArm = true;
                appendLog(getString(R.string.requesting_permission));
                Shizuku.requestPermission(REQUEST_SHIZUKU);
                return;
            }
            ensureReady(TRANSACTION_SET_AUTO);
        }
    }

    private void sendSetAuto(final boolean enabled) {
        if (userService == null || !userService.isBinderAlive()) {
            return;
        }
        new Thread(new Runnable() {
            @Override
            public void run() {
                Parcel data = Parcel.obtain();
                Parcel reply = Parcel.obtain();
                try {
                    data.writeInterfaceToken(DESCRIPTOR);
                    data.writeInt(enabled ? 1 : 0);
                    userService.transact(TRANSACTION_SET_AUTO, data, reply, 0);
                    reply.readException();
                    reply.readString();
                } catch (Throwable ignored) {
                } finally {
                    reply.recycle();
                    data.recycle();
                }
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        appendLog(getString(enabled ? R.string.auto_on : R.string.auto_off));
                    }
                });
            }
        }, "aptx-max-auto").start();
    }

    private void copyLog() {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm == null) {
            return;
        }
        cm.setPrimaryClip(ClipData.newPlainText("aptX Max", logView.getText().toString()));
        // Android 13+ shows its own clipboard confirmation, so no extra toast here.
    }

    private boolean ensureReady(int transaction) {
        if ((transaction == TRANSACTION_APPLY_MAX || transaction == TRANSACTION_CHECK_STATUS)
                && !isBluetoothOn()) {
            appendLog(getString(R.string.err_bt_off));
            updateState();
            return false;
        }
        if (!isShizukuRunning()) {
            appendLog(getString(R.string.shizuku_not_running));
            openShizukuManager();
            updateState();
            return false;
        }
        if (!hasShizukuPermission()) {
            appendLog(getString(R.string.requesting_permission));
            Shizuku.requestPermission(REQUEST_SHIZUKU);
            return false;
        }
        if (userService == null || !userService.isBinderAlive()) {
            bindUserService(transaction);
            return false;
        }
        return true;
    }

    private void bindUserService(int transaction) {
        pendingTransaction = transaction;
        setBusy(true);
        appendLog(getString(R.string.connecting_service));
        serviceArgs = new Shizuku.UserServiceArgs(
                new ComponentName(getPackageName(), AptxUserService.class.getName()))
                .daemon(true)
                .debuggable(false)
                .processNameSuffix("aptx")
                .tag("aptx-max")
                .version(8);
        Shizuku.bindUserService(serviceArgs, connection);
    }

    private void runRemote(final int transaction) {
        if (userService == null || !userService.isBinderAlive()) {
            bindUserService(transaction);
            return;
        }
        setBusy(true);
        appendLog(transaction == TRANSACTION_APPLY_MAX
                ? getString(R.string.applying_best)
                : getString(R.string.reading_current));
        new Thread(new Runnable() {
            @Override
            public void run() {
                final String result;
                try {
                    result = transact(transaction);
                } catch (Throwable throwable) {
                    final String message = throwable.toString();
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            setBusy(false);
                            appendLog(message);
                        }
                    });
                    return;
                }
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        setBusy(false);
                        appendLog(result);
                        updateState();
                    }
                });
            }
        }, "aptx-max-call").start();
    }

    private String transact(int transaction) throws RemoteException {
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(DESCRIPTOR);
            userService.transact(transaction, data, reply, 0);
            reply.readException();
            return reply.readString();
        } finally {
            reply.recycle();
            data.recycle();
        }
    }

    private void updateState() {
        boolean shizukuRunning = isShizukuRunning();
        boolean shizukuPerm = shizukuRunning && hasShizukuPermission();
        boolean shellUp = userService != null && userService.isBinderAlive();
        boolean btOn = isBluetoothOn();

        SpannableStringBuilder status = new SpannableStringBuilder();
        appendDot(status, shizukuPerm, "Shizuku");
        status.append("    ");
        appendDot(status, shellUp, "Shell");
        status.append("    ");
        appendDot(status, btOn, "Bluetooth");
        stateView.setText(status);

        if (!shizukuRunning) {
            actionButton.setText(getString(R.string.btn_start_shizuku));
        } else if (!shizukuPerm) {
            actionButton.setText(getString(R.string.btn_grant));
        } else {
            actionButton.setText(getString(R.string.btn_enable_best));
        }
    }

    private boolean isBluetoothOn() {
        try {
            BluetoothManager manager = (BluetoothManager) getSystemService(Context.BLUETOOTH_SERVICE);
            BluetoothAdapter adapter = manager != null ? manager.getAdapter() : null;
            return adapter != null && adapter.isEnabled();
        } catch (Throwable ignored) {
            return false;
        }
    }

    private void appendDot(SpannableStringBuilder builder, boolean ok, String label) {
        int start = builder.length();
        builder.append("\u25CF");
        int color = getColor(ok ? R.color.status_ok : R.color.status_bad);
        builder.setSpan(new ForegroundColorSpan(color), start, builder.length(),
                Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        builder.append(" ").append(label);
    }

    private boolean isShizukuRunning() {
        try {
            return Shizuku.pingBinder();
        } catch (Throwable ignored) {
            return false;
        }
    }

    private boolean hasShizukuPermission() {
        try {
            return Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private void openShizukuManager() {
        Intent intent = getPackageManager().getLaunchIntentForPackage("moe.shizuku.privileged.api");
        if (intent == null) {
            appendLog(getString(R.string.shizuku_not_installed));
            return;
        }
        appendLog(getString(R.string.opening_shizuku));
        startActivity(intent);
    }

    private void setBusy(boolean busy) {
        actionButton.setEnabled(!busy);
        checkButton.setEnabled(!busy);
    }

    private void appendLog(String message) {
        logView.append("\n" + message + "\n");
        final ScrollView parent = (ScrollView) logView.getParent();
        parent.post(new Runnable() {
            @Override
            public void run() {
                parent.fullScroll(View.FOCUS_DOWN);
            }
        });
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }
}

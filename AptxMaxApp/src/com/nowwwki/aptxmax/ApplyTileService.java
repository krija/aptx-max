package com.nowwwki.aptxmax;

import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.IBinder;
import android.os.Parcel;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

import rikka.shizuku.Shizuku;

public final class ApplyTileService extends TileService {
    private static final String DESCRIPTOR = "com.nowwwki.aptxmax.AptxUserService";
    private static final int TRANSACTION_APPLY_MAX = IBinder.FIRST_CALL_TRANSACTION;

    private IBinder userService;
    private boolean pendingApply;
    private boolean binding;

    @Override
    public void onStartListening() {
        super.onStartListening();
        Tile tile = getQsTile();
        if (tile != null) {
            tile.setState(Tile.STATE_ACTIVE);
            tile.setLabel(getString(R.string.tile_label));
            tile.updateTile();
        }
        // Pre-bind while the panel is open, so a click applies almost instantly.
        if (ready() && !serviceAlive() && !binding) {
            pendingApply = false;
            bind();
        }
    }

    private final ServiceConnection connection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder service) {
            binding = false;
            userService = service;
            if (pendingApply) {
                pendingApply = false;
                applyAsync();
            }
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            binding = false;
            userService = null;
        }
    };

    @Override
    public void onClick() {
        super.onClick();
        if (!ready()) {
            openApp();
            return;
        }
        if (!isBluetoothOn()) {
            updateSubtitle(getString(R.string.tile_bt_off));
            return;
        }
        showBusy();
        if (serviceAlive()) {
            applyAsync();
            return;
        }
        pendingApply = true;
        if (!binding) {
            bind();
        }
    }

    private void bind() {
        try {
            Shizuku.UserServiceArgs args = new Shizuku.UserServiceArgs(
                    new ComponentName(getPackageName(), AptxUserService.class.getName()))
                    .daemon(true)
                    .debuggable(false)
                    .processNameSuffix("aptx")
                    .tag("aptx-max")
                    .version(8);
            binding = true;
            Shizuku.bindUserService(args, connection);
        } catch (Throwable throwable) {
            binding = false;
            updateSubtitle(throwable.toString());
        }
    }

    private void applyAsync() {
        final IBinder service = userService;
        if (service == null) {
            return;
        }
        new Thread(new Runnable() {
            @Override
            public void run() {
                String result;
                Parcel data = Parcel.obtain();
                Parcel reply = Parcel.obtain();
                try {
                    data.writeInterfaceToken(DESCRIPTOR);
                    service.transact(TRANSACTION_APPLY_MAX, data, reply, 0);
                    reply.readException();
                    result = reply.readString();
                } catch (Throwable throwable) {
                    result = throwable.toString();
                } finally {
                    reply.recycle();
                    data.recycle();
                }
                updateSubtitle(compact(lastLine(result)));
            }
        }, "aptx-tile").start();
    }

    private String lastLine(String text) {
        if (text == null || text.isEmpty()) {
            return getString(R.string.tile_applied);
        }
        String[] parts = text.split("\n");
        for (int i = parts.length - 1; i >= 0; i--) {
            String line = parts[i].trim();
            if (!line.isEmpty()) {
                return line;
            }
        }
        return getString(R.string.tile_applied);
    }

    // Shortens "Teraz: aptX / 44.1 kHz / 16-bit / stereo" to "aptX · 44.1k/16"
    // so the whole codec fits in the tile subtitle. Locale-independent: the
    // " / ", " kHz" and "-bit" tokens are literals in the service output.
    private String compact(String line) {
        if (line == null) {
            return getString(R.string.tile_applied);
        }
        String s = line;
        int colon = s.indexOf(": ");
        if (colon >= 0) {
            s = s.substring(colon + 2);
        }
        String[] p = s.split(" / ");
        if (p.length < 3) {
            return line; // not a codec line (error / fallback) — leave untouched
        }
        String codec = p[0].trim();
        if (codec.isEmpty()) {
            return line;
        }
        String rate = p[1].trim();
        int khz = rate.indexOf(" kHz");
        if (khz > 0) {
            rate = rate.substring(0, khz).trim() + "k";
        }
        String bits = p[2].trim();
        int dash = bits.indexOf("-bit");
        bits = dash > 0 ? bits.substring(0, dash).trim() : "";
        return bits.isEmpty() ? codec + " · " + rate : codec + " · " + rate + "/" + bits;
    }

    private void showBusy() {
        Tile tile = getQsTile();
        if (tile != null) {
            tile.setState(Tile.STATE_ACTIVE);
            tile.setLabel(getString(R.string.tile_label));
            tile.setSubtitle(getString(R.string.tile_applying));
            tile.updateTile();
        }
    }

    private void updateSubtitle(final String text) {
        new Handler(getMainLooper()).post(new Runnable() {
            @Override
            public void run() {
                Tile tile = getQsTile();
                if (tile != null) {
                    tile.setState(Tile.STATE_ACTIVE);
                    tile.setSubtitle(text);
                    tile.updateTile();
                }
            }
        });
    }

    private void openApp() {
        Intent intent = getPackageManager().getLaunchIntentForPackage(getPackageName());
        if (intent == null) {
            return;
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent pending = PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE);
        startActivityAndCollapse(pending);
    }

    private boolean ready() {
        return pingShizuku() && hasPermission();
    }

    private boolean isBluetoothOn() {
        try {
            android.bluetooth.BluetoothManager manager =
                    (android.bluetooth.BluetoothManager) getSystemService(BLUETOOTH_SERVICE);
            android.bluetooth.BluetoothAdapter adapter = manager != null ? manager.getAdapter() : null;
            return adapter != null && adapter.isEnabled();
        } catch (Throwable ignored) {
            return false;
        }
    }

    private boolean serviceAlive() {
        return userService != null && userService.isBinderAlive();
    }

    private boolean pingShizuku() {
        try {
            return Shizuku.pingBinder();
        } catch (Throwable ignored) {
            return false;
        }
    }

    private boolean hasPermission() {
        try {
            return Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable ignored) {
            return false;
        }
    }
}

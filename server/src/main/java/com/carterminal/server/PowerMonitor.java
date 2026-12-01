package com.carterminal.server;

import android.content.*;
import android.os.*;

public final class PowerMonitor implements AutoCloseable {
    public interface Listener {
        void onBattery(boolean powered, int percent, float temperature);
        void onAccChanged(boolean active);
    }
    private final Context context;
    private final Listener listener;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final long delay;
    private boolean registered, active, initialized, pending;
    private final Runnable sleep = () -> { pending = false; change(false); };
    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            if (Intent.ACTION_BATTERY_CHANGED.equals(i.getAction())) read(i);
        }
    };
    public PowerMonitor(Context context, int delaySeconds, Listener listener) {
        this.context = context.getApplicationContext();
        this.listener = listener;
        this.delay = Math.max(10, Math.min(300, delaySeconds)) * 1000L;
    }
    public void start() {
        if (registered) return;
        registered = true;
        IntentFilter filter = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
        Intent initial = context.registerReceiver(receiver, filter);
        if (initial != null) read(initial);
    }
    private void read(Intent i) {
        if (!registered) return;
        boolean powered = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
        int level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
        int percent = level >= 0 && scale > 0 ? Math.round(level * 100f / scale) : -1;
        float temperature = i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Integer.MIN_VALUE) / 10f;
        listener.onBattery(powered, percent, temperature);
        if (!initialized) {
            initialized = true;
            active = powered;
            listener.onAccChanged(active);
        }
        if (powered) {
            handler.removeCallbacks(sleep);
            pending = false;
            change(true);
        } else if (active && !pending) {
            pending = true;
            handler.postDelayed(sleep, delay);
        }
    }
    private void change(boolean next) {
        if (!registered || active == next) return;
        active = next;
        listener.onAccChanged(next);
    }
    @Override public void close() {
        handler.removeCallbacks(sleep);
        if (registered) {
            registered = false;
            context.unregisterReceiver(receiver);
        }
        initialized = false;
        pending = false;
    }
}

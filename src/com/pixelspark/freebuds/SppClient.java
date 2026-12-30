package com.pixelspark.freebuds;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Method;
import java.util.List;
import java.util.UUID;

/**
 * RFCOMM SPP connection to the earbuds (Huawei SPP, service port 1).
 *
 * State machine (ConnState) is the single source of truth; every
 * transition is logged in Persian and reported via onStateChanged -
 * including manual disconnects, which the previous version silently
 * swallowed (UI kept showing "connected" / disconnect looked broken).
 * disconnect() closes streams AND socket (socket.close() alone does not
 * interrupt a blocked read() on some devices) and a watchdog forces
 * IDLE if the reader thread does not exit.
 */
public final class SppClient {
    public static final UUID SPP_UUID =
            UUID.fromString("00001101-0000-1000-8000-00805f9b34fb");

    private static final int CMD_DIAGNOSTIC = 0x0a0d;
    private static final long ATTEMPT_TIMEOUT_MS = 6000;
    private static final long DISCONNECT_WATCHDOG_MS = 1500;

    public interface Listener {
        void onStateChanged(ConnState state, String reason);
        void onFrame(Protocol.Frame frame);
        void onLog(String line);
    }

    private interface SocketFactory {
        BluetoothSocket create() throws Exception;
    }

    private final Listener listener;
    private final Object lock = new Object();
    private ConnState state = ConnState.IDLE;
    private BluetoothSocket socket;
    private BluetoothSocket pendingSocket;
    private InputStream in;
    private OutputStream out;
    private int generation;
    private int diagCount;
    private volatile long lastRxAt;

    public SppClient(Listener listener) {
        this.listener = listener;
    }

    public ConnState getState() {
        synchronized (lock) { return state; }
    }

    public boolean isConnected() { return getState() == ConnState.CONNECTED; }
    public boolean isConnecting() { return getState() == ConnState.CONNECTING; }
    public long lastRxAt() { return lastRxAt; }

    /** Transition + log + notify. Returns false if transition is illegal. */
    private boolean transition(ConnState next, String reason) {
        synchronized (lock) {
            if (!state.canGoTo(next)) {
                listener.onLog("گذار وضعیت نامعتبر رد شد: " + state + " ← " + next
                        + " (" + reason + ")");
                return false;
            }
            ConnState prev = state;
            state = next;
            listener.onLog("وضعیت اتصال: " + prev.labelFa() + " ← " + next.labelFa()
                    + " (" + reason + ")");
        }
        listener.onStateChanged(next, reason);
        return true;
    }

    @SuppressLint("MissingPermission")
    public boolean connect(final BluetoothDevice device) {
        // Defensive gate (also checked in the UI): never open an SPP
        // socket to a device that is not bonded with this phone.
        if (device == null
                || device.getBondState() != BluetoothDevice.BOND_BONDED) {
            listener.onLog("اتصال رد شد؛ دستگاه Pair (Bond) نشده است");
            return false;
        }
        final int gen;
        synchronized (lock) {
            if (state != ConnState.IDLE) {
                listener.onLog("درخواست اتصال رد شد؛ وضعیت فعلی: " + state.labelFa());
                return false;
            }
            gen = ++generation;
            diagCount = 0;
        }
        if (!transition(ConnState.CONNECTING, "شروع اتصال به " + device.getAddress())) {
            return false;
        }
        new Thread(new Runnable() {
            @Override public void run() { runConnect(device, gen); }
        }, "spp-client").start();
        return true;
    }

    /**
     * Manual or forced disconnect. Always ends in IDLE with a callback,
     * even if the reader thread is stuck in read().
     */
    public void disconnect(final String reason) {
        final int gen;
        synchronized (lock) {
            if (state == ConnState.IDLE || state == ConnState.DISCONNECTING) {
                listener.onLog("درخواست قطع اتصال نادیده گرفته شد؛ وضعیت: "
                        + state.labelFa());
                return;
            }
            gen = ++generation; // invalidate reader/connect threads
        }
        transition(ConnState.DISCONNECTING, reason);
        closeAll();
        // Watchdog: if reader thread does not exit, force IDLE anyway.
        new Thread(new Runnable() {
            @Override public void run() {
                try { Thread.sleep(DISCONNECT_WATCHDOG_MS); }
                catch (InterruptedException ignored) {}
                synchronized (lock) {
                    if (gen != generation) return;
                }
                if (getState() == ConnState.DISCONNECTING) {
                    listener.onLog("نخ خواننده به‌موقع بسته نشد؛ وضعیت به‌زور قطع شد");
                    finishToIdle("قطع اجباری: " + reason);
                }
            }
        }, "spp-disconnect-watchdog").start();
    }

    private void finishToIdle(String reason) {
        synchronized (lock) {
            socket = null; pendingSocket = null; in = null; out = null;
            if (diagCount > 1) {
                listener.onLog("مجموع بسته‌های تشخیصی 0a0d نادیده‌گرفته‌شده: " + diagCount);
                diagCount = 0;
            }
        }
        transition(ConnState.IDLE, reason);
    }

    private void closeAll() {
        InputStream i; OutputStream o;
        BluetoothSocket s, p;
        synchronized (lock) {
            i = in; o = out; s = socket; p = pendingSocket;
        }
        // Close streams first: unblocks read() where socket.close() doesn't.
        if (i != null) try { i.close(); } catch (IOException ignored) {}
        if (o != null) try { o.close(); } catch (IOException ignored) {}
        closeQuietly(p);
        closeQuietly(s);
    }

    @SuppressLint("MissingPermission")
    private void runConnect(BluetoothDevice device, int gen) {
        BluetoothSocket s = null;
        boolean wasConnected = false;
        try {
            BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
            if (adapter != null && adapter.isDiscovering()) {
                adapter.cancelDiscovery();
                listener.onLog("جست‌وجوی بلوتوث متوقف شد تا اتصال سریع‌تر شود");
            }
            // Secure (authenticated/encrypted) sockets are tried first;
            // insecure ones remain only as a fallback for models such
            // as the SE 2 that may refuse the secure channel. The log
            // records which method actually connected.
            String[] names = {
                    "کانال ۱ (امن)", "کانال ۱ (بدون رمزنگاری)",
                    "کانال ۱۶ (امن)", "کانال ۱۶ (بدون رمزنگاری)",
                    "SPP استاندارد (امن)", "SPP بدون رمزنگاری",
            };
            SocketFactory[] factories = new SocketFactory[]{
                    new SocketFactory() {
                        @Override public BluetoothSocket create() throws Exception {
                            Method m = device.getClass()
                                    .getMethod("createRfcommSocket", int.class);
                            return (BluetoothSocket) m.invoke(device, 1);
                        }
                    },
                    new SocketFactory() {
                        @Override public BluetoothSocket create() throws Exception {
                            Method m = device.getClass()
                                    .getMethod("createInsecureRfcommSocket", int.class);
                            return (BluetoothSocket) m.invoke(device, 1);
                        }
                    },
                    new SocketFactory() {
                        @Override public BluetoothSocket create() throws Exception {
                            Method m = device.getClass()
                                    .getMethod("createRfcommSocket", int.class);
                            return (BluetoothSocket) m.invoke(device, 16);
                        }
                    },
                    new SocketFactory() {
                        @Override public BluetoothSocket create() throws Exception {
                            Method m = device.getClass()
                                    .getMethod("createInsecureRfcommSocket", int.class);
                            return (BluetoothSocket) m.invoke(device, 16);
                        }
                    },
                    new SocketFactory() {
                        @Override public BluetoothSocket create() throws Exception {
                            return device.createRfcommSocketToServiceRecord(SPP_UUID);
                        }
                    },
                    new SocketFactory() {
                        @Override public BluetoothSocket create() throws Exception {
                            return device.createInsecureRfcommSocketToServiceRecord(SPP_UUID);
                        }
                    },
            };

            Exception lastError = null;
            for (int i = 0; i < factories.length; i++) {
                if (gen != generation) { listener.onLog("اتصال لغو شد"); return; }
                listener.onLog("تلاش اتصال " + (i + 1) + " از " + factories.length
                        + ": " + names[i]);
                try {
                    s = factories[i].create();
                    synchronized (lock) { pendingSocket = s; }
                    connectWithTimeout(s, ATTEMPT_TIMEOUT_MS);
                    synchronized (lock) { pendingSocket = null; }
                    lastError = null;
                    listener.onLog("اتصال با روش «" + names[i] + "» برقرار شد");
                    break;
                } catch (Exception e) {
                    lastError = e;
                    listener.onLog("تلاش «" + names[i] + "» ناموفق: " + brief(e));
                    closeQuietly(s);
                    s = null;
                    synchronized (lock) { pendingSocket = null; }
                }
            }
            if (gen != generation) { closeQuietly(s); return; }
            if (s == null) {
                finishToIdle("اتصال برقرار نشد: "
                        + (lastError == null ? "نامشخص" : brief(lastError)));
                return;
            }

            InputStream input = s.getInputStream();
            OutputStream output = s.getOutputStream();
            synchronized (lock) {
                if (gen != generation) { closeQuietly(s); return; }
                socket = s; in = input; out = output;
            }
            lastRxAt = System.currentTimeMillis();
            wasConnected = true;
            transition(ConnState.CONNECTED, "سوکت SPP باز شد");

            Protocol.Parser parser = new Protocol.Parser();
            byte[] buf = new byte[1024];
            while (gen == generation) {
                int n = input.read(buf);
                if (n < 0) {
                    listener.onLog("خواندن از سوکت تمام شد (EOF)");
                    break;
                }
                lastRxAt = System.currentTimeMillis();
                List<Protocol.Frame> frames = parser.feed(buf, 0, n);
                for (Protocol.Frame f : frames) {
                    if (gen != generation) return;
                    if (f.command == CMD_DIAGNOSTIC) {
                        diagCount++;
                        if (diagCount == 1) {
                            listener.onLog("بسته‌های تشخیصی 0a0d دریافت می‌شود؛ "
                                    + "برای شلوغ نشدن گزارش نمایش داده نمی‌شوند");
                        }
                        continue;
                    }
                    listener.onLog("RX cmd=" + String.format("%04x", f.command)
                            + " " + Protocol.hex(f.raw));
                    listener.onFrame(f);
                }
            }
            if (gen == generation) {
                finishToIdle("اتصال توسط دستگاه بسته شد");
            }
        } catch (Exception e) {
            if (gen == generation) {
                listener.onLog("خطای اتصال: " + brief(e));
                finishToIdle((wasConnected ? "اتصال قطع شد: " : "اتصال برقرار نشد: ")
                        + brief(e));
            } else {
                listener.onLog("نخ اتصال قدیمی با خطا تمام شد (نادیده گرفته شد): "
                        + brief(e));
            }
        } finally {
            closeQuietly(s);
            // If we were DISCONNECTING and this reader was the current gen
            // at disconnect time, watchdog/idle is handled there; if gen is
            // still current and state stuck DISCONNECTING, finish now.
            if (getState() == ConnState.DISCONNECTING) {
                finishToIdle("قطع اتصال کامل شد");
            }
        }
    }

    private void connectWithTimeout(final BluetoothSocket s, long timeoutMs) throws Exception {
        final Exception[] error = new Exception[1];
        Thread t = new Thread(new Runnable() {
            @Override public void run() {
                try { s.connect(); } catch (Exception e) { error[0] = e; }
            }
        }, "spp-connect");
        t.start();
        t.join(timeoutMs);
        if (t.isAlive()) {
            closeQuietly(s);
            t.join(1500);
            throw new IOException("مهلت اتصال تمام شد (" + (timeoutMs / 1000) + " ثانیه)");
        }
        if (error[0] != null) throw error[0];
    }

    private static String brief(Exception e) {
        String m = e.getMessage();
        if (m == null || m.isEmpty()) m = e.getClass().getSimpleName();
        Throwable cause = e.getCause();
        if (cause != null && cause.getMessage() != null) m = cause.getMessage();
        return m;
    }

    public boolean send(byte[] data, String label) {
        OutputStream o;
        final int gen;
        synchronized (lock) { o = out; gen = generation; }
        if (!isConnected() || o == null) {
            listener.onLog("ارسال «" + label + "» رد شد؛ وضعیت: " + getState().labelFa());
            return false;
        }
        try {
            synchronized (o) {
                o.write(data);
                o.flush();
            }
            listener.onLog("TX " + label + " " + Protocol.hex(data));
            return true;
        } catch (IOException e) {
            listener.onLog("خطای ارسال " + label + ": " + e.getMessage()
                    + "؛ اتصال مرده فرض می‌شود");
            // Only tear down if this is still the current connection;
            // a stale stream must not disconnect a newer session.
            synchronized (lock) {
                if (gen != generation || out != o) return false;
            }
            disconnect("خطای ارسال");
            return false;
        }
    }

    private static void closeQuietly(BluetoothSocket s) {
        if (s != null) {
            try { s.close(); } catch (IOException ignored) {}
        }
    }
}

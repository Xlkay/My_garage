package com.mygarage.app;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.*;
import android.bluetooth.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.*;
import android.widget.Toast;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;

public final class ObdService extends Service {
  static final String CHANNEL = "obd-trip";
  static final int PERMISSION = 68;
  static final UUID SPP = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");
  private final Handler main = new Handler(Looper.getMainLooper());
  private volatile BluetoothSocket socket;
  private volatile boolean closed;
  private TripApp app;
  private final ScheduledExecutorService watchdog = Executors.newSingleThreadScheduledExecutor();

  @SuppressLint("MissingPermission")
  static void toggle(Activity a) {
    TripApp app = (TripApp) a.getApplication();
    if (app.obd) {
      a.stopService(new Intent(a, ObdService.class));
      return;
    }
    if (Build.VERSION.SDK_INT >= 31
        && a.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)
            != PackageManager.PERMISSION_GRANTED) {
      a.requestPermissions(new String[] {Manifest.permission.BLUETOOTH_CONNECT}, PERMISSION);
      return;
    }
    try {
      BluetoothManager manager = a.getSystemService(BluetoothManager.class);
      BluetoothAdapter bt = manager == null ? null : manager.getAdapter();
      if (bt == null || !bt.isEnabled() || bt.getBondedDevices().isEmpty()) {
        new GarageDialog(a)
            .title("Подключение OBD2")
            .message(
                "Включи Bluetooth и сопряги OBD2-адаптер в настройках телефона. Поддерживается"
                    + " Bluetooth Classic.")
            .positive(
                "Bluetooth",
                (d, w) ->
                    a.startActivity(
                        new Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS)))
            .negative("Назад", null)
            .show();
        return;
      }
      List<BluetoothDevice> bonded = new ArrayList<>(bt.getBondedDevices());
      String[] names = new String[bonded.size()];
      for (int i = 0; i < names.length; i++) {
        BluetoothDevice device = bonded.get(i);
        names[i] =
            (device.getName() == null ? "Устройство" : device.getName())
                + "   ·   "
                + device.getAddress().substring(12);
      }
      new GarageDialog(a)
          .title("Выбери свой OBD2-адаптер")
          .items(
              names,
              -1,
              new GarageIcon.Mark[] {GarageIcon.Mark.BLUETOOTH},
              (d, i) -> {
                try {
                  a.startForegroundService(
                      new Intent(a, ObdService.class)
                          .putExtra("adapter", bonded.get(i).getAddress()));
                } catch (RuntimeException e) {
                  Toast.makeText(a, "Не удалось запустить OBD2", Toast.LENGTH_LONG).show();
                }
              })
          .show();
    } catch (RuntimeException e) {
      Toast.makeText(a, "Проверь Bluetooth и разрешения", Toast.LENGTH_LONG).show();
    }
  }

  // ELM327 with headers disabled. Reject echoes, truncated frames and negative replies.
  static double parse(int pid, String reply) {
    String prefix = String.format(Locale.US, "41%02X", pid);
    int bytes = pid == 166 ? 4 : pid == 94 ? 2 : 1;
    for (String line : reply.toUpperCase(Locale.ROOT).split("[\\r\\n>]+")) {
      line = line.replace(" ", "").replace("SEARCHING...", "");
      if (!line.startsWith(prefix) || line.length() != 4 + 2 * bytes) continue;
      try {
        long raw = Long.parseLong(line.substring(4), 16);
        if (pid == 13 && raw < 255) return raw;
        if (pid == 166 && raw < 100_000_000L) return raw / 10.0;
        if (pid == 47) return raw * 100.0 / 255;
        if (pid == 94 && raw < 10000) return raw * .05;
      } catch (NumberFormatException ignored) {
      }
    }
    return Double.NaN;
  }

  private void disconnect() {
    BluetoothSocket s = socket;
    if (s != null)
      try {
        s.close();
      } catch (IOException ignored) {
      }
  }

  private String request(String cmd, int seconds) throws IOException {
    if (closed) throw new IOException();
    ScheduledFuture<?> timeout = watchdog.schedule(this::disconnect, seconds, TimeUnit.SECONDS);
    try {
      OutputStream out = socket.getOutputStream();
      out.write((cmd + "\r").getBytes(StandardCharsets.US_ASCII));
      out.flush();
      InputStream in = socket.getInputStream();
      StringBuilder response = new StringBuilder();
      while (!closed && response.length() < 2048) {
        int next = in.read();
        if (next < 0) throw new EOFException();
        if (next == '>') return response.toString();
        response.append((char) next);
      }
      throw new IOException();
    } finally {
      timeout.cancel(false);
    }
  }

  @SuppressLint("MissingPermission")
  private void readTrip(String address) {
    String message = "Соединение с OBD2 прервано";
    try {
      BluetoothAdapter bt = getSystemService(BluetoothManager.class).getAdapter();
      socket = bt.getRemoteDevice(address).createRfcommSocketToServiceRecord(SPP);
      if (closed) return;
      ScheduledFuture<?> timeout = watchdog.schedule(this::disconnect, 18, TimeUnit.SECONDS);
      try {
        socket.connect();
      } finally {
        timeout.cancel(false);
      }
      for (String init : new String[] {"ATE0", "ATL0", "ATH0", "ATS0"}) request(init, 4);
      main.post(
          () -> {
            if (!closed) app.obdStatus = "Проверяю датчики…";
          });
      // Read-only current data. No diagnostic trouble code clearing or ECU writes.
      int misses = 0;
      for (int round = 0; !closed; round++) {
        boolean any = false;
        for (int pid : new int[] {13, 94, 166, 47}) {
          if (round % 5 != 0 && pid != 13 && pid != 94) continue;
          String reply = request(String.format(Locale.US, "01%02X", pid), round == 0 ? 16 : 5);
          double val = parse(pid, reply);
          long time = SystemClock.elapsedRealtime();
          if (Double.isFinite(val)) {
            any = true;
            main.post(
                () -> {
                  if (!closed) app.obdSample(pid, val, time);
                });
          }
        }
        misses = any ? 0 : misses + 1;
        if (misses >= 6) {
          message = "OBD2 не передал поддерживаемых показаний";
          break;
        }
        Thread.sleep(650);
      }
    } catch (Exception ignored) {
      if (!app.obdReady) message = "Проверь подключение OBD2 и поддержку Bluetooth Classic";
    } finally {
      disconnect();
      String status = message;
      main.post(
          () -> {
            if (!closed) {
              app.obdStatus = status;
              stopSelf();
            }
          });
    }
  }

  @Override
  public IBinder onBind(Intent intent) {
    return null;
  }

  @Override
  public void onCreate() {
    super.onCreate();
    app = (TripApp) getApplication();
  }

  @Override
  public int onStartCommand(Intent intent, int flags, int id) {
    if (intent == null || intent.getStringExtra("adapter") == null) {
      app.obdStatus = "";
      stopSelf();
      return START_NOT_STICKY;
    }
    if (app.obd) return START_NOT_STICKY;
    getSystemService(NotificationManager.class)
        .createNotificationChannel(
            new NotificationChannel(CHANNEL, "Поездка с OBD2", NotificationManager.IMPORTANCE_LOW));
    PendingIntent stop =
        PendingIntent.getService(
            this,
            0,
            new Intent(this, ObdService.class).setAction("stop"),
            PendingIntent.FLAG_IMMUTABLE);
    Notification info =
        new Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.route)
            .setContentTitle("My Garage · OBD2")
            .setContentText("Чтение показаний автомобиля")
            .setOngoing(true)
            .setContentIntent(
                PendingIntent.getActivity(
                    this, 0, new Intent(this, TripActivity.class), PendingIntent.FLAG_IMMUTABLE))
            .addAction(new Notification.Action.Builder(null, "Отключить", stop).build())
            .build();
    try {
      startForeground(11, info);
      app.openObd();
      new Thread(() -> readTrip(intent.getStringExtra("adapter")), "garage-obd").start();
    } catch (RuntimeException denied) {
      app.obdStatus = "Нет доступа к Bluetooth";
      stopSelf();
    }
    return START_NOT_STICKY;
  }

  @Override
  public void onDestroy() {
    closed = true;
    disconnect();
    watchdog.shutdownNow();
    app.closeObd();
    stopForeground(STOP_FOREGROUND_REMOVE);
    super.onDestroy();
  }
}

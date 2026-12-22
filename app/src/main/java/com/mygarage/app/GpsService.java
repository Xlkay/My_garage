package com.mygarage.app;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.widget.Toast;

/** Explicitly started on the phone. Coordinates are never written to disk or sent anywhere. */
public final class GpsService extends Service implements LocationListener {
  private static final String CHANNEL = "trip-location";
  private LocationManager location;
  private TripApp app;
  private Location previous;

  @Override
  public IBinder onBind(Intent intent) {
    return null;
  }

  @Override
  public void onCreate() {
    super.onCreate();
    app = (TripApp) getApplication();
    location = getSystemService(LocationManager.class);
  }

  @SuppressLint("MissingPermission")
  @Override
  public int onStartCommand(Intent intent, int flags, int id) {
    if (intent == null || "stop".equals(intent.getAction())) {
      stopSelf();
      return START_NOT_STICKY;
    }
    if (app.gps) return START_NOT_STICKY;
    if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
            != PackageManager.PERMISSION_GRANTED
        || location == null
        || !location.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
      Toast.makeText(this, "Для записи включи точное местоположение", Toast.LENGTH_LONG).show();
      stopSelf();
      return START_NOT_STICKY;
    }
    getSystemService(NotificationManager.class)
        .createNotificationChannel(
            new NotificationChannel(CHANNEL, "Запись поездки", NotificationManager.IMPORTANCE_LOW));
    PendingIntent open =
        PendingIntent.getActivity(
            this, 0, new Intent(this, TripActivity.class), PendingIntent.FLAG_IMMUTABLE);
    PendingIntent end =
        PendingIntent.getService(
            this,
            1,
            new Intent(this, GpsService.class).setAction("stop"),
            PendingIntent.FLAG_IMMUTABLE);
    Notification note =
        new Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.route)
            .setContentTitle("My Garage · поездка")
            .setContentText("Идёт расчёт пути и средней скорости по GPS")
            .setOngoing(true)
            .setContentIntent(open)
            .addAction(new Notification.Action.Builder(null, "Остановить GPS", end).build())
            .build();
    try {
      startForeground(10, note);
      location.requestLocationUpdates(
          LocationManager.GPS_PROVIDER, 1000L, 0f, this, Looper.getMainLooper());
      app.openGps();
    } catch (SecurityException | IllegalArgumentException | IllegalStateException e) {
      Toast.makeText(this, "Запись GPS недоступна. Проверь разрешения.", Toast.LENGTH_LONG).show();
      stopSelf();
    }
    return START_NOT_STICKY;
  }

  @Override
  public void onLocationChanged(Location fix) {
    if (!app.gps || !fix.hasAccuracy() || fix.getAccuracy() > 30) return;
    long now = SystemClock.elapsedRealtime(), at = fix.getElapsedRealtimeNanos() / 1_000_000;
    if (now - at > 5000 || at > now) return;
    if (previous != null && previous.getElapsedRealtimeNanos() >= fix.getElapsedRealtimeNanos())
      return;
    double mps;
    if (fix.hasSpeed()
        && (!fix.hasSpeedAccuracy() || fix.getSpeedAccuracyMetersPerSecond() < 2.5f)) {
      mps = fix.getSpeed();
    } else if (previous != null) {
      double dt = (fix.getElapsedRealtimeNanos() - previous.getElapsedRealtimeNanos()) / 1e9;
      if (dt < 3) return;
      double delta = previous.distanceTo(fix);
      if (dt > 10) {
        previous = fix;
        return;
      }
      mps = delta > Math.max(fix.getAccuracy(), previous.getAccuracy()) ? delta / dt : 0;
    } else {
      previous = fix;
      return;
    }
    previous = fix;
    if (Double.isFinite(mps)) app.gpsSpeed(at, mps);
  }

  @Override
  public void onProviderDisabled(String provider) {
    previous = null;
    app.gpsStatus = "GPS отключён";
  }

  @Override
  public void onProviderEnabled(String provider) {
    app.gpsStatus = "Ищу спутники";
  }

  @Override
  public void onStatusChanged(String p, int status, Bundle b) {}

  @Override
  public void onDestroy() {
    if (location != null) location.removeUpdates(this);
    previous = null;
    app.closeGps();
    stopForeground(STOP_FOREGROUND_REMOVE);
    super.onDestroy();
  }
}

package com.mygarage.app;

import android.app.Application;
import android.content.SharedPreferences;
import android.os.SystemClock;

/** Main-thread state shared by the phone, optional GPS service and projected car session. */
public final class TripApp extends Application {
  static final String[] CAR_PERMISSIONS = {
    "com.google.android.gms.permission.CAR_MILEAGE",
    "com.google.android.gms.permission.CAR_SPEED",
    "com.google.android.gms.permission.CAR_FUEL"
  };
  private SharedPreferences prefs;
  private Trip running;
  private Trip.Reading last;
  private int carSessions;
  private long checkpoint;
  boolean gps, obd, obdReady;
  String obdStatus = "";
  String vehicleId = "", vehicleName = "";
  String gpsStatus = "";
  final String[] carStatus = {"—", "—", "—"};
  Runnable refreshCar;

  @Override
  public void onCreate() {
    super.onCreate();
    selectActive();
  }

  boolean boundTo(String id) {
    return id != null && id.equals(vehicleId);
  }

  void forgetCar(String id) {
    getSharedPreferences("trip-" + id, MODE_PRIVATE).edit().clear().apply();
    if (boundTo(id) && !active()) {
      last = null;
      prefs = null;
    }
  }

  void afterRestore() {
    if (!active()) {
      prefs = null;
      selectActive();
    }
  }

  void selectActive() {
    if (active()) return;
    org.json.JSONObject c = GarageData.current(this);
    String id = c == null ? "" : c.optString("id", "");
    vehicleName = c == null ? "" : c.optString("name", "");
    if (prefs != null && boundTo(id)) return;
    vehicleId = id;
    last = null;
    prefs = getSharedPreferences("trip-" + id, MODE_PRIVATE);
    if (prefs.contains("km")) {
      last =
          new Trip.Reading(
              number("km"),
              number("avg"),
              number("burn"),
              number("odo"),
              number("level"),
              prefs.getLong("seconds", 0),
              prefs.getString("source", "—"),
              prefs.getString("note", "—"));
    }
  }

  private double number(String key) {
    try {
      return Double.parseDouble(prefs.getString(key, "NaN"));
    } catch (NumberFormatException ignored) {
      return Trip.NONE;
    }
  }

  double capacity() {
    return number("capacity");
  }

  void capacity(double liters) {
    prefs.edit().putString("capacity", String.valueOf(liters)).apply();
  }

  boolean connected() {
    return carSessions > 0;
  }

  boolean active() {
    return running != null;
  }

  boolean hasLast() {
    return last != null;
  }

  void forget() {
    if (active()) return;
    last = null;
    SharedPreferences.Editor e = prefs.edit();
    for (String k :
        new String[] {"km", "avg", "burn", "odo", "level", "seconds", "source", "note", "pending"})
      e.remove(k);
    e.apply();
  }

  Trip.Reading read() {
    if (running != null) return running.read(SystemClock.elapsedRealtime(), capacity());
    return last == null ? Trip.Reading.empty() : last;
  }

  void openCar() {
    if (carSessions++ == 0) java.util.Arrays.fill(carStatus, "Ожидание");
    ensureTrip();
  }

  void closeCar() {
    if (carSessions > 0) carSessions--;
    if (!connected()) refreshCar = null;
    finishIfIdle();
  }

  void openGps() {
    gps = true;
    gpsStatus = "Ищу спутники";
    ensureTrip();
  }

  void closeGps() {
    gps = false;
    gpsStatus = "";
    finishIfIdle();
  }

  boolean sync() {
    return prefs != null && prefs.getBoolean("sync", false);
  }

  void sync(boolean allowed) {
    prefs.edit().putBoolean("sync", allowed).apply();
  }

  static boolean applyOdometer(org.json.JSONObject car, double km) throws org.json.JSONException {
    double old = car.optDouble("km", Double.NaN);
    if (!Double.isFinite(old) || !Double.isFinite(km) || km <= old || km - old > 3000) return false;
    car.put("km", km);
    return true;
  }

  void syncIfReady(org.json.JSONArray cars) {
    if (active()
        || !sync()
        || last == null
        || vehicleId.isEmpty()
        || !prefs.getBoolean("pending", false)) return;
    org.json.JSONObject car = GarageData.find(cars, vehicleId);
    if (car == null) return;
    try {
      if (applyOdometer(car, last.odometer))
        GarageData.prefs(this).edit().putString("cars", cars.toString()).apply();
      prefs.edit().remove("pending").apply();
    } catch (org.json.JSONException ignored) {
    }
  }

  void openObd() {
    ensureTrip();
    obd = true;
    obdReady = false;
    obdStatus = "Подключение…";
  }

  void closeObd() {
    obd = false;
    obdReady = false;
    finishIfIdle();
  }

  void obdSample(int pid, double value, long at) {
    if (!obd || running == null || !Double.isFinite(value)) return;
    boolean accepted = false;
    if (pid == 13) accepted = running.speed(at, value / 3.6, false);
    if (pid == 166) accepted = running.odometer(at, value * 1000);
    if (pid == 47) accepted = running.level(at, value);
    if (pid == 94) accepted = running.rate(at, value);
    if (accepted) {
      obdReady = true;
      obdStatus = "OBD2 · получены данные";
      checkpoint();
    }
  }

  private void ensureTrip() {
    if (running == null) {
      selectActive();
      running = new Trip(SystemClock.elapsedRealtime());
      checkpoint = 0;
    }
  }

  private void finishIfIdle() {
    if (running == null || connected() || gps || obd) return;
    running.finish(SystemClock.elapsedRealtime());
    persist();
    if (sync() && Double.isFinite(read().odometer))
      prefs.edit().putBoolean("pending", true).apply();
    running = null;
  }

  private void persist() {
    Trip.Reading r = read();
    if (!Double.isFinite(r.distance) && !Double.isFinite(r.odometer)) return;
    last = r;
    prefs
        .edit()
        .putString("km", String.valueOf(r.distance))
        .putString("avg", String.valueOf(r.average))
        .putString("burn", String.valueOf(r.consumption))
        .putString("odo", String.valueOf(r.odometer))
        .putString("level", String.valueOf(r.level))
        .putString("source", r.source)
        .putString("note", r.note)
        .putLong("seconds", r.seconds)
        .apply();
    checkpoint = SystemClock.elapsedRealtime();
  }

  private void checkpoint() {
    if (SystemClock.elapsedRealtime() - checkpoint >= 15_000) persist();
  }

  void carData(int index, double value, long timestamp) {
    if (!connected() || running == null) return;
    long now = SystemClock.elapsedRealtime();
    if (timestamp <= 0 || timestamp > now + 1000) timestamp = now;
    if (index == 1 && now - timestamp > Trip.GAP) return;
    if (index != 1) timestamp = now;
    boolean ok =
        index == 0
            ? running.odometer(timestamp, value)
            : index == 1 ? running.speed(timestamp, value, false) : running.level(timestamp, value);
    if (ok) {
      carStatus[index] = "Получено";
      checkpoint();
    }
  }

  void gpsSpeed(long at, double mps) {
    if (gps && running != null && running.speed(at, mps, true)) {
      gpsStatus = "GPS активен";
      checkpoint();
    }
  }
}

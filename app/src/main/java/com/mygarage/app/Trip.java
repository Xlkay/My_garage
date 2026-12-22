package com.mygarage.app;

import java.util.Locale;

/**
 * All times use elapsedRealtime in ms. There is no dependency on local time, GPS tracks or the main
 * garage.
 */
final class Trip {
  static final double NONE = Double.NaN;
  static final long GAP = 12_000L;
  private final long start;
  private long lastSample = -1, lastOdo = -1, lastFuel = -1, lastCarSpeed = -1;
  private double integrated = 0, lastMps = NONE;
  private double carStart = NONE, carMeters = NONE, offset = 0;
  private double initialFuel = NONE, fuel = NONE, fuelKmStart = NONE, fuelKmEnd = NONE;
  private boolean gpsWasUsed, possibleRefill, gap;
  private int speedSamples, odometerSamples;
  private double lowestFuel = 100;
  private long stop = -1;
  private long rateAt = -1;
  private double liters, lastRate, rateStartKm = NONE, rateEndKm = NONE;

  // Integrate only consecutive fresh engine fuel-rate samples, including idling.
  boolean rate(long at, double lph) {
    if (stop >= 0 || at < start || at <= rateAt || !Double.isFinite(lph) || lph < 0 || lph > 500)
      return false;
    double km = km();
    if (!Double.isFinite(km)) return false;
    if (rateAt < 0 || at - rateAt > GAP) {
      rateStartKm = km;
      liters = 0;
    } else liters += (lph + lastRate) * (at - rateAt) / 7_200_000d;
    rateAt = at;
    rateEndKm = km;
    lastRate = lph;
    return true;
  }

  double obdConsumption(long at) {
    double distance = rateEndKm - rateStartKm;
    if (!(distance >= 1) || at - rateAt > GAP || (!useOdo() && gap)) return NONE;
    double value = liters * 100 / distance;
    return value >= 0 && value <= 150 ? value : NONE;
  }

  Trip(long start) {
    this.start = start;
  }

  // Keep a continuous distance integral, choosing just one speed source per time interval.
  boolean speed(long at, double mps, boolean gps) {
    if (stop >= 0 || at < start || at <= lastSample || !Double.isFinite(mps) || mps < 0 || mps > 90)
      return false;
    if (gps && lastCarSpeed >= 0 && at - lastCarSpeed < 3_000L) return false;
    if (!gps) lastCarSpeed = at;
    if (gps && mps < 0.9) mps = 0;
    if (lastSample >= 0) {
      long dt = at - lastSample;
      if (dt <= GAP) integrated += (lastMps + mps) * dt / 2_000.0;
      else gap = true; // never infer travel across a loss of signal
    }
    speedSamples++;
    lastSample = at;
    gpsWasUsed |= gps;
    lastMps = mps;
    return true;
  }

  boolean odometer(long at, double meters) {
    if (stop >= 0 || at < start || at <= lastOdo || !Double.isFinite(meters) || meters < 0)
      return false;
    if (lastOdo < 0) {
      carStart = meters;
      offset = integrated; // if the car joins later, count the initial GPS portion once
    } else if (meters < carMeters || meters - carMeters > 1050 + (at - lastOdo) * 0.09) {
      return false;
    }
    odometerSamples++;
    carMeters = meters;
    lastOdo = at;
    return true;
  }

  private boolean useOdo() {
    if (lastOdo < 0) return false;
    if (lastSample < 0) return true;
    if (carMeters <= carStart) return false;
    // A speed feed can stop altogether. A fresh odometer remains authoritative
    // even when an incomplete speed integral cannot agree with its distance.
    if (lastOdo >= lastSample - 15_000L) return true;
    if (lastSample - lastOdo >= 60_000L || gap) return false;
    return Math.abs(carMeters - carStart + offset - integrated) <= 1100;
  }

  double km() {
    if (useOdo()) return (carMeters - carStart + offset) / 1000;
    return lastSample >= 0 ? integrated / 1000 : NONE;
  }

  boolean level(long at, double percent) {
    if (stop >= 0
        || at < start
        || at <= lastFuel
        || !Double.isFinite(percent)
        || percent < 0
        || percent > 100) return false;
    double currentKm = km();
    if (!Double.isFinite(currentKm)) currentKm = 0;
    if (Double.isNaN(initialFuel)) {
      initialFuel = percent;
      fuelKmStart = currentKm;
    }
    lowestFuel = Math.min(lowestFuel, percent);
    if (percent > lowestFuel + 2) possibleRefill = true;
    fuel = percent;
    fuelKmEnd = currentKm;
    lastFuel = at;
    return true;
  }

  void finish(long at) {
    if (stop < 0) stop = Math.max(start, at);
  }

  long elapsed(long at) {
    return Math.max(0, (stop >= 0 ? stop : at) - start);
  }

  double average(long at) {
    long duration = elapsed(at);
    if (duration < 10_000) return NONE;
    if (useOdo()) {
      if (odometerSamples < 2) return NONE;
    } else if (speedSamples < 2 || gap || (stop >= 0 ? stop : at) - lastSample > GAP) {
      return NONE;
    }
    double result = km() * 3_600_000 / duration;
    return result >= 0 && result <= 324 ? result : NONE;
  }

  // A tank gauge is coarse. Only show an estimate for a sufficiently long paired interval.
  double estimate(double capacity) {
    double distance = fuelKmEnd - fuelKmStart, drop = initialFuel - fuel;
    if (!(capacity >= 5 && capacity <= 1000 && distance >= 30 && drop >= 5)
        || possibleRefill
        || (gap && !useOdo())) return NONE;
    double estimate = drop * capacity / distance;
    return estimate > 0 && estimate <= 150 ? estimate : NONE;
  }

  String fuelNote(double capacity) {
    if (possibleRefill) return "Уровень вырос · возможна заправка";
    if (Double.isNaN(fuel)) return "Нет данных об уровне топлива";
    if (capacity < 5 || capacity > 1000 || !Double.isFinite(capacity)) return "Укажи объём бака";
    if (gap && !useOdo()) return "Пропуск данных о пути";
    if (Double.isFinite(estimate(capacity)))
      return "Оценка по баку за " + show(fuelKmEnd - fuelKmStart) + " км";
    return "Нужно 30 км и снижение на 5 п. п.";
  }

  static String show(double value) {
    if (!Double.isFinite(value)) return "—";
    return String.format(Locale.US, "%,.1f", value).replace(',', ' ').replace('.', ',');
  }

  static String clock(long seconds) {
    return String.format(
        Locale.US, "%02d:%02d:%02d", seconds / 3600, (seconds / 60) % 60, seconds % 60);
  }

  static final class Reading {
    final double distance, average, consumption, odometer, level;
    final long seconds;
    final String source, note;

    Reading(
        double distance,
        double average,
        double consumption,
        double odometer,
        double level,
        long seconds,
        String source,
        String note) {
      this.distance = distance;
      this.average = average;
      this.consumption = consumption;
      this.odometer = odometer;
      this.level = level;
      this.seconds = seconds;
      this.source = source;
      this.note = note;
    }

    String fuelText() {
      return Double.isFinite(consumption) ? "≈ " + show(consumption) : "—";
    }

    static Reading empty() {
      return new Reading(
          NONE, NONE, NONE, NONE, NONE, 0, "Нет данных", "Нужен уровень топлива от авто");
    }
  }

  Reading read(long at, double capacity) {
    String source =
        useOdo()
            ? (offset > 0 ? "Авто + расчёт" : "Одометр")
            : lastSample < 0 ? "Ожидание данных" : gpsWasUsed ? "По GPS" : "По скорости авто";
    if (!useOdo() && gap) source += " · пропуск";
    double byRate = obdConsumption(stop < 0 ? at : stop);
    return new Reading(
        km(),
        average(at),
        Double.isFinite(byRate) ? byRate : estimate(capacity),
        carMeters / 1000.0,
        fuel,
        elapsed(at) / 1000,
        source,
        Double.isFinite(byRate)
            ? "OBD2 · за " + show(rateEndKm - rateStartKm) + " км"
            : fuelNote(capacity));
  }

  // A synthetic trip goes through the same formulas. This object never enters the live store.
  static Reading demo(int progress) {
    double part = Math.max(0, Math.min(100, progress)) / 100.0;
    long ms = Math.round(part * 5_400_000);
    Trip t = new Trip(0);
    t.odometer(0, 24_546_000);
    t.level(0, 82);
    if (ms > 0) {
      t.odometer(ms, 24_546_000 + 72_400 * part);
      t.level(ms, 82 - 9 * part);
    }
    return t.read(ms, 50);
  }
}

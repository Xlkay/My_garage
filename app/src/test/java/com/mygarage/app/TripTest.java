package com.mygarage.app;

import static org.junit.Assert.*;

import org.junit.Test;

public class TripTest {
  @Test
  public void emptyNeverInventsMeasurements() {
    Trip.Reading r = new Trip(0).read(90_000, 50);
    assertTrue(Double.isNaN(r.distance));
    assertTrue(Double.isNaN(r.average));
    assertTrue(Double.isNaN(r.consumption));
    assertTrue(Double.isNaN(r.odometer));
  }

  @Test
  public void irregularSamplingIsTimeWeightedAndIncludesStops() {
    Trip t = new Trip(0);
    t.speed(0, 20, false);
    t.speed(5000, 20, false);
    t.speed(10000, 0, false);
    t.speed(20000, 0, false);
    assertEquals(.15, t.km(), .0001);
    assertEquals(27, t.average(20000), .0001);
    t.finish(20000);
    assertEquals(27, t.average(400000), .0001);
    assertFalse(t.speed(400001, 40, false));
  }

  @Test
  public void odometerUsesDeltaAndKeepsAbsolute() {
    Trip t = new Trip(300);
    t.odometer(300, 200_000_000);
    t.odometer(3600300, 200_063_000);
    Trip.Reading r = t.read(3600300, 50);
    assertEquals(200063, r.odometer, .01);
    assertEquals(63, r.distance, .01);
    assertEquals(63, r.average, .01);
  }

  @Test
  public void noDuplicateSourceOrReverseOdometer() {
    Trip t = new Trip(0);
    t.odometer(0, 300000);
    for (long at = 0; at <= 10000; at += 1000) {
      assertTrue(t.speed(at, 20, false));
      assertFalse(t.speed(at + 100, 20, true));
    }
    t.odometer(10000, 300200);
    assertFalse(t.odometer(10001, 299999));
    assertFalse(t.odometer(10002, 308000));
    assertEquals(.20, t.km(), .001);
    assertEquals(72, t.average(10000), .01);
  }

  @Test
  public void noInventedDistanceOnGpsLoss() {
    Trip t = new Trip(0);
    t.speed(0, 15, true);
    t.speed(5000, 15, true);
    t.speed(100000, 15, true);
    assertEquals(.075, t.km(), .00001);
    assertTrue(Double.isNaN(t.average(100000)));
    assertTrue(Double.isNaN(t.read(100000, 50).odometer));
  }

  @Test
  public void noNoiseOrBadPackets() {
    Trip t = new Trip(500);
    assertFalse(t.speed(499, 1, false));
    assertFalse(t.speed(500, -2, false));
    assertFalse(t.speed(500, 240, false));
    assertFalse(t.speed(500, Double.NaN, false));
    assertFalse(t.level(600, 101));
    assertFalse(t.level(700, -2));
    t.speed(500, 0.2, true);
    t.speed(10500, 0.6, true);
    assertEquals(0, t.km(), 0);
    assertFalse(t.speed(10000, 20, true));
  }

  @Test
  public void fuelUsesPairedIntervalOnly() {
    Trip t = new Trip(0);
    t.odometer(0, 300000);
    t.odometer(600000, 310000);
    t.level(600000, 90);
    t.odometer(3600000, 360000);
    t.level(3600000, 82);
    t.odometer(3800000, 363000);
    assertEquals(8, t.estimate(50), .0001);
    assertTrue(Double.isNaN(t.estimate(Double.NaN)));
    assertTrue(Double.isNaN(t.estimate(0)));
  }

  @Test
  public void hideShortTripsAndSmallFuelDrops() {
    Trip t = new Trip(0);
    t.odometer(0, 300000);
    t.level(0, 70);
    t.odometer(300000, 305000);
    t.level(300000, 65);
    assertTrue(Double.isNaN(t.estimate(50)));
    t.odometer(3600000, 360000);
    t.level(3600000, 66);
    assertTrue(Double.isNaN(t.estimate(50)));
  }

  @Test
  public void refuelStopsEstimates() {
    Trip t = new Trip(0);
    t.odometer(0, 300000);
    t.level(0, 85);
    t.odometer(3600000, 360000);
    t.level(3600000, 75);
    assertTrue(t.estimate(50) > 0);
    t.level(3700000, 95);
    t.odometer(7800000, 430000);
    t.level(7800000, 74);
    assertTrue(Double.isNaN(t.estimate(50)));
  }

  @Test
  public void demoIsCalculated() {
    Trip.Reading r = Trip.demo(100);
    assertEquals(72.4, r.distance, 0.0001);
    assertEquals("48,3", Trip.show(r.average));
    assertEquals("≈ 6,2", r.fuelText());
    assertEquals("01:30:00", Trip.clock(r.seconds));
    assertTrue(Double.isNaN(Trip.demo(20).consumption));
  }

  @Test
  public void noAverageFromSingleStaleReading() {
    Trip t = new Trip(0);
    t.odometer(0, 50000);
    assertTrue(Double.isNaN(t.average(75000)));
    t.speed(75000, 16, false);
    assertTrue(Double.isNaN(t.average(75000)));
  }

  @Test
  public void staleSpeedCannotSuppressReliableOdometer() {
    Trip t = new Trip(0);
    t.odometer(0, 2500000);
    t.speed(0, 15, false);
    t.level(0, 80);
    t.odometer(3600000, 2550000);
    t.level(3600000, 72);
    assertEquals(50, t.km(), 0.0001);
    assertEquals(50, t.average(3600000), 0.0001);
    assertEquals(8, t.estimate(50), 0.0001);
  }

  @Test
  public void gradualRefillAlsoCancelsEstimate() {
    Trip t = new Trip(0);
    t.odometer(0, 300000);
    t.level(0, 85);
    t.odometer(3600000, 360000);
    t.level(3600000, 75);
    t.level(3601000, 76);
    t.level(3602000, 77);
    t.level(3603000, 78);
    assertTrue(Double.isNaN(t.estimate(50)));
  }
}

package com.mygarage.app;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.SeekBar;
import android.widget.TextView;
import androidx.car.app.CarContext;
import androidx.car.app.hardware.CarHardwareManager;
import androidx.car.app.hardware.common.CarValue;
import androidx.car.app.hardware.common.OnCarDataAvailableListener;
import androidx.car.app.hardware.info.CarInfo;
import androidx.car.app.hardware.info.EnergyLevel;
import androidx.car.app.hardware.info.Mileage;
import androidx.car.app.hardware.info.Speed;
import androidx.car.app.model.PaneTemplate;
import androidx.car.app.testing.ScreenController;
import androidx.car.app.testing.TestCarContext;
import androidx.lifecycle.Lifecycle;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Proxy;
import java.time.Duration;
import java.util.HashMap;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowSystemClock;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, qualifiers = "w412dp-h915dp-xxhdpi")
public class TripAndroidTest {
  static TextView find(View root, String title) {
    if (root instanceof TextView && ((TextView) root).getText().toString().equals(title))
      return (TextView) root;
    if (root instanceof ViewGroup) {
      ViewGroup parent = (ViewGroup) root;
      for (int i = 0; i < parent.getChildCount(); i++) {
        TextView hit = find(parent.getChildAt(i), title);
        if (hit != null) return hit;
      }
    }
    return null;
  }

  static void render(View v, String name) throws Exception {
    if (System.getProperty("preview.dir") == null) return;
    int w = v.getResources().getDisplayMetrics().widthPixels;
    int h = v.getResources().getDisplayMetrics().heightPixels;
    v.measure(
        View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
        View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
    v.layout(0, 0, w, h);
    Bitmap png = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
    v.draw(new Canvas(png));
    try (FileOutputStream out =
        new FileOutputStream(new File(System.getProperty("preview.dir"), name + ".png"))) {
      assertTrue(png.compress(Bitmap.CompressFormat.PNG, 100, out));
    }
    png.recycle();
  }

  @Test
  @GraphicsMode(GraphicsMode.Mode.NATIVE)
  public void phoneDemoNeverTouchesLiveNumbers() throws Exception {
    try (var controller = Robolectric.buildActivity(TripActivity.class).setup()) {
      TripActivity a = controller.get();
      View root = a.findViewById(android.R.id.content);
      assertNotNull(find(root, "Начать поездку с GPS"));
      render(root, "standby");
      assertTrue(find(root, "Демо").performClick());
      assertNotNull(find(root, "72,4"));
      assertNotNull(find(root, "≈ 6,2"));
      assertNotNull(find(root, "48,3"));
      render(root, "demo");
      assertTrue(find(root, "Посмотреть экран Android Auto").performClick());
      var dialog = org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
      assertNotNull(find(dialog.getWindow().getDecorView(), "≈ 6,2 л/100 км"));
      dialog.dismiss();
      java.util.ArrayList<View> hits = new java.util.ArrayList<>();
      root.findViewsWithText(
          hits, "Прогресс демонстрационной поездки", View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION);
      assertFalse(hits.isEmpty());
      ((SeekBar) hits.get(0)).setProgress(20);
      assertNotNull(find(root, "14,5"));
      assertNull(find(root, "≈ 6,2"));
      assertTrue(find(root, "Поездка").performClick());
      assertNull(find(root, "72,4"));
      assertFalse(((TripApp) a.getApplication()).hasLast());
      assertTrue(find(root, "Данные автомобиля").performClick());
      assertTrue(org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog().isShowing());
    }
  }

  @Test
  public void androidAutoTemplateAndSignalHandling() {
    TripApp app = (TripApp) RuntimeEnvironment.getApplication();
    TestCarContext car = TestCarContext.createCarContext(app);
    TripCarService.Dashboard panel = new TripCarService.Dashboard(car, app);
    ScreenController controller = new ScreenController(panel);
    controller.moveToState(Lifecycle.State.RESUMED);
    assertTrue(app.connected());
    app.capacity(50);
    panel.accept(1, new CarValue<>(null, 0, CarValue.STATUS_UNIMPLEMENTED));
    assertEquals("Нет поддержки", app.carStatus[1]);
    panel.accept(0, success(25_000_000));
    panel.accept(2, success(77));
    ShadowSystemClock.advanceBy(Duration.ofHours(1));
    panel.accept(0, success(25_050_000));
    panel.accept(2, success(70));
    PaneTemplate screen = (PaneTemplate) panel.onGetTemplate();
    var rows = screen.getPane().getRows();
    assertEquals(3, rows.size());
    assertTrue(rows.get(0).getTexts().get(0).toString().contains("50,0 км"));
    assertTrue(rows.get(1).getTexts().get(0).toString().contains("50,0 км/ч"));
    assertTrue(rows.get(2).getTexts().get(0).toString().contains("≈ 7,0"));
    panel.stations();
    assertEquals(CarContext.ACTION_NAVIGATE, car.getStartCarAppIntents().get(0).getAction());
    controller.moveToState(Lifecycle.State.DESTROYED);
    assertFalse(app.active());
    assertTrue(app.hasLast());
    app.forget();
    assertFalse(app.hasLast());
  }

  private static CarValue<Float> success(float value) {
    return new CarValue<>(value, SystemClock.elapsedRealtime(), CarValue.STATUS_SUCCESS);
  }

  @Test
  public void multipleSourcesFinishExactlyOnce() {
    TripApp app = (TripApp) RuntimeEnvironment.getApplication();
    app.openGps();
    app.openCar();
    app.gpsSpeed(SystemClock.elapsedRealtime(), 10);
    ShadowSystemClock.advanceBy(Duration.ofSeconds(10));
    app.gpsSpeed(SystemClock.elapsedRealtime(), 10);
    app.closeCar();
    assertTrue(app.active());
    app.closeGps();
    assertFalse(app.active());
    assertTrue(app.hasLast());
    assertEquals(.1, app.read().distance, .0001);
    assertEquals(36, app.read().average, .0001);
    app.openCar();
    assertTrue(Double.isNaN(app.read().distance));
    app.closeCar();
    assertEquals(.1, app.read().distance, .0001);
  }

  @SuppressWarnings("unchecked")
  @Test
  public void carHostDeliversAllThreeChannelsAndDisconnects() {
    TripApp app = (TripApp) RuntimeEnvironment.getApplication();
    shadowOf(app).grantPermissions(TripApp.CAR_PERMISSIONS);
    TestCarContext car = TestCarContext.createCarContext(app);
    HashMap<String, Object> listeners = new HashMap<>();
    CarInfo info =
        (CarInfo)
            Proxy.newProxyInstance(
                CarInfo.class.getClassLoader(),
                new Class[] {CarInfo.class},
                (proxy, method, args) -> {
                  String key = method.getName();
                  if (key.startsWith("add")) listeners.put(key.substring(3), args[1]);
                  if (key.startsWith("remove"))
                    assertSame(listeners.remove(key.substring(6)), args[0]);
                  return null;
                });
    car.overrideCarService(
        CarHardwareManager.class,
        new CarHardwareManager() {
          @Override
          public CarInfo getCarInfo() {
            return info;
          }
        });
    TripCarService.Dashboard dash = new TripCarService.Dashboard(car, app);
    ScreenController controller = new ScreenController(dash);
    controller.moveToState(Lifecycle.State.RESUMED);
    assertEquals(3, listeners.size());
    var odo = (OnCarDataAvailableListener<Mileage>) listeners.get("MileageListener");
    var speed = (OnCarDataAvailableListener<Speed>) listeners.get("SpeedListener");
    var fuel = (OnCarDataAvailableListener<EnergyLevel>) listeners.get("EnergyLevelListener");
    app.capacity(50);
    odo.onCarDataAvailable(new Mileage.Builder().setOdometerMeters(success(2000000)).build());
    speed.onCarDataAvailable(new Speed.Builder().setRawSpeedMetersPerSecond(success(15)).build());
    fuel.onCarDataAvailable(new EnergyLevel.Builder().setFuelPercent(success(80)).build());
    ShadowSystemClock.advanceBy(Duration.ofHours(1));
    odo.onCarDataAvailable(new Mileage.Builder().setOdometerMeters(success(2050000)).build());
    fuel.onCarDataAvailable(new EnergyLevel.Builder().setFuelPercent(success(72)).build());
    assertEquals(8, app.read().consumption, .1);
    assertEquals(50, app.read().average, .1);
    assertEquals(2050, app.read().odometer, .1);
    controller.moveToState(Lifecycle.State.DESTROYED);
    assertTrue(listeners.isEmpty());
  }

  @Test
  public void gpsServiceStartsAndStopsWithoutSavingCoordinates() {
    TripApp app = (TripApp) RuntimeEnvironment.getApplication();
    shadowOf(app)
        .grantPermissions(
            android.Manifest.permission.ACCESS_FINE_LOCATION,
            android.Manifest.permission.ACCESS_COARSE_LOCATION,
            android.Manifest.permission.POST_NOTIFICATIONS);
    var manager = app.getSystemService(android.location.LocationManager.class);
    shadowOf(manager).setProviderEnabled(android.location.LocationManager.GPS_PROVIDER, true);
    var c = Robolectric.buildService(GpsService.class).create();
    GpsService service = c.get();
    service.onStartCommand(new android.content.Intent(app, GpsService.class), 0, 1);
    assertTrue(app.gps);
    for (int i = 0; i <= 10; i++) {
      android.location.Location fix = new android.location.Location("gps");
      fix.setElapsedRealtimeNanos(SystemClock.elapsedRealtimeNanos());
      fix.setAccuracy(5);
      fix.setSpeed(10);
      service.onLocationChanged(fix);
      if (i < 10) ShadowSystemClock.advanceBy(Duration.ofSeconds(1));
    }
    assertEquals(.1, app.read().distance, .001);
    assertEquals(36, app.read().average, .01);
    assertTrue(Double.isNaN(app.read().consumption));
    c.destroy();
    assertFalse(app.gps);
    var keys = app.getSharedPreferences("trip-" + app.vehicleId, 0).getAll().keySet();
    var allowed =
        java.util.Arrays.asList(
            "km", "avg", "burn", "odo", "level", "source", "note", "seconds", "capacity");
    assertTrue(keys.contains("km"));
    assertTrue(allowed.containsAll(keys));
  }
}

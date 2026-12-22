package com.mygarage.app;

import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import androidx.car.app.CarAppService;
import androidx.car.app.CarContext;
import androidx.car.app.CarToast;
import androidx.car.app.Screen;
import androidx.car.app.Session;
import androidx.car.app.hardware.CarHardwareManager;
import androidx.car.app.hardware.common.CarValue;
import androidx.car.app.hardware.common.OnCarDataAvailableListener;
import androidx.car.app.hardware.info.CarInfo;
import androidx.car.app.hardware.info.EnergyLevel;
import androidx.car.app.hardware.info.Mileage;
import androidx.car.app.hardware.info.Speed;
import androidx.car.app.model.Action;
import androidx.car.app.model.Pane;
import androidx.car.app.model.PaneTemplate;
import androidx.car.app.model.ParkedOnlyOnClickListener;
import androidx.car.app.model.Row;
import androidx.car.app.model.Template;
import androidx.car.app.validation.HostValidator;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;
import java.util.ArrayList;
import java.util.concurrent.Executor;

/** Fuel stop search with the current trip summary. Only a validated car host may bind. */
public final class TripCarService extends CarAppService {
  @Override
  public HostValidator createHostValidator() {
    return new HostValidator.Builder(this)
        .addAllowedHosts(androidx.car.app.R.array.hosts_allowlist_sample)
        .build();
  }

  @Override
  public Session onCreateSession() {
    return new Session() {
      @Override
      public Screen onCreateScreen(Intent intent) {
        return new Dashboard(getCarContext(), (TripApp) TripCarService.this.getApplication());
      }
    };
  }

  static final class Dashboard extends Screen implements DefaultLifecycleObserver {
    private final TripApp app;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Executor main = handler::post;
    private CarInfo info;
    private boolean attached;
    private final boolean[] listening = new boolean[3];
    private final OnCarDataAvailableListener<Mileage> mileage =
        v -> accept(0, v.getOdometerMeters());
    private final OnCarDataAvailableListener<Speed> speed =
        v ->
            accept(
                1,
                v.getRawSpeedMetersPerSecond().getStatus() == CarValue.STATUS_SUCCESS
                    ? v.getRawSpeedMetersPerSecond()
                    : v.getDisplaySpeedMetersPerSecond());
    private final OnCarDataAvailableListener<EnergyLevel> energy =
        v -> accept(2, v.getFuelPercent());
    private final Runnable tick =
        new Runnable() {
          @Override
          public void run() {
            if (attached) {
              invalidate();
              handler.postDelayed(this, 5000L);
            }
          }
        };

    Dashboard(CarContext context, TripApp app) {
      super(context);
      this.app = app;
      getLifecycle().addObserver(this);
    }

    @Override
    public void onCreate(LifecycleOwner owner) {
      if (attached) return;
      attached = true;
      app.openCar();
      app.refreshCar = this::subscribe;
      subscribe();
    }

    private boolean permitted(int i) {
      return getCarContext().checkSelfPermission(TripApp.CAR_PERMISSIONS[i])
          == PackageManager.PERMISSION_GRANTED;
    }

    private ArrayList<String> missing() {
      ArrayList<String> result = new ArrayList<>();
      for (int i = 0; i < 3; i++) if (!permitted(i)) result.add(TripApp.CAR_PERMISSIONS[i]);
      return result;
    }

    void subscribe() {
      if (!attached) return;
      try {
        info = getCarContext().getCarService(CarHardwareManager.class).getCarInfo();
      } catch (RuntimeException e) {
        java.util.Arrays.fill(app.carStatus, "Нет поддержки");
        return;
      }
      for (int i = 0; i < 3; i++) {
        if (listening[i]) continue;
        if (!permitted(i)) {
          app.carStatus[i] = "Нет доступа";
          continue;
        }
        try {
          app.carStatus[i] = "Ожидание";
          if (i == 0) info.addMileageListener(main, mileage);
          if (i == 1) info.addSpeedListener(main, speed);
          if (i == 2) info.addEnergyLevelListener(main, energy);
          listening[i] = true;
        } catch (SecurityException denied) {
          app.carStatus[i] = "Нет доступа";
        } catch (RuntimeException unsupported) {
          app.carStatus[i] = "Недоступно";
        }
      }
    }

    void accept(int index, CarValue<Float> value) {
      if (!attached) return;
      Float num = value.getValue();
      if (value.getStatus() == CarValue.STATUS_SUCCESS && num != null && Float.isFinite(num)) {
        app.carData(index, num, value.getTimestampMillis());
      } else {
        app.carStatus[index] =
            value.getStatus() == CarValue.STATUS_UNIMPLEMENTED ? "Нет поддержки" : "Нет данных";
      }
    }

    @Override
    public void onStart(LifecycleOwner owner) {
      handler.removeCallbacks(tick);
      handler.postDelayed(tick, 5000L);
    }

    @Override
    public void onStop(LifecycleOwner owner) {
      handler.removeCallbacks(tick);
    }

    @Override
    public void onDestroy(LifecycleOwner owner) {
      if (!attached) return;
      attached = false;
      handler.removeCallbacksAndMessages(null);
      if (info != null) {
        for (int i = 0; i < 3; i++) {
          if (!listening[i]) continue;
          try {
            if (i == 0) info.removeMileageListener(mileage);
            if (i == 1) info.removeSpeedListener(speed);
            if (i == 2) info.removeEnergyLevelListener(energy);
          } catch (RuntimeException ignored) {
            /* Host has already disconnected. */
          }
        }
      }
      app.closeCar();
    }

    private void permissions() {
      ArrayList<String> required = missing();
      if (required.isEmpty()) return;
      try {
        getCarContext()
            .requestPermissions(
                required,
                (granted, rejected) -> {
                  if (attached) {
                    subscribe();
                    invalidate();
                  }
                });
      } catch (RuntimeException ex) {
        CarToast.makeText(
                getCarContext(), "Разреши доступ на телефоне на стоянке", CarToast.LENGTH_LONG)
            .show();
      }
    }

    void stations() {
      try {
        getCarContext()
            .startCarApp(
                new Intent(
                    CarContext.ACTION_NAVIGATE, Uri.parse("geo:0,0?q=" + Uri.encode("АЗС"))));
      } catch (RuntimeException e) {
        CarToast.makeText(getCarContext(), "Навигатор недоступен", CarToast.LENGTH_SHORT).show();
      }
    }

    private static Row row(String name, String value) {
      return new Row.Builder().setTitle(name).addText(value).build();
    }

    static Pane.Builder readings(Trip.Reading r) {
      String path = Double.isFinite(r.distance) ? Trip.show(r.distance) + " км" : "Нет данных";
      if (Double.isFinite(r.odometer)) path += "  ·  Всего " + Trip.show(r.odometer) + " км";
      String speedText = Double.isFinite(r.average) ? Trip.show(r.average) + " км/ч" : "—";
      String burn = Double.isFinite(r.consumption) ? r.fuelText() + " л/100 км" : r.note;
      return new Pane.Builder()
          .addRow(row("Пробег за поездку", path))
          .addRow(row("Средняя скорость", speedText))
          .addRow(row("Средний расход · оценка", burn));
    }

    @SuppressWarnings("deprecation")
    @Override
    public Template onGetTemplate() {
      Pane.Builder pane =
          readings(app.read())
              .addAction(
                  new Action.Builder()
                      .setTitle("АЗС рядом")
                      .setOnClickListener(this::stations)
                      .build());
      if (!missing().isEmpty()) {
        pane.addAction(
            new Action.Builder()
                .setTitle("Доступ")
                .setOnClickListener(ParkedOnlyOnClickListener.create(this::permissions))
                .build());
      }
      return new PaneTemplate.Builder(pane.build())
          .setTitle("My Garage · Поездка")
          .setHeaderAction(Action.APP_ICON)
          .build();
    }
  }
}

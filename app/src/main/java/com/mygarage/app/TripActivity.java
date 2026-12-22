package com.mygarage.app;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import java.util.ArrayList;

public final class TripActivity extends Activity {
  static final int BG = 0xff080f1c,
      CARD = 0xff101e31,
      EDGE = 0xff223349,
      TEXT = 0xfff2f7ff,
      DIM = 0xffa1b3c9,
      MINT = 0xff57dfd2,
      BLUE = 0xff81baff,
      GOLD = 0xffffca7b;
  static final int W = -1, H = -2;
  private TripApp app;
  private boolean demo;
  private int progress = 100;
  private final Handler clock = new Handler(Looper.getMainLooper());
  private final Runnable update =
      new Runnable() {
        @Override
        public void run() {
          refresh();
          clock.postDelayed(this, 1000);
        }
      };
  private LinearLayout root, preview, live;
  private TextView badge,
      tabTrip,
      tabDemo,
      mode,
      km,
      odo,
      time,
      speed,
      burn,
      fuelHint,
      status,
      details,
      gpsButton,
      obdButton,
      obdText,
      clear,
      sliderTitle;
  private SeekBar slider;

  private int dp(int a) {
    return Math.round(a * getResources().getDisplayMetrics().density);
  }

  private GradientDrawable box(int color, int border, int r) {
    GradientDrawable b = new GradientDrawable();
    b.setColor(color);
    if (border != 0) b.setStroke(dp(1), border);
    b.setCornerRadius(dp(r));
    return b;
  }

  private LinearLayout group(boolean vertical) {
    LinearLayout l = new LinearLayout(this);
    l.setOrientation(vertical ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
    if (!vertical) l.setGravity(Gravity.CENTER_VERTICAL);
    return l;
  }

  private void put(LinearLayout l, View v, int width, int height, int top, int left, float weight) {
    LinearLayout.LayoutParams p =
        new LinearLayout.LayoutParams(
            width > 0 ? dp(width) : width, height > 0 ? dp(height) : height, weight);
    p.topMargin = dp(top);
    p.leftMargin = dp(left);
    l.addView(v, p);
  }

  private void add(LinearLayout l, View v, int top) {
    put(l, v, W, H, top, 0, 0);
  }

  private void flex(LinearLayout l, View v, int left) {
    put(l, v, 0, H, 0, left, 1f);
  }

  private void pad(View v, int horizontal, int vertical) {
    v.setPadding(dp(horizontal), dp(vertical), dp(horizontal), dp(vertical));
  }

  private TextView label(String s, int size, int color, boolean bold) {
    TextView t = new TextView(this);
    t.setText(s);
    t.setTextSize(size);
    t.setTextColor(color);
    t.setIncludeFontPadding(false);
    t.setTypeface(Typeface.create(bold ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
    t.setFontFeatureSettings("tnum");
    t.setLineSpacing(0, 1.13f);
    return t;
  }

  private TextView button(String text, int fill, int color, Runnable job) {
    TextView v = label(text, 15, color, true);
    v.setBackground(box(fill, 0, 15));
    pad(v, 12, 12);
    v.setMinHeight(dp(49));
    v.setGravity(Gravity.CENTER);
    v.setOnClickListener(x -> job.run());
    v.setFocusable(true);
    v.setAccessibilityDelegate(
        new View.AccessibilityDelegate() {
          @Override
          public void onInitializeAccessibilityNodeInfo(
              View host, android.view.accessibility.AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(host, info);
            info.setClassName("android.widget.Button");
          }
        });
    return v;
  }

  private LinearLayout panel() {
    LinearLayout l = group(true);
    l.setBackground(box(CARD, EDGE, 21));
    pad(l, 17, 16);
    return l;
  }

  private TextView number(int size) {
    TextView t = label("—", size, TEXT, true);
    t.setMaxLines(1);
    t.setAutoSizeTextTypeUniformWithConfiguration(16, size, 1, TypedValue.COMPLEX_UNIT_SP);
    t.setMinHeight(dp(size + 4));
    t.setLetterSpacing(-0.025f);
    return t;
  }

  @Override
  protected void onCreate(Bundle state) {
    super.onCreate(state);
    app = (TripApp) getApplication();
    app.selectActive();
    demo = state != null && state.getBoolean("demo");
    progress = state != null ? state.getInt("progress", 100) : 100;
    ScrollView scroll = new ScrollView(this);
    scroll.setBackgroundColor(BG);
    scroll.setFillViewport(true);
    scroll.setVerticalScrollBarEnabled(false);
    scroll.setOnApplyWindowInsetsListener(
        (v, i) -> {
          if (Build.VERSION.SDK_INT >= 30) {
            android.graphics.Insets in =
                i.getInsets(
                    android.view.WindowInsets.Type.systemBars()
                        | android.view.WindowInsets.Type.displayCutout());
            v.setPadding(in.left, in.top, in.right, in.bottom);
          }
          return i;
        });
    if (Build.VERSION.SDK_INT >= 30) getWindow().setDecorFitsSystemWindows(false);
    root = group(true);
    pad(root, 18, 20);
    FrameLayout.LayoutParams frame =
        new FrameLayout.LayoutParams(
            Math.min(getResources().getDisplayMetrics().widthPixels, dp(650)),
            H,
            Gravity.CENTER_HORIZONTAL);
    scroll.addView(root, frame);
    LinearLayout top = group(false);
    ImageView logo = new ImageView(this);
    logo.setImageResource(R.drawable.garage);
    logo.setClipToOutline(true);
    logo.setBackground(box(CARD, 0, 12));
    put(top, logo, 40, 40, 0, 0, 0);
    flex(top, label("My Garage", 23, TEXT, true), 10);
    badge = label("‹  НАЗАД", 11, MINT, true);
    badge.setOnClickListener(v -> finish());
    badge.setLetterSpacing(.10f);
    badge.setBackground(box(0xff102e38, 0xff1d4e57, 20));
    pad(badge, 12, 7);
    put(top, badge, H, H, 0, 0, 0);
    add(root, top, 0);

    if (!app.vehicleName.isEmpty()) add(root, label(app.vehicleName, 17, MINT, true), 13);
    LinearLayout tabs = group(false);
    tabs.setBackground(box(0xff101c2b, EDGE, 17));
    pad(tabs, 4, 4);
    tabTrip = button("Поездка", 0, TEXT, () -> select(false));
    tabDemo = button("Демо", 0, TEXT, () -> select(true));
    flex(tabs, tabTrip, 0);
    flex(tabs, tabDemo, 4);
    add(root, tabs, 19);
    mode = label("", 12, DIM, true);
    mode.setLetterSpacing(.055f);
    add(root, mode, 20);

    LinearLayout hero = panel();
    GradientDrawable heroBg =
        new GradientDrawable(
            GradientDrawable.Orientation.TL_BR, new int[] {0xff133345, 0xff102334, 0xff101e31});
    heroBg.setStroke(dp(1), 0xff295064);
    heroBg.setCornerRadius(dp(23));
    hero.setBackground(heroBg);
    LinearLayout summary = group(false), main = group(true);
    add(main, label("Пробег за поездку", 15, 0xffc4dbe8, true), 0);
    LinearLayout distance = group(false);
    distance.setGravity(Gravity.BOTTOM);
    km = number(46);
    int screen = getResources().getConfiguration().screenWidthDp;
    km.setMaxWidth(
        dp(Math.max(102, Math.min(310, screen - 124 - Math.max(74, Math.min(129, screen - 282))))));
    put(distance, km, H, H, 0, 0, 0);
    TextView unit = label("км", 19, MINT, true);
    unit.setPadding(0, 0, 0, dp(5));
    put(distance, unit, H, H, 0, 7, 0);
    add(main, distance, 7);
    flex(summary, main, 0);
    int artWidth =
        Math.min(129, Math.max(74, getResources().getConfiguration().screenWidthDp - 282));
    put(
        summary,
        new ClusterArt(this, ClusterArt.ROAD, MINT),
        artWidth,
        (int) (artWidth * .73f),
        0,
        4,
        0);
    add(hero, summary, 0);
    View divider = new View(this);
    divider.setBackgroundColor(0xff2b4458);
    put(hero, divider, W, 1, 15, 0, 0);
    LinearLayout sub = group(false);
    put(sub, new ClusterArt(this, ClusterArt.CLOCK, MINT), 17, 17, 0, 0, 0);
    time = label("", 14, TEXT, true);
    put(sub, time, H, H, 0, 7, 0);
    odo = label("", 13, 0xffbad0df, false);
    odo.setGravity(Gravity.END);
    flex(sub, odo, 10);
    add(hero, sub, 13);
    add(root, hero, 9);
    LinearLayout metrics = group(false);
    speed = instrument(metrics, ClusterArt.SPEED, BLUE, "Средняя скорость", "км/ч", 0);
    burn = instrument(metrics, ClusterArt.PUMP, GOLD, "Средний расход", "л/100 км", 10);
    add(root, metrics, 11);
    fuelHint = label("", 13, DIM, false);
    add(root, fuelHint, 11);

    preview = panel();
    sliderTitle = label("", 16, TEXT, true);
    add(preview, sliderTitle, 0);
    slider = new SeekBar(this);
    slider.setContentDescription("Прогресс демонстрационной поездки");
    slider.setMax(100);
    slider.setProgress(progress);
    slider.setOnSeekBarChangeListener(
        new SeekBar.OnSeekBarChangeListener() {
          @Override
          public void onStartTrackingTouch(SeekBar s) {}

          @Override
          public void onStopTrackingTouch(SeekBar s) {}

          @Override
          public void onProgressChanged(SeekBar s, int value, boolean user) {
            progress = value;
            refresh();
          }
        });
    put(preview, slider, W, 49, 5, 0, 0);
    add(
        preview,
        label(
            "Передвинь ползунок. На учебной поездке бак 50 л, а уровень топлива падает с 82 до"
                + " 73%.",
            14, DIM, false),
        0);
    add(
        preview,
        button("Посмотреть экран Android Auto", 0xff203858, MINT, this::showCarPreview),
        15);
    add(root, preview, 18);

    live = group(true);
    LinearLayout connect = panel();
    status = label("", 16, TEXT, true);
    add(connect, status, 0);
    details = label("", 14, DIM, false);
    add(connect, details, 7);
    add(connect, button("Данные автомобиля", 0xff203858, BLUE, this::settings), 13);
    add(live, connect, 0);
    gpsButton = button("", MINT, BG, this::toggleGPS);
    add(live, gpsButton, 12);
    obdButton =
        button(
            "",
            0xff203858,
            BLUE,
            () -> {
              if (app.obd) app.obdStatus = "";
              ObdService.toggle(this);
            });
    add(live, obdButton, 10);
    obdText = label("", 13, DIM, false);
    add(live, obdText, 7);
    clear = button("Очистить результат", 0, DIM, this::forget);
    add(live, clear, 6);
    add(
        live,
        label(
            "GPS считает путь и скорость. Координаты не сохраняются. Настраивай приложение на"
                + " стоянке.",
            13,
            DIM,
            false),
        10);
    add(root, live, 17);
    setContentView(scroll);
    select(demo);
  }

  private TextView instrument(
      LinearLayout parent, int icon, int color, String title, String unit, int left) {
    LinearLayout p = panel();
    LinearLayout head = group(false);
    put(head, new ClusterArt(this, icon, color), 23, 23, 0, 0, 0);
    TextView units = label(unit, 13, color, true);
    units.setGravity(Gravity.END);
    flex(head, units, 4);
    add(p, head, 0);
    TextView value = number(32);
    add(p, value, 11);
    TextView cap = label(title, 13, DIM, false);
    cap.setAutoSizeTextTypeUniformWithConfiguration(11, 14, 1, TypedValue.COMPLEX_UNIT_SP);
    cap.setMaxLines(1);
    cap.setMinHeight(dp(20));
    add(p, cap, 3);
    flex(parent, p, left);
    return value;
  }

  void select(boolean value) {
    demo = value;
    preview.setVisibility(demo ? View.VISIBLE : View.GONE);
    live.setVisibility(demo ? View.GONE : View.VISIBLE);
    for (TextView t : new TextView[] {tabTrip, tabDemo}) {
      boolean current = (t == tabDemo) == demo;
      t.setBackground(box(current ? 0xff233852 : 0, 0, 13));
      t.setTextColor(current ? TEXT : DIM);
      t.setSelected(current);
    }
    refresh();
  }

  void refresh() {
    Trip.Reading r = demo ? Trip.demo(progress) : app.read();
    mode.setTextColor(demo ? GOLD : app.active() ? MINT : DIM);
    mode.setText(
        demo
            ? "ДЕМО  /  УЧЕБНЫЕ ДАННЫЕ"
            : app.active()
                ? "ИДЁТ ПОЕЗДКА"
                : app.hasLast() ? "ПОСЛЕДНЯЯ ПОЕЗДКА" : "ДО НАЧАЛА ПОЕЗДКИ");
    km.setText(Trip.show(r.distance));
    speed.setText(Trip.show(r.average));
    burn.setText(r.fuelText());
    time.setText(Trip.clock(r.seconds));
    odo.setText("Одометр  " + Trip.show(r.odometer) + " км");
    fuelHint.setText(
        (demo ? "" : app.active() || app.hasLast() ? r.source + "   ·   " : "") + r.note);
    if (demo) {
      sliderTitle.setText("Поездка  ·  " + progress + "%");
      return;
    }
    status.setText(app.connected() ? "Android Auto подключён" : "Android Auto не подключён");
    details.setText(
        app.connected()
            ? "Одометр — "
                + app.carStatus[0]
                + "\nСкорость — "
                + app.carStatus[1]
                + "\nТопливо — "
                + (Double.isFinite(r.level) ? Trip.show(r.level) + "%" : app.carStatus[2])
            : app.gps
                ? app.gpsStatus
                : "Для проверки без машины открой «Демо» или запусти GPS на телефоне.");
    gpsButton.setText(
        app.gps ? "Остановить GPS" : app.connected() ? "Добавить GPS" : "Начать поездку с GPS");
    obdButton.setText(app.obd ? "Отключить OBD2" : "Подключить OBD2 по Bluetooth");
    obdText.setText(app.obdStatus);
    obdText.setVisibility(app.obdStatus.isEmpty() ? View.GONE : View.VISIBLE);
    clear.setVisibility(!app.active() && app.hasLast() ? View.VISIBLE : View.GONE);
  }

  private void showCarPreview() {
    // Present the actual Android Auto pane contents without needing a car host.
    var pane = TripCarService.Dashboard.readings(Trip.demo(progress)).build();
    LinearLayout preview = group(true);
    pad(preview, 21, 14);
    add(preview, label("ДЕМО  /  ANDROID AUTO", 12, GOLD, true), 0);
    LinearLayout rows = panel();
    int n = 0;
    for (var row : pane.getRows()) {
      if (n++ > 0) {
        View divider = new View(this);
        divider.setBackgroundColor(EDGE);
        put(rows, divider, W, 1, 14, 0, 0);
      }
      add(rows, label(row.getTitle().toString(), 14, DIM, false), n == 1 ? 0 : 14);
      add(rows, label(row.getTexts().get(0).toString(), 18, TEXT, true), 6);
    }
    add(preview, rows, 14);
    add(
        preview,
        label(
            "Так будут выглядеть данные поездки. Оформление экрана зависит от магнитолы.",
            14,
            DIM,
            false),
        14);
    ScrollView sc = new ScrollView(this);
    sc.addView(preview);
    AlertDialog dialog =
        new AlertDialog.Builder(this).setView(sc).setPositiveButton("Закрыть", null).create();
    dialog.show();
    dialog.getWindow().setBackgroundDrawable(box(BG, EDGE, 20));
  }

  private void settings() {
    LinearLayout content = group(true);
    pad(content, 22, 10);
    add(
        content,
        label(
            "Android Auto передаёт только доступные датчики. Разреши доступ к пробегу, скорости и"
                + " уровню топлива.",
            14,
            TEXT,
            false),
        0);
    CheckBox automatic = new CheckBox(this);
    automatic.setText("Переносить одометр в карточку после поездки");
    automatic.setTextColor(TEXT);
    automatic.setChecked(app.sync());
    automatic.setEnabled(!app.vehicleId.isEmpty());
    add(content, automatic, 12);
    add(
        content,
        label(
            "Только для выбранной машины. Проверь профиль до подключения. Уменьшение и скачки более"
                + " 3 000 км блокируются.",
            13,
            DIM,
            false),
        3);
    add(content, label("Объём бака, л", 14, MINT, true), 18);
    EditText input = new EditText(this);
    input.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
    input.setHint("Например, 50");
    input.setSingleLine(true);
    if (Double.isFinite(app.capacity())) input.setText(Double.toString(app.capacity()));
    add(content, input, 4);
    add(
        content,
        label(
            "При поддержке OBD2 расход считается по подаче топлива от 1 км. Для оценки по уровню"
                + " нужны объём бака, путь от 30 км и падение уровня минимум на 5 процентных"
                + " пунктов. Реальный расход может отличаться.",
            13,
            DIM,
            false),
        8);
    add(
        content,
        label(
            "Экран машины проверяется через тестовый канал Google Play или эмулятор Android Auto."
                + " Установка APK на телефон сама по себе его не включает.",
            13,
            DIM,
            false),
        12);
    ScrollView sc = new ScrollView(this);
    sc.addView(content);
    AlertDialog d =
        new AlertDialog.Builder(this)
            .setTitle("Данные автомобиля")
            .setView(sc)
            .setNegativeButton("Назад", null)
            .setPositiveButton("Сохранить", null)
            .setNeutralButton("Доступ", null)
            .create();
    d.show();
    d.getButton(AlertDialog.BUTTON_POSITIVE)
        .setOnClickListener(
            v -> {
              String raw = input.getText().toString().trim().replace(',', '.');
              double liters = Trip.NONE;
              if (!raw.isEmpty()) {
                try {
                  liters = Double.parseDouble(raw);
                } catch (NumberFormatException ignored) {
                }
                if (!(liters >= 5 && liters <= 1000)) {
                  input.setError("Укажи объём от 5 до 1000 л");
                  return;
                }
              }
              app.sync(automatic.isChecked());
              app.capacity(liters);
              d.dismiss();
              refresh();
            });
    d.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> requestCar());
  }

  private void requestCar() {
    ArrayList<String> need = new ArrayList<>();
    int found = 0;
    for (String p : TripApp.CAR_PERMISSIONS) {
      try {
        getPackageManager().getPermissionInfo(p, 0);
        found++;
      } catch (PackageManager.NameNotFoundException noPermission) {
        continue;
      }
      if (checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) need.add(p);
    }
    if (!need.isEmpty()) requestPermissions(need.toArray(new String[0]), 21);
    else
      notice(
          found == 0
              ? "Разрешения Android Auto недоступны на этом устройстве"
              : "Доступные разрешения уже выданы");
  }

  private void toggleGPS() {
    if (app.gps) {
      stopService(new Intent(this, GpsService.class));
      return;
    }
    ArrayList<String> permissions = new ArrayList<>();
    if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
        != PackageManager.PERMISSION_GRANTED) {
      permissions.add(Manifest.permission.ACCESS_COARSE_LOCATION);
      permissions.add(Manifest.permission.ACCESS_FINE_LOCATION);
    }
    if (Build.VERSION.SDK_INT >= 33
        && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED)
      permissions.add(Manifest.permission.POST_NOTIFICATIONS);
    if (!permissions.isEmpty()) requestPermissions(permissions.toArray(new String[0]), 22);
    else startGPS();
  }

  private void startGPS() {
    if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
        != PackageManager.PERMISSION_GRANTED) {
      notice("Для поездки нужно точное местоположение. Демо работает без разрешений.");
      return;
    }
    LocationManager m = getSystemService(LocationManager.class);
    if (m == null || !m.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
      new AlertDialog.Builder(this)
          .setMessage("Включи GPS и снова начни поездку.")
          .setNegativeButton("Закрыть", null)
          .setPositiveButton(
              "Настройки",
              (dialog, v) -> startActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)))
          .show();
      return;
    }
    try {
      startForegroundService(new Intent(this, GpsService.class));
    } catch (IllegalStateException | SecurityException ex) {
      notice("Не удалось запустить GPS. Проверь разрешения.");
    }
  }

  @Override
  public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
    super.onRequestPermissionsResult(code, permissions, results);
    if (code == ObdService.PERMISSION) {
      if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED)
        ObdService.toggle(this);
      else notice("Для адаптера нужен доступ к Bluetooth");
    }
    if (code == 22) startGPS();
    if (code == 21) {
      if (app.refreshCar != null) app.refreshCar.run();
      int granted = 0;
      for (String p : TripApp.CAR_PERMISSIONS)
        if (checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED) granted++;
      notice("Разрешений получено " + granted + " из 3");
    }
  }

  private void notice(String s) {
    Toast.makeText(this, s, Toast.LENGTH_LONG).show();
  }

  private void forget() {
    new AlertDialog.Builder(this)
        .setMessage("Удалить итог последней поездки?")
        .setNegativeButton("Отмена", null)
        .setPositiveButton(
            "Удалить",
            (d, i) -> {
              app.forget();
              refresh();
            })
        .show();
  }

  @Override
  protected void onSaveInstanceState(Bundle b) {
    super.onSaveInstanceState(b);
    b.putBoolean("demo", demo);
    b.putInt("progress", progress);
  }

  @Override
  protected void onResume() {
    super.onResume();
    clock.post(update);
  }

  @Override
  protected void onPause() {
    clock.removeCallbacks(update);
    super.onPause();
  }
}

package com.mygarage.app;

import android.app.*;
import android.content.*;
import android.os.*;
import android.view.Gravity;
import android.widget.*;
import org.json.*;

public class MainActivity extends Activity {
  int tab = 0;
  JSONArray expenses = new JSONArray();
  JSONArray trips = new JSONArray(), events = new JSONArray();
  JSONArray cars = new JSONArray();
  LinearLayout root;
  SharedPreferences prefs;

  final Manage manage = new Manage(this);
  private boolean loaded;

  void notice(String s) {
    Toast.makeText(this, s, Toast.LENGTH_LONG).show();
  }

  @Override
  public void onCreate(Bundle b) {
    super.onCreate(b);
    prefs = GarageData.prefs(this);
    if (b != null) {
      tab = b.getInt("tab", 0);
      garageDetails = b.getBoolean("details");
    }
    if (Build.VERSION.SDK_INT >= 30) getWindow().setDecorFitsSystemWindows(false);
    reload();
    show();
    Deadlines.check(this);
  }

  @Override
  protected void onSaveInstanceState(Bundle b) {
    b.putInt("tab", tab);
    b.putBoolean("details", garageDetails);
    super.onSaveInstanceState(b);
  }

  void reload() {
    try {
      JSONArray cc = GarageData.cars(this);
      JSONArray tt = new JSONArray(prefs.getString("trips", "[]")),
          ee = new JSONArray(prefs.getString("events", "[]")),
          xx = new JSONArray(prefs.getString("expenses", "[]"));
      GarageData.migrate(cc, prefs);
      GarageData.linkOldRows(xx, cc);
      GarageData.linkOldRows(tt, cc);
      cars = cc;
      trips = tt;
      events = ee;
      expenses = xx;
      loaded = true;
      prefs
          .edit()
          .putString("cars", cars.toString())
          .putString("trips", tt.toString())
          .putString("expenses", xx.toString())
          .apply();
    } catch (Exception e) {
      loaded = false;
    }
  }

  @Override
  public void onResume() {
    super.onResume();
    if (loaded
        && profileDraft == null
        && (!cars.toString().equals(prefs.getString("cars", "[]")) || tab == 5 || tab == 0)) {
      reload();
      show();
    }
    TripApp t = (TripApp) getApplication();
    if (loaded && profileDraft == null) {
      t.selectActive();
      String old = cars.toString();
      t.syncIfReady(cars);
      if (!old.equals(cars.toString())) show();
    }
    Deadlines.check(this);
  }

  @Override
  public void onBackPressed() {
    if (garageDetails) {
      garageDetails = false;
      show();
    } else if (tab != 0) {
      tab = 0;
      show();
    } else super.onBackPressed();
  }

  @Override
  public void onRequestPermissionsResult(int code, String[] p, int[] r) {
    super.onRequestPermissionsResult(code, p, r);
    if (code == 298) {
      Deadlines.check(this);
      show();
    }
  }

  void tripPanel() {
    if (activeCar() == null) {
      notice("Сначала добавьте автомобиль");
      return;
    }
    TripApp t = (TripApp) getApplication();
    t.selectActive();
    startActivity(new Intent(this, TripActivity.class));
  }

  void records(JSONObject c, JSONObject part, boolean documents) {
    startActivity(RecordsActivity.intent(this, c, documents ? "documents" : "history", part));
  }

  void save() {
    if (!loaded) return;
    prefs
        .edit()
        .putString("cars", cars.toString())
        .putString("trips", trips.toString())
        .putString("events", events.toString())
        .putString("expenses", expenses.toString())
        .apply();
    show();
  }

  int bg = 0xff07111f,
      panel = 0xff101f32,
      ink = 0xfff1f5f9,
      muted = 0xffa8b9cf,
      accent = 0xff60a5fa;
  float uiScale = 1f;

  int dp(float n) {
    return (int) (n * getResources().getDisplayMetrics().density * uiScale + 0.5f);
  }

  android.graphics.drawable.GradientDrawable shape(int color, int radius) {
    android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable();
    d.setColor(color);
    d.setCornerRadius(dp(radius));
    return d;
  }

  TextView text(String s, int size, int color) {
    TextView t = new TextView(this);
    t.setText(s);
    t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, dp(size));
    try {
      t.setTypeface(android.graphics.Typeface.createFromAsset(getAssets(), "Inter.ttf"));
    } catch (Exception ignored) {
    }
    t.setTextColor(color);
    return t;
  }

  void label(String s) {
    TextView t = text(s, 17, ink);
    t.setPadding(dp(12), dp(12), dp(12), dp(12));
    root.addView(t);
  }

  void card(String title, String detail) {
    LinearLayout c = new LinearLayout(this);
    c.setOrientation(LinearLayout.VERTICAL);
    c.setPadding(dp(16), dp(14), dp(16), dp(14));
    android.graphics.drawable.GradientDrawable cd = shape(panel, 18);
    cd.setStroke(dp(1), prefs.getBoolean("light", false) ? 0xffd5dfeb : 0xff233c57);
    c.setBackground(cd);
    TextView h = text(title, 16, ink);
    h.setTypeface(null, android.graphics.Typeface.BOLD);
    c.addView(h);
    TextView d = text(detail, 14, muted);
    d.setPadding(0, dp(8), 0, 0);
    c.addView(d);
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
    p.bottomMargin = dp(12);
    root.addView(c, p);
  }

  void button(String s, Runnable r) {
    TextView b = text(s, 15, accent);
    b.setGravity(17);
    b.setPadding(dp(12), dp(14), dp(12), dp(14));
    android.graphics.drawable.GradientDrawable bd = shape(panel, 12);
    bd.setStroke(dp(1), prefs.getBoolean("light", false) ? 0xffd5dfeb : 0xff28527a);
    b.setBackground(bd);
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
    p.bottomMargin = dp(8);
    root.addView(b, p);
    b.setOnClickListener(v -> r.run());
  }

  interface Submit {
    void run(String[] v) throws Exception;
  }

  void dialog(String title, String[] hints, Submit f) {
    LinearLayout l = new LinearLayout(this);
    l.setOrientation(LinearLayout.VERTICAL);
    l.setPadding(dp(22), dp(22), dp(22), dp(18));
    l.setBackground(shape(panel, 22));
    TextView h = text(title, 24, ink);
    h.setTypeface(null, android.graphics.Typeface.BOLD);
    l.addView(h);
    EditText[] es = new EditText[hints.length];
    for (int i = 0; i < hints.length; i++) {
      TextView caption = text(hints[i], 13, muted);
      caption.setPadding(0, dp(16), 0, dp(6));
      l.addView(caption);
      EditText e = new EditText(this);
      es[i] = e;
      e.setTextColor(ink);
      e.setHintTextColor(muted);
      e.setTextSize(16);
      e.setSingleLine(true);
      e.setPadding(dp(14), dp(12), dp(14), dp(12));
      e.setBackground(shape(bg, 12));
      if (hints[i].contains("км") || hints[i].contains("грн") || hints[i].equals("Километры"))
        e.setInputType(8194);
      l.addView(e, new LinearLayout.LayoutParams(-1, -2));
    }
    ScrollView scroll = new ScrollView(this);
    scroll.addView(l);
    Dialog d = new Dialog(this);
    d.setContentView(scroll);
    LinearLayout actions = new LinearLayout(this);
    actions.setPadding(0, dp(22), 0, 0);
    l.addView(actions);
    TextView cancel = text("Отмена", 15, muted), ok = text("Сохранить", 15, bg);
    for (TextView t : new TextView[] {cancel, ok}) {
      t.setGravity(17);
      t.setPadding(dp(8), dp(13), dp(8), dp(13));
      actions.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
    }
    ok.setBackground(shape(accent, 12));
    ok.setTypeface(null, android.graphics.Typeface.BOLD);
    cancel.setOnClickListener(v -> d.dismiss());
    ok.setOnClickListener(
        v -> {
          try {
            String[] values = new String[es.length];
            for (int i = 0; i < es.length; i++) {
              values[i] = es[i].getText().toString().trim();
              if (values[i].isEmpty()) {
                es[i].setError("Заполните поле");
                return;
              }
            }
            f.run(values);
            d.dismiss();
            save();
          } catch (Exception ex) {
            Toast.makeText(this, "Проверьте данные", Toast.LENGTH_SHORT).show();
          }
        });
    d.show();
    if (d.getWindow() != null) {
      d.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
      d.getWindow().setLayout(getResources().getDisplayMetrics().widthPixels - dp(40), -2);
      d.getWindow()
          .setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
    }
  }

  double n(String s) {
    double x = Double.parseDouble(s.replace(',', '.'));
    if (!Double.isFinite(x) || x < 0) throw new IllegalArgumentException();
    return x;
  }

  JSONObject activeCar() {
    return cars.optJSONObject(
        Math.max(0, Math.min(prefs.getInt("active_car", 0), cars.length() - 1)));
  }

  boolean belongs(JSONObject e) {
    JSONObject c = activeCar();
    return c != null
        && (e.has("carId")
            ? e.optString("carId").equals(c.optString("id"))
            : e.optString("car").equals(c.optString("name")));
  }

  void selectCar(int i) {
    garageDetails = false;
    prefs.edit().putInt("active_car", i).apply();
    tab = 0;
    show();
  }

  void show() {
    if (!loaded) {
      TextView problem =
          text(
              "Не удалось прочитать базу. Исходные данные сохранены. Не удаляйте приложение.",
              18,
              ink);
      problem.setBackgroundColor(bg);
      problem.setGravity(17);
      setContentView(problem);
      return;
    }
    float density = getResources().getDisplayMetrics().density;
    float width = getResources().getDisplayMetrics().widthPixels / density;
    float height = getResources().getDisplayMetrics().heightPixels / density;
    uiScale = Math.min(width / 390f, (height - 64f) / 800f);
    uiScale = Math.max(.65f, uiScale);
    if (prefs.getBoolean("light", false)) {
      bg = 0xffeef3f9;
      panel = 0xffffffff;
      ink = 0xff17243a;
      muted = 0xff52647b;
      accent = 0xff2563eb;
    } else {
      bg = 0xff090f19;
      panel = 0xff111e30;
      ink = 0xfff1f5f9;
      muted = 0xffa8b9cf;
      accent = 0xff60a5fa;
    }
    getWindow().setStatusBarColor(bg);
    getWindow().setNavigationBarColor(bg);
    LinearLayout shell = new LinearLayout(this);
    shell.setOrientation(LinearLayout.VERTICAL);
    shell.setBackgroundColor(bg);
    shell.setOnApplyWindowInsetsListener(
        (v, in) -> {
          if (Build.VERSION.SDK_INT >= 30) {
            android.graphics.Insets p =
                in.getInsets(
                    android.view.WindowInsets.Type.systemBars()
                        | android.view.WindowInsets.Type.displayCutout());
            v.setPadding(p.left, p.top, p.right, p.bottom);
          }
          return in;
        });
    LinearLayout header = new LinearLayout(this);
    header.setGravity(android.view.Gravity.CENTER_VERTICAL);
    header.setPadding(dp(20), dp(12), dp(20), dp(12));
    TextView brand = text("MY GARAGE", 22, accent);
    brand.setTypeface(brand.getTypeface(), android.graphics.Typeface.BOLD);
    header.addView(brand, new LinearLayout.LayoutParams(0, -2, 1));
    TextView version =
        text(
            "v"
                + BuildConfig.VERSION_NAME
                + (BuildConfig.APPLICATION_ID.endsWith(".preview") ? "   ТЕСТ" : ""),
            12,
            muted);
    header.addView(version);
    shell.addView(header);
    String[] names = {"Главная", "Гараж", "Т.О.", "Календарь", "Финансы", "Ещё"};
    TextView heading = text(names[tab], 26, ink);
    heading.setTypeface(null, android.graphics.Typeface.BOLD);
    heading.setPadding(dp(20), 0, dp(20), 0);
    if (tab == 1) {
      LinearLayout hr = new LinearLayout(this);
      hr.setGravity(android.view.Gravity.CENTER_VERTICAL);
      hr.addView(heading, new LinearLayout.LayoutParams(0, dp(40), 1));
      heading.setGravity(android.view.Gravity.CENTER_VERTICAL);
      NavIcon plus = new NavIcon(this, 9, accent);
      plus.setBackground(shape(panel, 12));
      LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(dp(40), dp(40));
      hp.rightMargin = dp(16);
      if (garageDetails) {
        TextView back = text("←  Назад", 16, accent);
        back.setGravity(17);
        back.setIncludeFontPadding(false);
        back.setTypeface(back.getTypeface(), android.graphics.Typeface.BOLD);
        back.setShadowLayer(dp(3), 0, 0, accent);
        android.graphics.drawable.GradientDrawable backBg = shape(panel, 12);
        backBg.setStroke(dp(1), 0xff31577d);
        back.setBackground(backBg);
        hp.width = dp(100);
        hr.addView(back, hp);
        back.setOnClickListener(
            v -> {
              garageDetails = false;
              show();
            });
      } else hr.addView(plus, hp);
      plus.setContentDescription("Добавить автомобиль");
      plus.setOnClickListener(v -> addVehicle());
      hr.setPadding(0, 0, 0, dp(12));
      shell.addView(hr);
    } else shell.addView(heading);
    ScrollView scroll = new ScrollView(this);
    root = new LinearLayout(this);
    root.setOrientation(LinearLayout.VERTICAL);
    root.setPadding(dp(16), 0, dp(16), dp(16));
    scroll.setFillViewport(false);
    scroll.setFocusable(false);
    root.setFocusableInTouchMode(true);
    scroll.addView(root);
    shell.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
    LinearLayout nav = new LinearLayout(this);
    nav.setBackgroundColor(panel);
    nav.setPadding(0, dp(8), 0, dp(8));
    android.view.View divider = new android.view.View(this);
    divider.setBackgroundColor(0xff2d7ece);
    shell.addView(divider, new LinearLayout.LayoutParams(-1, dp(1)));
    String[] shortNames = {"Главная", "Гараж", "Т.О.", "Календарь", "Финансы", "Ещё"};
    for (int i = 0; i < 6; i++) {
      final int index = i;
      LinearLayout item = new LinearLayout(this);
      item.setOrientation(LinearLayout.VERTICAL);
      item.setGravity(17);
      item.setPadding(0, dp(3), 0, dp(3));
      item.addView(
          new NavIcon(this, i, i == tab ? 0xff00baff : muted),
          new LinearLayout.LayoutParams(dp(24), dp(24)));
      TextView caption = text(shortNames[i], 10, i == tab ? 0xff00baff : muted);
      caption.setGravity(17);
      caption.setPadding(0, dp(5), 0, 0);
      if (i == 2) caption.setTranslationX(-dp(2));
      if (i == tab && !prefs.getBoolean("light", false))
        caption.setShadowLayer(dp(5), 0, 0, 0xff269dff);
      item.addView(caption);
      nav.addView(item, new LinearLayout.LayoutParams(0, -2, 1));
      item.setOnClickListener(
          v -> {
            garageDetails = false;
            tab = index;
            show();
          });
    }
    shell.addView(nav);
    setContentView(shell);
    if (Build.VERSION.SDK_INT >= 30 && getWindow().getInsetsController() != null) {
      final int bars =
          android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
              | android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS;
      getWindow()
          .getInsetsController()
          .setSystemBarsAppearance(
              GarageData.prefs(this).getBoolean("light", false) ? bars : 0, bars);
    }
    root.requestFocus();
    scroll.post(() -> scroll.scrollTo(0, 0));
    if (tab == 0) {
      dashboard();
    } else if (tab == 1) {
      if (garageDetails) {
        vehicleDetails();
      } else {
        for (int i = 0; i < cars.length(); i++) {
          JSONObject c = cars.optJSONObject(i);
          if (c != null) vehicleCard(c, i);
        }
        if (cars.length() == 0) label("Добавьте первый автомобиль кнопкой +");
      }
    } else if (tab == 2) {
      JSONObject c = activeCar();
      if (c == null) {
        card("Нет автомобиля", "Добавьте автомобиль в гараже");
        button(
            "Открыть гараж",
            () -> {
              tab = 1;
              show();
            });
      } else {
        card(c.optString("name"), c.optString("plate") + " • " + fmt(c.optDouble("km")) + " км");
        vehicleMaintenance(c);
      }
    } else if (tab == 3) {
      JSONObject selected = activeCar();
      if (selected != null) {
        button(
            "Документы   ·   " + selected.optString("name"), () -> records(selected, null, true));
        JSONArray docs = selected.optJSONArray("documents");
        java.util.ArrayList<JSONObject> ordered = new java.util.ArrayList<>();
        for (int i = 0; docs != null && i < docs.length(); i++)
          if (docs.optJSONObject(i) != null) ordered.add(docs.optJSONObject(i));
        java.util.Collections.sort(
            ordered, java.util.Comparator.comparing(o -> o.optString("date")));
        for (JSONObject doc : ordered) {
          card(
              doc.optString("name"),
              Deadlines.date(doc)
                  + "   ·   "
                  + Deadlines.status(Deadlines.remaining(doc, java.time.LocalDate.now())));
          root.getChildAt(root.getChildCount() - 1)
              .setOnClickListener(v -> records(selected, null, true));
        }
      } else label("Чтобы вести документы, добавьте автомобиль в гараж");
      CalendarView calendar =
          new CalendarView(
              new android.view.ContextThemeWrapper(
                  this,
                  prefs.getBoolean("light", false)
                      ? android.R.style.Theme_Material_Light
                      : android.R.style.Theme_Material));
      root.addView(calendar);
      final String[] date = {
        new java.text.SimpleDateFormat("dd.MM.yyyy", java.util.Locale.getDefault())
            .format(new java.util.Date())
      };
      calendar.setOnDateChangeListener(
          (v, y, m, d) ->
              date[0] = String.format(java.util.Locale.ROOT, "%02d.%02d.%04d", d, m + 1, y));
      button(
          "Запланировать обслуживание",
          () ->
              dialog(
                  "ТО на " + date[0],
                  new String[] {"Название работы"},
                  v -> {
                    JSONObject e = new JSONObject();
                    e.put("name", v[0]);
                    if (selected != null) e.put("carId", selected.optString("id"));
                    e.put("date", date[0]);
                    events.put(e);
                  }));
      for (int i = 0; i < events.length(); i++) {
        JSONObject e = events.optJSONObject(i);
        if (e != null && (!e.has("carId") || belongs(e)))
          card(e.optString("name"), e.optString("date"));
      }
    } else if (tab == 4) {
      finance();
    } else {
      button("Поездка   ·   Android Auto и OBD2", this::tripPanel);
      manage.render();
    }
  }

  String tripHistory() {
    StringBuilder b = new StringBuilder();
    for (int i = trips.length() - 1; i >= 0; i--) {
      JSONObject t = trips.optJSONObject(i);
      if (t != null && belongs(t))
        b.append(t.optString("car"))
            .append(" • ")
            .append(t.optDouble("km"))
            .append(" км • ")
            .append(t.optString("date"))
            .append("\n");
    }
    return b.length() == 0 ? "Нет поездок" : b.toString();
  }

  boolean garageDetails = false;
  JSONObject profileDraft;
  boolean creatingProfile;
  AlertDialog profileDialog;
  TextView[] photoLabels;

  void addVehicle() {
    JSONObject c = new JSONObject();
    try {
      c.put("id", java.util.UUID.randomUUID().toString());
      c.put("parts", new JSONArray());
    } catch (Exception ignored) {
    }
    profileForm(c, true);
  }

  boolean incomplete(JSONObject c) {
    for (String k :
        new String[] {
          "name",
          "plate",
          "km",
          "photo",
          "docFront",
          "docBack",
          "vin",
          "engine",
          "price",
          "releaseDate",
          "volume",
          "grossMass",
          "emptyMass"
        }) if (c.isNull(k) || c.optString(k, "").trim().isEmpty()) return true;
    double km = c.optDouble("km", Double.NaN), price = c.optDouble("price", Double.NaN);
    return !Double.isFinite(km)
        || km < 0
        || !Double.isFinite(price)
        || price < 0
        || !Double.isFinite(c.optDouble("volume"))
        || c.optDouble("volume") <= 0
        || !Double.isFinite(c.optDouble("grossMass"))
        || !Double.isFinite(c.optDouble("emptyMass"))
        || c.optDouble("emptyMass") <= 0
        || c.optDouble("grossMass") < c.optDouble("emptyMass");
  }

  void profileForm(JSONObject c, boolean fresh) {
    profileDraft = c;
    creatingProfile = fresh;
    LinearLayout l = new LinearLayout(this);
    l.setOrientation(LinearLayout.VERTICAL);
    l.setPadding(dp(18), dp(12), dp(18), dp(12));
    l.setBackgroundColor(panel);
    String[] keys =
        fresh
            ? new String[] {"name", "plate", "km"}
            : new String[] {
              "name",
              "plate",
              "km",
              "vin",
              "engine",
              "price",
              "releaseDate",
              "volume",
              "grossMass",
              "emptyMass"
            };
    String[] hints = {
      "Название автомобиля *",
      "Госномер *",
      "Пробег, км *",
      "VIN",
      "Двигатель",
      "Цена покупки, грн",
      "Дата выпуска",
      "Объём двигателя, л",
      "Полная масса, кг",
      "Масса без нагрузки, кг"
    };
    EditText[] fields = new EditText[keys.length];
    for (int i = 0; i < keys.length; i++) {
      TextView fieldLabel = text(hints[i], 15, accent);
      fieldLabel.setTypeface(fieldLabel.getTypeface(), android.graphics.Typeface.BOLD);
      fieldLabel.setPadding(0, dp(12), 0, dp(7));
      l.addView(fieldLabel);
      EditText e = new EditText(this);
      e.setTextColor(ink);
      e.setHintTextColor(muted);
      e.setSingleLine(true);
      if (i == 2 || i == 5 || i >= 7) e.setInputType(8194);
      try {
        e.setTypeface(android.graphics.Typeface.createFromAsset(getAssets(), "Inter.ttf"));
      } catch (Exception ignored) {
        e.setTypeface(
            android.graphics.Typeface.create(
                "sans-serif-medium", android.graphics.Typeface.NORMAL));
      }
      e.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, dp(18));
      e.setText(c.isNull(keys[i]) ? "" : c.optString(keys[i]));
      e.setPadding(dp(14), dp(12), dp(14), dp(12));
      android.graphics.drawable.GradientDrawable normal = shape(bg, 12);
      normal.setStroke(dp(1), 0xff31577d);
      android.graphics.drawable.GradientDrawable focused = shape(bg, 12);
      focused.setStroke(dp(2), accent);
      android.graphics.drawable.StateListDrawable fieldBg =
          new android.graphics.drawable.StateListDrawable();
      fieldBg.addState(new int[] {android.R.attr.state_focused}, focused);
      fieldBg.addState(new int[] {}, normal);
      e.setBackground(fieldBg);
      fields[i] = e;
      l.addView(e, new LinearLayout.LayoutParams(-1, -2));
    }
    Catalog.Picker picker = new Catalog.Picker(this, l, c, fields[0]);
    String[] pk = {"photo", "docFront", "docBack"};
    String[] names = {
      "Фото автомобиля", "Техпаспорт — лицевая сторона", "Техпаспорт — обратная сторона"
    };
    photoLabels = new TextView[3];
    for (int i = 0; i < 3; i++) {
      final int j = i;
      LinearLayout photoRow = new LinearLayout(this);
      photoRow.setGravity(16);
      photoRow.setPadding(dp(12), dp(14), dp(12), dp(14));
      android.graphics.drawable.GradientDrawable photoBg = shape(bg, 14);
      photoBg.setStroke(dp(1), 0xff31577d);
      photoRow.setBackground(photoBg);
      LinearLayout.LayoutParams pr = new LinearLayout.LayoutParams(-1, -2);
      pr.topMargin = dp(10);
      l.addView(photoRow, pr);
      photoRow.addView(
          new NavIcon(this, i == 0 ? 15 : 16, accent),
          new LinearLayout.LayoutParams(dp(28), dp(28)));
      TextView t = text(names[i] + (c.optString(pk[i]).isEmpty() ? "  +" : "  ✓"), 18, ink);
      t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD);
      t.setPadding(dp(12), 0, dp(6), 0);
      photoRow.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
      photoLabels[i] = t;
      TextView arrow = text("›", 24, accent);
      photoRow.addView(arrow);
      photoRow.setOnClickListener(
          v -> {
            prefs
                .edit()
                .putString("photo_target", c.optString("id"))
                .putString("photo_field", pk[j])
                .apply();
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.setType("image/*");
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            startActivityForResult(intent, 91);
          });
    }
    ScrollView sc = new ScrollView(this);
    sc.addView(l);
    profileDialog =
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle(fresh ? "Добавить автомобиль" : "Редактировать профиль")
            .setView(sc)
            .setNegativeButton("Отмена", null)
            .setPositiveButton("Сохранить", null)
            .create();
    profileDialog.show();
    profileDialog.getWindow().setBackgroundDrawable(shape(panel, 18));
    profileDialog.getButton(-1).setTextColor(accent);
    profileDialog.getButton(-2).setTextColor(accent);
    profileDialog
        .getButton(-1)
        .setOnClickListener(
            v -> {
              try {
                for (int i = 0; i < 3; i++)
                  if (fields[i].getText().toString().trim().isEmpty()) throw new Exception();
                double km = Double.parseDouble(fields[2].getText().toString().replace(',', '.'));
                if (!Double.isFinite(km) || km < 0) throw new Exception();
                if (!fresh) {
                  for (int j : new int[] {5, 7, 8, 9}) {
                    String z = fields[j].getText().toString().trim();
                    if (!z.isEmpty()) {
                      double value = n(z);
                      if (j >= 7 && value <= 0) throw new Exception();
                    }
                  }
                  String g = fields[8].getText().toString().trim(),
                      e = fields[9].getText().toString().trim();
                  if (!g.isEmpty() && !e.isEmpty() && n(g) < n(e)) {
                    Toast.makeText(
                            this, "Полная масса меньше массы без нагрузки", Toast.LENGTH_SHORT)
                        .show();
                    return;
                  }
                }
                for (int i = 0; i < keys.length; i++) {
                  String val = fields[i].getText().toString().trim();
                  if (i == 2) c.put(keys[i], km);
                  else if (i == 5 || i >= 7) {
                    if (val.isEmpty()) c.remove(keys[i]);
                    else {
                      double price = Double.parseDouble(val.replace(',', '.'));
                      if (!Double.isFinite(price) || price < 0) throw new Exception();
                      c.put(keys[i], price);
                    }
                  } else c.put(keys[i], val);
                }
                picker.apply(c);
                if (fresh) {
                  cars.put(c);
                  prefs.edit().putInt("active_car", cars.length() - 1).apply();
                } else {
                  for (int j = 0; j < cars.length(); j++)
                    if (c.optString("id").equals(cars.getJSONObject(j).optString("id"))) {
                      JSONObject previous = cars.getJSONObject(j);
                      cars.put(j, c);
                      for (String key : pk)
                        if (!previous.optString(key).equals(c.optString(key)))
                          try {
                            FilesBox.photo(this, previous.optString(key)).delete();
                          } catch (Exception ignored) {
                          }
                      break;
                    }
                }
                profileDraft = null;
                profileDialog.dismiss();
                save();
                if (!fresh && !incomplete(c))
                  Toast.makeText(this, "Профиль заполнен", Toast.LENGTH_SHORT).show();
              } catch (Exception e) {
                Toast.makeText(this, "Проверьте обязательные поля", Toast.LENGTH_SHORT).show();
              }
            });
    profileDialog.setOnDismissListener(
        d -> {
          if (profileDraft == c) {
            JSONObject original = GarageData.find(cars, c.optString("id"));
            for (String k : pk)
              if (original == null || !original.optString(k).equals(c.optString(k))) {
                try {
                  FilesBox.photo(this, c.optString(k)).delete();
                } catch (Exception ignored) {
                }
              }
          }
          profileDraft = null;
        });
  }

  void vehicleCard(JSONObject c, int index) {
    LinearLayout row = new LinearLayout(this);
    row.setGravity(android.view.Gravity.CENTER_VERTICAL);
    row.setPadding(dp(12), dp(12), dp(12), dp(12));
    android.graphics.drawable.GradientDrawable d = shape(panel, 18);
    d.setStroke(dp(c == activeCar() ? 2 : 1), c == activeCar() ? 0xff62b6ff : 0xff233c57);
    android.widget.FrameLayout cardFrame = new android.widget.FrameLayout(this);
    cardFrame.setBackground(d);
    LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, dp(128));
    rp.bottomMargin = dp(12);
    root.addView(cardFrame, rp);
    android.widget.FrameLayout.LayoutParams body =
        new android.widget.FrameLayout.LayoutParams(-1, -1);
    cardFrame.addView(row, body);
    ImageView image = new ImageView(this);
    image.setScaleType(ImageView.ScaleType.FIT_CENTER);
    image.setBackground(shape(0xff192b40, 12));
    String uri = c.optString("photo");
    if (!uri.isEmpty())
      try {
        image.setImageURI(android.net.Uri.parse(uri));
      } catch (Exception ignored) {
      }
    LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(dp(88), dp(78));
    ip.rightMargin = dp(14);
    row.addView(image, ip);
    if (image.getDrawable() == null) {
      android.widget.FrameLayout placeholder = new android.widget.FrameLayout(this);
      row.removeView(image);
      placeholder.setBackground(shape(0xff192b40, 12));
      row.addView(placeholder, ip);
      placeholder.addView(
          new Catalog.Badge(this, Catalog.key(c)), new FrameLayout.LayoutParams(-1, -1, 17));
    } else {
      row.removeView(image);
      FrameLayout cover = new FrameLayout(this);
      row.addView(cover, ip);
      image.setScaleType(ImageView.ScaleType.CENTER_CROP);
      image.setClipToOutline(true);
      cover.addView(image, new FrameLayout.LayoutParams(-1, -1));
      cover.addView(
          new Catalog.Badge(this, Catalog.key(c)),
          new FrameLayout.LayoutParams(dp(29), dp(29), Gravity.BOTTOM | Gravity.END));
    }
    LinearLayout info = new LinearLayout(this);
    info.setOrientation(LinearLayout.VERTICAL);
    row.addView(info, new LinearLayout.LayoutParams(0, -2, 1));
    TextView name = text(c.optString("name"), 16, ink);
    name.setTypeface(name.getTypeface(), android.graphics.Typeface.BOLD);
    name.setSingleLine(true);
    name.setEllipsize(android.text.TextUtils.TruncateAt.END);
    info.addView(name);
    LinearLayout plateRow = new LinearLayout(this);
    plateRow.setGravity(16);
    plateRow.setPadding(0, dp(5), 0, dp(5));
    info.addView(plateRow);
    NavIcon ua = new NavIcon(this, 12, accent);
    plateRow.addView(ua, new LinearLayout.LayoutParams(dp(20), dp(18)));
    TextView plate = text(c.optString("plate", "Номер не указан"), 13, muted);
    plate.setPadding(dp(5), 0, 0, 0);
    plateRow.addView(plate);
    LinearLayout kmRow = new LinearLayout(this);
    kmRow.setGravity(16);
    info.addView(kmRow);
    kmRow.addView(new NavIcon(this, 13, accent), new LinearLayout.LayoutParams(dp(20), dp(20)));
    TextView mileage = text(fmt(c.optDouble("km")) + " км", 15, accent);
    mileage.setPadding(dp(5), 0, 0, 0);
    kmRow.addView(mileage);
    LinearLayout actions = new LinearLayout(this);
    actions.setOrientation(LinearLayout.VERTICAL);
    actions.setGravity(17);
    row.addView(actions, new LinearLayout.LayoutParams(dp(36), -1));
    NavIcon more = new NavIcon(this, 5, accent);
    more.setContentDescription("Полная информация");
    actions.addView(more, new LinearLayout.LayoutParams(dp(32), dp(32)));
    row.addOnLayoutChangeListener(
        (v, l, t, rr, bb, ol, ot, orr, obb) -> {
          if (more.getVisibility() == android.view.View.VISIBLE)
            more.setTranslationY(
                info.getTop()
                    + kmRow.getTop()
                    + kmRow.getHeight() / 2f
                    - actions.getTop()
                    - more.getTop()
                    - more.getHeight() / 2f);
        });
    more.setOnClickListener(
        v -> {
          prefs.edit().putInt("active_car", index).apply();
          garageDetails = true;
          show();
        });
    NavIcon pencil = new NavIcon(this, 10, accent);
    pencil.setContentDescription("Редактировать профиль");
    LinearLayout.LayoutParams pencilLp = new LinearLayout.LayoutParams(dp(32), dp(32));
    actions.addView(pencil, pencilLp);
    pencil.setVisibility(android.view.View.INVISIBLE);
    pencil.setOnClickListener(v -> editVehicle(c));
    cardFrame.setOnClickListener(v -> selectCar(index));
    NavIcon trash = new NavIcon(this, 14, 0xffff5252);
    trash.setContentDescription("Удалить автомобиль");
    trash.setVisibility(android.view.View.GONE);
    actions.addView(trash, 0, new LinearLayout.LayoutParams(dp(32), dp(32)));
    trash.setOnClickListener(v -> confirmDeleteVehicle(c));
    cardFrame.setOnLongClickListener(
        v -> {
          boolean editing = pencil.getVisibility() != android.view.View.VISIBLE;
          pencilLp.topMargin = editing ? dp(12) : 0;
          pencil.setLayoutParams(pencilLp);
          pencil.setVisibility(editing ? android.view.View.VISIBLE : android.view.View.INVISIBLE);
          more.setVisibility(editing ? android.view.View.GONE : android.view.View.VISIBLE);
          trash.setVisibility(editing ? android.view.View.VISIBLE : android.view.View.GONE);
          if (!editing)
            row.post(
                () ->
                    more.setTranslationY(
                        info.getTop()
                            + kmRow.getTop()
                            + kmRow.getHeight() / 2f
                            - actions.getTop()
                            - more.getTop()
                            - more.getHeight() / 2f));
          return true;
        });
  }

  void editVehicle(JSONObject c) {
    try {
      profileForm(new JSONObject(c.toString()), false);
    } catch (Exception e) {
      notice("Не удалось открыть профиль");
    }
  }

  void detailLine(String title, String value, boolean ua) {
    LinearLayout line = new LinearLayout(this);
    line.setGravity(16);
    line.setPadding(dp(12), dp(10), dp(12), dp(10));
    line.setBackground(shape(panel, 12));
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
    lp.bottomMargin = dp(6);
    root.addView(line, lp);
    line.addView(text(title, 13, muted), new LinearLayout.LayoutParams(0, -2, 1));
    if (ua)
      line.addView(new NavIcon(this, 12, accent), new LinearLayout.LayoutParams(dp(20), dp(20)));
    TextView val = text(value, 14, ink);
    val.setGravity(5);
    val.setMaxWidth(dp(175));
    line.addView(val);
  }

  String detailValue(JSONObject c, String k, String unit) {
    String v = c.optString(k, "").trim();
    return v.isEmpty() || c.isNull(k) ? "Не указано" : v + unit;
  }

  String detailNumber(JSONObject c, String k, String unit) {
    double v = c.optDouble(k, Double.NaN);
    return Double.isFinite(v) ? fmt(v) + unit : "Не указано";
  }

  void detailPhoto(JSONObject c, String key, String title) {
    label(title);
    String uri = c.optString(key);
    if (uri.isEmpty()) {
      label("Не добавлено");
      return;
    }
    ImageView img = new ImageView(this);
    img.setScaleType(ImageView.ScaleType.FIT_CENTER);
    img.setBackground(shape(panel, 12));
    try {
      img.setImageURI(android.net.Uri.parse(uri));
    } catch (Exception ignored) {
    }
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(220));
    p.bottomMargin = dp(12);
    root.addView(img, p);
  }

  void vehicleDetails() {
    JSONObject c = activeCar();
    if (c == null) return;
    TextView title = text(c.optString("name"), 24, ink);
    title.setGravity(17);
    title.setTypeface(title.getTypeface(), android.graphics.Typeface.BOLD);
    root.addView(title);
    TextView sub = text("Полная информация", 13, muted);
    sub.setGravity(17);
    sub.setPadding(0, dp(4), 0, dp(16));
    root.addView(sub);
    if (incomplete(c)) button("Дополнить профиль", () -> editVehicle(c));
    detailPhoto(c, "photo", "Основное фото");
    if (c.has("kind"))
      detailLine(
          "Тип",
          Catalog.LABELS[
              Math.max(0, java.util.Arrays.asList(Catalog.TYPES).indexOf(c.optString("kind")))],
          false);
    if (!c.optString("make").isEmpty()) detailLine("Марка", c.optString("make"), false);
    if (!c.optString("model").isEmpty()) detailLine("Модель", c.optString("model"), false);
    detailLine("Госномер", detailValue(c, "plate", ""), true);
    detailLine("Пробег", detailNumber(c, "km", " км"), false);
    detailLine("Цена при покупке", detailNumber(c, "price", " грн"), false);
    detailLine("VIN", detailValue(c, "vin", ""), false);
    detailLine("Дата выпуска", detailValue(c, "releaseDate", ""), false);
    detailLine("Двигатель", detailValue(c, "engine", ""), false);
    detailLine("Объём", detailValue(c, "volume", " л"), false);
    detailLine("Полная масса", detailNumber(c, "grossMass", " кг"), false);
    detailLine("Масса без нагрузки", detailNumber(c, "emptyMass", " кг"), false);
    double g = c.optDouble("grossMass"), e = c.optDouble("emptyMass");
    detailLine(
        "Грузоподъёмность",
        Double.isFinite(g) && Double.isFinite(e) && g >= e ? fmt(g - e) + " кг" : "Не рассчитана",
        false);
    detailPhoto(c, "docFront", "Техпаспорт — лицевая сторона");
    detailPhoto(c, "docBack", "Техпаспорт — обратная сторона");
  }

  void vehicleMaintenance(JSONObject c) {
    button("История обслуживания   ›", () -> records(c, null, false));
    button(
        "Добавить пробег",
        () ->
            dialog(
                "Пробег",
                new String[] {"Километры"},
                v -> {
                  double distance = n(v[0]);
                  c.put("km", c.optDouble("km") + distance);
                  JSONObject trip = new JSONObject();
                  trip.put("car", c.optString("name"));
                  trip.put("carId", c.optString("id"));
                  trip.put("km", distance);
                  trip.put(
                      "date",
                      new java.text.SimpleDateFormat(
                              "dd.MM.yyyy HH:mm", java.util.Locale.getDefault())
                          .format(new java.util.Date()));
                  trips.put(trip);
                }));
    button(
        "＋ Добавить комплектующее",
        () ->
            dialog(
                "Новое комплектующее",
                new String[] {
                  "Название", "Регламент замены, км", "Пробег при установке, км", "Цена, грн"
                },
                v -> {
                  double k = n(v[1]), last = n(v[2]), price = n(v[3]);
                  if (!Double.isFinite(k)
                      || !Double.isFinite(last)
                      || !Double.isFinite(price)
                      || k <= 0
                      || last < 0
                      || last > c.optDouble("km")
                      || price < 0) throw new Exception();
                  JSONObject p = new JSONObject();
                  p.put("name", v[0]);
                  p.put("interval", k);
                  p.put("price", price);
                  p.put("last", last);
                  JSONArray parts = c.optJSONArray("parts");
                  if (parts == null) {
                    parts = new JSONArray();
                    c.put("parts", parts);
                  }
                  GarageData.ensureId(p);
                  parts.put(p);
                }));
    JSONArray a = c.optJSONArray("parts");
    double cost = 0;
    for (int j = 0; a != null && j < a.length(); j++) {
      JSONObject p = a.optJSONObject(j);
      if (p == null) continue;
      double interval = p.optDouble("interval", 0);
      if (!Double.isFinite(interval) || interval <= 0) continue;
      double used = Math.max(0, c.optDouble("km") - p.optDouble("last", c.optDouble("km")));
      double left = interval - used;
      float ratio = (float) Math.min(1, used / interval);
      cost += p.optDouble("price", 0) / interval;
      int color = resourceColor(ratio);
      LinearLayout serviceCard = new LinearLayout(this);
      serviceCard.setOrientation(LinearLayout.VERTICAL);
      serviceCard.setPadding(dp(14), dp(12), dp(14), dp(12));
      android.graphics.drawable.GradientDrawable serviceBg = shape(panel, 18);
      serviceBg.setStroke(dp(1), 0xff233c57);
      serviceCard.setBackground(serviceBg);
      LinearLayout.LayoutParams serviceLp = new LinearLayout.LayoutParams(-1, -2);
      serviceLp.bottomMargin = dp(12);
      root.addView(serviceCard, serviceLp);
      LinearLayout serviceHeader = new LinearLayout(this);
      serviceHeader.setGravity(16);
      serviceCard.addView(serviceHeader);
      TextView partName = text(p.optString("name"), 17, ink);
      partName.setTypeface(partName.getTypeface(), android.graphics.Typeface.BOLD);
      partName.setOnClickListener(v -> records(c, p, false));
      serviceHeader.addView(partName, new LinearLayout.LayoutParams(0, -2, 1));
      NavIcon reminder = new NavIcon(this, 3, accent);
      reminder.setContentDescription("Запланировать ТО в календаре");
      serviceHeader.addView(reminder, new LinearLayout.LayoutParams(dp(40), dp(40)));
      reminder.setOnClickListener(v -> calendarService(c, p));
      serviceCard.addView(
          text("Регламент: " + fmt(interval) + " км • Пройдено: " + fmt(used) + " км", 13, muted));
      TextView status =
          text(
              left <= 0
                  ? "Требуется замена • " + fmt(-left) + " км сверх регламента"
                  : "До замены: " + fmt(left) + " км",
              14,
              color);
      serviceCard.addView(status);
      ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
      bar.setMax(1000);
      bar.setProgress(Math.round(ratio * 1000));
      bar.setLayoutDirection(android.view.View.LAYOUT_DIRECTION_LTR);
      bar.setProgressTintList(android.content.res.ColorStateList.valueOf(color));
      bar.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(0xff29394b));
      serviceCard.addView(bar, new LinearLayout.LayoutParams(-1, dp(16)));
      serviceCard.addView(text(Math.round(ratio * 100) + "% ресурса использовано", 12, muted));
      boolean serviced = GarageData.locked(c, p);
      TextView done =
          text(serviced ? "✓ Обслужено" : "Обслужить", 16, serviced ? 0xff35d76a : accent);
      done.setGravity(17);
      done.setPadding(dp(8), dp(12), dp(8), dp(12));
      android.graphics.drawable.GradientDrawable doneBg = shape(bg, 12);
      doneBg.setStroke(dp(1), serviced ? 0xff35d76a : 0xff31577d);
      done.setBackground(doneBg);
      serviceCard.addView(done, new LinearLayout.LayoutParams(-1, -2));
      done.setClickable(!serviced);
      done.setFocusable(!serviced);
      if (!serviced)
        done.setOnClickListener(
            v -> {
              try {
                GarageData.service(c, p);
                save();
                notice("Обслуживание записано. Фото и чек можно прикрепить в истории.");
              } catch (Exception e) {
                notice("Не удалось сохранить запись");
              }
            });
    }
    label(String.format("Резерв на ТО: %.2f грн/км", cost));
  }

  void calendarService(JSONObject c, JSONObject p) {
    Intent intent = new Intent(Intent.ACTION_INSERT);
    intent.setData(android.provider.CalendarContract.Events.CONTENT_URI);
    intent.putExtra(
        android.provider.CalendarContract.Events.TITLE,
        "ТО: " + c.optString("name") + " — " + p.optString("name"));
    intent.putExtra(
        android.provider.CalendarContract.Events.DESCRIPTION,
        "Госномер: "
            + c.optString("plate")
            + "\nРегламент замены: "
            + fmt(p.optDouble("interval"))
            + " км");
    try {
      startActivity(intent);
    } catch (android.content.ActivityNotFoundException e) {
      Toast.makeText(this, "На телефоне нет приложения календаря", Toast.LENGTH_LONG).show();
    }
  }

  int resourceColor(float f) {
    int[] colors = {0xff35d76a, 0xffeacb38, 0xffff4545};
    float x = Math.max(0, Math.min(1, f)) * 2;
    int i = Math.min(1, (int) x);
    float t = x - i;
    int a = colors[i], b = colors[i + 1];
    return android.graphics.Color.rgb(
        Math.round(
            android.graphics.Color.red(a)
                + (android.graphics.Color.red(b) - android.graphics.Color.red(a)) * t),
        Math.round(
            android.graphics.Color.green(a)
                + (android.graphics.Color.green(b) - android.graphics.Color.green(a)) * t),
        Math.round(
            android.graphics.Color.blue(a)
                + (android.graphics.Color.blue(b) - android.graphics.Color.blue(a)) * t));
  }

  void confirmDeleteVehicle(JSONObject c) {
    TripApp session = (TripApp) getApplication();
    if (session.active() && session.boundTo(c.optString("id"))) {
      notice("Сначала завершите поездку");
      return;
    }
    new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
        .setTitle("Удалить автопрофиль?")
        .setMessage(
            "Удалить автомобиль «"
                + c.optString("name")
                + "» вместе с документами, фото и историей ТО? Это действие нельзя отменить.")
        .setNegativeButton("Отмена", null)
        .setPositiveButton(
            "Удалить",
            (d, w) -> {
              JSONObject active = activeCar();
              for (int i = 0; i < cars.length(); i++)
                if (cars.optJSONObject(i) == c) {
                  cars.remove(i);
                  FilesBox.eraseCar(this, c);
                  ((TripApp) getApplication()).forgetCar(c.optString("id"));
                  break;
                }
              int next = 0;
              for (int i = 0; i < cars.length(); i++) if (cars.optJSONObject(i) == active) next = i;
              prefs.edit().putInt("active_car", next).apply();
              garageDetails = false;
              save();
            })
        .show();
  }

  void finance() {
    for (int i = 0; i < cars.length(); i++) {
      JSONObject c = cars.optJSONObject(i);
      if (c == null || c != activeCar()) continue;
      double fuel = c.optDouble("fuel", 0) * c.optDouble("fuelPrice", 0) / 100;
      double service = 0;
      JSONArray a = c.optJSONArray("parts");
      for (int j = 0; a != null && j < a.length(); j++) {
        JSONObject p = a.optJSONObject(j);
        if (p != null && p.optDouble("interval", 0) > 0)
          service += p.optDouble("price", 0) / p.optDouble("interval");
      }
      double life = c.optDouble("life", 0);
      double amort =
          life > 0 ? Math.max(0, c.optDouble("price", 0) - c.optDouble("resale", 0)) / life : 0;
      double total = fuel + service + amort + c.optDouble("reserve", 0);
      card(
          c.optString("name"),
          String.format(
              "Топливо %.2f • ТО %.2f • Амортизация %.2f грн/км\n"
                  + "Себестоимость %.2f грн/км\n"
                  + "Тариф %.2f грн/км",
              fuel, service, amort, total, total * (1 + c.optDouble("markup", 0) / 100)));
      button(
          "Настроить себестоимость",
          () ->
              dialog(
                  "Параметры",
                  new String[] {
                    "Расход л/100 км",
                    "Цена топлива грн/л",
                    "Остаточная цена грн",
                    "Ресурс владения км",
                    "Резерв грн/км",
                    "Наценка %"
                  },
                  v -> {
                    double[] x = new double[v.length];
                    for (int k = 0; k < v.length; k++) x[k] = n(v[k]);
                    if (x[3] <= 0) throw new Exception();
                    String[] keys = {"fuel", "fuelPrice", "resale", "life", "reserve", "markup"};
                    for (int k = 0; k < keys.length; k++) c.put(keys[k], x[k]);
                  }));
      button(
          "Добавить расход / заправку",
          () ->
              dialog(
                  "Расход",
                  new String[] {"Категория", "Сумма грн"},
                  v -> {
                    JSONObject e = new JSONObject();
                    e.put("car", c.optString("name"));
                    e.put("carId", c.optString("id"));
                    e.put("category", v[0]);
                    e.put("amount", n(v[1]));
                    e.put(
                        "date",
                        new java.text.SimpleDateFormat(
                                "dd.MM.yyyy HH:mm", java.util.Locale.getDefault())
                            .format(new java.util.Date()));
                    expenses.put(e);
                  }));
    }
    for (int i = expenses.length() - 1; i >= 0; i--) {
      JSONObject e = expenses.optJSONObject(i);
      if (e != null && belongs(e))
        card(
            e.optString("category") + " • " + e.optDouble("amount") + " грн",
            e.optString("car") + " • " + e.optString("date"));
    }
  }

  String photoTarget = "";

  void choosePhoto() {
    choosePhotoFor(activeCar());
  }

  void choosePhotoFor(JSONObject c) {
    if (c == null) {
      Toast.makeText(this, "Сначала добавьте автомобиль", Toast.LENGTH_SHORT).show();
      return;
    }
    photoTarget = c.optString("id");
    prefs.edit().putString("photo_target", photoTarget).apply();
    Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
    i.setType("image/*");
    i.addCategory(Intent.CATEGORY_OPENABLE);
    i.addFlags(
        Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
    startActivityForResult(i, 91);
  }

  void editPhoto(android.net.Uri uri, String target) throws Exception {
    android.graphics.BitmapFactory.Options bounds = new android.graphics.BitmapFactory.Options();
    bounds.inJustDecodeBounds = true;
    try (java.io.InputStream in = getContentResolver().openInputStream(uri)) {
      android.graphics.BitmapFactory.decodeStream(in, null, bounds);
    }
    android.graphics.BitmapFactory.Options opt = new android.graphics.BitmapFactory.Options();
    opt.inSampleSize = 1;
    while (Math.max(bounds.outWidth, bounds.outHeight) / opt.inSampleSize > 2400)
      opt.inSampleSize *= 2;
    android.graphics.Bitmap bitmap;
    try (java.io.InputStream in = getContentResolver().openInputStream(uri)) {
      bitmap = android.graphics.BitmapFactory.decodeStream(in, null, opt);
    }
    if (bitmap == null) throw new Exception();
    try (java.io.InputStream in = getContentResolver().openInputStream(uri)) {
      android.media.ExifInterface exif = new android.media.ExifInterface(in);
      int o = exif.getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1);
      android.graphics.Matrix m = new android.graphics.Matrix();
      switch (o) {
        case 2:
          m.setScale(-1, 1);
          break;
        case 3:
          m.setRotate(180);
          break;
        case 4:
          m.setScale(1, -1);
          break;
        case 5:
          m.setRotate(90);
          m.postScale(-1, 1);
          break;
        case 6:
          m.setRotate(90);
          break;
        case 7:
          m.setRotate(270);
          m.postScale(-1, 1);
          break;
        case 8:
          m.setRotate(270);
          break;
      }
      if (!m.isIdentity())
        bitmap =
            android.graphics.Bitmap.createBitmap(
                bitmap, 0, 0, bitmap.getWidth(), bitmap.getHeight(), m, true);
    } catch (Exception ignored) {
    }
    LinearLayout layout = new LinearLayout(this);
    layout.setOrientation(LinearLayout.VERTICAL);
    layout.setBackground(shape(panel, 18));
    layout.setPadding(dp(16), dp(12), dp(16), dp(12));
    PhotoEditor editor = new PhotoEditor(bitmap);
    layout.addView(editor, new LinearLayout.LayoutParams(-1, dp(260)));
    layout.addView(text("Перемещайте фото и масштабируйте двумя пальцами", 13, ink));
    SeekBar zoom = new SeekBar(this);
    zoom.setMax(300);
    layout.addView(zoom);
    zoom.setOnSeekBarChangeListener(
        new SeekBar.OnSeekBarChangeListener() {
          public void onStartTrackingTouch(SeekBar b) {}

          public void onStopTrackingTouch(SeekBar b) {}

          public void onProgressChanged(SeekBar b, int p, boolean user) {
            if (user) {
              editor.zoom = 1 + p / 100f;
              editor.invalidate();
            }
          }
        });
    LinearLayout rotate = new LinearLayout(this);
    for (int direction : new int[] {-90, 90}) {
      TextView turn = text(direction < 0 ? "↶  −90°" : "↷  +90°", 16, accent);
      turn.setGravity(17);
      turn.setPadding(0, dp(12), 0, dp(12));
      rotate.addView(turn, new LinearLayout.LayoutParams(0, -2, 1));
      turn.setOnClickListener(
          v -> {
            android.graphics.Matrix m = new android.graphics.Matrix();
            m.setRotate(direction);
            editor.bitmap =
                android.graphics.Bitmap.createBitmap(
                    editor.bitmap,
                    0,
                    0,
                    editor.bitmap.getWidth(),
                    editor.bitmap.getHeight(),
                    m,
                    true);
            editor.dx = editor.dy = 0;
            editor.invalidate();
          });
    }
    layout.addView(rotate);
    zoom.setProgressTintList(android.content.res.ColorStateList.valueOf(accent));
    zoom.setThumbTintList(android.content.res.ColorStateList.valueOf(accent));
    TextView title = text("Настроить фотографию", 20, ink);
    title.setPadding(dp(16), dp(16), dp(16), dp(8));
    title.setBackgroundColor(panel);
    AlertDialog dialog =
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setCustomTitle(title)
            .setView(layout)
            .setNeutralButton("Целиком", (d, w) -> storePhoto(editor.bitmap, target))
            .setNegativeButton("Отмена", null)
            .setPositiveButton("Сохранить", (d, w) -> storePhoto(editor.render(), target))
            .create();
    dialog.show();
    dialog.getWindow().setBackgroundDrawable(shape(panel, 18));
    for (int which : new int[] {-1, -2, -3}) dialog.getButton(which).setTextColor(accent);
  }

  void storePhoto(android.graphics.Bitmap bitmap, String target) {
    try {
      String field = prefs.getString("photo_field", "photo");
      if (profileDraft == null || !target.equals(profileDraft.optString("id"))) {
        notice("Откройте профиль заново");
        return;
      }
      java.io.File file = FilesBox.media(this, GarageData.id());
      try (java.io.FileOutputStream out = new java.io.FileOutputStream(file)) {
        bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 92, out);
      }
      if (profileDraft != null && profileDraft.optString("id").equals(target)) {
        String old = profileDraft.optString(field);
        JSONObject initial = GarageData.find(cars, target);
        profileDraft.put(field, android.net.Uri.fromFile(file).toString());
        if (initial == null || !initial.optString(field).equals(old))
          try {
            FilesBox.photo(this, old).delete();
          } catch (Exception ignored) {
          }
        String[] ks = {"photo", "docFront", "docBack"};
        String[] ns = {
          "Фото автомобиля", "Техпаспорт — лицевая сторона", "Техпаспорт — обратная сторона"
        };
        for (int j = 0; j < 3; j++) if (ks[j].equals(field)) photoLabels[j].setText(ns[j] + "  ✓");

        return;
      }
    } catch (Exception e) {
      Toast.makeText(this, "Ошибка сохранения фото", Toast.LENGTH_SHORT).show();
    }
  }

  class PhotoEditor extends android.view.View {
    android.graphics.Bitmap bitmap;
    android.graphics.Paint paint = new android.graphics.Paint(3);
    float zoom = 1, dx = 0, dy = 0, lastX, lastY;
    android.view.ScaleGestureDetector detector;

    PhotoEditor(android.graphics.Bitmap b) {
      super(MainActivity.this);
      bitmap = b;
      detector =
          new android.view.ScaleGestureDetector(
              MainActivity.this,
              new android.view.ScaleGestureDetector.SimpleOnScaleGestureListener() {
                public boolean onScale(android.view.ScaleGestureDetector d) {
                  zoom = Math.max(1, Math.min(4, zoom * d.getScaleFactor()));
                  invalidate();
                  return true;
                }
              });
    }

    void drawPhoto(android.graphics.Canvas c, float w, float h) {
      c.drawColor(0xff101f32);
      float scale = Math.min(w / bitmap.getWidth(), h / bitmap.getHeight()) * zoom;
      float bw = bitmap.getWidth() * scale, bh = bitmap.getHeight() * scale;
      float x = (w - bw) / 2 + dx * w / getWidth(), y = (h - bh) / 2 + dy * h / getHeight();
      c.drawBitmap(bitmap, null, new android.graphics.RectF(x, y, x + bw, y + bh), paint);
    }

    protected void onDraw(android.graphics.Canvas c) {
      drawPhoto(c, getWidth(), getHeight());
    }

    public boolean onTouchEvent(android.view.MotionEvent e) {
      detector.onTouchEvent(e);
      if (e.getActionMasked() == 0) {
        lastX = e.getX();
        lastY = e.getY();
      } else if (e.getActionMasked() == 2 && e.getPointerCount() == 1 && !detector.isInProgress()) {
        dx += e.getX() - lastX;
        dy += e.getY() - lastY;
        invalidate();
      }
      lastX = e.getX();
      lastY = e.getY();
      return true;
    }

    android.graphics.Bitmap render() {
      int w = 1200, h = Math.max(1, Math.round(1200f * getHeight() / getWidth()));
      android.graphics.Bitmap out =
          android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888);
      drawPhoto(new android.graphics.Canvas(out), w, h);
      return out;
    }
  }

  @Override
  protected void onActivityResult(int request, int result, Intent data) {
    super.onActivityResult(request, result, data);
    if (request == 91 && result == RESULT_OK && data != null && data.getData() != null) {
      try {
        try {
          getContentResolver()
              .takePersistableUriPermission(data.getData(), Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (Exception ignored) {
        }
        editPhoto(data.getData(), prefs.getString("photo_target", ""));
      } catch (Exception e) {
        Toast.makeText(this, "Не удалось открыть фото", Toast.LENGTH_SHORT).show();
      }
      return;
    }
    if (request >= Manage.BACKUP && request <= Manage.ALLOW) manage.result(request, result, data);
  }

  String fmt(double x) {
    return String.format(java.util.Locale.US, "%,.0f", x).replace(',', ' ');
  }

  LinearLayout tile(int color) {
    LinearLayout l = new LinearLayout(this);
    l.setOrientation(LinearLayout.HORIZONTAL);
    l.setGravity(android.view.Gravity.CENTER_VERTICAL);
    l.setPadding(dp(10), dp(10), dp(10), dp(10));
    android.graphics.drawable.GradientDrawable d =
        new android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
            new int[] {0xff111e30, 0xff101a29});
    d.setCornerRadius(dp(14));
    d.setStroke(dp(1), color);
    l.setBackground(d);
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
    p.bottomMargin = dp(7);
    root.addView(l, p);
    return l;
  }

  void glyph(LinearLayout l, String symbol, int color) {
    NavIcon t = new NavIcon(this, Integer.parseInt(symbol), color);
    t.setPadding(dp(8), dp(8), dp(8), dp(8));
    android.graphics.drawable.GradientDrawable d = shape(bg, 40);
    d.setStroke(dp(1), color);
    t.setBackground(d);
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(48), dp(48));
    p.rightMargin = dp(9);
    l.addView(t, p);
  }

  LinearLayout details(LinearLayout l, String title, String value, String sub, int color) {
    LinearLayout c = new LinearLayout(this);
    c.setOrientation(LinearLayout.VERTICAL);
    l.addView(c, new LinearLayout.LayoutParams(0, -2, 1));
    TextView h = text(title, 16, ink);
    h.setTypeface(null, android.graphics.Typeface.BOLD);
    c.addView(h);
    TextView v = text(value, 19, color);
    v.setTypeface(null, android.graphics.Typeface.BOLD);
    v.setPadding(0, dp(2), 0, dp(2));
    c.addView(v);
    if (!sub.isEmpty()) c.addView(text(sub, 12, muted));
    return c;
  }

  void dashboard() {
    JSONObject selected = activeCar();
    double nearestRatio = 0;
    double total = 0,
        reserve = 0,
        nearest = Double.POSITIVE_INFINITY,
        fuel = 0,
        cost = 0,
        tariff = 0,
        month = 0;
    int due = 0, count = 0, configured = 0;
    String next = "";
    for (int i = 0; i < cars.length(); i++) {
      JSONObject c = cars.optJSONObject(i);
      if (c == null || c != selected) continue;
      total += c.optDouble("km", 0);
      double service = 0;
      JSONArray a = c.optJSONArray("parts");
      for (int j = 0; a != null && j < a.length(); j++) {
        JSONObject p = a.optJSONObject(j);
        if (p == null) continue;
        double interval = p.optDouble("interval", 0);
        if (interval <= 0) continue;
        count++;
        double left = p.optDouble("last", 0) + interval - c.optDouble("km", 0);
        if (left <= 0) due++;
        if (left < nearest) {
          nearest = left;
          nearestRatio = Math.max(0, Math.min(1, 1 - left / interval));
          next = c.optString("name") + " • " + p.optString("name");
        }
        service += p.optDouble("price", 0) / interval;
      }
      reserve += service;
      if (c.has("fuel")) {
        configured++;
        fuel += c.optDouble("fuel", 0);
        double life = c.optDouble("life", 0);
        double v =
            c.optDouble("fuel", 0) * c.optDouble("fuelPrice", 0) / 100
                + service
                + c.optDouble("reserve", 0)
                + (life > 0
                    ? Math.max(0, c.optDouble("price", 0) - c.optDouble("resale", 0)) / life
                    : 0);
        cost += v;
        tariff += v * (1 + c.optDouble("markup", 0) / 100);
      }
    }
    String current =
        new java.text.SimpleDateFormat("MM.yyyy", java.util.Locale.getDefault())
            .format(new java.util.Date());
    for (int i = 0; i < expenses.length(); i++) {
      JSONObject e = expenses.optJSONObject(i);
      if (e != null
          && belongs(e)
          && e.optString("date").length() >= 10
          && e.optString("date").substring(3, 10).equals(current))
        month += e.optDouble("amount", 0);
    }
    int green = 0xff53d86a, orange = 0xffffa04d;
    TextView subtitle = text("Твой автопарк под контролем", 13, muted);
    subtitle.setPadding(dp(4), 0, 0, dp(13));
    root.addView(subtitle);
    android.widget.FrameLayout fleet = designCard(148);
    place(fleet, "АКТИВНЫЙ АВТОМОБИЛЬ", 11, muted, 16, 15, false);
    place(fleet, selected == null ? "Нет авто" : selected.optString("name"), 23, ink, 16, 40, true);
    place(fleet, "Пробег автомобиля", 12, muted, 16, 75, false);
    place(fleet, fmt(total) + " км", 20, ink, 16, 95, true);
    TextView carName = (TextView) fleet.getChildAt(1);
    carName.setMaxWidth(dp(183));
    carName.setAutoSizeTextTypeUniformWithConfiguration(
        dp(14), dp(23), 1, android.util.TypedValue.COMPLEX_UNIT_PX);
    TextView placeholder = text("Фото авто", 14, muted);
    placeholder.setGravity(17);
    placeholder.setBackground(shape(0xff192b40, 12));
    android.widget.FrameLayout.LayoutParams pp =
        new android.widget.FrameLayout.LayoutParams(
            dp(136), dp(102), android.view.Gravity.RIGHT | android.view.Gravity.TOP);
    pp.rightMargin = dp(17);
    pp.topMargin = dp(25);
    if (selected == null) fleet.addView(placeholder, pp);
    else fleet.addView(new Catalog.Badge(this, Catalog.key(selected)), pp);
    String photoUri = selected == null ? "" : selected.optString("photo");
    if (!photoUri.isEmpty()) {
      ImageView img = new ImageView(this);
      img.setScaleType(ImageView.ScaleType.FIT_CENTER);
      img.setBackground(shape(panel, 12));
      img.setClipToOutline(false);
      try {
        img.setImageURI(android.net.Uri.parse(photoUri));
        fleet.addView(img, new android.widget.FrameLayout.LayoutParams(pp));
      } catch (Exception ignored) {
      }
    }
    android.widget.FrameLayout service = designCard(94);
    place(service, "Состояние ТО", 12, muted, 16, 14, false);
    place(
        service,
        count == 0 ? "Нет данных" : due == 0 ? "Всё в норме" : "Требуется ТО",
        21,
        due > 0 ? orange : green,
        16,
        36,
        true);
    place(
        service,
        count == 0
            ? "Добавьте расходники"
            : due == 0 ? "Нет просроченных работ" : due + " просрочено",
        12,
        muted,
        16,
        65,
        false);
    android.widget.FrameLayout.LayoutParams rp =
        new android.widget.FrameLayout.LayoutParams(
            dp(64), dp(64), android.view.Gravity.RIGHT | android.view.Gravity.TOP);
    rp.rightMargin = dp(16);
    rp.topMargin = dp(15);
    service.addView(
        new Ring(
            this,
            count == 0 ? -1 : (int) Math.round(100.0 * (count - due) / count),
            due > 0 ? orange : green),
        rp);
    service.setOnClickListener(
        v -> {
          tab = 2;
          show();
        });
    android.widget.FrameLayout upcoming = designCard(100);
    place(upcoming, "Ближайшее ТО", 12, muted, 16, 13, false);
    place(
        upcoming,
        count == 0 ? "Не задано" : nearest <= 0 ? "Просрочено" : "через " + fmt(nearest) + " км",
        21,
        orange,
        16,
        34,
        true);
    place(upcoming, count == 0 ? "Добавьте интервал замены" : next, 12, muted, 16, 62, false);
    android.widget.FrameLayout.LayoutParams bp =
        new android.widget.FrameLayout.LayoutParams(-1, dp(4));
    bp.leftMargin = dp(16);
    bp.rightMargin = dp(16);
    bp.topMargin = dp(83);
    ViewBar(
        upcoming, bp, resourceColor((float) nearestRatio), (int) Math.round(nearestRatio * 100));
    upcoming.setOnClickListener(
        v -> {
          tab = 2;
          show();
        });
    TripApp trip = (TripApp) getApplication();
    trip.selectActive();
    boolean own = selected != null && trip.boundTo(selected.optString("id"));
    Trip.Reading latest = own ? trip.read() : Trip.Reading.empty();
    boolean measured = Double.isFinite(latest.consumption);
    LinearLayout row = designRow();
    designMetric(
        row,
        measured ? "Расход за поездку" : "Расход топлива",
        measured
            ? latest.fuelText()
            : configured == 0
                ? "—"
                : String.format(java.util.Locale.getDefault(), "%.1f", fuel / configured),
        "л / 100 км");
    designMetric(row, "Расходы за месяц", fmt(month), "грн");
    row = designRow();
    designMetric(
        row,
        "Себестоимость",
        configured == 0 ? "—" : String.format("%.2f", cost / configured),
        "грн / км");
    designMetric(
        row,
        "Тариф",
        configured == 0 ? "—" : String.format("%.2f", tariff / configured),
        "грн / км");
    TextView open = text("Открыть гараж  ›", 16, 0xffffffff);
    open.setGravity(17);
    open.setTypeface(null, android.graphics.Typeface.BOLD);
    android.graphics.drawable.GradientDrawable ob = shape(0xff176de8, 15);
    ob.setStroke(dp(1), 0xff62b6ff);
    open.setBackground(ob);
    open.setElevation(dp(5));
    if (Build.VERSION.SDK_INT >= 28) open.setOutlineAmbientShadowColor(0xff269dff);
    if (Build.VERSION.SDK_INT >= 28) open.setOutlineSpotShadowColor(0xff269dff);
    if (selected != null) {
      if (own && (trip.hasLast() || trip.active())) {
        Trip.Reading r = trip.read();
        card(
            trip.active() ? "Текущая поездка" : "Последняя поездка",
            Trip.show(r.distance)
                + " км   ·   "
                + Trip.show(r.average)
                + " км/ч   ·   "
                + r.fuelText()
                + " л/100 км");
      }
      button("Поездка   ·   Android Auto и OBD2", this::tripPanel);
    }
    root.addView(open, new LinearLayout.LayoutParams(-1, dp(48)));
    open.setOnClickListener(
        v -> {
          tab = 1;
          show();
        });
  }

  android.widget.FrameLayout designCard(int h) {
    android.widget.FrameLayout f = new android.widget.FrameLayout(this);
    android.graphics.drawable.GradientDrawable d = shape(panel, 18);
    d.setStroke(dp(1), 0xff233c57);
    f.setBackground(d);
    f.setElevation(dp(3));
    if (Build.VERSION.SDK_INT >= 28) f.setOutlineAmbientShadowColor(0xff269dff);
    if (Build.VERSION.SDK_INT >= 28) f.setOutlineSpotShadowColor(0xff269dff);
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(h));
    p.bottomMargin = dp(12);
    root.addView(f, p);
    return f;
  }

  void place(
      android.widget.FrameLayout f, String value, int size, int color, int x, int y, boolean bold) {
    TextView t = text(value, size, color);
    t.setIncludeFontPadding(false);
    t.setSingleLine(true);
    t.setEllipsize(android.text.TextUtils.TruncateAt.END);
    if (bold) t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD);
    android.widget.FrameLayout.LayoutParams p = new android.widget.FrameLayout.LayoutParams(-2, -2);
    p.leftMargin = dp(x);
    p.topMargin = dp(y);
    p.rightMargin = dp(12);
    f.addView(t, p);
  }

  void ViewBar(
      android.widget.FrameLayout f,
      android.widget.FrameLayout.LayoutParams p,
      int color,
      int value) {
    ProgressBar b = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
    b.setMax(100);
    b.setProgress(value);
    b.setProgressTintList(android.content.res.ColorStateList.valueOf(color));
    f.addView(b, p);
  }

  LinearLayout designRow() {
    LinearLayout row = new LinearLayout(this);
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(78));
    p.bottomMargin = dp(10);
    root.addView(row, p);
    return row;
  }

  void designMetric(LinearLayout row, String title, String value, String unit) {
    android.widget.FrameLayout f = new android.widget.FrameLayout(this);
    android.graphics.drawable.GradientDrawable d = shape(panel, 18);
    d.setStroke(dp(1), 0xff233c57);
    f.setBackground(d);
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -1, 1);
    if (row.getChildCount() > 0) p.leftMargin = dp(10);
    row.addView(f, p);
    place(f, title, 11, muted, 12, 10, false);
    place(f, value, 23, ink, 12, 28, true);
    place(f, unit, 11, muted, 12, 56, false);
    f.setOnClickListener(
        v -> {
          tab = 4;
          show();
        });
  }

  LinearLayout metricRow() {
    LinearLayout row = new LinearLayout(this);
    row.setOrientation(LinearLayout.HORIZONTAL);
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
    p.bottomMargin = dp(7);
    root.addView(row, p);
    return row;
  }

  void metric(LinearLayout parent, String title, String value, String symbol) {
    LinearLayout l = new LinearLayout(this);
    l.setOrientation(LinearLayout.VERTICAL);
    l.setPadding(dp(10), dp(9), dp(10), dp(9));
    android.graphics.drawable.GradientDrawable d =
        new android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
            new int[] {0xff111e30, 0xff101a29});
    d.setCornerRadius(dp(15));
    d.setStroke(dp(1), 0xff20517d);
    l.setBackground(d);
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
    if (parent.getChildCount() > 0) lp.leftMargin = dp(7);
    parent.addView(l, lp);
    NavIcon icon =
        new NavIcon(
            this,
            symbol.equals("⛽") ? 6 : symbol.equals("₴") ? 4 : symbol.equals("▥") ? 7 : 8,
            0xff62b6ff);
    l.addView(icon, new LinearLayout.LayoutParams(dp(22), dp(22)));
    l.addView(text(title, 12, muted));
    TextView v = text(value, 17, ink);
    v.setTypeface(null, android.graphics.Typeface.BOLD);
    l.addView(v);
    l.setOnClickListener(
        w -> {
          tab = 4;
          show();
        });
  }

  class Ring extends android.view.View {
    int percent, color;
    android.graphics.Paint p = new android.graphics.Paint(3);

    Ring(Context c, int n, int co) {
      super(c);
      percent = n;
      color = co;
    }

    protected void onDraw(android.graphics.Canvas c) {
      super.onDraw(c);
      float w = getWidth(), h = getHeight(), r = Math.min(w, h) / 2 - dp(5);
      p.setStyle(android.graphics.Paint.Style.STROKE);
      p.setStrokeWidth(dp(5));
      p.setColor(0xff334155);
      c.drawCircle(w / 2, h / 2, r, p);
      p.setColor(color);
      p.setStrokeCap(android.graphics.Paint.Cap.ROUND);
      if (percent >= 0)
        c.drawArc(w / 2 - r, h / 2 - r, w / 2 + r, h / 2 + r, -90, percent * 3.6f, false, p);
      p.setStyle(android.graphics.Paint.Style.FILL);
      p.setColor(ink);
      p.setTextSize(dp(16));
      p.setTextAlign(android.graphics.Paint.Align.CENTER);
      c.drawText(percent < 0 ? "—" : percent + "%", w / 2, h / 2 + dp(5), p);
    }
  }

  class CarArt extends android.view.View {
    android.graphics.Paint p = new android.graphics.Paint(3);

    CarArt(Context c) {
      super(c);
    }

    protected void onDraw(android.graphics.Canvas c) {
      super.onDraw(c);
      c.save();
      c.scale(getWidth() / 160f, getHeight() / 100f);
      p.setColor(0xff263c54);
      android.graphics.Path path = new android.graphics.Path();
      path.moveTo(8, 66);
      path.lineTo(13, 48);
      path.lineTo(39, 43);
      path.lineTo(60, 25);
      path.quadTo(82, 19, 105, 26);
      path.lineTo(126, 44);
      path.lineTo(148, 49);
      path.lineTo(155, 65);
      path.lineTo(149, 73);
      path.lineTo(12, 73);
      path.close();
      c.drawPath(path, p);
      p.setColor(0xff7394b5);
      android.graphics.Path glass = new android.graphics.Path();
      glass.moveTo(45, 43);
      glass.lineTo(64, 29);
      glass.lineTo(84, 27);
      glass.lineTo(84, 43);
      glass.close();
      c.drawPath(glass, p);
      glass.reset();
      glass.moveTo(89, 27);
      glass.lineTo(103, 30);
      glass.lineTo(120, 43);
      glass.lineTo(89, 43);
      glass.close();
      c.drawPath(glass, p);
      p.setColor(0xff0b111b);
      c.drawCircle(38, 72, 14, p);
      c.drawCircle(126, 72, 14, p);
      p.setColor(0xff8da2b8);
      c.drawCircle(38, 72, 8, p);
      c.drawCircle(126, 72, 8, p);
      p.setColor(0xffdceeff);
      c.drawRoundRect(141, 50, 152, 55, 2, 2, p);
      p.setColor(0xffed6464);
      c.drawRoundRect(10, 49, 20, 54, 2, 2, p);
      c.restore();
    }
  }

  class NavIcon extends android.view.View {
    int kind, color;
    android.graphics.Paint p = new android.graphics.Paint(3);

    NavIcon(Context c, int k, int co) {
      super(c);
      kind = k;
      color = co;
      setLayerType(android.view.View.LAYER_TYPE_SOFTWARE, null);
    }

    protected void onDraw(android.graphics.Canvas c) {
      super.onDraw(c);
      c.save();
      c.scale(getWidth() / 32f, getHeight() / 32f);
      p.setColor(color);
      if (!prefs.getBoolean("light", false))
        p.setShadowLayer(color == 0xff00baff ? 5f : 2f, 0, 0, 0xff269dff);
      p.setStrokeWidth(2.7f);
      p.setStyle(android.graphics.Paint.Style.STROKE);
      p.setStrokeCap(android.graphics.Paint.Cap.ROUND);
      p.setStrokeJoin(android.graphics.Paint.Join.ROUND);
      android.graphics.Path q = new android.graphics.Path();
      switch (kind) {
        case 0:
          q.moveTo(3, 14);
          q.lineTo(16, 3);
          q.lineTo(29, 14);
          q.moveTo(7, 12);
          q.lineTo(7, 28);
          q.lineTo(13, 28);
          q.lineTo(13, 19);
          q.lineTo(19, 19);
          q.lineTo(19, 28);
          q.lineTo(25, 28);
          q.lineTo(25, 12);
          c.drawPath(q, p);
          break;
        case 1:
          c.drawRoundRect(3, 14, 29, 25, 4, 4, p);
          q.moveTo(6, 14);
          q.lineTo(10, 6);
          q.lineTo(22, 6);
          q.lineTo(26, 14);
          c.drawPath(q, p);
          c.drawLine(7, 25, 7, 29, p);
          c.drawLine(25, 25, 25, 29, p);
          c.drawCircle(9, 19, 2.7f, p);
          c.drawCircle(23, 19, 2.7f, p);
          break;
        case 2:
          q.moveTo(19, 5);
          q.cubicTo(12, 3, 8, 9, 10, 15);
          q.lineTo(4, 23);
          q.cubicTo(1, 27, 6, 31, 10, 27);
          q.lineTo(18, 19);
          q.cubicTo(25, 21, 30, 14, 27, 8);
          q.lineTo(21, 14);
          q.lineTo(17, 10);
          q.close();
          c.drawPath(q, p);
          break;
        case 3:
          c.drawRoundRect(4, 6, 28, 29, 3, 3, p);
          c.drawLine(4, 13, 28, 13, p);
          c.drawLine(10, 3, 10, 9, p);
          c.drawLine(22, 3, 22, 9, p);
          for (int x = 10; x <= 22; x += 6)
            for (int y = 18; y <= 24; y += 6) c.drawCircle(x, y, 1, p);
          break;
        case 12:
          p.clearShadowLayer();
          p.setStyle(android.graphics.Paint.Style.FILL);
          p.setColor(0xff176de8);
          c.drawRoundRect(3, 2, 29, 30, 3, 3, p);
          p.setColor(0xffffd500);
          c.drawRect(8, 12, 24, 18, p);
          p.setColor(0xff62b6ff);
          c.drawRect(8, 6, 24, 12, p);
          p.setColor(0xffffffff);
          p.setTextSize(10);
          p.setTextAlign(android.graphics.Paint.Align.CENTER);
          c.drawText("UA", 16, 27, p);
          break;
        case 13:
          c.drawLine(11, 3, 3, 29, p);
          c.drawLine(21, 3, 29, 29, p);
          for (int y = 4; y < 29; y += 9) c.drawLine(16, y, 16, y + 5, p);
          break;
        case 11:
          p.clearShadowLayer();
          q.moveTo(16, 4);
          q.lineTo(29, 27);
          q.lineTo(3, 27);
          q.close();
          c.drawPath(q, p);
          c.drawLine(16, 12, 16, 19, p);
          c.drawCircle(16, 23, 0.7f, p);
          break;
        case 9:
          c.drawLine(10, 16, 22, 16, p);
          c.drawLine(16, 10, 16, 22, p);
          break;
        case 15:
          c.drawRoundRect(3, 5, 29, 27, 3, 3, p);
          c.drawCircle(11, 12, 3, p);
          q.moveTo(5, 24);
          q.lineTo(14, 16);
          q.lineTo(19, 21);
          q.lineTo(24, 15);
          q.lineTo(28, 20);
          c.drawPath(q, p);
          break;
        case 16:
          c.drawRoundRect(3, 6, 29, 26, 3, 3, p);
          c.drawCircle(10, 13, 3, p);
          c.drawLine(6, 21, 14, 21, p);
          c.drawLine(18, 12, 25, 12, p);
          c.drawLine(18, 17, 25, 17, p);
          c.drawLine(18, 22, 25, 22, p);
          break;
        case 14:
          c.drawRoundRect(8, 10, 24, 28, 3, 3, p);
          c.drawLine(5, 7, 27, 7, p);
          c.drawRoundRect(12, 3, 20, 7, 2, 2, p);
          c.drawLine(13, 13, 13, 24, p);
          c.drawLine(19, 13, 19, 24, p);
          break;
        case 10:
          q.moveTo(7, 22);
          q.lineTo(5, 27);
          q.lineTo(11, 25);
          q.lineTo(26, 10);
          q.lineTo(22, 6);
          q.close();
          c.drawPath(q, p);
          c.drawLine(19, 9, 23, 13, p);
          break;
        case 6:
          c.drawRoundRect(5, 4, 19, 28, 2, 2, p);
          c.drawRect(8, 7, 16, 14, p);
          q.moveTo(19, 19);
          q.lineTo(23, 19);
          q.lineTo(23, 25);
          q.quadTo(28, 29, 28, 23);
          q.lineTo(28, 12);
          q.lineTo(24, 8);
          c.drawPath(q, p);
          break;
        case 7:
          for (int i = 0; i < 3; i++) c.drawRect(5 + i * 8, 20 - i * 6, 10 + i * 8, 28, p);
          break;
        case 8:
          c.drawCircle(16, 16, 11, p);
          c.drawCircle(16, 16, 5, p);
          break;
        case 4:
          c.drawRoundRect(4, 7, 28, 26, 4, 4, p);
          c.drawLine(4, 13, 28, 13, p);
          c.drawRoundRect(19, 16, 28, 22, 2, 2, p);
          break;
        default:
          for (int i = 0; i < 3; i++) c.drawCircle(7 + i * 9, 16, 2.7f, p);
      }
      c.restore();
    }
  }
}

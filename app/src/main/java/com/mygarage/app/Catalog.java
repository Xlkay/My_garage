package com.mygarage.app;

import android.app.AlertDialog;
import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.text.*;
import android.view.*;
import android.widget.*;
import androidx.core.graphics.PathParser;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.*;
import org.json.*;

final class Catalog {
  static final String[] TYPES = {"car", "van", "truck", "motorcycle"};
  static final String[] LABELS = {
    "Легковой автомобиль", "Микроавтобус / фургон", "Грузовик / тягач", "Мотоцикл"
  };
  static final String URL_DB =
      "https://raw.githubusercontent.com/Xlkay/My_garage/garage-4.0/app/src/main/assets/catalog.json";
  private static JSONObject logos;
  private static Catalog current;
  final JSONObject vehicles;
  final int version;

  private Catalog(JSONObject raw) throws Exception {
    version = raw.getInt("version");
    if (version <= 0) throw new IOException();
    vehicles = raw.getJSONObject("vehicles");
    for (String kind : TYPES) {
      JSONObject list = vehicles.getJSONObject(kind);
      if (list.length() < 1 || list.length() > 4000) throw new IOException();
      for (Iterator<String> it = list.keys(); it.hasNext(); ) {
        String make = it.next();
        if (!valid(make)) throw new IOException();
        JSONArray entries = list.getJSONArray(make);
        if (entries.length() < 1 || entries.length() > 5000) throw new IOException();
        for (int i = 0; i < entries.length(); i++)
          if (!(entries.get(i) instanceof String) || !valid(entries.getString(i)))
            throw new IOException();
      }
    }
  }

  private static boolean valid(String s) {
    return s.length() <= 100 && !s.trim().isEmpty() && !s.contains("\n");
  }

  static JSONObject parse(InputStream in) throws Exception {
    ByteArrayOutputStream b = new ByteArrayOutputStream();
    FilesBox.copy(in, b, 3 * 1024 * 1024);
    return new JSONObject(b.toString("UTF-8"));
  }

  static synchronized Catalog get(Context context) {
    if (current == null) {
      try (InputStream stream = context.getAssets().open("catalog.json")) {
        current = new Catalog(parse(stream));
      } catch (Exception e) {
        throw new IllegalStateException("Повреждён встроенный каталог", e);
      }
      File local = new File(context.getFilesDir(), "catalog.json");
      if (local.isFile())
        try (InputStream in = new FileInputStream(local)) {
          Catalog override = new Catalog(parse(in));
          if (override.version > current.version) current = override;
        } catch (Exception ignored) {
          /* The bundled data remains available offline. */
        }
    }
    return current;
  }

  static synchronized boolean install(Context context, InputStream in) throws Exception {
    JSONObject raw = parse(in);
    Catalog newer = new Catalog(raw);
    if (newer.version <= get(context).version) return false;
    File target = new File(context.getFilesDir(), "catalog.json");
    File tmp = new File(context.getFilesDir(), "catalog.new");
    try (FileOutputStream out = new FileOutputStream(tmp)) {
      out.write(raw.toString().getBytes(StandardCharsets.UTF_8));
      out.getFD().sync();
    }
    if (!tmp.renameTo(target)) throw new IOException();
    current = newer;
    return true;
  }

  static void update(MainActivity a, Uri uri) {
    Toast.makeText(a, "Проверяю каталог…", Toast.LENGTH_SHORT).show();
    new Thread(
            () -> {
              HttpURLConnection request = null;
              try {
                if (uri == null) {
                  request = (HttpURLConnection) new URL(URL_DB).openConnection();
                  request.setConnectTimeout(10000);
                  request.setReadTimeout(18000);
                  request.setInstanceFollowRedirects(false);
                  if (request.getResponseCode() != 200) throw new IOException();
                }
                boolean changed;
                try (InputStream in =
                    uri == null
                        ? request.getInputStream()
                        : a.getContentResolver().openInputStream(uri)) {
                  changed = install(a, in);
                }
                a.runOnUiThread(
                    () -> {
                      if (!a.isDestroyed()) {
                        a.notice(changed ? "Каталог обновлён" : "Установлена актуальная версия");
                        a.show();
                      }
                    });
              } catch (Exception e) {
                a.runOnUiThread(
                    () -> a.notice("Не удалось обновить каталог. Локальная база сохранена."));
              } finally {
                if (request != null) request.disconnect();
              }
            })
        .start();
  }

  static void credits(MainActivity a) {
    try (InputStream in = a.getAssets().open("ATTRIBUTION.md")) {
      ByteArrayOutputStream buf = new ByteArrayOutputStream();
      FilesBox.copy(in, buf, 200000);
      new GarageDialog(a)
          .title("Источники каталога")
          .message(
              "Vehicle data by VehiclesDB (vehiclesdb.com) · CC BY 4.0 · v2026.12.2\n"
                  + "Выбраны четыре категории, модели сгруппированы по маркам.\n\n"
                  + "Логотипы — Simple Icons 13.21.0 (simpleicons.org). Права на товарные знаки"
                  + " принадлежат их владельцам.\n\n"
                  + buf.toString("UTF-8"))
          .neutral(
              "VehiclesDB",
              (d, w) ->
                  a.startActivity(
                      new Intent(Intent.ACTION_VIEW, Uri.parse("https://vehiclesdb.com"))))
          .positive("Закрыть", null)
          .show();
    } catch (Exception e) {
      a.notice("Vehicle data by VehiclesDB (vehiclesdb.com)");
    }
  }

  static String fold(String s) {
    return Normalizer.normalize(s, Normalizer.Form.NFD)
        .replaceAll("\\p{M}+", "")
        .toLowerCase(Locale.ROOT);
  }

  static String slug(String name) {
    return fold(name).replaceAll("[^a-z0-9]", "");
  }

  static String key(JSONObject car) {
    String make = car.optString("make");
    if (!make.isEmpty()) return make;
    String name = car.optString("name").trim();
    if (name.toLowerCase(Locale.ROOT).startsWith("mercedes")) return "Mercedes-Benz";
    return name.split(" ")[0];
  }

  static final class Badge extends View {
    Path path;
    final Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);
    String mark;

    Badge(MainActivity a, String name) {
      super(a);
      pen.setColor(a.accent);
      pen.setTextAlign(Paint.Align.CENTER);
      pen.setTypeface(Typeface.DEFAULT_BOLD);
      setBackground(a.shape(a.prefs.getBoolean("light", false) ? 0xffe3efff : 0xff152d46, 13));
      bind(name);
    }

    void bind(String make) {
      path = null;
      String code = slug(make);
      if (code.equals("mercedes")) code = "mercedesbenz";
      mark =
          make.isEmpty()
              ? "MG"
              : make.substring(0, Math.min(make.length(), 2)).toUpperCase(Locale.ROOT);
      try {
        if (logos == null)
          try (InputStream stream = getContext().getAssets().open("logos.json")) {
            logos = parse(stream);
          }
        if (logos.has(code)) path = PathParser.createPathFromPathData(logos.getString(code));
      } catch (Exception ignored) {
      }
      setContentDescription(make);
      invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
      float dim = Math.min(getWidth(), getHeight());
      if (path != null) {
        float scale = dim / 34f;
        canvas.save();
        canvas.translate(getWidth() / 2f - scale * 12, getHeight() / 2f - scale * 12);
        canvas.scale(scale, scale);
        canvas.drawPath(path, pen);
        canvas.restore();
      } else {
        pen.setTextSize(dim * .36f);
        canvas.drawText(
            mark, getWidth() / 2f, getHeight() / 2f - (pen.ascent() + pen.descent()) / 2f, pen);
      }
    }
  }

  static final class Picker {
    final MainActivity a;
    final TextView type, make, model;
    final Badge badge;
    final EditText name;
    int kind;
    String brand = "", variant = "";

    Picker(MainActivity a, LinearLayout column, JSONObject c, EditText name) {
      this.a = a;
      this.name = name;
      kind = Math.max(0, Arrays.asList(TYPES).indexOf(c.optString("kind")));
      brand = c.optString("make");
      variant = c.optString("model");
      LinearLayout block = new LinearLayout(a);
      block.setOrientation(LinearLayout.VERTICAL);
      column.addView(block, 0);
      type = cell();
      block.addView(type);
      LinearLayout pair = new LinearLayout(a);
      pair.setGravity(Gravity.CENTER_VERTICAL);
      badge = new Badge(a, brand);
      pair.addView(badge, new LinearLayout.LayoutParams(a.dp(46), a.dp(46)));
      make = cell();
      LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
      p.leftMargin = a.dp(8);
      pair.addView(make, p);
      block.addView(pair);
      model = cell();
      block.addView(model);
      type.setOnClickListener(
          v ->
              new GarageDialog(a)
                  .title("Тип транспорта")
                  .items(
                      LABELS,
                      kind,
                      GarageIcon.VEHICLES,
                      (d, i) -> {
                        if (i != kind) {
                          clearPrevious();
                          kind = i;
                          brand = "";
                          variant = "";
                          refresh();
                        }
                      })
                  .show());
      make.setOnClickListener(v -> choose(true));
      model.setOnClickListener(v -> choose(brand.isEmpty()));
      refresh();
    }

    TextView cell() {
      TextView t = a.text("", 16, a.ink);
      a.ui.selector(t, null);
      LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
      p.topMargin = a.ui.dp(4);
      p.bottomMargin = a.ui.dp(4);
      t.setLayoutParams(p);
      return t;
    }

    void refresh() {
      type.setText(LABELS[kind]);
      type.setCompoundDrawablesRelative(
          new GarageIcon(GarageIcon.VEHICLES[kind], a.accent, a.ui.dp(26)),
          null,
          new GarageIcon(GarageIcon.Mark.DOWN, a.accent, a.ui.dp(19)),
          null);
      make.setText(brand.isEmpty() ? "Выбрать марку" : brand);
      model.setText(variant.isEmpty() ? "Выбрать модель" : variant);
      badge.bind(brand);
    }

    void choose(boolean brands) {
      JSONObject group = get(a).vehicles.optJSONObject(TYPES[kind]);
      List<String> entries = new ArrayList<>();
      if (brands) {
        for (Iterator<String> it = group.keys(); it.hasNext(); ) entries.add(it.next());
      } else {
        JSONArray list = group.optJSONArray(brand);
        if (list != null) for (int i = 0; i < list.length(); i++) entries.add(list.optString(i));
      }
      Collections.sort(entries, String.CASE_INSENSITIVE_ORDER);
      LinearLayout l = new LinearLayout(a);
      l.setOrientation(LinearLayout.VERTICAL);

      EditText query = new EditText(a);
      query.setHint(brands ? "Поиск марки" : "Поиск модели");
      query.setTextColor(a.ink);
      query.setHintTextColor(a.muted);
      query.setSingleLine();
      a.ui.input(query);
      query.setCompoundDrawablesRelative(
          new GarageIcon(GarageIcon.Mark.SEARCH, a.accent, a.ui.dp(21)), null, null, null);
      query.setCompoundDrawablePadding(a.ui.dp(10));
      l.addView(query);
      ListView list = new ListView(a);
      list.setDividerHeight(0);
      list.setPadding(0, a.ui.dp(8), 0, a.ui.dp(8));
      list.setClipToPadding(false);
      list.setSelector(android.R.color.transparent);
      l.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
      List<String> found = new ArrayList<>(entries);
      ArrayAdapter<String> adapter =
          new ArrayAdapter<String>(a, android.R.layout.simple_list_item_1, found) {
            @Override
            public View getView(int i, View old, ViewGroup parent) {
              String item = getItem(i);
              LinearLayout line = new LinearLayout(a);
              line.setGravity(Gravity.CENTER_VERTICAL);
              boolean selected = item.equals(brands ? brand : variant);
              line.setSelected(selected);
              line.setBackground(a.ui.touch(selected ? a.ui.selected : Color.TRANSPARENT, 0, 12));
              line.setPadding(a.ui.dp(6), a.ui.dp(7), a.ui.dp(8), a.ui.dp(7));
              line.setMinimumHeight(a.dp(50));
              if (brands)
                line.addView(new Badge(a, item), new LinearLayout.LayoutParams(a.dp(40), a.dp(40)));
              TextView text = a.ui.label(a, item, 16, selected ? a.accent : a.ink, selected);
              if (selected)
                text.setCompoundDrawablesRelative(
                    null, null, new GarageIcon(GarageIcon.Mark.CHECK, a.accent, a.ui.dp(22)), null);
              text.setPadding(a.dp(12), 0, 0, 0);
              line.addView(text, new LinearLayout.LayoutParams(0, -2, 1));
              return line;
            }
          };
      list.setAdapter(adapter);
      TextView custom = a.text("Ввести свой вариант", 15, a.accent);
      custom.setGravity(17);
      custom.setPadding(0, a.dp(16), 0, a.dp(16));
      custom.setBackground(a.ui.touch(a.ui.selected, a.ui.stroke, 13));
      custom.setMinHeight(a.ui.dp(48));
      custom.setPadding(a.ui.dp(8), a.ui.dp(11), a.ui.dp(8), a.ui.dp(11));
      custom.setMaxLines(2);
      custom.setEllipsize(android.text.TextUtils.TruncateAt.END);
      l.addView(custom);
      AlertDialog dlg = new GarageDialog(a).title(brands ? "Марка" : brand).picker(l).open();
      query.addTextChangedListener(
          new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int i, int j, int k) {}

            public void onTextChanged(CharSequence s, int i, int j, int k) {}

            public void afterTextChanged(Editable e) {
              String q = fold(e.toString().trim());
              found.clear();
              for (String s : entries) if (fold(s).contains(q)) found.add(s);
              adapter.notifyDataSetChanged();
              custom.setText(
                  q.isEmpty()
                      ? "Ввести свой вариант"
                      : "Использовать «" + e.toString().trim() + "»");
            }
          });
      list.setOnItemClickListener((v, row, i, id) -> selected(brands, found.get(i), dlg));
      custom.setOnClickListener(
          v -> {
            String value = query.getText().toString().trim();
            if (!valid(value)) {
              query.setError("Введите от 1 до 100 символов");
              query.requestFocus();
              return;
            }
            for (String e : entries)
              if (fold(value).equals(fold(e))) {
                value = e;
                break;
              }
            selected(brands, value, dlg);
          });
    }

    void clearPrevious() {
      if (!brand.isEmpty()
          && name.getText().toString().trim().equals((brand + " " + variant).trim()))
        name.setText("");
    }

    void selected(boolean brands, String value, AlertDialog d) {
      d.dismiss();
      if (brands) {
        if (!value.equals(brand)) {
          clearPrevious();
          brand = value;
          variant = "";
        }
        refresh();
        choose(false);
      } else {
        variant = value;
        name.setText(brand + " " + variant);
        refresh();
      }
    }

    void apply(JSONObject car) throws JSONException {
      car.put("kind", TYPES[kind]);
      car.put("make", brand);
      car.put("model", variant);
    }
  }
}

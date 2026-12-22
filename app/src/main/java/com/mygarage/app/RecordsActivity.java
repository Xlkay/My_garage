package com.mygarage.app;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import androidx.core.content.FileProvider;
import java.io.*;
import java.time.LocalDate;
import java.util.*;
import org.json.*;

public final class RecordsActivity extends Activity {
  static Intent intent(Context ctx, JSONObject car, String view, JSONObject part) {
    return new Intent(ctx, RecordsActivity.class)
        .putExtra("car", car.optString("id"))
        .putExtra("view", view)
        .putExtra("part", part == null ? "" : part.optString("id"));
  }

  private String carId, partId, entryId = "", exportId = "";
  private boolean documents, startedAtPart, busy;
  private JSONArray fleet;
  private JSONObject car, part, entry;
  private LinearLayout root;
  private int bg, card, ink, dim, blue, border;
  private static final int ADD = 240, EXPORT = 241;
  private static final int MAX = 6;

  private int dp(int v) {
    return Math.round(getResources().getDisplayMetrics().density * v);
  }

  private void note(String s) {
    Toast.makeText(this, s, Toast.LENGTH_LONG).show();
  }

  @Override
  public void onCreate(Bundle saved) {
    super.onCreate(saved);
    carId = getIntent().getStringExtra("car");
    partId = getIntent().getStringExtra("part");
    if (partId == null) partId = "";
    startedAtPart = !partId.isEmpty();
    documents = "documents".equals(getIntent().getStringExtra("view"));
    if (saved != null) {
      partId = saved.getString("part", "");
      entryId = saved.getString("entry", "");
      exportId = saved.getString("file", "");
    }
    boolean light = GarageData.prefs(this).getBoolean("light", false);
    bg = light ? 0xffeef3f9 : 0xff090f19;
    card = light ? Color.WHITE : 0xff111e30;
    ink = light ? 0xff17243a : 0xfff1f5f9;
    dim = light ? 0xff52647b : 0xffa8b9cf;
    blue = light ? 0xff1762c9 : 0xff65c5ff;
    border = light ? 0xffd5dfeb : 0xff243d57;
    if (Build.VERSION.SDK_INT >= 30) getWindow().setDecorFitsSystemWindows(false);
    draw();
  }

  @Override
  protected void onSaveInstanceState(Bundle out) {
    super.onSaveInstanceState(out);
    out.putString("part", partId);
    out.putString("entry", entryId);
    out.putString("file", exportId);
  }

  @Override
  public void onBackPressed() {
    back();
  }

  private void back() {
    if (busy) return;
    if (!entryId.isEmpty()) entryId = "";
    else if (!partId.isEmpty() && !startedAtPart) partId = "";
    else {
      finish();
      return;
    }
    draw();
  }

  private GradientDrawable shape(int color, int radius) {
    GradientDrawable d = new GradientDrawable();
    d.setColor(color);
    d.setCornerRadius(dp(radius));
    d.setStroke(dp(1), border);
    return d;
  }

  private LinearLayout box(LinearLayout parent) {
    LinearLayout l = new LinearLayout(this);
    l.setOrientation(LinearLayout.VERTICAL);
    l.setPadding(dp(16), dp(14), dp(16), dp(14));
    l.setBackground(shape(card, 18));
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
    lp.bottomMargin = dp(10);
    parent.addView(l, lp);
    return l;
  }

  private TextView label(LinearLayout parent, String text, int size, int color, boolean bold) {
    TextView v = new TextView(this);
    v.setText(text);
    v.setTextColor(color);
    v.setTextSize(size);
    v.setTypeface(
        Typeface.create(
            bold ? "sans-serif-medium" : "sans-serif", android.graphics.Typeface.NORMAL));
    v.setPadding(0, dp(3), 0, dp(4));
    parent.addView(v, new LinearLayout.LayoutParams(-1, -2));
    return v;
  }

  private void action(LinearLayout parent, String text, Runnable job) {
    TextView v = label(parent, text, 15, blue, true);
    v.setGravity(17);
    v.setBackground(shape(card, 14));
    v.setMinHeight(dp(49));
    LinearLayout.LayoutParams p = (LinearLayout.LayoutParams) v.getLayoutParams();
    p.topMargin = dp(4);
    p.bottomMargin = dp(9);
    v.setOnClickListener(
        ignore -> {
          if (!busy) job.run();
        });
  }

  private String money(double amount) {
    return String.format(Locale.getDefault(), "%,.2f грн", amount);
  }

  private String km(double mileage) {
    return String.format(Locale.US, "%,.0f км", mileage).replace(',', ' ');
  }

  private void draw() {
    try {
      fleet = GarageData.cars(this);
      car = GarageData.find(fleet, carId);
      if (car == null) {
        finish();
        return;
      }
      part = GarageData.find(car.optJSONArray("parts"), partId);
      if (!partId.isEmpty() && part == null) {
        finish();
        return;
      }
      LinearLayout page = new LinearLayout(this);
      page.setOrientation(LinearLayout.VERTICAL);
      page.setBackgroundColor(bg);
      page.setOnApplyWindowInsetsListener(
          (v, i) -> {
            if (Build.VERSION.SDK_INT >= 30) {
              Insets pad =
                  i.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
              v.setPadding(pad.left, pad.top, pad.right, pad.bottom);
            }
            return i;
          });
      LinearLayout top = new LinearLayout(this);
      top.setGravity(Gravity.CENTER_VERTICAL);
      top.setPadding(dp(18), dp(6), dp(18), 0);
      TextView back = label(top, "‹  Назад", 17, blue, true);
      back.setGravity(Gravity.CENTER_VERTICAL);
      back.setLayoutParams(new LinearLayout.LayoutParams(dp(106), dp(48)));
      back.setOnClickListener(v -> back());
      TextView vehicle =
          label(top, car.optString("name") + "  ·  " + car.optString("plate"), 13, dim, false);
      vehicle.setGravity(Gravity.END);
      vehicle.setMaxLines(2);
      page.addView(top);
      ScrollView scroll = new ScrollView(this);
      root = new LinearLayout(this);
      root.setOrientation(LinearLayout.VERTICAL);
      root.setPadding(dp(17), dp(3), dp(17), dp(22));
      scroll.addView(root);
      page.addView(scroll);
      setContentView(page);
      if (Build.VERSION.SDK_INT >= 30 && getWindow().getInsetsController() != null) {
        final int bars =
            android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
                | android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS;
        getWindow()
            .getInsetsController()
            .setSystemBarsAppearance(
                GarageData.prefs(this).getBoolean("light", false) ? bars : 0, bars);
      }
      String heading =
          documents ? "Документы" : part == null ? "История обслуживания" : part.optString("name");
      label(root, heading, 25, ink, true).setPadding(0, 0, 0, dp(16));
      if (!documents && part == null) {
        showParts();
        return;
      }
      JSONArray rows =
          GarageData.array(documents ? car : part, documents ? "documents" : "history");
      entry = GarageData.find(rows, entryId);
      if (entry != null) {
        detail(rows);
        return;
      }
      entryId = "";
      if (documents) action(root, "＋  Добавить документ", () -> edit(null));
      if (rows.length() == 0)
        label(
            root,
            documents
                ? "Добавь страховку, техосмотр или другой документ."
                : "После «Обслужить» здесь появятся дата, пробег и чеки.",
            15,
            dim,
            false);
      List<JSONObject> ordered = new ArrayList<>();
      for (int i = rows.length() - 1; i >= 0; i--) ordered.add(rows.getJSONObject(i));
      if (documents)
        Collections.sort(ordered, Comparator.comparing(o -> o.optString("date", "9999-12-31")));
      for (JSONObject item : ordered) {
        LinearLayout box = box(root);
        label(box, documents ? item.optString("name") : Deadlines.date(item), 18, ink, true);
        if (documents) {
          long left = Deadlines.remaining(item, LocalDate.now());
          label(
              box,
              Deadlines.date(item) + "   ·   " + Deadlines.status(left),
              14,
              left < 0
                  ? 0xfff35d60
                  : left <= GarageData.prefs(this).getInt(Deadlines.DAYS, 7) ? 0xffe09325 : dim,
              false);
        } else
          label(
              box,
              km(item.optDouble("km"))
                  + (item.has("price") ? "   ·   " + money(item.optDouble("price")) : ""),
              15,
              dim,
              false);
        String notes = item.optString("note");
        if (!notes.isEmpty()) label(box, notes, 14, dim, false).setMaxLines(2);
        label(
            box,
            "Вложения  " + GarageData.array(item, "files").length() + " / 6    ›",
            14,
            blue,
            true);
        box.setOnClickListener(
            v -> {
              entryId = item.optString("id");
              draw();
            });
      }
    } catch (Exception e) {
      note("Не удалось прочитать записи");
      finish();
    }
  }

  private void showParts() throws JSONException {
    JSONArray parts = GarageData.array(car, "parts");
    if (parts.length() == 0)
      label(root, "Сначала добавь комплектующее во вкладке Т.О.", 15, dim, false);
    for (int i = 0; i < parts.length(); i++) {
      JSONObject p = parts.getJSONObject(i);
      LinearLayout b = box(root);
      label(b, p.optString("name"), 17, ink, true);
      JSONArray h = GarageData.array(p, "history");
      label(
          b,
          "Записей — " + h.length() + "   ·   Установка на " + km(p.optDouble("last")),
          14,
          dim,
          false);
      label(b, "Открыть историю   ›", 14, blue, true);
      b.setOnClickListener(
          v -> {
            partId = p.optString("id");
            draw();
          });
    }
  }

  private void save() {
    GarageData.prefs(this).edit().putString("cars", fleet.toString()).apply();
    if (documents) Deadlines.check(this);
    draw();
  }

  private void detail(JSONArray rows) throws Exception {
    LinearLayout hero = box(root);
    label(hero, documents ? entry.optString("name") : km(entry.optDouble("km")), 20, ink, true);
    label(hero, (documents ? "Действует до  " : "") + Deadlines.date(entry), 15, dim, false);
    if (!documents && entry.has("price"))
      label(hero, money(entry.optDouble("price")), 16, blue, true);
    if (entry.has("interval"))
      label(hero, "Регламент  " + km(entry.optDouble("interval")), 14, dim, false);
    if (!entry.optString("note").isEmpty()) label(hero, entry.optString("note"), 15, ink, false);
    action(hero, documents ? "Изменить документ" : "Стоимость и заметки", () -> edit(entry));
    JSONArray files = GarageData.array(entry, "files");
    label(root, documents ? "Фото и файлы" : "Фото и чеки", 18, ink, true);
    if (files.length() < MAX)
      action(
          root,
          "＋  Прикрепить   ·   " + files.length() + " / 6",
          () -> {
            Intent i =
                new Intent(Intent.ACTION_OPEN_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE)
                    .setType(documents ? "*/*" : "image/*")
                    .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
            startActivityForResult(i, ADD);
          });
    else label(root, "Прикреплено 6 из 6", 14, dim, false);
    for (int k = 0; k < files.length(); k++) {
      JSONObject f = files.getJSONObject(k);
      LinearLayout panel = box(root);
      File disk = FilesBox.media(this, f.getString("id"));
      if (f.optString("mime").startsWith("image/")) {
        ImageView pic = new ImageView(this);
        pic.setScaleType(ImageView.ScaleType.FIT_CENTER);
        pic.setBackground(shape(bg, 14));
        panel.addView(pic, new LinearLayout.LayoutParams(-1, dp(178)));
        new Thread(
                () -> {
                  Bitmap b = FilesBox.thumbnail(disk, 960);
                  runOnUiThread(
                      () -> {
                        if (!isDestroyed() && b != null) pic.setImageBitmap(b);
                      });
                })
            .start();
        pic.setOnClickListener(v -> open(f, disk));
      }
      label(panel, f.optString("name"), 15, ink, true).setMaxLines(2);
      action(panel, "Открыть", () -> open(f, disk));
      action(
          panel,
          "Скачать на телефон",
          () -> {
            exportId = f.optString("id");
            startActivityForResult(
                new Intent(Intent.ACTION_CREATE_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE)
                    .setType(f.optString("mime", "application/octet-stream"))
                    .putExtra(Intent.EXTRA_TITLE, f.optString("name")),
                EXPORT);
          });
      action(
          panel,
          "Удалить вложение",
          () ->
              confirm(
                  "Удалить вложение?",
                  () -> {
                    GarageData.remove(files, f.optString("id"));
                    save();
                    FilesBox.discard(this, f);
                  }));
    }
    if (documents)
      action(
          root,
          "Удалить документ",
          () ->
              confirm(
                  "Удалить документ со всеми файлами?",
                  () -> {
                    JSONObject old = entry;
                    GarageData.remove(rows, entryId);
                    entryId = "";
                    Deadlines.clear(this, old);
                    save();
                    for (int i = 0; i < files.length(); i++)
                      FilesBox.discard(this, files.optJSONObject(i));
                  }));
  }

  private void open(JSONObject file, File disk) {
    try {
      if (!disk.isFile()) throw new IOException();
      Uri u = FileProvider.getUriForFile(this, getPackageName() + ".files", disk);
      startActivity(
          new Intent(Intent.ACTION_VIEW)
              .setDataAndType(u, file.optString("mime", "application/octet-stream"))
              .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
    } catch (Exception e) {
      note("Файл не открылся. Попробуй скачать его на телефон.");
    }
  }

  private void confirm(String message, Runnable job) {
    new AlertDialog.Builder(this)
        .setMessage(message)
        .setNegativeButton("Отмена", null)
        .setPositiveButton("Удалить", (d, i) -> job.run())
        .show();
  }

  private void edit(JSONObject item) {
    LinearLayout form = new LinearLayout(this);
    form.setPadding(dp(20), dp(6), dp(20), dp(10));
    form.setOrientation(LinearLayout.VERTICAL);
    EditText first = new EditText(this), notes = new EditText(this);
    first.setSingleLine();
    first.setHint(documents ? "Страховка, техосмотр…" : "Стоимость, грн");
    if (!documents) first.setInputType(8194);
    if (item != null) first.setText(item.optString(documents ? "name" : "price"));
    form.addView(first);
    TextView date = label(form, "", 16, blue, true);
    LocalDate[] expiry = {LocalDate.now().plusYears(1)};
    if (documents) {
      if (item != null) expiry[0] = LocalDate.parse(item.optString("date"));
      date.setText("До  " + expiry[0].format(Deadlines.SHORT) + "   ›");
      date.setMinHeight(dp(50));
      date.setGravity(16);
      date.setOnClickListener(
          v ->
              new DatePickerDialog(
                      this,
                      (picker, y, m, d) -> {
                        expiry[0] = LocalDate.of(y, m + 1, d);
                        date.setText("До  " + expiry[0].format(Deadlines.SHORT) + "   ›");
                      },
                      expiry[0].getYear(),
                      expiry[0].getMonthValue() - 1,
                      expiry[0].getDayOfMonth())
                  .show());
    } else date.setVisibility(View.GONE);
    notes.setHint("Заметка");
    notes.setMaxLines(4);
    if (item != null) notes.setText(item.optString("note"));
    form.addView(notes);
    AlertDialog dlg =
        new AlertDialog.Builder(this)
            .setTitle(documents ? "Документ" : "Обслуживание")
            .setView(form)
            .setNegativeButton("Отмена", null)
            .setPositiveButton("Сохранить", null)
            .create();
    dlg.show();
    dlg.getButton(AlertDialog.BUTTON_POSITIVE)
        .setOnClickListener(
            v -> {
              try {
                String value = first.getText().toString().trim();
                JSONObject obj = item == null ? new JSONObject() : item;
                if (documents) {
                  if (value.isEmpty()) {
                    first.setError("Введи название");
                    return;
                  }
                  if (item != null && !item.optString("date").equals(expiry[0].toString()))
                    Deadlines.clear(this, item);
                  obj.put("name", value).put("date", expiry[0].toString());
                } else if (value.isEmpty()) obj.remove("price");
                else {
                  double amount = Double.parseDouble(value.replace(',', '.'));
                  if (amount < 0 || !Double.isFinite(amount)) throw new NumberFormatException();
                  obj.put("price", amount);
                }
                obj.put("note", notes.getText().toString().trim());
                entryId = GarageData.ensureId(obj);
                if (item == null) GarageData.array(car, "documents").put(obj);
                dlg.dismiss();
                save();
                if (documents
                    && item == null
                    && !GarageData.prefs(this).getBoolean(Deadlines.ENABLED, false)) {
                  new AlertDialog.Builder(this)
                      .setTitle("Напоминать о документах?")
                      .setMessage(
                          "За 7 дней до окончания срока. Интервал можно изменить в разделе «Ещё».")
                      .setNegativeButton("Позже", null)
                      .setPositiveButton("Включить", (d, w) -> enable(this))
                      .show();
                }
              } catch (Exception ex) {
                first.setError("Проверь значение");
              }
            });
  }

  static void enable(Activity a) {
    GarageData.prefs(a).edit().putBoolean(Deadlines.ENABLED, true).apply();
    if (Build.VERSION.SDK_INT >= 33 && !Deadlines.permitted(a))
      a.requestPermissions(new String[] {android.Manifest.permission.POST_NOTIFICATIONS}, 298);
    Deadlines.check(a);
  }

  @Override
  public void onRequestPermissionsResult(int request, String[] p, int[] r) {
    super.onRequestPermissionsResult(request, p, r);
    if (request == 298) {
      Deadlines.check(this);
      if (!Deadlines.permitted(this)) note("Разреши уведомления в настройках Android");
    }
  }

  @Override
  protected void onActivityResult(int request, int result, Intent data) {
    super.onActivityResult(request, result, data);
    if (result != RESULT_OK || data == null || entry == null || busy) return;
    JSONArray files = entry.optJSONArray("files");
    if (files == null) return;
    if (request == EXPORT && data.getData() != null) {
      JSONObject f = GarageData.find(files, exportId);
      if (f == null) return;
      busy = true;
      new Thread(
              () -> {
                boolean ok = false;
                try (InputStream in = new FileInputStream(FilesBox.media(this, f.getString("id")));
                    OutputStream out =
                        getContentResolver().openOutputStream(data.getData(), "wt")) {
                  FilesBox.copy(in, out, FilesBox.FILE_LIMIT);
                  ok = true;
                } catch (Exception e) {
                  ok = false;
                }
                final boolean success = ok;
                runOnUiThread(
                    () -> {
                      busy = false;
                      note(success ? "Файл сохранён" : "Ошибка сохранения файла");
                    });
              })
          .start();
    } else if (request == ADD) {
      LinkedHashSet<Uri> uris = new LinkedHashSet<>();
      ClipData clip = data.getClipData();
      if (clip != null)
        for (int i = 0; i < clip.getItemCount(); i++) uris.add(clip.getItemAt(i).getUri());
      else if (data.getData() != null) uris.add(data.getData());
      if (uris.isEmpty()) return;
      if (files.length() + uris.size() > MAX) {
        note("Можно добавить ещё " + (MAX - files.length()) + " из 6");
        return;
      }
      busy = true;
      android.app.ProgressDialog progress =
          android.app.ProgressDialog.show(this, null, "Сохраняю вложения…", true, false);
      new Thread(
              () -> {
                ArrayList<JSONObject> fresh = new ArrayList<>();
                boolean valid = true;
                try {
                  for (Uri u : uris) fresh.add(FilesBox.take(this, u, !documents));
                } catch (Exception e) {
                  valid = false;
                }
                final boolean success = valid;
                runOnUiThread(
                    () -> {
                      busy = false;
                      if (!isDestroyed()) progress.dismiss();
                      if (!success || isDestroyed() || isFinishing()) {
                        for (JSONObject f : fresh) FilesBox.discard(this, f);
                        if (!isDestroyed()) note("Выбери доступные файлы до 50 МБ каждый");
                      } else {
                        for (JSONObject f : fresh) files.put(f);
                        save();
                      }
                    });
              })
          .start();
    }
  }
}

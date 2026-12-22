package com.mygarage.app;

import android.content.*;
import android.database.Cursor;
import android.graphics.*;
import android.net.Uri;
import android.provider.OpenableColumns;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;
import org.json.*;

final class FilesBox {
  static final long FILE_LIMIT = 50L * 1024 * 1024, BACKUP_LIMIT = 1024L * 1024 * 1024;
  static final String[] PHOTOS = {"photo", "docFront", "docBack"};

  static long copy(InputStream in, OutputStream out, long limit) throws IOException {
    if (in == null || out == null) throw new IOException("Не удалось открыть файл");
    byte[] buf = new byte[32768];
    long total = 0;
    for (int n; (n = in.read(buf)) != -1; ) {
      total += n;
      if (total > limit) throw new IOException("Превышен допустимый размер");
      out.write(buf, 0, n);
    }
    return total;
  }

  static String safeName(String name) {
    name = name.replace('/', '_').replace((char) 92, '_').replaceAll("[\\p{Cntrl}]", "").trim();
    return name.isEmpty() || name.equals(".") || name.equals("..")
        ? "Документ"
        : name.substring(0, Math.min(name.length(), 170));
  }

  static File media(Context c, String id) throws IOException {
    if (!id.matches("[a-f0-9-]{36}")) throw new IOException("Недопустимое вложение");
    File dir = new File(c.getFilesDir(), "media");
    if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException();
    return new File(dir, id);
  }

  static Bitmap thumbnail(File f, int target) {
    BitmapFactory.Options opts = new BitmapFactory.Options();
    opts.inJustDecodeBounds = true;
    BitmapFactory.decodeFile(f.getPath(), opts);
    if (opts.outHeight < 1 || opts.outWidth < 1) return null;
    opts.inJustDecodeBounds = false;
    opts.inSampleSize = 1;
    while (Math.max(opts.outHeight, opts.outWidth) / opts.inSampleSize > target)
      opts.inSampleSize *= 2;
    return BitmapFactory.decodeFile(f.getPath(), opts);
  }

  static JSONObject take(Context c, Uri uri, boolean image) throws Exception {
    if (!ContentResolver.SCHEME_CONTENT.equals(uri.getScheme())) throw new IOException();
    ContentResolver cr = c.getContentResolver();
    String name = "Документ", mime = cr.getType(uri);
    try (Cursor row =
        cr.query(uri, new String[] {OpenableColumns.DISPLAY_NAME}, null, null, null)) {
      if (row != null && row.moveToFirst() && !row.isNull(0)) name = safeName(row.getString(0));
    }
    if (mime == null) mime = "application/octet-stream";
    String id = GarageData.id();
    File f = media(c, id);
    try (InputStream in = cr.openInputStream(uri);
        OutputStream out = new FileOutputStream(f)) {
      long size = copy(in, out, FILE_LIMIT);
      if (size == 0) throw new IOException("Пустой файл");
      if (image && (!mime.startsWith("image/") || thumbnail(f, 512) == null))
        throw new IOException("Нужна фотография");
      return new JSONObject().put("id", id).put("name", name).put("mime", mime).put("size", size);
    } catch (Exception e) {
      f.delete();
      throw e;
    }
  }

  static void discard(Context c, JSONObject file) {
    try {
      media(c, file.getString("id")).delete();
    } catch (Exception ignored) {
    }
  }

  static List<JSONObject> entries(JSONObject car) {
    List<JSONObject> flat = new ArrayList<>();
    JSONArray docs = car.optJSONArray("documents");
    if (docs != null)
      for (int i = 0; i < docs.length(); i++)
        if (docs.optJSONObject(i) != null) flat.add(docs.optJSONObject(i));
    JSONArray parts = car.optJSONArray("parts");
    for (int i = 0; parts != null && i < parts.length(); i++) {
      JSONObject p = parts.optJSONObject(i);
      if (p == null) continue;
      JSONArray history = p.optJSONArray("history");
      for (int j = 0; history != null && j < history.length(); j++)
        if (history.optJSONObject(j) != null) flat.add(history.optJSONObject(j));
    }
    return flat;
  }

  static File photo(Context c, String path) throws IOException {
    Uri uri = Uri.parse(path);
    if (!"file".equals(uri.getScheme()) || uri.getPath() == null) throw new IOException();
    File f = new File(uri.getPath()).getCanonicalFile();
    File dir = c.getFilesDir().getCanonicalFile();
    if (dir.equals(f.getParentFile())
        && f.getName().matches("car-[a-zA-Z0-9-]{1,100}-(photo|docFront|docBack)\\.jpg")) return f;
    if (new File(dir, "media").equals(f.getParentFile())) return media(c, f.getName());
    throw new IOException();
  }

  static void eraseCar(Context c, JSONObject car) {
    for (JSONObject entry : entries(car)) {
      JSONArray files = entry.optJSONArray("files");
      for (int i = 0; files != null && i < files.length(); i++) discard(c, files.optJSONObject(i));
    }
    JSONArray docs = car.optJSONArray("documents");
    for (int i = 0; docs != null && i < docs.length(); i++)
      if (docs.optJSONObject(i) != null) Deadlines.clear(c, docs.optJSONObject(i));
    for (String key : PHOTOS)
      if (!car.optString(key).isEmpty())
        try {
          photo(c, car.optString(key)).delete();
        } catch (Exception ignored) {
        }
  }

  static void backup(Context c, OutputStream stream) throws Exception {
    SharedPreferences pref = GarageData.prefs(c);
    JSONObject data =
        new JSONObject()
            .put("format", 4)
            .put("light", pref.getBoolean("light", false))
            .put("active", pref.getInt("active_car", 0))
            .put("days", pref.getInt(Deadlines.DAYS, 7))
            .put("notify", pref.getBoolean(Deadlines.ENABLED, false));
    for (String k : GarageData.TABLES) data.put(k, new JSONArray(pref.getString(k, "[]")));
    Map<String, File> assets = new LinkedHashMap<>();
    JSONArray fleet = data.getJSONArray("cars");
    JSONObject readings = new JSONObject();
    data.put("readings", readings);
    for (int i = 0; i < fleet.length(); i++) {
      JSONObject car = fleet.getJSONObject(i);
      String carId = car.getString("id");
      JSONObject trip =
          new JSONObject(c.getSharedPreferences("trip-" + carId, Context.MODE_PRIVATE).getAll());
      trip.remove("pending");
      readings.put(carId, trip);
      for (String field : PHOTOS)
        if (!car.optString(field).isEmpty()) {
          File f = photo(c, car.optString(field));
          String id = GarageData.id();
          assets.put(id, f);
          car.put(field, id);
        }
      for (JSONObject entry : entries(car)) {
        JSONArray files = entry.optJSONArray("files");
        for (int j = 0; files != null && j < files.length(); j++) {
          String id = files.getJSONObject(j).getString("id");
          assets.put(id, media(c, id));
        }
      }
    }
    try (ZipOutputStream zip = new ZipOutputStream(new BufferedOutputStream(stream))) {
      byte[] metadata = data.toString().getBytes(StandardCharsets.UTF_8);
      if (metadata.length > 8 * 1024 * 1024) throw new IOException();
      zip.putNextEntry(new ZipEntry("garage.json"));
      zip.write(metadata);
      zip.closeEntry();
      long remaining = BACKUP_LIMIT;
      for (Map.Entry<String, File> e : assets.entrySet()) {
        zip.putNextEntry(new ZipEntry("media/" + e.getKey()));
        try (InputStream in = new FileInputStream(e.getValue())) {
          remaining -= copy(in, zip, Math.min(FILE_LIMIT, remaining));
        }
        zip.closeEntry();
      }
    }
  }

  static JSONObject readJson(InputStream in) throws Exception {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    copy(in, out, 8L * 1024 * 1024);
    return new JSONObject(out.toString("UTF-8"));
  }

  private static String require(Map<String, String> assets, Set<String> used, String old)
      throws IOException {
    if (!assets.containsKey(old) || !used.add(old)) throw new IOException("Не хватает вложения");
    return assets.get(old);
  }

  // Stage files under fresh, opaque IDs. No path from a ZIP is used as a local filename.
  static int restore(Context c, InputStream stream) throws Exception {
    BufferedInputStream input = new BufferedInputStream(stream);
    input.mark(10);
    boolean archive = input.read() == 'P';
    input.reset();
    Map<String, String> staged = new HashMap<>();
    Set<String> used = new HashSet<>();
    int missing = 0;
    try {
      JSONObject data = null;
      if (archive) {
        try (ZipInputStream zip = new ZipInputStream(input)) {
          long left = BACKUP_LIMIT;
          int count = 0;
          for (ZipEntry e; (e = zip.getNextEntry()) != null; ) {
            if (++count > 10000) throw new IOException();
            String key = e.getName();
            if (key.equals("garage.json") && data == null) {
              data = readJson(zip);
              continue;
            }
            if (!key.matches("media/[a-f0-9-]{36}")) throw new IOException();
            String before = key.substring(6), after = GarageData.id();
            if (staged.containsKey(before)) throw new IOException();
            staged.put(before, after);
            try (OutputStream out = new FileOutputStream(media(c, after))) {
              long bytes = copy(zip, out, Math.min(left, FILE_LIMIT));
              if (bytes == 0) throw new IOException();
              left -= bytes;
            }
          }
        }
        if (data == null || data.getInt("format") != 4) throw new IOException();
      } else {
        data = readJson(input);
      }
      SharedPreferences p = GarageData.prefs(c);
      JSONArray cars = data.getJSONArray("cars");
      Set<String> ids = new HashSet<>();
      for (int i = 0; i < cars.length(); i++) {
        JSONObject car = cars.getJSONObject(i);
        String id = GarageData.ensureId(car);
        if (!id.matches("[a-zA-Z0-9-]{1,100}")
            || !ids.add(id)
            || car.optString("name").isEmpty()
            || !Double.isFinite(car.optDouble("km"))
            || car.optDouble("km") < 0) throw new IOException();
        for (String k : PHOTOS)
          if (!car.optString(k).isEmpty()) {
            if (archive) {
              File file = media(c, require(staged, used, car.getString(k)));
              if (thumbnail(file, 400) == null) throw new IOException();
              car.put(k, Uri.fromFile(file).toString());
            } else {
              try {
                if (!photo(c, car.getString(k)).isFile()) throw new IOException();
              } catch (Exception gone) {
                car.remove(k);
                missing++;
              }
            }
          }
        for (JSONObject row : entries(car)) {
          GarageData.ensureId(row);
          JSONArray files = row.optJSONArray("files");
          if (files != null && files.length() > 6) throw new IOException();
          for (int j = 0; files != null && j < files.length(); j++) {
            JSONObject f = files.getJSONObject(j);
            f.put("id", require(staged, used, f.getString("id")));
            f.put("name", safeName(f.getString("name")));
          }
        }
      }
      if (used.size() != staged.size()) throw new IOException();
      GarageData.migrate(cars, p);
      SharedPreferences.Editor edit = p.edit();
      for (String key : GarageData.TABLES) {
        JSONArray a = data.getJSONArray(key);
        for (int j = 0; j < a.length(); j++) a.getJSONObject(j);
        edit.putString(key, a.toString());
      }
      if (archive)
        edit.putBoolean("light", data.optBoolean("light"))
            .putInt(Deadlines.DAYS, Math.min(90, Math.max(0, data.optInt("days", 7))))
            .putBoolean(Deadlines.ENABLED, data.optBoolean("notify"));
      int selected =
          Math.min(Math.max(0, data.optInt("active", 0)), Math.max(cars.length() - 1, 0));
      JSONArray old = GarageData.cars(c);
      if (!edit.putInt("active_car", selected).remove("dashboard_photo").commit())
        throw new IOException();
      staged.clear();
      if (archive) {
        JSONObject readings = data.optJSONObject("readings");
        for (int i = 0; i < old.length(); i++) {
          JSONObject car = old.optJSONObject(i);
          if (car == null) continue;
          eraseCar(c, car);
          String oldId = car.optString("id");
          if (!ids.contains(oldId) && oldId.matches("[a-zA-Z0-9-]{1,100}"))
            c.getSharedPreferences("trip-" + oldId, Context.MODE_PRIVATE).edit().clear().apply();
        }
        for (String id : ids) {
          JSONObject info = readings == null ? null : readings.optJSONObject(id);
          SharedPreferences.Editor editor =
              c.getSharedPreferences("trip-" + id, Context.MODE_PRIVATE).edit().clear();
          if (info != null) {
            for (String key :
                new String[] {"km", "avg", "burn", "odo", "level", "source", "note", "capacity"})
              if (info.has(key)) editor.putString(key, info.optString(key));
            editor
                .putBoolean("sync", info.optBoolean("sync"))
                .putLong("seconds", Math.max(0L, info.optLong("seconds")));
          }
          editor.apply();
        }
      }
      return missing;
    } finally {
      for (String id : staged.values()) media(c, id).delete();
    }
  }
}

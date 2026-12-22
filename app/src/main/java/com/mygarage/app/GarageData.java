package com.mygarage.app;

import android.content.Context;
import android.content.SharedPreferences;
import java.time.LocalDate;
import java.util.UUID;
import org.json.*;

final class GarageData {
  static final String[] TABLES = {"cars", "trips", "events", "expenses"};

  static SharedPreferences prefs(Context c) {
    return c.getSharedPreferences("garage", Context.MODE_PRIVATE);
  }

  static String id() {
    return UUID.randomUUID().toString();
  }

  static String ensureId(JSONObject o) throws JSONException {
    if (o.optString("id", "").isEmpty()) o.put("id", id());
    return o.getString("id");
  }

  static JSONArray array(JSONObject parent, String k) throws JSONException {
    if (parent.isNull(k)) parent.put(k, new JSONArray());
    return parent.getJSONArray(k);
  }

  static JSONObject find(JSONArray list, String id) {
    if (list != null && id != null && !id.isEmpty())
      for (int i = 0; i < list.length(); i++) {
        JSONObject item = list.optJSONObject(i);
        if (item != null && id.equals(item.optString("id"))) return item;
      }
    return null;
  }

  static void remove(JSONArray list, String id) {
    if (list != null && id != null)
      for (int i = 0; i < list.length(); i++) {
        JSONObject item = list.optJSONObject(i);
        if (item != null && id.equals(item.optString("id"))) {
          list.remove(i);
          return;
        }
      }
  }

  static JSONArray cars(Context c) throws JSONException {
    return new JSONArray(prefs(c).getString("cars", "[]"));
  }

  static JSONObject current(Context c) {
    try {
      JSONArray list = cars(c);
      return list.optJSONObject(
          Math.max(0, Math.min(prefs(c).getInt("active_car", 0), list.length() - 1)));
    } catch (Exception e) {
      return null;
    }
  }

  static void migrate(JSONArray cars, SharedPreferences prefs) throws JSONException {
    for (int i = 0; i < cars.length(); i++) {
      JSONObject car = cars.getJSONObject(i);
      if (i == 0
          && !car.has("id")
          && car.optString("photo").isEmpty()
          && !prefs.getString("dashboard_photo", "").isEmpty())
        car.put("photo", prefs.getString("dashboard_photo", ""));
      ensureId(car);
      JSONArray parts = array(car, "parts");
      for (int j = 0; j < parts.length(); j++) {
        JSONObject p = parts.getJSONObject(j);
        ensureId(p);
        if (!p.has("history") && p.optBoolean("serviced") && p.has("last")) {
          JSONObject record =
              new JSONObject().put("id", id()).put("km", p.getDouble("last")).put("legacy", true);
          array(p, "history").put(record);
        }
      }
    }
  }

  static boolean locked(JSONObject c, JSONObject part) {
    return part.optBoolean("serviced")
        && c.optDouble("km", 0) - part.optDouble("last", 0) < part.optDouble("interval", 0) * 0.5;
  }

  static void service(JSONObject c, JSONObject p) throws JSONException {
    if (locked(c, p)) return;
    ensureId(p);
    double km = c.getDouble("km");
    JSONObject record =
        new JSONObject()
            .put("id", id())
            .put("date", LocalDate.now().toString())
            .put("km", km)
            .put("price", p.optDouble("price", 0))
            .put("interval", p.getDouble("interval"));
    array(p, "history").put(record);
    p.put("last", km).put("serviced", true);
  }

  static void linkOldRows(JSONArray records, JSONArray cars) throws JSONException {
    for (int i = 0; i < records.length(); i++) {
      JSONObject row = records.optJSONObject(i);
      if (row == null || row.has("carId") || !row.has("car")) continue;
      JSONObject match = null;
      for (int j = 0; j < cars.length(); j++) {
        JSONObject car = cars.getJSONObject(j);
        if (row.optString("car").equals(car.optString("name"))) {
          if (match != null) {
            match = null;
            break;
          }
          match = car;
        }
      }
      if (match != null) row.put("carId", match.optString("id"));
    }
  }
}

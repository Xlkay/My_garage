package com.mygarage.app;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.Build;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import org.json.*;

public final class Deadlines extends BroadcastReceiver {
  static final String CHANNEL = "garage-docs", ENABLED = "docNotify", DAYS = "docDays";
  static final DateTimeFormatter SHORT = DateTimeFormatter.ofPattern("dd.MM.yyyy");

  static String date(JSONObject item) {
    try {
      return LocalDate.parse(item.optString("date")).format(SHORT);
    } catch (Exception e) {
      return "Дата не указана";
    }
  }

  static long remaining(JSONObject item, LocalDate today) {
    try {
      return ChronoUnit.DAYS.between(today, LocalDate.parse(item.optString("date")));
    } catch (Exception e) {
      return Long.MAX_VALUE;
    }
  }

  static boolean due(long remaining, int advance) {
    return remaining >= 0 && remaining <= advance;
  }

  static String status(long remaining) {
    if (remaining == Long.MAX_VALUE) return "Без даты";
    if (remaining < 0) return "Срок истёк";
    if (remaining == 0) return "Истекает сегодня";
    if (remaining == 1) return "Истекает завтра";
    return "Осталось " + remaining + " дн.";
  }

  static boolean permitted(Context c) {
    NotificationManager n = c.getSystemService(NotificationManager.class);
    if (Build.VERSION.SDK_INT >= 33
        && c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED) return false;
    NotificationChannel channel = n.getNotificationChannel(CHANNEL);
    return n.areNotificationsEnabled()
        && (channel == null || channel.getImportance() != NotificationManager.IMPORTANCE_NONE);
  }

  static void clear(Context c, JSONObject doc) {
    String key = "alert-" + doc.optString("id");
    c.getSystemService(NotificationManager.class).cancel(key, 1);
    GarageData.prefs(c).edit().remove(key).apply();
  }

  static void check(Context c) {
    SharedPreferences pref = GarageData.prefs(c);
    AlarmManager alarms = c.getSystemService(AlarmManager.class);
    PendingIntent alarm =
        PendingIntent.getBroadcast(
            c,
            203,
            new Intent(c, Deadlines.class),
            PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    if (!pref.getBoolean(ENABLED, false)) {
      alarms.cancel(alarm);
      return;
    }
    NotificationManager nm = c.getSystemService(NotificationManager.class);
    nm.createNotificationChannel(
        new NotificationChannel(
            CHANNEL, "Сроки документов", NotificationManager.IMPORTANCE_DEFAULT));
    ZonedDateTime now = ZonedDateTime.now(),
        next = now.withHour(9).withMinute(0).withSecond(0).withNano(0);
    if (!next.isAfter(now)) next = next.plusDays(1);
    alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.toInstant().toEpochMilli(), alarm);
    if (!permitted(c)) return;
    int ahead = pref.getInt(DAYS, 7);
    try {
      JSONArray cars = GarageData.cars(c);
      for (int i = 0; i < cars.length(); i++) {
        JSONObject car = cars.getJSONObject(i);
        JSONArray docs = car.optJSONArray("documents");
        for (int j = 0; docs != null && j < docs.length(); j++) {
          JSONObject doc = docs.getJSONObject(j);
          long left = remaining(doc, now.toLocalDate());
          if (!due(left, ahead)) continue;
          String tag = "alert-" + doc.getString("id"), mark = doc.getString("date") + "-" + ahead;
          if (mark.equals(pref.getString(tag, ""))) continue;
          Intent open = RecordsActivity.intent(c, car, "documents", null);
          open.setData(android.net.Uri.parse("mygarage:doc/" + doc.getString("id")));
          PendingIntent click =
              PendingIntent.getActivity(
                  c, 0, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
          Notification note =
              new Notification.Builder(c, CHANNEL)
                  .setSmallIcon(R.drawable.route)
                  .setContentTitle(car.optString("name") + " · " + doc.optString("name"))
                  .setContentText(status(left) + " · " + date(doc))
                  .setAutoCancel(true)
                  .setContentIntent(click)
                  .setVisibility(Notification.VISIBILITY_PRIVATE)
                  .build();
          nm.notify(tag, 1, note);
          pref.edit().putString(tag, mark).apply();
        }
      }
    } catch (JSONException | SecurityException ignored) {
    }
  }

  @Override
  public void onReceive(Context c, Intent i) {
    String action = i.getAction();
    if (action == null
        || Intent.ACTION_BOOT_COMPLETED.equals(action)
        || Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)
        || Intent.ACTION_TIME_CHANGED.equals(action)
        || Intent.ACTION_TIMEZONE_CHANGED.equals(action)) check(c);
  }
}

package com.mygarage.app;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.widget.*;
import androidx.core.content.FileProvider;
import java.io.*;
import java.time.LocalDate;
import java.util.Arrays;

final class Manage {
  static final int BACKUP = 400, RESTORE = 401, CATALOG = 402, APK = 403, ALLOW = 404;
  private final MainActivity a;

  Manage(MainActivity a) {
    this.a = a;
  }

  void render() {
    a.label("Настройки");
    a.button(
        a.prefs.getBoolean("light", false) ? "Тёмная тема" : "Светлая тема",
        () -> {
          a.prefs.edit().putBoolean("light", !a.prefs.getBoolean("light", false)).apply();
          a.show();
        });
    a.label("Напоминания");
    boolean on = a.prefs.getBoolean(Deadlines.ENABLED, false);
    int days = a.prefs.getInt(Deadlines.DAYS, 7);
    a.button(
        "Документы   ·   "
            + (!on ? "выключены" : days == 0 ? "в день окончания" : "за " + days + " дн."),
        this::notificationOptions);
    if (on && !Deadlines.permitted(a))
      a.button(
          "Разрешить уведомления в Android",
          () ->
              a.startActivity(
                  new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                      .putExtra(Settings.EXTRA_APP_PACKAGE, a.getPackageName())));
    a.label("Данные и обновления");
    a.button(
        "Сохранить резервную копию",
        () ->
            new AlertDialog.Builder(a)
                .setTitle("Резервная копия")
                .setMessage(
                    "ZIP содержит данные гаража, личные фото и документы без пароля. Выбери"
                        + " защищённое место для хранения.")
                .setNegativeButton("Отмена", null)
                .setPositiveButton(
                    "Выбрать папку",
                    (d, w) ->
                        a.startActivityForResult(
                            new Intent(Intent.ACTION_CREATE_DOCUMENT)
                                .setType("application/zip")
                                .addCategory(Intent.CATEGORY_OPENABLE)
                                .putExtra(
                                    Intent.EXTRA_TITLE, "MyGarage-" + LocalDate.now() + ".zip"),
                            BACKUP))
                .show());
    a.button("Восстановить из ZIP или JSON", () -> pick(RESTORE));
    a.button("Обновить приложение из APK", () -> pick(APK));
    Catalog catalog = Catalog.get(a);
    a.button(
        "Обновить каталог   ·   " + catalog.version,
        () ->
            new AlertDialog.Builder(a)
                .setTitle("Марки и модели")
                .setItems(
                    new String[] {
                      "Проверить обновления", "Выбрать файл JSON", "Источники и лицензии"
                    },
                    (d, i) -> {
                      if (i == 0) Catalog.update(a, null);
                      else if (i == 1) pick(CATALOG);
                      else Catalog.credits(a);
                    })
                .show());
    a.card(
        "My Garage  "
            + BuildConfig.VERSION_NAME
            + (BuildConfig.APPLICATION_ID.endsWith(".preview") ? " · Тест" : ""),
        "Километры  ·  гривны\n"
            + "Данные хранятся на телефоне\n"
            + "Vehicle data by VehiclesDB (vehiclesdb.com)");
  }

  void notificationOptions() {
    int[] values = {-1, 0, 1, 3, 7, 14, 30};
    int chosen = 0;
    if (a.prefs.getBoolean(Deadlines.ENABLED, false))
      for (int i = 1; i < values.length; i++)
        if (values[i] == a.prefs.getInt(Deadlines.DAYS, 7)) chosen = i;
    new AlertDialog.Builder(a)
        .setTitle("Когда напоминать о документах")
        .setSingleChoiceItems(
            new String[] {
              "Выключить",
              "В день окончания",
              "За день",
              "За 3 дня",
              "За неделю",
              "За 2 недели",
              "За 30 дней"
            },
            chosen,
            (d, i) -> {
              d.dismiss();
              if (i == 0) {
                a.prefs.edit().putBoolean(Deadlines.ENABLED, false).apply();
                a.getSystemService(NotificationManager.class).cancelAll();
                Deadlines.check(a);
              } else {
                a.prefs.edit().putInt(Deadlines.DAYS, values[i]).apply();
                RecordsActivity.enable(a);
              }
              a.show();
            })
        .setNegativeButton("Назад", null)
        .show();
  }

  private void pick(int code) {
    Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE);
    i.setType(code == APK ? "application/vnd.android.package-archive" : "*/*");
    a.startActivityForResult(i, code);
  }

  void result(int code, int result, Intent data) {
    if (code == ALLOW) {
      if (a.getPackageManager().canRequestPackageInstalls()) checkAndInstall(null);
      else a.notice("Установка не разрешена. Текущая версия сохранена.");
      return;
    }
    if (result != Activity.RESULT_OK || data == null || data.getData() == null) return;
    Uri uri = data.getData();
    if (!ContentResolver.SCHEME_CONTENT.equals(uri.getScheme())) {
      a.notice("Выбери файл через проводник");
      return;
    }
    if (code == CATALOG) Catalog.update(a, uri);
    if (code == APK) checkAndInstall(uri);
    if (code == BACKUP) archive(uri, false);
    if (code == RESTORE) {
      if (((TripApp) a.getApplication()).active()) {
        a.notice("Сначала заверши поездку");
        return;
      }
      new AlertDialog.Builder(a)
          .setTitle("Заменить данные гаража?")
          .setMessage(
              "Копия заменит текущие машины, историю, расходы и вложения. Старый JSON 3.5 не"
                  + " содержит самих фотографий. Сначала сохрани текущую копию.")
          .setNegativeButton("Отмена", null)
          .setPositiveButton("Восстановить", (d, i) -> archive(uri, true))
          .show();
    }
  }

  private void archive(Uri uri, boolean restore) {
    ProgressDialog progress =
        ProgressDialog.show(a, null, restore ? "Проверяю копию…" : "Сохраняю архив…", true, false);
    new Thread(
            () -> {
              try {
                int missing;
                if (restore)
                  try (InputStream in = a.getContentResolver().openInputStream(uri)) {
                    missing = FilesBox.restore(a, in);
                  }
                else
                  try (OutputStream out = a.getContentResolver().openOutputStream(uri, "wt")) {
                    FilesBox.backup(a, out);
                    missing = 0;
                  }
                a.runOnUiThread(
                    () -> {
                      if (a.isDestroyed()) return;
                      progress.dismiss();
                      if (restore) {
                        ((TripApp) a.getApplication()).afterRestore();
                        a.reload();
                        a.show();
                        Deadlines.check(a);
                      }
                      a.notice(
                          !restore
                              ? "Архив сохранён"
                              : missing == 0
                                  ? "Копия восстановлена"
                                  : "Данные восстановлены. Недоступно фото из старой копии — "
                                      + missing);
                    });
              } catch (Exception e) {
                a.runOnUiThread(
                    () -> {
                      if (!a.isDestroyed()) {
                        progress.dismiss();
                        a.notice(
                            restore
                                ? "Не удалось восстановить копию. Проверь файл."
                                : "Не удалось сохранить архив. Проверь место и доступ к файлам.");
                      }
                    });
              }
            })
        .start();
  }

  @SuppressWarnings("deprecation")
  static boolean sameSigner(PackageInfo local, PackageInfo apk) {
    Signature[] a =
        Build.VERSION.SDK_INT >= 28 ? local.signingInfo.getApkContentsSigners() : local.signatures;
    Signature[] b =
        Build.VERSION.SDK_INT >= 28 ? apk.signingInfo.getApkContentsSigners() : apk.signatures;
    return a != null && b != null && a.length > 0 && Arrays.equals(a, b);
  }

  @SuppressWarnings("deprecation")
  static long version(PackageInfo info) {
    return Build.VERSION.SDK_INT >= 28 ? info.getLongVersionCode() : info.versionCode;
  }

  @SuppressWarnings("deprecation")
  private void checkAndInstall(Uri input) {
    File dir = new File(a.getCacheDir(), "apk");
    dir.mkdirs();
    File file = new File(dir, "mygarage.apk");
    ProgressDialog progress =
        ProgressDialog.show(a, null, "Проверяю пакет и подпись…", true, false);
    new Thread(
            () -> {
              try {
                if (input != null)
                  try (InputStream in = a.getContentResolver().openInputStream(input);
                      FileOutputStream out = new FileOutputStream(file)) {
                    FilesBox.copy(in, out, 150L * 1024 * 1024);
                  }
                int flag =
                    Build.VERSION.SDK_INT >= 28
                        ? PackageManager.GET_SIGNING_CERTIFICATES
                        : PackageManager.GET_SIGNATURES;
                PackageManager pm = a.getPackageManager();
                PackageInfo local = pm.getPackageInfo(a.getPackageName(), flag);
                PackageInfo apk = pm.getPackageArchiveInfo(file.getPath(), flag);
                if (apk == null || !a.getPackageName().equals(apk.packageName))
                  throw new IllegalArgumentException("Выбран файл другого приложения");
                if (version(apk) <= version(local))
                  throw new IllegalArgumentException("Выбери более новую версию My Garage");
                if (!sameSigner(local, apk))
                  throw new IllegalArgumentException(
                      "Подпись APK отличается. Не удаляй установленное приложение.");
                a.runOnUiThread(
                    () -> {
                      if (a.isDestroyed()) return;
                      progress.dismiss();
                      new AlertDialog.Builder(a)
                          .setTitle("Обновить My Garage до " + apk.versionName + "?")
                          .setMessage(
                              "Подпись совпадает. Подтверди обновление в системном окне Android.")
                          .setNegativeButton("Отмена", null)
                          .setPositiveButton(
                              "Обновить",
                              (d, i) -> {
                                try {
                                  if (!pm.canRequestPackageInstalls()) {
                                    a.startActivityForResult(
                                        new Intent(
                                            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                            Uri.parse("package:" + a.getPackageName())),
                                        ALLOW);
                                  } else {
                                    Uri u =
                                        FileProvider.getUriForFile(
                                            a, a.getPackageName() + ".files", file);
                                    a.startActivity(
                                        new Intent(Intent.ACTION_VIEW)
                                            .setDataAndType(
                                                u, "application/vnd.android.package-archive")
                                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
                                  }
                                } catch (Exception ex) {
                                  a.notice("Открой APK в файловом менеджере Android");
                                }
                              })
                          .show();
                    });
              } catch (Exception e) {
                file.delete();
                String message =
                    e instanceof IllegalArgumentException
                        ? e.getMessage()
                        : "Не удалось проверить обновление";
                a.runOnUiThread(
                    () -> {
                      if (!a.isDestroyed()) {
                        progress.dismiss();
                        a.notice(message);
                      }
                    });
              }
            })
        .start();
  }
}

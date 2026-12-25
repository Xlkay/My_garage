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
          GarageStyle.prepare(a);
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
            new GarageDialog(a)
                .title("Резервная копия")
                .message(
                    "ZIP содержит данные гаража, личные фото и документы без пароля. Выбери"
                        + " защищённое место для хранения.")
                .negative("Отмена", null)
                .positive(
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
            new GarageDialog(a)
                .title("Марки и модели")
                .items(
                    new String[] {
                      "Проверить обновления", "Выбрать файл JSON", "Источники и лицензии"
                    },
                    -1,
                    new GarageIcon.Mark[] {
                      GarageIcon.Mark.UPDATE, GarageIcon.Mark.FILE, GarageIcon.Mark.INFO
                    },
                    (d, i) -> {
                      if (i == 0) Catalog.update(a, null);
                      else if (i == 1) pick(CATALOG);
                      else Catalog.credits(a);
                    })
                .show());
    a.card(
        a.getString(R.string.app_name),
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
    new GarageDialog(a)
        .title("Когда напоминать о документах")
        .items(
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
            null,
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
      new GarageDialog(a)
          .title("Заменить данные гаража?")
          .message(
              "Копия заменит текущие машины, историю, расходы и вложения. Старый JSON 3.5 не"
                  + " содержит самих фотографий. Сначала сохрани текущую копию.")
          .negative("Отмена", null)
          .dangerous()
          .positive("Восстановить", (d, i) -> archive(uri, true))
          .show();
    }
  }

  private void archive(Uri uri, boolean restore) {
    GarageDialog progress =
        GarageDialog.progress(a, restore ? "Проверяю копию…" : "Сохраняю архив…");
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
                        GarageStyle.prepare(a);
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
    if (Build.VERSION.SDK_INT >= 28 && (local.signingInfo == null || apk.signingInfo == null))
      return false;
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

  static void checkUpdate(PackageInfo local, PackageInfo apk) {
    if (apk == null || !local.packageName.equals(apk.packageName))
      throw new IllegalArgumentException(
          "Этот APK не обновит My Garage Тест. Выбери файл Test-Signed.apk.");
    if (version(apk) <= version(local))
      throw new IllegalArgumentException("Выбери более новую версию My Garage");
    if (!sameSigner(local, apk))
      throw new IllegalArgumentException(
          "Подпись APK отличается. Не удаляй установленное приложение.");
  }

  @SuppressWarnings("deprecation")
  private void checkAndInstall(Uri input) {
    File dir = new File(a.getCacheDir(), "apk");
    dir.mkdirs();
    File file = new File(dir, "mygarage.apk");
    GarageDialog progress = GarageDialog.progress(a, "Проверяю пакет и подпись…");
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
                checkUpdate(local, apk);
                a.runOnUiThread(
                    () -> {
                      if (a.isDestroyed()) return;
                      progress.dismiss();
                      new GarageDialog(a)
                          .title("Обновить My Garage Тест?")
                          .message(
                              local.versionName
                                  + " → "
                                  + apk.versionName
                                  + "\n"
                                  + "Карточки, документы и настройки сохранятся. Подтверди"
                                  + " обновление в Android.")
                          .negative("Отмена", null)
                          .positive(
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

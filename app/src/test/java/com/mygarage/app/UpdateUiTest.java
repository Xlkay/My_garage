package com.mygarage.app;

import static com.mygarage.app.TripAndroidTest.find;
import static com.mygarage.app.TripAndroidTest.render;
import static org.junit.Assert.*;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.nio.file.Files;
import java.time.LocalDate;
import java.util.*;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowAlertDialog;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, qualifiers = "w412dp-h915dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class UpdateUiTest {
  TripApp app;
  SharedPreferences prefs;
  JSONObject first, second;

  @Before
  public void fixture() throws Exception {
    app = (TripApp) RuntimeEnvironment.getApplication();
    prefs = GarageData.prefs(app);
    first = new JSONObject("{id:'a',name:'Škoda Roomster',plate:'KA 1520 AA',km:16164,parts:[]}");
    second =
        new JSONObject("{id:'b',name:'Renault Kardian',plate:'KA 7944 CB',km:164959,parts:[]}");
    prefs
        .edit()
        .clear()
        .putString("cars", new JSONArray().put(first).put(second).toString())
        .putInt("active_car", 0)
        .apply();
    app.selectActive();
  }

  private View root(Activity a) {
    return a.findViewById(android.R.id.content);
  }

  private View panel(AlertDialog d) {
    return d.getWindow().getDecorView();
  }

  private GarageDialog latest() {
    AlertDialog d = ShadowAlertDialog.getLatestAlertDialog();
    assertTrue(d instanceof GarageDialog);
    assertTrue(d.isShowing());
    return (GarageDialog) d;
  }

  private static <T extends View> T inside(View v, Class<T> kind) {
    if (kind.isInstance(v)) return kind.cast(v);
    if (v instanceof ViewGroup parent)
      for (int i = 0; i < parent.getChildCount(); i++) {
        T item = inside(parent.getChildAt(i), kind);
        if (item != null) return item;
      }
    return null;
  }

  // Render the actual view hierarchy and stacked windows at their requested sizes.
  private void screen(String name, Activity a, AlertDialog... dialogs) throws Exception {
    View base = root(a);
    int w = a.getResources().getDisplayMetrics().widthPixels;
    int h = a.getResources().getDisplayMetrics().heightPixels;
    Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
    Canvas canvas = new Canvas(out);
    base.measure(
        View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
        View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
    base.layout(0, 0, w, h);
    base.draw(canvas);
    for (AlertDialog d : dialogs) {
      View v = panel(d);
      WindowManager.LayoutParams lp = d.getWindow().getAttributes();
      int cap = h - a.getResources().getDisplayMetrics().densityDpi / 2;
      v.measure(
          View.MeasureSpec.makeMeasureSpec(lp.width, View.MeasureSpec.EXACTLY),
          View.MeasureSpec.makeMeasureSpec(
              lp.height > 0 ? Math.min(cap, lp.height) : cap,
              lp.height > 0 ? View.MeasureSpec.EXACTLY : View.MeasureSpec.AT_MOST));
      int x = v.getMeasuredWidth(), y = v.getMeasuredHeight();
      assertTrue(x > 0 && y > 0 && x <= w && y <= h);
      v.layout(0, 0, x, y);
      canvas.drawColor(Color.argb(Math.round(255 * lp.dimAmount), 0, 0, 0));
      int save = canvas.save();
      canvas.translate((w - x) / 2f, (h - y) / 2f);
      v.draw(canvas);
      canvas.restoreToCount(save);
    }
    if (System.getProperty("preview.dir") != null)
      try (FileOutputStream stream =
          new FileOutputStream(new File(System.getProperty("preview.dir"), name + ".png"))) {
        assertTrue(out.compress(Bitmap.CompressFormat.PNG, 100, stream));
      }
    out.recycle();
  }

  @Test
  public void nestedPickersRespectThemeSelectionAndCancellation() throws Exception {
    try (var c = Robolectric.buildActivity(MainActivity.class).setup()) {
      MainActivity a = c.get();
      for (boolean light : new boolean[] {false, true}) {
        if (light) {
          a.tab = 5;
          a.show();
          find(a.root, "Светлая тема").performClick();
        }
        a.tab = 1;
        a.show();
        assertEquals(light, a.ui.light);
        String theme = light ? "light" : "dark";
        screen("cards-" + theme, a);
        a.addVehicle();
        AlertDialog form = a.profileDialog;
        assertTrue(find(panel(form), Catalog.LABELS[0]).performClick());
        GarageDialog menu = latest();
        screen("vehicles-" + theme, a, form, menu);
        for (int i = 0; i < 4; i++) {
          TextView option = find(panel(menu), Catalog.LABELS[i]);
          assertNotNull(option);
          assertEquals(i == 0, option.isSelected());
          assertEquals(i == 0 ? a.ui.accent : a.ui.ink, option.getCurrentTextColor());
          assertNotNull(option.getCompoundDrawablesRelative()[0]);
        }
        find(panel(menu), Catalog.LABELS[1]).performClick();
        assertFalse(menu.isShowing());
        assertTrue(find(panel(form), Catalog.LABELS[1]).performClick());
        assertTrue(find(panel(latest()), Catalog.LABELS[1]).isSelected());
        latest().cancel();
        find(panel(form), "Выбрать марку").performClick();
        GarageDialog brand = latest();
        EditText q = inside(panel(brand), EditText.class);
        q.setText("renault");
        screen("catalog-" + theme, a, form, brand);
        find(panel(brand), "Использовать «renault»").performClick();
        GarageDialog model = latest();
        assertTrue(model != brand);
        inside(panel(model), EditText.class).setText("Mascott");
        find(panel(model), "Использовать «Mascott»").performClick();
        assertNotNull(find(panel(form), "Renault Mascott"));
        screen("vehicle-form-" + theme, a, form);
        form.getButton(AlertDialog.BUTTON_NEGATIVE).performClick();
        assertEquals(2, GarageData.cars(a).length());
      }
    }
  }

  @Test
  public void warningIsScopedToIncompleteProfiles() throws Exception {
    try (var c = Robolectric.buildActivity(MainActivity.class).setup()) {
      MainActivity a = c.get();
      a.tab = 1;
      a.show();
      JSONObject car = a.activeCar();
      assertEquals(a.ui.red, find(a.root.getChildAt(0), "Дополните профиль").getCurrentTextColor());
      for (String key :
          new String[] {"engine", "vin", "releaseDate", "photo", "docFront", "docBack"})
        car.put(key, "test");
      car.put("grossMass", 1800).put("emptyMass", 1250).put("volume", 1.6).put("price", 90000);
      a.show();
      assertNull(find(a.root.getChildAt(0), "Дополните профиль"));
      assertNotNull(find(a.root.getChildAt(1), "Дополните профиль"));
      car.remove("vin");
      a.show();
      assertNotNull(find(a.root.getChildAt(0), "Дополните профиль"));
      car.remove("photo");
      a.show();
      a.confirmDeleteVehicle(car);
      screen("confirm-car", a, latest());
      latest().getButton(AlertDialog.BUTTON_NEGATIVE).performClick();
      assertEquals(2, GarageData.cars(a).length());
    }
  }

  @Config(qualifiers = "w320dp-h568dp-xhdpi")
  @Test
  public void smallWindowActionsAndLoadingUseGarageTheme() throws Exception {
    try (var c = Robolectric.buildActivity(MainActivity.class).setup()) {
      MainActivity a = c.get();
      a.tab = 2;
      a.show();
      find(a.root, "Добавить пробег").performClick();
      GarageDialog d = latest();
      inside(panel(d), EditText.class).setText("156");
      d.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
      assertEquals(16320, a.activeCar().getInt("km"));
      a.tab = 4;
      a.show();
      find(a.root, "Настроить себестоимость").performClick();
      screen("money-input", a, latest());
      latest().cancel();
      a.tab = 5;
      a.show();
      a.manage.notificationOptions();
      screen("reminders", a, latest());
      latest().cancel();
      find(a.root, "Сохранить резервную копию").performClick();
      screen("backup-dialog", a, latest());
      latest().cancel();
      GarageDialog loading = GarageDialog.progress(a, "Проверяю копию…");
      assertNotNull(inside(panel(loading), ProgressBar.class));
      loading.dismiss();
    }
  }

  @Test
  public void documentsAndTripDialogsInLightMode() throws Exception {
    prefs.edit().putBoolean("light", true).apply();
    try (var c =
        Robolectric.buildActivity(
                RecordsActivity.class, RecordsActivity.intent(app, first, "documents", null))
            .setup()) {
      RecordsActivity a = c.get();
      find(root(a), "＋  Добавить документ").performClick();
      GarageDialog editor = latest();
      inside(panel(editor), EditText.class).setText("Страховка");
      screen("policy-form", a, editor);
      find(panel(editor), LocalDate.now().plusYears(1).format(Deadlines.SHORT)).performClick();
      GarageDialog date = latest();
      Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
      screen("policy-date", a, editor, date);
      DatePicker picker = inside(panel(date), DatePicker.class);
      assertNotNull(picker);
      picker.updateDate(2028, 4, 1);
      date.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
      assertNotNull(find(panel(editor), "01.05.2028"));
      editor.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
      assertEquals(
          "2028-05-01",
          GarageData.current(app).getJSONArray("documents").getJSONObject(0).getString("date"));
      latest().cancel();
    }
    try (var c = Robolectric.buildActivity(TripActivity.class).setup()) {
      TripActivity a = c.get();
      find(root(a), "Данные автомобиля").performClick();
      screen("trip-options", a, latest());
      latest().cancel();
      render(root(a), "trip-light");
    }
  }

  @Test
  public void packageReplacedAndLaunchKeepExistingGarageAndFiles() throws Exception {
    String mediaId = GarageData.id();
    File f = FilesBox.media(app, mediaId);
    byte[] content = {1, 4, 9, 16};
    Files.write(f.toPath(), content);
    JSONObject file =
        new JSONObject()
            .put("name", "policy.pdf")
            .put("id", mediaId)
            .put("mime", "application/pdf");
    second.put(
        "documents",
        new JSONArray()
            .put(
                new JSONObject()
                    .put("name", "Полис")
                    .put("id", "policy")
                    .put("date", "2029-05-01")
                    .put("files", new JSONArray().put(file))));
    second.put(
        "parts",
        new JSONArray(
            "[{id:'part',name:'Масло',interval:10000,serviced:true,last:160000,history:[{id:'old',km:160000,price:1550}]}]"));
    String cars = new JSONArray().put(first).put(second).toString();
    prefs
        .edit()
        .putString("cars", cars)
        .putInt("active_car", 1)
        .putBoolean("light", true)
        .putInt(Deadlines.DAYS, 14)
        .putString("expenses", "[{carId:'b',amount:100}]")
        .putString("trips", "[{carId:'b',km:200}]")
        .putString("events", "[{carId:'b',date:'10.10.2028'}]")
        .apply();
    app.selectActive();
    app.capacity(49);
    app.sync(true);
    new Deadlines().onReceive(app, new Intent(Intent.ACTION_MY_PACKAGE_REPLACED));
    try (var c = Robolectric.buildActivity(MainActivity.class).setup()) {
      MainActivity a = c.get();
      assertEquals(cars, a.cars.toString());
      assertEquals("b", a.activeCar().getString("id"));
      assertTrue(a.ui.light);
      assertTrue(app.sync());
      assertEquals(49, app.capacity(), .01);
      assertEquals(14, prefs.getInt(Deadlines.DAYS, 7));
      assertEquals(100, a.expenses.getJSONObject(0).getInt("amount"));
      assertEquals(200, a.trips.getJSONObject(0).getInt("km"));
      assertEquals(1, a.events.length());
      assertArrayEquals(content, Files.readAllBytes(f.toPath()));
      assertEquals("com.mygarage.app.preview", BuildConfig.APPLICATION_ID);
      assertEquals("com.mygarage.app.preview", a.getPackageName());
      assertEquals(
          "My Garage " + BuildConfig.VERSION_NAME + " Тест", a.getString(R.string.app_name));
      assertTrue(BuildConfig.VERSION_CODE > 4199999);
    }
  }

  private PackageInfo apk(String packageId, long version, String certificate) {
    PackageInfo info = new PackageInfo();
    info.packageName = packageId;
    info.setLongVersionCode(version);
    info.signingInfo = new SigningInfo();
    Shadows.shadowOf(info.signingInfo).setSignatures(new Signature[] {new Signature(certificate)});
    return info;
  }

  @Test
  public void onlyNewerBuildOfSameAppAndSignerCanReplaceInstalledApp() {
    String preview = "com.mygarage.app.preview";
    PackageInfo installed = apk(preview, 4100020, "aabb");
    PackageInfo next = apk(BuildConfig.APPLICATION_ID, BuildConfig.VERSION_CODE, "aabb");
    Manage.checkUpdate(apk(preview, 40, "aabb"), installed);
    Manage.checkUpdate(installed, next);
    Manage.checkUpdate(apk(preview, 4199999, "aabb"), next);
    Manage.checkUpdate(next, apk(preview, BuildConfig.VERSION_CODE + 1L, "aabb"));
    assertThrows(IllegalArgumentException.class, () -> Manage.checkUpdate(next, installed));
    assertThrows(IllegalArgumentException.class, () -> Manage.checkUpdate(next, next));
    assertThrows(
        IllegalArgumentException.class,
        () ->
            Manage.checkUpdate(
                installed, apk("com.mygarage.app", BuildConfig.VERSION_CODE, "aabb")));
    assertThrows(
        IllegalArgumentException.class,
        () -> Manage.checkUpdate(installed, apk(preview, BuildConfig.VERSION_CODE, "bbcc")));
    next.signingInfo = null;
    assertThrows(IllegalArgumentException.class, () -> Manage.checkUpdate(installed, next));
  }
}

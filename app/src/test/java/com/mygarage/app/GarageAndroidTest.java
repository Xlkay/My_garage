package com.mygarage.app;

import static com.mygarage.app.TripAndroidTest.*;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

import android.app.*;
import android.content.*;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.SystemClock;
import android.view.View;
import android.widget.*;
import java.io.*;
import java.nio.file.Files;
import java.time.*;
import java.util.*;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, qualifiers = "w412dp-h915dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class GarageAndroidTest {
  TripApp app;
  SharedPreferences p;
  JSONArray cars;

  @Before
  public void setUp() throws Exception {
    app = (TripApp) RuntimeEnvironment.getApplication();
    p = GarageData.prefs(app);
    cars =
        new JSONArray(
            "[{id:'a',name:'Renault Kardian',plate:'KA 1234"
                + " AA',km:24000,parts:[{name:'Колодки',last:22000,interval:10000,serviced:true,price:1200},{name:'Моторное"
                + " масло',last:14200,interval:10000,price:1950}]},{id:'b',name:'Renault"
                + " Mascott',plate:'KA 5678"
                + " BB',km:170000,parts:[{name:'Амортизаторы',last:148000,interval:40000}]}]");
    p.edit()
        .clear()
        .putString("cars", cars.toString())
        .putString("expenses", "[{car:'Renault Kardian',amount:150}]")
        .putString("trips", "[{car:'Renault Mascott',km:17}]")
        .putInt("active_car", 0)
        .apply();
    app.selectActive();
  }

  @Test
  public void allTabsAndMigrationKeepEachCarsOwnRecords() throws Exception {
    try (var activity = Robolectric.buildActivity(MainActivity.class).setup()) {
      MainActivity a = activity.get();
      View content = a.findViewById(android.R.id.content);
      for (int i = 0; i < 6; i++) {
        a.tab = i;
        a.show();
        render(
            content,
            new String[] {"home", "garage", "service", "calendar", "finance", "settings"}[i]);
      }
      a.tab = 1;
      a.garageDetails = true;
      a.show();
      render(content, "profile");
      a.tab = 2;
      a.show();
      JSONObject pads = a.activeCar().getJSONArray("parts").getJSONObject(0);
      assertEquals(22000, pads.getJSONArray("history").getJSONObject(0).getInt("km"));
      a.reload();
      a.show();
      assertEquals(
          1, a.activeCar().getJSONArray("parts").getJSONObject(0).getJSONArray("history").length());
      assertTrue(a.belongs(a.expenses.getJSONObject(0)));
      assertFalse(a.belongs(a.trips.getJSONObject(0)));
      assertNull(find(a.root, "Амортизаторы"));
      assertNotNull(find(a.root, "Колодки"));
      assertFalse(find(a.root, "✓ Обслужено").isClickable());
      assertTrue(find(a.root, "Обслужить").performClick());
      JSONObject oil = a.activeCar().getJSONArray("parts").getJSONObject(1);
      assertTrue(GarageData.locked(a.activeCar(), oil));
      GarageData.service(a.activeCar(), oil);
      assertEquals(1, oil.getJSONArray("history").length());
      a.activeCar().put("km", 28999);
      assertTrue(GarageData.locked(a.activeCar(), oil));
      a.activeCar().put("km", 29000);
      assertFalse(GarageData.locked(a.activeCar(), oil));
      a.selectCar(1);
      a.tab = 2;
      a.show();
      assertNotNull(find(a.root, "Амортизаторы"));
      assertNull(find(a.root, "Колодки"));
      assertTrue(a.belongs(a.trips.getJSONObject(0)));
    }
  }

  @Test
  public void offlineCatalogAndVehicleForm() throws Exception {
    Catalog cat = Catalog.get(app);
    int count = 0;
    Set<String> makes = new HashSet<>();
    for (String type : Catalog.TYPES) {
      JSONObject g = cat.vehicles.getJSONObject(type);
      for (Iterator<String> it = g.keys(); it.hasNext(); ) {
        String k = it.next();
        makes.add(k);
        count += g.getJSONArray(k).length();
      }
    }
    assertTrue(count >= 14485);
    assertTrue(makes.size() >= 707);
    assertTrue(
        cat.vehicles.getJSONObject("car").getJSONArray("Renault").toString().contains("Kardian"));
    assertTrue(
        cat.vehicles.getJSONObject("truck").getJSONArray("Renault").toString().contains("Mascott"));
    assertFalse(Catalog.install(app, app.getAssets().open("catalog.json")));
    assertThrows(
        Exception.class, () -> Catalog.install(app, bytes("{version:99999999,vehicles:{}}")));
    assertEquals(cat, Catalog.get(app));
    try (var activity = Robolectric.buildActivity(MainActivity.class).setup()) {
      MainActivity a = activity.get();
      JSONObject icons = Catalog.parse(a.getAssets().open("logos.json"));
      Iterator<String> keys = icons.keys();
      while (keys.hasNext()) {
        String logo = keys.next();
        assertNotNull(logo, new Catalog.Badge(a, logo).path);
      }
      a.addVehicle();
      var form = a.profileDialog;
      assertTrue(form.isShowing());
      render(form.getWindow().getDecorView(), "newcar");
      View button = find(form.getWindow().getDecorView(), "Выбрать марку   ›");
      assertTrue(button.performClick());
      var dialog = ShadowAlertDialog.getLatestAlertDialog();
      assertTrue(dialog.isShowing());
      render(dialog.getWindow().getDecorView(), "brands");
      dialog.dismiss();
      form.dismiss();
    }
  }

  private void seedRecords() throws Exception {
    GarageData.migrate(cars, p);
    cars.getJSONObject(0)
        .put(
            "documents",
            new JSONArray()
                .put(
                    new JSONObject()
                        .put("id", "policy")
                        .put("name", "Страховка")
                        .put("date", LocalDate.now().plusDays(7).toString())));
    p.edit().putString("cars", cars.toString()).apply();
  }

  @Test
  public void historyAndLimitOnMultipleSelection() throws Exception {
    seedRecords();
    try (var activity =
        Robolectric.buildActivity(
                RecordsActivity.class,
                RecordsActivity.intent(app, cars.getJSONObject(0), "history", null))
            .setup()) {
      RecordsActivity a = activity.get();
      View v = a.findViewById(android.R.id.content);
      render(v, "history");
      assertTrue(((View) find(v, "Колодки").getParent()).performClick());
      assertTrue(((View) find(v, "Дата не указана").getParent()).performClick());
      assertTrue(find(v, "＋  Прикрепить   ·   0 / 6").performClick());
      Intent request = shadowOf(a).getNextStartedActivity();
      assertTrue(request.getBooleanExtra(Intent.EXTRA_ALLOW_MULTIPLE, false));
      Intent data = new Intent();
      ClipData clip = ClipData.newRawUri("files", Uri.parse("content://example/0"));
      for (int i = 1; i <= 6; i++)
        clip.addItem(new ClipData.Item(Uri.parse("content://example/" + i)));
      data.setClipData(clip);
      a.onActivityResult(240, Activity.RESULT_OK, data);
      assertEquals("Можно добавить ещё 6 из 6", ShadowToast.getTextOfLatestToast());
      assertNotNull(find(v, "Фото и чеки"));
    }
  }

  @Test
  public void deadlinesFireOnceInsideWindowAndDocumentCanBeExported() throws Exception {
    seedRecords();
    JSONObject car = cars.getJSONObject(0);
    JSONObject record = car.getJSONArray("documents").getJSONObject(0);
    LocalDate today = LocalDate.now();
    assertEquals(7, Deadlines.remaining(record, today));
    assertFalse(Deadlines.due(8, 7));
    assertTrue(Deadlines.due(7, 7));
    assertTrue(Deadlines.due(0, 7));
    assertFalse(Deadlines.due(-1, 7));
    shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS);
    p.edit().putBoolean(Deadlines.ENABLED, true).apply();
    Deadlines.check(app);
    Deadlines.check(app);
    assertEquals(1, shadowOf(app.getSystemService(NotificationManager.class)).size());
    Deadlines.clear(app, record);
    assertEquals(0, shadowOf(app.getSystemService(NotificationManager.class)).size());
    GarageData.array(record, "files").put(addFile("полис.pdf", "application/pdf"));
    p.edit().putString("cars", cars.toString()).putBoolean("light", true).apply();
    try (var activity =
        Robolectric.buildActivity(
                RecordsActivity.class, RecordsActivity.intent(app, car, "documents", null))
            .setup()) {
      RecordsActivity a = activity.get();
      View v = a.findViewById(android.R.id.content);
      render(v, "documents");
      assertTrue(((View) find(v, "Страховка").getParent()).performClick());
      assertTrue(find(v, "Скачать на телефон").performClick());
      Intent export = shadowOf(a).getNextStartedActivity();
      assertEquals(Intent.ACTION_CREATE_DOCUMENT, export.getAction());
      assertEquals("полис.pdf", export.getStringExtra(Intent.EXTRA_TITLE));
      assertEquals("application/pdf", export.getType());
    }
  }

  private JSONObject addFile(String name, String mime) throws Exception {
    String id = GarageData.id();
    Files.write(FilesBox.media(app, id).toPath(), name.getBytes("UTF-8"));
    return new JSONObject().put("id", id).put("name", name).put("mime", mime);
  }

  @Test
  public void portableBackupIncludesImagesReceiptsAndSettings() throws Exception {
    seedRecords();
    JSONObject c = cars.getJSONObject(0);
    for (String key : FilesBox.PHOTOS) {
      File f = new File(app.getFilesDir(), "car-a-" + key + ".jpg");
      try (FileOutputStream out = new FileOutputStream(f)) {
        assertTrue(
            Bitmap.createBitmap(20, 20, Bitmap.Config.ARGB_8888)
                .compress(Bitmap.CompressFormat.JPEG, 90, out));
      }
      c.put(key, Uri.fromFile(f).toString());
    }
    JSONArray receipts =
        GarageData.array(
            c.getJSONArray("parts").getJSONObject(0).getJSONArray("history").getJSONObject(0),
            "files");
    for (int i = 0; i < 6; i++) receipts.put(addFile("чек" + i + ".jpg", "image/jpeg"));
    GarageData.array(c.getJSONArray("documents").getJSONObject(0), "files")
        .put(addFile("Страховка.pdf", "application/pdf"));
    p.edit()
        .putString("cars", cars.toString())
        .putBoolean("light", true)
        .putInt(Deadlines.DAYS, 14)
        .putInt("active_car", 1)
        .apply();
    app.capacity(53);
    app.sync(true);
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    FilesBox.backup(app, out);
    p.edit().clear().apply();
    app.forgetCar("a");
    assertEquals(0, FilesBox.restore(app, new ByteArrayInputStream(out.toByteArray())));
    assertEquals(1, p.getInt("active_car", 0));
    assertTrue(p.getBoolean("light", false));
    assertEquals(14, p.getInt(Deadlines.DAYS, 0));
    JSONObject restored = GarageData.cars(app).getJSONObject(0);
    for (String key : FilesBox.PHOTOS)
      assertTrue(FilesBox.photo(app, restored.getString(key)).length() > 0);
    int count = 0;
    for (JSONObject item : FilesBox.entries(restored)) {
      JSONArray ff = item.optJSONArray("files");
      for (int i = 0; ff != null && i < ff.length(); i++) {
        JSONObject f = ff.getJSONObject(i);
        count++;
        assertArrayEquals(
            f.getString("name").getBytes("UTF-8"),
            Files.readAllBytes(FilesBox.media(app, f.getString("id")).toPath()));
      }
    }
    assertEquals(7, count);
    p.edit().putInt("active_car", 0).apply();
    app.selectActive();
    assertTrue(app.sync());
    assertEquals(53, app.capacity(), .01);
  }

  static ByteArrayInputStream bytes(String s) throws Exception {
    return new ByteArrayInputStream(s.getBytes("UTF-8"));
  }

  @Test
  public void legacyAndDamagedBackup() throws Exception {
    cars.getJSONObject(0).put("photo", "file:///missing-on-other-phone.jpg");
    assertEquals(
        1, FilesBox.restore(app, bytes("{cars:" + cars + ",expenses:[],events:[],trips:[]}")));
    String good = p.getString("cars", "");
    assertTrue(good.contains("Колодки"));
    assertFalse(good.contains("missing-on-other-phone"));
    for (String invalid :
        new String[] {
          "PKbad",
          "{}",
          "{cars:[{name:'x',km:-1}],expenses:[],events:[],trips:[]}",
          "{cars:[],expenses:[]}"
        }) {
      assertThrows(Exception.class, () -> FilesBox.restore(app, bytes(invalid)));
      assertEquals(good, p.getString("cars", ""));
    }
  }

  @Test
  public void obdAndAutomaticMileageAreScopedToOriginalCar() throws Exception {
    assertFalse(app.sync());
    app.openObd();
    app.sync(true);
    app.obdSample(166, 24005, SystemClock.elapsedRealtime());
    p.edit().putInt("active_car", 1).apply();
    app.selectActive();
    assertTrue(app.boundTo("a"));
    app.closeObd();
    app.syncIfReady(cars);
    assertEquals(24005, cars.getJSONObject(0).getInt("km"));
    assertEquals(170000, cars.getJSONObject(1).getInt("km"));
    app.selectActive();
    assertFalse(app.hasLast());
    assertFalse(app.sync());
    assertFalse(TripApp.applyOdometer(cars.getJSONObject(1), 150000));
    assertFalse(TripApp.applyOdometer(cars.getJSONObject(1), 999999));
    assertFalse(TripApp.applyOdometer(cars.getJSONObject(1), Double.NaN));
  }
}

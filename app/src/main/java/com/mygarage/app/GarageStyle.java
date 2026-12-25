package com.mygarage.app;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import androidx.core.view.WindowCompat;

/** One palette for activities, nested panels and editable controls. */
final class GarageStyle {
  final boolean light;
  final int bg, panel, ink, muted, accent, stroke, field, selected, button, red, warning, good, nav;
  private final float density;

  GarageStyle(Context ctx) {
    density = ctx.getResources().getDisplayMetrics().density;
    light = GarageData.prefs(ctx).getBoolean("light", false);
    bg = light ? 0xffeef3f9 : 0xff090f19;
    panel = light ? Color.WHITE : 0xff111e30;
    ink = light ? 0xff14263e : 0xfff1f5f9;
    muted = light ? 0xff52647b : 0xffa8b9cf;
    accent = light ? 0xff185ac5 : 0xff69b9ff;
    stroke = light ? 0xffcbdced : 0xff29445f;
    field = light ? 0xfff4f8fd : 0xff0a1524;
    selected = light ? 0xffe6f1ff : 0xff142f50;
    button = light ? 0xff145ccb : 0xff1768d9;
    red = light ? 0xffbc2444 : 0xffff637c;
    warning = light ? 0xff9a5307 : 0xffffb651;
    good = light ? 0xff117544 : 0xff40de88;
    nav = light ? accent : 0xff20bbff;
  }

  static void prepare(Activity a) {
    a.setTheme(
        GarageData.prefs(a).getBoolean("light", false) ? R.style.GarageLight : R.style.GarageDark);
  }

  int dialogTheme() {
    return light ? R.style.GarageDialogLight : R.style.GarageDialogDark;
  }

  void bars(Activity a) {
    Window w = a.getWindow();
    w.setStatusBarColor(bg);
    w.setNavigationBarColor(bg);
    var controls = WindowCompat.getInsetsController(w, w.getDecorView());
    controls.setAppearanceLightStatusBars(light);
    controls.setAppearanceLightNavigationBars(light);
  }

  int dp(float n) {
    return Math.round(n * density);
  }

  GradientDrawable surface(int fill, int border, float r) {
    GradientDrawable d = new GradientDrawable();
    d.setColor(fill);
    d.setCornerRadius(dp(r));
    if (border != 0) d.setStroke(dp(1), border);
    return d;
  }

  RippleDrawable touch(int fill, int border, int radius) {
    return new RippleDrawable(
        ColorStateList.valueOf(light ? 0x22185ac5 : 0x3369b9ff),
        surface(fill, border, radius),
        surface(Color.WHITE, 0, radius));
  }

  void type(TextView t, int size, int color, boolean medium) {
    t.setTypeface(Typeface.create(medium ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
    t.setTextSize(size);
    t.setTextColor(color);
    t.setIncludeFontPadding(false);
    t.setLineSpacing(0, 1.12f);
  }

  TextView label(Context c, String text, int size, int color, boolean medium) {
    TextView t = new TextView(c);
    type(t, size, color, medium);
    t.setText(text);
    return t;
  }

  void input(EditText e) {
    type(e, 16, ink, false);
    e.setHintTextColor(muted);
    e.setHighlightColor(light ? 0x44185ac5 : 0x5569b9ff);
    e.setMinHeight(dp(50));
    e.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
    e.setPadding(dp(14), dp(11), dp(14), dp(11));
    StateListDrawable state = new StateListDrawable();
    GradientDrawable focus = surface(field, accent, 13);
    focus.setStroke(dp(1.5f), accent);
    state.addState(new int[] {android.R.attr.state_focused}, focus);
    state.addState(new int[] {}, surface(field, stroke, 13));
    e.setBackground(state);
  }

  void caption(LinearLayout form, String text) {
    TextView v = label(form.getContext(), text, 14, accent, true);
    v.setPadding(0, dp(13), 0, dp(7));
    form.addView(v, new LinearLayout.LayoutParams(-1, -2));
  }

  void selector(TextView v, GarageIcon.Mark icon) {
    type(v, 16, ink, true);
    v.setBackground(touch(field, stroke, 13));
    v.setMinHeight(dp(50));
    v.setPadding(dp(13), dp(11), dp(13), dp(11));
    v.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
    v.setCompoundDrawablePadding(dp(11));
    v.setCompoundDrawablesRelative(
        icon == null ? null : new GarageIcon(icon, accent, dp(25)),
        null,
        new GarageIcon(GarageIcon.Mark.NEXT, accent, dp(18)),
        null);
    v.setFocusable(true);
  }
}

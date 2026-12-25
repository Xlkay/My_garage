package com.mygarage.app;

import android.app.*;
import android.content.DialogInterface;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import java.util.*;

/** The same sheet for nested pickers, confirmations and forms. Only the middle scrolls. */
final class GarageDialog extends AlertDialog {
  private final GarageStyle ui;
  private final Activity activity;
  private final Map<Integer, Button> buttons = new LinkedHashMap<>();
  private String heading;
  private View content;
  private boolean fixed, destructive, busy;
  private int width;

  GarageDialog(Activity a) {
    this(a, new GarageStyle(a));
  }

  private GarageDialog(Activity a, GarageStyle style) {
    super(a, style.dialogTheme());
    ui = style;
    activity = a;
    setOwnerActivity(a);
    setCanceledOnTouchOutside(true);
  }

  private int dp(int n) {
    return ui.dp(n);
  }

  GarageDialog title(String text) {
    heading = text;
    return this;
  }

  GarageDialog message(String text) {
    TextView v = ui.label(getContext(), text, 15, ui.ink, false);
    v.setLineSpacing(0, 1.28f);
    v.setPadding(0, 0, 0, dp(5));
    return content(v);
  }

  GarageDialog content(View custom) {
    content = custom;
    return this;
  }

  GarageDialog picker(View custom) {
    fixed = true;
    return content(custom);
  }

  GarageDialog dangerous() {
    destructive = true;
    return this;
  }

  GarageDialog positive(String text, DialogInterface.OnClickListener job) {
    return action(BUTTON_POSITIVE, text, job);
  }

  GarageDialog negative(String text, DialogInterface.OnClickListener job) {
    return action(BUTTON_NEGATIVE, text, job);
  }

  GarageDialog neutral(String text, DialogInterface.OnClickListener job) {
    return action(BUTTON_NEUTRAL, text, job);
  }

  private GarageDialog action(int which, String text, DialogInterface.OnClickListener job) {
    Button v = new Button(getContext(), null, 0);
    v.setAllCaps(false);
    v.setGravity(Gravity.CENTER);
    v.setMinHeight(dp(48));
    v.setMinimumHeight(dp(48));
    v.setMinWidth(0);
    v.setMinimumWidth(0);
    v.setPadding(dp(9), dp(10), dp(9), dp(10));
    v.setLetterSpacing(0);
    ui.type(v, 15, ui.ink, true);
    v.setText(text);
    v.setStateListAnimator(null);
    v.setOnClickListener(
        ignore -> {
          dismiss();
          if (job != null) job.onClick(this, which);
        });
    buttons.put(which, v);
    return this;
  }

  @Override
  public Button getButton(int which) {
    return buttons.get(which);
  }

  GarageDialog items(
      String[] options, int chosen, GarageIcon.Mark[] icons, DialogInterface.OnClickListener job) {
    LinearLayout list = new LinearLayout(getContext());
    list.setOrientation(LinearLayout.VERTICAL);
    for (int i = 0; i < options.length; i++) {
      int index = i;
      boolean selected = i == chosen;
      TextView v = ui.label(getContext(), options[i], 16, selected ? ui.accent : ui.ink, true);
      v.setFocusable(true);
      v.setSelected(selected);
      v.setAccessibilityDelegate(
          new View.AccessibilityDelegate() {
            @Override
            public void onInitializeAccessibilityNodeInfo(
                View host, android.view.accessibility.AccessibilityNodeInfo info) {
              super.onInitializeAccessibilityNodeInfo(host, info);
              info.setClassName(chosen < 0 ? Button.class.getName() : RadioButton.class.getName());
              if (chosen >= 0) {
                info.setCheckable(true);
                info.setChecked(selected);
              }
            }
          });
      v.setBackground(
          ui.touch(selected ? ui.selected : ui.field, selected ? ui.accent : ui.stroke, 14));
      v.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
      v.setPadding(dp(14), dp(12), dp(13), dp(12));
      v.setMinHeight(dp(icons == GarageIcon.VEHICLES ? 64 : 52));
      v.setCompoundDrawablePadding(dp(12));
      GarageIcon.Mark icon = icons == null ? null : icons[icons.length == 1 ? 0 : i];
      GarageIcon.Mark end =
          selected ? GarageIcon.Mark.CHECK : chosen < 0 ? GarageIcon.Mark.NEXT : null;
      v.setCompoundDrawablesRelative(
          icon == null
              ? null
              : new GarageIcon(icon, ui.accent, dp(icons == GarageIcon.VEHICLES ? 31 : 23)),
          null,
          end == null ? null : new GarageIcon(end, selected ? ui.accent : ui.muted, dp(20)),
          null);
      LinearLayout.LayoutParams row = new LinearLayout.LayoutParams(-1, -2);
      if (i != 0) row.topMargin = dp(9);
      list.addView(v, row);
      v.setOnClickListener(
          view -> {
            dismiss();
            job.onClick(this, index);
          });
    }
    return content(list);
  }

  private LinearLayout header() {
    LinearLayout top = new LinearLayout(getContext());
    top.setGravity(Gravity.CENTER_VERTICAL);
    TextView title = ui.label(getContext(), heading, 21, ui.ink, true);
    title.setTypeface(Typeface.DEFAULT_BOLD);
    title.setLetterSpacing(-.015f);
    top.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
    if (buttons.isEmpty()) {
      ImageButton close = new ImageButton(getContext(), null, 0);
      close.setBackground(ui.touch(ui.field, ui.stroke, 14));
      close.setImageDrawable(new GarageIcon(GarageIcon.Mark.CLOSE, ui.accent, dp(22)));
      close.setScaleType(ImageView.ScaleType.CENTER);
      close.setContentDescription("Закрыть");
      close.setOnClickListener(v -> cancel());
      LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(dp(46), dp(46));
      cp.setMarginStart(dp(8));
      top.addView(close, cp);
    }
    top.setPadding(0, dp(buttons.isEmpty() ? 0 : 4), 0, dp(16));
    return top;
  }

  private LinearLayout footer() {
    LinearLayout foot = new LinearLayout(getContext());
    foot.setGravity(Gravity.CENTER_VERTICAL);
    foot.setPadding(0, dp(15), 0, 0);
    int size = buttons.size();
    float slot = (width - dp(36 + 9 * (size - 1))) / (float) size;
    boolean vertical = false;
    for (Button b : buttons.values())
      if (b.getPaint().measureText(b.getText().toString()) + dp(21) > slot) vertical = true;
    if (vertical) foot.setOrientation(LinearLayout.VERTICAL);
    for (int which : new int[] {BUTTON_NEUTRAL, BUTTON_NEGATIVE, BUTTON_POSITIVE}) {
      Button b = buttons.get(which);
      if (b == null) continue;
      boolean primary = which == BUTTON_POSITIVE;
      b.setTextColor(primary ? Color.WHITE : which == BUTTON_NEGATIVE ? ui.muted : ui.accent);
      b.setBackground(
          ui.touch(
              primary ? (destructive ? 0xffc62545 : ui.button) : ui.field,
              primary ? 0 : ui.stroke,
              13));
      LinearLayout.LayoutParams lp =
          vertical
              ? new LinearLayout.LayoutParams(-1, -2)
              : new LinearLayout.LayoutParams(0, -2, 1);
      if (foot.getChildCount() > 0) {
        if (vertical) lp.topMargin = dp(8);
        else lp.setMarginStart(dp(9));
      }
      foot.addView(b, lp);
    }
    return foot;
  }

  @Override
  protected void onCreate(Bundle state) {
    int screen = activity.getResources().getDisplayMetrics().widthPixels;
    int h = activity.getResources().getDisplayMetrics().heightPixels;
    width = Math.min(screen - dp(screen < dp(360) ? 20 : 32), dp(520));
    LinearLayout panel = new LinearLayout(getContext());
    panel.setOrientation(LinearLayout.VERTICAL);
    panel.setBackground(ui.surface(ui.panel, ui.stroke, 23));
    panel.setPadding(dp(18), dp(17), dp(18), dp(18));
    panel.setFocusableInTouchMode(true);
    if (heading != null) panel.addView(header(), new LinearLayout.LayoutParams(-1, -2));
    if (fixed) panel.addView(content, new LinearLayout.LayoutParams(-1, 0, 1));
    else {
      ScrollView scroll = new ScrollView(getContext());
      scroll.setVerticalScrollBarEnabled(false);
      scroll.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
      scroll.addView(content, new ScrollView.LayoutParams(-1, -2));
      panel.addView(scroll, new LinearLayout.LayoutParams(-1, -2, 1));
    }
    if (!buttons.isEmpty()) panel.addView(footer(), new LinearLayout.LayoutParams(-1, -2));
    setView(panel);
    super.onCreate(state);
    Window w = getWindow();
    w.setBackgroundDrawableResource(android.R.color.transparent);
    w.setDimAmount(ui.light ? .38f : .70f);
    w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
    w.setLayout(
        width,
        fixed ? Math.min(dp(720), Math.round(h * .84f)) : WindowManager.LayoutParams.WRAP_CONTENT);
    if (heading != null) w.setTitle(heading);
    if (busy) setCancelable(false);
  }

  GarageDialog open() {
    show();
    return this;
  }

  static GarageDialog progress(Activity a, String text) {
    GarageDialog d = new GarageDialog(a);
    d.busy = true;
    d.setCanceledOnTouchOutside(false);
    LinearLayout line = new LinearLayout(d.getContext());
    line.setGravity(Gravity.CENTER_VERTICAL);
    ProgressBar spin = new ProgressBar(d.getContext());
    spin.setIndeterminateTintList(ColorStateList.valueOf(d.ui.accent));
    line.addView(spin, new LinearLayout.LayoutParams(d.dp(32), d.dp(32)));
    TextView t = d.ui.label(d.getContext(), text, 16, d.ui.ink, true);
    t.setPadding(d.dp(14), d.dp(8), 0, d.dp(8));
    line.addView(t);
    return d.content(line).open();
  }
}

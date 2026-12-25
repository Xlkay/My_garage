package com.mygarage.app;

import android.graphics.*;
import android.graphics.drawable.Drawable;
import androidx.core.graphics.PathParser;

/** Small line icons use a 28-unit grid and remain crisp at different densities. */
final class GarageIcon extends Drawable {
  enum Mark {
    CAR(
        "M2 18V14Q2 12.7 4 12L7.5 11L11 7.5Q11.7 7 13 7H17Q18.5 7 19.5 8.5L22 12L25 13Q26 13.5 26"
            + " 15V18H24 M10 18H18 M4 18H2 M8 11.5H21 M15 7.5V11.5 M24 15H26",
        7,
        18,
        21,
        18,
        2.75f),
    VAN(
        "M2 18V8Q2 6 4 6H17.5Q19.5 6 21 8L25 13Q26 14 26 16V18H24 M18 18H10 M4 18H2 M17 6V12H24 M5"
            + " 9H13V12H5Z M9 9V12 M17 12V15",
        7,
        18,
        21,
        18,
        2.75f),
    TRUCK(
        "M4 19H2V6H17V19H10 M17 10H21.5L26 15V19H24 M17 19H18 M20 10V15H25 M2 15H17",
        7,
        19,
        21,
        19,
        2.75f),
    MOTO(
        "M6 18L11 11L14 18H6 M14 18L18.5 11 M10 11H8L6 10 M10 11Q13.5 8.5 18 11 M22 18L17 6H14 M18"
            + " 8H21",
        6,
        18,
        22,
        18,
        4),
    CLOSE("M7 7L21 21 M21 7L7 21"),
    NEXT("M10 6L18 14L10 22"),
    DOWN("M6 10L14 18L22 10"),
    CHECK("M6 14L11.5 19.5L22 8.5"),
    SEARCH("M19 19L25 25 M21 12A9 9 0 1 1 3 12A9 9 0 1 1 21 12Z"),
    DATE(
        "M6 5H22Q24 5 24 7V22Q24 24 22 24H6Q4 24 4 22V7Q4 5 6 5Z M4 11H24 M9 3V7 M19 3V7 M9 16H10"
            + " M14 16H15 M19 16H20 M9 20H10 M14 20H15"),
    UPDATE(
        "M4 13A10 10 0 0 1 21.5 7.5L24 10 M24 4V10H18 M24 15A10 10 0 0 1 6.5 20.5L4 18 M4"
            + " 24V18H10"),
    FILE("M6 3H16L22 9V25H6Z M16 3V9H22 M10 14H18 M10 19H15"),
    INFO("M24 14A10 10 0 1 1 4 14A10 10 0 1 1 24 14Z M14 13V19 M14 9V9.5"),
    BLUETOOTH("M7 7L20 20L14 25V3L20 8L7 21");
    final Path path;

    Mark(String d) {
      path = PathParser.createPathFromPathData(d);
    }

    Mark(String d, float x, float y, float x2, float y2, float r) {
      this(d);
      path.addCircle(x, y, r, Path.Direction.CW);
      path.addCircle(x2, y2, r, Path.Direction.CW);
    }
  }

  static final Mark[] VEHICLES = {Mark.CAR, Mark.VAN, Mark.TRUCK, Mark.MOTO};
  private final Mark mark;
  private final int size;

  @Override
  public int getIntrinsicHeight() {
    return size;
  }

  @Override
  public int getIntrinsicWidth() {
    return size;
  }

  private final Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);

  GarageIcon(Mark mark, int color, int size) {
    this.mark = mark;
    this.size = size;
    pen.setStyle(Paint.Style.STROKE);
    pen.setStrokeWidth(mark == Mark.CHECK ? 3f : 1.85f);
    pen.setStrokeCap(Paint.Cap.ROUND);
    pen.setStrokeJoin(Paint.Join.ROUND);
    pen.setColor(color);
    setBounds(0, 0, size, size);
  }

  @Override
  public void draw(Canvas canvas) {
    Rect b = getBounds();
    int saved = canvas.save();
    canvas.translate(b.left, b.top);
    canvas.scale(b.width() / 28f, b.height() / 28f);
    canvas.drawPath(mark.path, pen);
    canvas.restoreToCount(saved);
  }

  @Override
  public void setAlpha(int a) {
    pen.setAlpha(a);
    invalidateSelf();
  }

  @Override
  public void setColorFilter(ColorFilter f) {
    pen.setColorFilter(f);
    invalidateSelf();
  }

  @Override
  public int getOpacity() {
    return PixelFormat.TRANSLUCENT;
  }
}

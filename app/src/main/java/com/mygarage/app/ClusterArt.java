package com.mygarage.app;

import android.content.Context;
import android.graphics.*;
import android.view.View;

/** Scalable ornamental road and outline instrument icons, with no position data. */
final class ClusterArt extends View {
  static final int ROAD = 0, SPEED = 1, PUMP = 2, CLOCK = 3;
  private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Path route = new Path(), marker = new Path(), path = new Path();
  private final DashPathEffect dashes = new DashPathEffect(new float[] {4, 6}, 0);
  private final int icon, color;

  public ClusterArt(Context c, android.util.AttributeSet attrs) {
    this(c, ROAD, new GarageStyle(c).accent);
  }

  ClusterArt(Context c, int icon, int color) {
    super(c);
    this.icon = icon;
    this.color = color;
    setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
  }

  private void stroke(int tint, float width) {
    p.setStyle(Paint.Style.STROKE);
    p.setColor(tint);
    p.setStrokeWidth(width);
    p.setStrokeCap(Paint.Cap.ROUND);
    p.setStrokeJoin(Paint.Join.ROUND);
  }

  private void dot(Canvas c, float x, float y, float radius, int tint) {
    p.setStyle(Paint.Style.FILL);
    p.setColor(tint);
    c.drawCircle(x, y, radius, p);
  }

  @Override
  protected void onDraw(Canvas c) {
    super.onDraw(c);
    p.reset();
    p.setAntiAlias(true);
    if (icon == ROAD) {
      c.scale(getWidth() / 156f, getHeight() / 114f);
      route.reset();
      route.moveTo(19, 93);
      route.cubicTo(21, 49, 133, 87, 114, 50);
      route.cubicTo(99, 23, 65, 47, 67, 22);
      route.cubicTo(69, 9, 104, 13, 138, 13);
      stroke(0x1469B9FF, 28);
      c.drawPath(route, p);
      stroke(0x2469B9FF, 18);
      c.drawPath(route, p);
      stroke(0xFF1b4169, 11);
      c.drawPath(route, p);
      stroke(color, 1.9f);
      p.setPathEffect(dashes);
      c.drawPath(route, p);
      p.setPathEffect(null);
      dot(c, 19, 93, 8, color);
      dot(c, 19, 93, 4, 0xFF112738);
      dot(c, 138, 13, 12, 0x3069b9ff);
      dot(c, 138, 13, 7, color);
      dot(c, 138, 13, 3, 0xFF112738);
      c.save();
      c.translate(82, 68);
      c.rotate(78);
      marker.reset();
      marker.moveTo(0, -15);
      marker.lineTo(-11, 12);
      marker.lineTo(0, 7);
      marker.lineTo(11, 12);
      marker.close();
      stroke(0xFF0D2232, 5);
      c.drawPath(marker, p);
      p.setStyle(Paint.Style.FILL);
      p.setColor(Color.WHITE);
      c.drawPath(marker, p);
      c.restore();
      return;
    }
    c.scale(getWidth() / 24f, getHeight() / 24f);
    stroke(color, 1.9f);
    if (icon == SPEED) {
      c.drawArc(2.5f, 4, 21.5f, 23, 144, 252, false, p);
      c.drawLine(12, 14, 17, 9, p);
      dot(c, 12, 14, 1.85f, color);
    } else if (icon == PUMP) {
      c.drawRoundRect(4, 3, 14, 21, 2, 2, p);
      c.drawLine(4, 10, 14, 10, p);
      c.drawLine(2, 21, 16, 21, p);
      path.reset();
      path.moveTo(14, 13);
      path.quadTo(17, 13, 17, 16);
      path.quadTo(17, 20, 19, 20);
      path.quadTo(21, 20, 21, 17);
      path.lineTo(21, 9);
      path.lineTo(17, 5);
      c.drawPath(path, p);
    } else {
      c.drawCircle(12, 12, 9, p);
      c.drawLine(12, 7, 12, 12, p);
      c.drawLine(12, 12, 16, 14, p);
    }
  }
}

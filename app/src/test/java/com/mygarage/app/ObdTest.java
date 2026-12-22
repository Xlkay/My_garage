package com.mygarage.app;

import static org.junit.Assert.*;

import org.junit.Test;

public class ObdTest {
  @Test
  public void modeOneRepliesAndUnsupportedSignals() {
    assertEquals(60, ObdService.parse(13, "010D\rSEARCHING...\r41 0D 3C\r>"), .01);
    assertEquals(8, ObdService.parse(94, "415E00A0"), .01);
    assertEquals(1000, ObdService.parse(166, "41 A6 00 00 27 10"), .01);
    assertEquals(100, ObdService.parse(47, "412FFF"), .1);
    for (String s :
        new String[] {"NO DATA", "7F 01 11", "41A6FF", "41A6FFFFFFFF", "41A60000oops", "010D"}) {
      assertTrue(Double.isNaN(ObdService.parse(166, s)));
    }
  }

  @Test
  public void litersPerHourIntegratedOnlyDuringPairedInterval() {
    Trip t = new Trip(0);
    for (int i = 0; i <= 70; i++) {
      t.speed(1000 * i, 60 / 3.6, false);
      t.rate(1000 * i, 6);
    }
    assertEquals(10, t.read(70000, 0).consumption, .01);
    assertTrue(Double.isNaN(t.read(90000, 0).consumption));
  }
}

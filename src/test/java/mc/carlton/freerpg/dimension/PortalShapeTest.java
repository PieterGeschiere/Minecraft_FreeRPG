package mc.carlton.freerpg.dimension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

class PortalShapeTest {

  /** A world of frame blocks only where the test puts them; everything else is air. */
  private static final class Fake implements PortalShape.Query {
    final Set<String> frames = new HashSet<>();

    void put(int x, int y, int z) {
      frames.add(x + "," + y + "," + z);
    }

    @Override
    public boolean frame(int x, int y, int z) {
      return frames.contains(x + "," + y + "," + z);
    }

    @Override
    public boolean empty(int x, int y, int z) {
      return !frame(x, y, z);
    }
  }

  /** Builds a frame around an opening of w by h whose lowest corner is (0, 10, 0). */
  private static Fake build(int w, int h, boolean axisX, boolean corners) {
    Fake world = new Fake();
    for (int i = -1; i <= w; i++) {
      for (int j = -1; j <= h; j++) {
        boolean inside = i >= 0 && i < w && j >= 0 && j < h;
        boolean corner = (i == -1 || i == w) && (j == -1 || j == h);
        if (!inside && (!corner || corners)) {
          if (axisX) {
            world.put(i, 10 + j, 0);
          } else {
            world.put(0, 10 + j, i);
          }
        }
      }
    }
    return world;
  }

  @Test
  void findsTheSmallestPortalWithoutCorners() {
    Fake world = build(2, 3, true, false);
    PortalShape shape = PortalShape.find(world, 1, 12, 0, true).orElseThrow();
    assertEquals(new PortalShape(true, 0, 10, 0, 2, 3), shape);
    assertEquals(6, shape.interior().size());
    assertEquals(10, shape.frame().size());
  }

  @Test
  void findsFromAnyCellAndOnTheZAxis() {
    Fake world = build(3, 4, false, true);
    for (int[] cell : new PortalShape(false, 0, 10, 0, 3, 4).interior()) {
      assertEquals(new PortalShape(false, 0, 10, 0, 3, 4),
          PortalShape.find(world, cell[0], cell[1], cell[2], false).orElseThrow());
    }
  }

  @Test
  void wrongAxisFindsNothing() {
    Fake world = build(2, 3, true, false);
    assertTrue(PortalShape.find(world, 0, 10, 0, false).isEmpty());
  }

  @Test
  void sizeLimitsAreTheNetherLimits() {
    assertTrue(PortalShape.find(build(1, 3, true, false), 0, 10, 0, true).isEmpty()); // too narrow
    assertTrue(PortalShape.find(build(2, 2, true, false), 0, 10, 0, true).isEmpty()); // too low
    assertTrue(PortalShape.find(build(21, 21, true, false), 0, 10, 0, true).isPresent());
    assertTrue(PortalShape.find(build(22, 5, true, false), 0, 10, 0, true).isEmpty()); // too wide
    assertTrue(PortalShape.find(build(2, 22, true, false), 0, 10, 0, true).isEmpty()); // too high
  }

  @Test
  void aHoleInTheFrameMeansNoPortal() {
    for (int[] block : new PortalShape(true, 0, 10, 0, 3, 4).frame()) {
      Fake world = build(3, 4, true, false);
      world.frames.remove(block[0] + "," + block[1] + "," + block[2]);
      assertTrue(PortalShape.find(world, 1, 11, 0, true).isEmpty(),
          "hole at " + block[0] + "," + block[1] + "," + block[2]);
    }
  }

  @Test
  void somethingInsideTheOpeningBlocksIt() {
    Fake world = build(3, 4, true, false);
    world.put(1, 11, 0); // a stray block in the opening
    assertTrue(PortalShape.find(world, 0, 10, 0, true).isEmpty());
  }

  @Test
  void containsAndFormatRoundTrip() {
    PortalShape shape = new PortalShape(true, 5, 64, -3, 2, 3);
    assertTrue(shape.containsInterior(6, 66, -3));
    assertFalse(shape.containsInterior(7, 66, -3));
    assertFalse(shape.containsInterior(6, 66, -2));
    assertTrue(shape.containsFrame(5, 63, -3));
    assertFalse(shape.containsFrame(4, 63, -3)); // corners are not part of the frame
    assertEquals(Optional.of(shape), PortalShape.parse(shape.format()));
    assertTrue(PortalShape.parse("X,1,2,3,1,3").isEmpty());
    assertTrue(PortalShape.parse("Q,1,2,3,2,3").isEmpty());
    assertTrue(PortalShape.parse("X,a,2,3,2,3").isEmpty());
    assertTrue(PortalShape.parse(null).isEmpty());
  }
}

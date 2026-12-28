package me.xxastaspastaxx.dimensions.completePortal;

import static org.junit.jupiter.api.Assertions.*;

import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

class PortalLinksTest {
  private static CompletePortal portal() {
    return new CompletePortal(null, null, null);
  }

  @Test
  void competingRegionsCanOnlyClaimOneReturnLink() throws Exception {
    try (var executor = Executors.newFixedThreadPool(2)) {
      for (int i = 0; i < 100; i++) {
        var a = portal();
        var b = portal();
        var exit = portal();
        var start = new CyclicBarrier(2);
        var first =
            executor.submit(
                () -> {
                  start.await(5, TimeUnit.SECONDS);
                  return PortalLinks.connect(a, exit);
                });
        var second =
            executor.submit(
                () -> {
                  start.await(5, TimeUnit.SECONDS);
                  return PortalLinks.connect(b, exit);
                });
        boolean won = first.get(5, TimeUnit.SECONDS);
        assertNotEquals(won, second.get(5, TimeUnit.SECONDS));
        assertSame(won ? a : b, exit.getLinkedPortal());
        assertSame(exit, exit.getLinkedPortal().getLinkedPortal());
        assertNull((won ? b : a).getLinkedPortal());
      }
    }
  }

  @Test
  void replacingAPairLeavesOnlyReciprocalPartnersDetached() {
    var a = portal();
    var b = portal();
    var c = portal();
    var d = portal();
    assertTrue(PortalLinks.connect(a, b));
    c.setLinkedPortal(d);
    d.setLinkedPortal(d);
    assertFalse(PortalLinks.replace(a, a));
    assertSame(b, a.getLinkedPortal());
    assertTrue(PortalLinks.replace(a, c));
    assertNull(b.getLinkedPortal());
    assertSame(c, a.getLinkedPortal());
    assertSame(a, c.getLinkedPortal());
    assertSame(d, d.getLinkedPortal());
    assertTrue(PortalLinks.disconnect(c));
    assertNull(a.getLinkedPortal());
    assertFalse(PortalLinks.disconnect(a));
  }

  @Test
  void anInspectedPairCannotBeReplacedOrUnlinkedAfterAConcurrentChange() {
    var first = portal();
    var old = portal();
    var current = portal();
    var target = portal();
    assertTrue(PortalLinks.connect(first, old));
    assertTrue(PortalLinks.replace(first, current));
    assertFalse(PortalLinks.disconnectIfLinked(first, old));
    assertFalse(PortalLinks.replaceIfUnchanged(first, target, old, null));
    assertFalse(PortalLinks.replaceIfUnchanged(target, first, null, old));
    assertSame(current, first.getLinkedPortal());
    assertSame(first, current.getLinkedPortal());
    assertNull(target.getLinkedPortal());
    assertTrue(PortalLinks.disconnectIfLinked(first, current));
    assertNull(current.getLinkedPortal());
    target.setLinkedPortal(target);
    assertFalse(PortalLinks.disconnectIfLinked(target, target));
    assertSame(target, target.getLinkedPortal());
  }

  @Test
  void aLateRestoreCannotStealAnExitOrResurrectARemovedPortal() {
    var a = portal();
    var b = portal();
    var exit = portal();
    a.setLinkedPortal(exit);
    assertTrue(PortalLinks.connect(b, exit));
    PortalLinks.finishRestore(a, exit);
    assertNull(a.getLinkedPortal());
    assertSame(b, exit.getLinkedPortal());
    PortalLinks.retire(exit);
    assertNull(b.getLinkedPortal());
    assertFalse(PortalLinks.connect(a, exit));
    assertFalse(PortalLinks.replace(exit, b));
  }
}

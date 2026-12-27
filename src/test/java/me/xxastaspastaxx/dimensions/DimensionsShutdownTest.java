package me.xxastaspastaxx.dimensions;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.logging.Level;
import java.util.logging.Logger;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddonManager;
import me.xxastaspastaxx.dimensions.builder.CreatePortalManager;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortalManager;
import me.xxastaspastaxx.dimensions.listener.PortalListener;
import org.junit.jupiter.api.Test;

class DimensionsShutdownTest {
  private final Dimensions plugin = mock(Dimensions.class);

  private AutoCloseable install(String name, Object replacement)
      throws ReflectiveOperationException {
    var field = Dimensions.class.getDeclaredField(name);
    field.setAccessible(true);
    Object previous = field.get(null);
    field.set(null, replacement);
    return () -> field.set(null, previous);
  }

  @Test
  void cleanupFailuresDoNotPreventTheFinalSnapshot() throws Exception {
    var listener = mock(PortalListener.class);
    var addons = mock(DimensionsAddonManager.class);
    var menus = mock(CreatePortalManager.class);
    var portals = mock(CompletePortalManager.class);
    var log = mock(Logger.class);
    when(plugin.getLogger()).thenReturn(log);
    doCallRealMethod().when(plugin).onDisable();
    doThrow(new NoClassDefFoundError("packets")).when(listener).cancelTasks();
    doThrow(new IllegalStateException("addon")).when(addons).onDisable();
    doThrow(new IllegalStateException("menu")).when(menus).cancel();

    try (var l = install("portalsListener", listener);
        var a = install("addonsManager", addons);
        var m = install("createPortalManager", menus);
        var p = install("completePortalManager", portals)) {
      plugin.onDisable();
      var order = inOrder(listener, addons, menus, portals);
      order.verify(listener).cancelTasks();
      order.verify(addons).onDisable();
      order.verify(menus).cancel();
      order.verify(portals).save(false);
      verify(log, times(3)).log(eq(Level.WARNING), anyString(), any(Throwable.class));
    }
  }

  @Test
  void disablingAPartiallyStartedPluginIsSafe() throws Exception {
    doCallRealMethod().when(plugin).onDisable();
    try (var l = install("portalsListener", null);
        var a = install("addonsManager", null);
        var m = install("createPortalManager", null);
        var p = install("completePortalManager", null)) {
      assertDoesNotThrow(plugin::onDisable);
    }
  }
}

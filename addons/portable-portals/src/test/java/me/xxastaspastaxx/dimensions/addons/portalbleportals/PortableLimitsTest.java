package me.xxastaspastaxx.dimensions.addons.portalbleportals;

import static me.xxastaspastaxx.dimensions.addons.DimensionsAddon.getOption;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.util.HashMap;
import java.util.List;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddon;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddonManager;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortal;
import me.xxastaspastaxx.dimensions.customportal.CustomPortalIgniteCause;
import me.xxastaspastaxx.dimensions.events.CustomPortalIgniteEvent;
import me.xxastaspastaxx.dimensions.events.CustomPortalUseEvent;
import org.junit.jupiter.api.Test;

class PortableLimitsTest {
  private final DimensionsPortablePortals addon = new DimensionsPortablePortals();
  private final DimensionsAddonManager manager = mock(DimensionsAddonManager.class);

  private static CompletePortal reload(CompletePortal portal) {
    var gson = new Gson();
    var copy = new CompletePortal(null, null, null);
    copy.setTags(
        gson.fromJson(
            gson.toJson(portal.getTags()), new TypeToken<HashMap<String, Object>>() {}.getType()));
    return copy;
  }

  @Test
  void reloadKeepsSuccessfulUsesAndOnlyReschedulesFutureEffects() {
    var portal = new CompletePortal(null, null, null);
    long start = 1_770_000_000_000L;
    PortableLimits.save(portal, 3, 10000, List.of("2000->early", "9000->late"), start);
    portal.setTag("portalUses", 2);
    try (var dimensions = mockStatic(Dimensions.class)) {
      dimensions.when(Dimensions::getAddonManager).thenReturn(manager);
      when(manager.getAddonByName(anyString())).thenReturn(mock(DimensionsAddon.class));
      var copy = reload(portal);
      assertTrue(PortableLimits.restore(copy, start + 5000));
      assertEquals(2, ((Number) copy.getTag("portalUses")).intValue());
      assertEquals(3, getOption(copy, "limitedUses"));
      assertEquals("Close", getOption(copy, "limitedUsesAction"));
      assertEquals(5000, getOption(copy, "timedPortalsDestroyAfter"));
      assertEquals(List.of("4000->late"), getOption(copy, "timedPortalsEffects"));
      var next = reload(copy);
      assertTrue(PortableLimits.restore(next, start + 8000));
      assertEquals(2000, getOption(next, "timedPortalsDestroyAfter"));
      assertEquals(List.of("1000->late"), getOption(next, "timedPortalsEffects"));
    }
  }

  @Test
  void overduePortalsBlockUseAndCloseOnTheNextTick() {
    var portal = new CompletePortal(null, null, null);
    PortableLimits.save(portal, 0, 1000, List.of("500->early"), 1000);
    var copy = reload(portal);
    try (var dimensions = mockStatic(Dimensions.class)) {
      dimensions.when(Dimensions::getAddonManager).thenReturn(manager);
      when(manager.getAddonByName("DimensionsTimedPortalsAddon"))
          .thenReturn(mock(DimensionsAddon.class));
      assertTrue(ignite(copy));
      assertEquals(1, getOption(copy, "timedPortalsDestroyAfter"));
      assertEquals(List.of(), getOption(copy, "timedPortalsEffects"));
      var use = new CustomPortalUseEvent(copy, null, null);
      addon.onPortalUse(use);
      assertTrue(use.isCancelled());
    }
  }

  @Test
  void missingDependenciesAndMalformedLimitsNeverSilentlyRemoveARestriction() {
    var portal = new CompletePortal(null, null, null);
    PortableLimits.save(portal, 3, 0, List.of(), 1000);
    try (var dimensions = mockStatic(Dimensions.class)) {
      dimensions.when(Dimensions::getAddonManager).thenReturn(manager);
      assertFalse(ignite(reload(portal)));
      when(manager.getAddonByName("DimensionsLimitedUsesAddon"))
          .thenReturn(mock(DimensionsAddon.class));
      assertTrue(ignite(reload(portal)));
      portal.setTag("portableMaxUses", 1.5);
      assertFalse(ignite(reload(portal)));
    }
  }

  private boolean ignite(CompletePortal portal) {
    var event =
        new CustomPortalIgniteEvent(portal, CustomPortalIgniteCause.LOAD_PORTAL, null, null);
    addon.onPortalIgnite(event);
    return !event.isCancelled();
  }
}

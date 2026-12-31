package me.xxastaspastaxx.dimensions.addons.betterportals;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.lauriethefish.betterportals.api.BetterPortal;
import com.lauriethefish.betterportals.api.BetterPortalsAPI;
import com.lauriethefish.betterportals.api.PortalPosition;
import com.lauriethefish.betterportals.api.PortalPredicate;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.DimensionsScheduler;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddon;
import me.xxastaspastaxx.dimensions.commands.DimensionsCommandManager;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortal;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortalManager;
import me.xxastaspastaxx.dimensions.completePortal.PortalEntity;
import me.xxastaspastaxx.dimensions.completePortal.PortalGeometry;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import me.xxastaspastaxx.dimensions.customportal.CustomPortalDestroyCause;
import me.xxastaspastaxx.dimensions.customportal.CustomPortalIgniteCause;
import me.xxastaspastaxx.dimensions.events.CustomPortalBreakEvent;
import me.xxastaspastaxx.dimensions.events.CustomPortalIgniteEvent;
import me.xxastaspastaxx.dimensions.events.CustomPortalUseEvent;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.PluginManager;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

class BetterViewsTest {
  private final World world = mock(World.class);
  private final CustomPortal type = mock(CustomPortal.class);
  private final BetterPortalsAPI api = mock(BetterPortalsAPI.class);
  private final BetterPortal forward = mock(BetterPortal.class);
  private final BetterPortal reverse = mock(BetterPortal.class);
  private final PluginManager events = mock(PluginManager.class);
  private final DimensionsBetterPortals addon = new DimensionsBetterPortals();
  private final CompletePortal first = portal(0);
  private final CompletePortal second = portal(20);
  private MockedStatic<Bukkit> bukkit;
  private MockedStatic<Dimensions> dimensions;

  private CompletePortal portal(int x) {
    var portal = mock(CompletePortal.class);
    var geometry = mock(PortalGeometry.class);
    var block = mock(PortalEntity.class);
    when(geometry.getMin()).thenReturn(new Vector(x, 60, 0));
    when(geometry.getMax()).thenReturn(new Vector(x + 4, 65, 0));
    when(portal.getPortalGeometry()).thenReturn(geometry);
    when(portal.getCenter()).thenReturn(new Location(world, x + 2.5, 63, 0.5));
    when(portal.getPortalEntities()).thenReturn(new ArrayList<>(List.of(block)));
    when(portal.getCustomPortal()).thenReturn(type);
    return portal;
  }

  @BeforeEach
  void setUp() {
    bukkit = mockStatic(Bukkit.class);
    dimensions = mockStatic(Dimensions.class);
    bukkit.when(Bukkit::getPluginManager).thenReturn(events);
    bukkit.when(() -> Bukkit.isOwnedByCurrentRegion(any(Location.class))).thenReturn(true);
    dimensions.when(Dimensions::getCommandManager).thenReturn(mock(DimensionsCommandManager.class));
    when(world.getName()).thenReturn("world");
    when(world.getUID()).thenReturn(UUID.randomUUID());
    when(forward.getId()).thenReturn(UUID.randomUUID());
    when(reverse.getId()).thenReturn(UUID.randomUUID());
    when(api.getPortalById(forward.getId())).thenReturn(forward);
    when(api.getPortalById(reverse.getId())).thenReturn(reverse);
    when(api.createPortal(any(), any(), any(), any(), eq("dimensions")))
        .thenReturn(forward, reverse);
    try (var provider = mockStatic(BetterPortalsAPI.class)) {
      provider.when(BetterPortalsAPI::get).thenReturn(api);
      addon.onEnable(mock(Dimensions.class));
    }
    addon.registerPortal(new YamlConfiguration(), type);
  }

  @AfterEach
  void close() {
    dimensions.close();
    bukkit.close();
  }

  @Test
  void quotedOptOutDoesNotCreateAView() {
    var disabled = mock(CustomPortal.class);
    var config = new YamlConfiguration();
    config.set("Addon.EnableBetterPortals", "false");
    addon.registerPortal(config, disabled);
    assertNull(DimensionsAddon.getOption(disabled, "betterPortal"));
  }

  @Test
  void unloadingOneSideRemovesBothRenderersAndRedrawsOnlyTheSurvivingEntrance() {
    assertTrue(addon.installViews(first, second, true));
    addon.onPortalUnload(first, second);
    verify(forward).remove(false);
    verify(reverse).remove(false);
    verify(first, never()).fill(null);
    verify(second).fill(null);
    var managed = new CustomPortalUseEvent(second, null, null, new ArrayList<>());
    addon.onPortalUse(managed);
    assertFalse(managed.isCancelled());
  }

  @Test
  void bothInteriorsAreHiddenWithoutRetiringEitherPortalAndAStaleViewCanBeCleared() {
    assertTrue(addon.installViews(first, second, true));
    for (var portal : List.of(first, second)) {
      verify(portal.getPortalEntities().getFirst()).destroyBroadcast();
      verify(portal, never()).destroy(null);
      verify(portal).setTag("mirrored", true);
    }
    var managed = new CustomPortalUseEvent(first, null, second, new ArrayList<>());
    addon.onPortalUse(managed);
    assertTrue(managed.isCancelled());
    var external = new CustomPortalUseEvent(first, null, second);
    addon.onPortalUse(external);
    assertFalse(external.isCancelled());
    when(first.getLinkedPortal()).thenReturn(second);
    when(second.getLinkedPortal()).thenReturn(first);
    when(api.getPortalById(reverse.getId())).thenReturn(null);
    addon.postDestroyPortal(
        new CustomPortalBreakEvent(first, CustomPortalDestroyCause.PLUGIN, null));
    verify(forward).remove(false);
    verify(second).setTag("hidePortalInside", null);
    verify(first, never()).fill(null);
    verify(second).fill(null);
    addon.onDisable();
    verify(forward).remove(false);
  }

  @Test
  void aLinkClaimedDuringRenderingWinsAndBothTemporaryViewsAreRemoved() {
    var winner = portal(40);
    when(api.createPortal(any(), any(), any(), any(), eq("dimensions")))
        .thenReturn(forward)
        .thenAnswer(
            call -> {
              when(second.getLinkedPortal()).thenReturn(winner);
              return reverse;
            });
    assertFalse(addon.installViews(first, second, false));
    verify(forward).remove(false);
    verify(reverse).remove(false);
    verify(first, never()).setLinkedPortal(any());
    verify(second, never()).setLinkedPortal(any());
    verify(first, never()).setTag(any(), any());
    verify(second, never()).setTag(any(), any());
  }

  @Test
  void aFailedReverseRendererCannotLeaveHalfAView() {
    when(api.createPortal(any(), any(), any(), any(), eq("dimensions")))
        .thenReturn(forward, (BetterPortal) null);
    assertFalse(addon.installViews(first, second, false));
    verify(forward).remove(false);
    verify(first, never()).setLinkedPortal(any());
    verify(first, never()).setTag(any(), any());
    assertFalse(addon.installViews(first, null, false));
  }

  @Test
  void staleOrCancelledTripsStayDeniedAndReloadDeactivatesTheOldPredicate() {
    var callback = ArgumentCaptor.forClass(PortalPredicate.class);
    verify(api).addPortalTeleportPredicate(callback.capture());
    var predicate = callback.getValue();
    var manager = mock(CompletePortalManager.class);
    dimensions.when(Dimensions::getCompletePortalManager).thenReturn(manager);
    var player = mock(Player.class);
    when(forward.getName()).thenReturn("dimensions");
    var pos = mock(PortalPosition.class);
    when(forward.getOriginPos()).thenReturn(pos);
    when(forward.getDestPos()).thenReturn(pos);
    when(manager.getCompletePortal(null, false, false)).thenReturn(null, second, first, second);
    assertFalse(predicate.test(forward, player));
    doAnswer(
            i -> {
              i.<CustomPortalUseEvent>getArgument(0).setCancelled(true);
              return null;
            })
        .when(events)
        .callEvent(any(CustomPortalUseEvent.class));
    assertFalse(predicate.test(forward, player));
    addon.onDisable();
    assertTrue(predicate.test(forward, player));
    verify(events).callEvent(any(CustomPortalUseEvent.class));
  }

  @Test
  void nonPlayerIgnitionBuildsOnceOnTheDestinationAndReleasesTheSlot() {
    var manager = mock(CompletePortalManager.class);
    dimensions.when(Dimensions::getCompletePortalManager).thenReturn(manager);
    var source = first.getCenter();
    var target = second.getCenter();
    when(manager.getCompletePortal(source, false, false)).thenReturn(first);
    when(type.canBuildExitPortal()).thenReturn(true);
    when(first.getDestinationLocation(null, null)).thenReturn(target);
    var event = new CustomPortalIgniteEvent(first, CustomPortalIgniteCause.PLUGIN, null, null);
    var jobs = new ArrayList<Runnable>();
    var scheduled = mock(ScheduledTask.class);
    try (var scheduler = mockStatic(DimensionsScheduler.class)) {
      scheduler
          .when(() -> DimensionsScheduler.run(any(), eq(target), any()))
          .thenAnswer(
              i -> {
                jobs.add(i.getArgument(2));
                return scheduled;
              });
      addon.postIgnitePortal(event);
      addon.postIgnitePortal(event);
      assertEquals(1, jobs.size());
      jobs.getFirst().run();
      verify(first).getDestinationPortal(true, null, null);
      addon.postIgnitePortal(event);
      assertEquals(2, jobs.size());
      addon.onDisable();
      scheduler.verify(() -> DimensionsScheduler.cancel(scheduled));
      jobs.getLast().run();
      verify(first).getDestinationPortal(true, null, null);
    }
  }

  @Test
  void noExitModeNeverStartsASeparateBuild() {
    var event = new CustomPortalIgniteEvent(first, CustomPortalIgniteCause.EVENT, null, null);
    addon.postIgnitePortal(event);
    verify(first, never()).getDestinationLocation(any(), any());
  }
}

package me.xxastaspastaxx.dimensions.addons.messageonuse;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import io.papermc.paper.threadedregions.scheduler.EntityScheduler;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddon;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortal;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import me.xxastaspastaxx.dimensions.events.CustomPortalUseEvent;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.PluginManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

class MessageOnUseTest {
  private final Dimensions plugin = mock(Dimensions.class);
  private final DimensionsMessageOnUse addon = new DimensionsMessageOnUse();
  private final CustomPortal type = mock(CustomPortal.class);
  private final CompletePortal portal = new CompletePortal(type, null, null);
  private final Player player = mock(Player.class);
  private final List<Consumer<Boolean>> results = new ArrayList<>();
  private final CustomPortalUseEvent event =
      new CustomPortalUseEvent(portal, player, null, results);
  private MockedStatic<Bukkit> bukkit;

  private void configure(String message) {
    var config = new YamlConfiguration();
    config.set("Addon.MessageOnUse", message);
    addon.registerPortal(config, type);
  }

  @BeforeEach
  void start() {
    bukkit = mockStatic(Bukkit.class);
    bukkit.when(Bukkit::getPluginManager).thenReturn(mock(PluginManager.class));
    bukkit.when(() -> Bukkit.isOwnedByCurrentRegion(player)).thenReturn(true);
    when(plugin.isEnabled()).thenReturn(true);
    addon.onEnable(plugin);
    configure("&aWelcome!");
  }

  @AfterEach
  void stop() {
    bukkit.close();
    DimensionsAddon.resetOptions();
  }

  @Test
  void failedTripsDoNotShowArrivalMessages() {
    addon.postPortalUse(event);
    verifyNoInteractions(player);
    results.getFirst().accept(false);
    verifyNoInteractions(player);
  }

  @Test
  void aSuccessfulUseDeliversTheOriginalMessageEvenAfterAConfigChange() {
    addon.postPortalUse(event);
    configure("new");
    results.getFirst().accept(true);
    verify(player).sendMessage("§aWelcome!");
  }

  @Test
  void aPlayerNowInAnotherRegionReceivesTheMessageOnTheirScheduler() {
    bukkit.when(() -> Bukkit.isOwnedByCurrentRegion(player)).thenReturn(false);
    var scheduler = mock(EntityScheduler.class);
    when(player.getScheduler()).thenReturn(scheduler);
    var tasks = new ArrayList<Consumer<ScheduledTask>>();
    when(scheduler.runDelayed(eq(plugin), any(), isNull(), eq(1L)))
        .thenAnswer(
            i -> {
              tasks.add(i.getArgument(1));
              return mock(ScheduledTask.class);
            });
    addon.postPortalUse(event);
    results.getFirst().accept(true);
    verify(player, never()).sendMessage(anyString());
    assertEquals(1, tasks.size());
    tasks.getFirst().accept(mock(ScheduledTask.class));
    verify(player).sendMessage("§aWelcome!");
  }

  @Test
  void commandOnlyAndExternalUsesRetainTheirMessages() {
    addon.postPortalUse(event);
    event.disableTeleport();
    results.getFirst().accept(false);
    addon.postPortalUse(new CustomPortalUseEvent(portal, player, null));
    verify(player, times(2)).sendMessage("§aWelcome!");
  }

  @Test
  void disabledOrBlankMessagesDoNotRegisterAResultListener() {
    for (String option : List.of("none", "NONE", "  ")) {
      configure(option);
      addon.postPortalUse(event);
    }
    assertTrue(results.isEmpty());
    verifyNoInteractions(player);
  }
}

package me.xxastaspastaxx.dimensions.addons.ignitebyevent;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import java.util.ArrayList;
import java.util.List;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.DimensionsScheduler;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.PluginManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

class TriggerTest {
  private final DimensionsIgniteByEvent addon = spy(new DimensionsIgniteByEvent());
  private final Dimensions plugin = mock(Dimensions.class);
  private final Location location = new Location(mock(World.class), 0, 64, 0);
  private final Item item = mock(Item.class);
  private final ItemStack stack = mock(ItemStack.class);
  private final ItemSpawnEvent spawn = mock(ItemSpawnEvent.class);
  private final List<Runnable> tasks = new ArrayList<>();
  private MockedStatic<Bukkit> bukkit;
  private MockedStatic<DimensionsScheduler> scheduler;
  private ListenerHandler listener;

  @BeforeEach
  void setUp() {
    bukkit = mockStatic(Bukkit.class);
    scheduler = mockStatic(DimensionsScheduler.class);
    var manager = mock(PluginManager.class);
    bukkit.when(Bukkit::getPluginManager).thenReturn(manager);
    addon.onEnable(plugin);
    var captured = ArgumentCaptor.forClass(ListenerHandler.class);
    verify(manager).registerEvents(captured.capture(), eq(plugin));
    listener = captured.getValue();
    scheduler
        .when(
            () ->
                DimensionsScheduler.runEntityDelayed(eq(item), eq(plugin), any(), any(), anyLong()))
        .thenAnswer(
            call -> {
              tasks.add(call.getArgument(2));
              return mock(ScheduledTask.class);
            });
    scheduler
        .when(() -> DimensionsScheduler.runDelayed(eq(plugin), eq(location), any(), anyLong()))
        .thenAnswer(
            call -> {
              tasks.add(call.getArgument(2));
              return mock(ScheduledTask.class);
            });
    when(spawn.getEntity()).thenReturn(item);
    when(item.getItemStack()).thenReturn(stack);
    when(item.getLocation()).thenReturn(location);
    when(item.isValid()).thenReturn(true);
    when(stack.getType()).thenReturn(Material.DIAMOND);
    when(stack.getAmount()).thenReturn(3);
  }

  @AfterEach
  void tearDown() {
    addon.onDisable();
    scheduler.close();
    bukkit.close();
  }

  @Test
  void bothConfiguredTriggersSurviveRegistrationAndAreReleasedOnReload() {
    var config = new YamlConfiguration();
    config.set("Addon.IgniteByEvent.Enable", true);
    config.set("Addon.IgniteByEvent.Events.DropItem", List.of("diamond"));
    config.set("Addon.IgniteByEvent.Events.EntityDeath", List.of("zombie"));
    var portal = mock(CustomPortal.class);
    addon.registerPortal(config, portal);
    config.set("Addon.IgniteByEvent.Enable", "true");
    addon.registerPortal(config, portal);
    assertEquals(1, addon.getHandler(DropItem.class).size());
    assertTrue(addon.getHandler(DropItem.class).getFirst().isAccepted(stack));
    var zombie = mock(LivingEntity.class);
    when(zombie.getType()).thenReturn(EntityType.ZOMBIE);
    assertTrue(addon.getHandler(EntityDeath.class).getFirst().isAccepted(zombie));
    addon.onDisable();
    assertTrue(addon.getHandler(HandledIgniteEvents.class).isEmpty());
  }

  @Test
  void onlyAcceptedFramesCanConsumeADropAndOnlyOneItemIsUsed() {
    var other = mock(DropItem.class);
    var match = mock(DropItem.class);
    when(match.isAccepted(stack)).thenReturn(true);
    when(match.ignite(location)).thenReturn(true);
    doReturn(List.of(other, match)).when(addon).getHandler(DropItem.class);
    listener.event(spawn);
    assertEquals(1, tasks.size());
    tasks.removeFirst().run();
    verify(other, never()).ignite(any());
    verify(match).ignite(location);
    verify(stack).setAmount(2);
    verify(item).setItemStack(stack);
    verify(item, never()).remove();
    assertTrue(tasks.isEmpty());
  }

  @Test
  void removedItemsAndOldTasksCannotIgniteAfterReload() {
    var match = mock(DropItem.class);
    when(match.isAccepted(stack)).thenReturn(true);
    doReturn(List.of(match)).when(addon).getHandler(DropItem.class);
    listener.event(spawn);
    when(item.isValid()).thenReturn(false);
    tasks.removeFirst().run();
    when(item.isValid()).thenReturn(true);
    listener.event(spawn);
    addon.onDisable();
    tasks.removeFirst().run();
    verify(match, never()).ignite(any());
    assertTrue(tasks.isEmpty());
  }

  @Test
  void deathTriesEachMatchingFrameUntilOneIgnites() {
    var event = mock(EntityDeathEvent.class);
    var zombie = mock(LivingEntity.class);
    when(event.getEntity()).thenReturn(zombie);
    when(zombie.getLocation()).thenReturn(location);
    var wrongFrame = mock(EntityDeath.class);
    var match = mock(EntityDeath.class);
    var duplicate = mock(EntityDeath.class);
    for (var trigger : List.of(wrongFrame, match, duplicate)) {
      when(trigger.isAccepted(zombie)).thenReturn(true);
    }
    when(match.ignite(location)).thenReturn(true);
    doReturn(List.of(wrongFrame, match, duplicate)).when(addon).getHandler(EntityDeath.class);
    listener.event(event);
    tasks.removeFirst().run();
    verify(wrongFrame).ignite(location);
    verify(match).ignite(location);
    verify(duplicate, never()).ignite(any());
  }
}

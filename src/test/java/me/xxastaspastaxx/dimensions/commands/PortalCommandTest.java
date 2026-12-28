package me.xxastaspastaxx.dimensions.commands;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import me.xxastaspastaxx.dimensions.completePortal.CompletePortal;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Material;
import org.bukkit.World;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PortalCommandTest {
  private final CustomPortal type = mock(CustomPortal.class);
  private final CompletePortal entrance = mock(CompletePortal.class);

  @BeforeEach
  void setUp() {
    when(type.getPortalId()).thenReturn("moon_gate");
    when(type.getDisplayName()).thenReturn("Moon Gate");
    when(type.getWorldName()).thenReturn("garden");
    when(type.getOutsideMaterial()).thenReturn(Material.GLOWSTONE);
    when(type.getLighterMaterial()).thenReturn(Material.WATER_BUCKET);
    when(type.getTeleportDelay()).thenReturn(4);
  }

  private String describe(CompletePortal portal) {
    return PlainTextComponentSerializer.plainText().serialize(PortalCommand.describe(type, portal));
  }

  @Test
  void typeDetailsIdentifyDisabledDefinitionsWithoutSuggestingAnActiveLink() {
    String info = describe(null);
    assertTrue(info.contains("Moon Gate"));
    assertTrue(info.contains("moon_gate"));
    assertTrue(info.contains("Disabled"));
    assertTrue(info.contains("GLOWSTONE"));
    assertTrue(info.contains("WATER_BUCKET"));
    assertTrue(info.contains("4s"));
    assertTrue(info.contains("Configured world garden"));
    assertTrue(info.contains("Auto-build exit off"));
    assertFalse(info.contains("Linked world"));
    assertFalse(info.contains("Unlinked"));
  }

  @Test
  void liveEntranceShowsItsOwnLinkSeparatelyAndNeverResolvesADestination() {
    when(type.isEnabled()).thenReturn(true);
    when(type.canBuildExitPortal()).thenReturn(true);
    when(type.getLighterMaterial()).thenReturn(null);
    when(type.getTeleportDelay()).thenReturn(0);
    var exit = mock(CompletePortal.class);
    var world = mock(World.class);
    when(world.getName()).thenReturn("hub");
    when(exit.getWorld()).thenReturn(world);
    when(entrance.getLinkedPortal()).thenReturn(exit);
    String info = describe(entrance);
    assertTrue(info.contains("Enabled"));
    assertTrue(info.contains("custom item"));
    assertTrue(info.contains("Auto-build exit on"));
    assertTrue(info.contains("Configured world garden"));
    assertTrue(info.contains("Linked world hub"));
    assertTrue(info.contains("immediate"));
    when(exit.isBroken()).thenReturn(true);
    assertTrue(describe(entrance).contains("Unlinked"));
    when(entrance.getLinkedPortal()).thenReturn(null);
    assertTrue(describe(entrance).contains("Unlinked"));
    verify(entrance, times(3)).getLinkedPortal();
    verifyNoMoreInteractions(entrance);
    verify(type, never()).getWorld();
  }
}

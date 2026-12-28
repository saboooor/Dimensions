package me.xxastaspastaxx.dimensions.addons.customlighter.commands;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.logging.Logger;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.addons.customlighter.DimensionsCustomLighter;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import me.xxastaspastaxx.dimensions.customportal.CustomPortalManager;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

class PortalEditCommandTest {
  private final DimensionsCustomLighter addon = mock(DimensionsCustomLighter.class);
  private final Player player = mock(Player.class);
  private final CustomFrameCommand frame =
      new CustomFrameCommand("setFrameBlock", "", new String[0], "", "", true, addon);
  private final CustomInsideCommand inside =
      new CustomInsideCommand("setInsideBlock", "", new String[0], "", "", true, addon);

  @Test
  void missingArgumentsNeverLookUpAnUnspecifiedPortal() {
    for (var command :
        List.of(
            frame,
            inside,
            new CustomLighterCommand("setLighter", "", new String[0], "", "", true, addon))) {
      command.execute(player, new String[] {command.getCommand()});
    }
    verify(player, times(3)).sendMessage(contains("<portal>"));
    verifyNoInteractions(addon);
  }

  @Test
  void blockEditsUseDifferentKeysAndFailedSavesOnlyReportFailure() {
    var block = mock(Block.class);
    var data = mock(BlockData.class);
    when(block.getType()).thenReturn(mock(Material.class));
    when(block.getBlockData()).thenReturn(data);
    when(data.getAsString()).thenReturn("minecraft:stone");
    when(player.getTargetBlockExact(5)).thenReturn(block);
    var config = new YamlConfiguration();
    frame.prepare(player).accept(config);
    assertEquals("minecraft:stone", config.getString("Addon.CustomLighter.FrameBlock"));
    assertFalse(config.contains("Addon.CustomLighter.InsideBlock"));
    inside.prepare(player).accept(config);
    assertEquals("minecraft:stone", config.getString("Addon.CustomLighter.InsideBlock"));
    var main = mock(Dimensions.class);
    when(main.getLogger()).thenReturn(mock(Logger.class));
    var manager = mock(CustomPortalManager.class);
    var portal = mock(CustomPortal.class);
    when(manager.getCustomPortal("gate")).thenReturn(portal);
    when(addon.getPortalConfig(portal)).thenReturn(config);
    try (var dimensions = mockStatic(Dimensions.class)) {
      dimensions.when(Dimensions::getCustomPortalManager).thenReturn(manager);
      dimensions.when(Dimensions::getInstance).thenReturn(main);
      frame.execute(player, new String[] {"setFrameBlock", "gate"});
    }
    verify(player).sendMessage(contains("Could not save"));
    verify(player, never()).sendMessage(contains("Saved"));
  }
}

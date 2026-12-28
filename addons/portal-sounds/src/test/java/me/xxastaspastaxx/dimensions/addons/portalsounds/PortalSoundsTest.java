package me.xxastaspastaxx.dimensions.addons.portalsounds;

import static me.xxastaspastaxx.dimensions.addons.DimensionsAddon.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortal;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class PortalSoundsTest {
  private final CustomPortal portal = mock(CustomPortal.class);
  private final DimensionsPortalSounds addon = new DimensionsPortalSounds();
  private final YamlConfiguration yaml = new YamlConfiguration();

  @AfterEach
  void tearDown() {
    resetOptions();
  }

  @Test
  void reconfiguringTheTypeRestoresDefaultsAndPreservesEntranceOverrides() throws Exception {
    yaml.loadFromString(
        """
        Addon:
          PortalSounds:
            Ignite: block.portal.travel
            Break: block.glass.break
            Travel: my_pack:enter_world
            Ambient: none
            AmbientFrequency: 25
        """);
    addon.registerPortal(yaml, portal);
    assertEquals("block.portal.travel", getOption(portal, "igniteSound"));
    assertEquals("block.glass.break", getOption(portal, "breakSound"));
    assertEquals("my_pack:enter_world", getOption(portal, "travelSound"));
    assertEquals("none", getOption(portal, "ambientSound"));
    assertEquals(25, getOption(portal, "ambientSoundFrequency"));
    var entrance = mock(CompletePortal.class);
    when(entrance.getCustomPortal()).thenReturn(portal);
    setOption(entrance, "travelSound", "none");
    addon.registerPortal(new YamlConfiguration(), portal);
    for (String key : List.of("igniteSound", "breakSound", "travelSound", "ambientSound"))
      assertNull(getOption(portal, key), key);
    assertEquals(80, getOption(portal, "ambientSoundFrequency"));
    assertEquals("none", getOption(entrance, "travelSound"));
  }

  @Test
  void ambientIntervalsAreWholeTicksAndCannotWrapOrAccidentallyUnmute() throws Exception {
    for (String input : List.of("0", "'0'", "4294967297", "-4294967295", "1.7", "false", "junk")) {
      yaml.loadFromString("Addon.PortalSounds.AmbientFrequency: " + input + "\n");
      addon.registerPortal(yaml, portal);
      assertEquals(0, getOption(portal, "ambientSoundFrequency"), input);
    }
    for (String input : List.of("100", "' 100 '", "100.0")) {
      yaml.loadFromString("Addon.PortalSounds.AmbientFrequency: " + input + "\n");
      addon.registerPortal(yaml, portal);
      assertEquals(100, getOption(portal, "ambientSoundFrequency"), input);
    }
  }
}

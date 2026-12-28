package me.xxastaspastaxx.dimensions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

import java.util.Locale;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.World;
import org.junit.jupiter.api.Test;

class PortalSoundTest {
  private final World world = mock(World.class);
  private final Location at = new Location(world, 5, 64, 5);

  private void play(Object option) {
    DimensionsUtils.playPortalSound(at, option, Sound.BLOCK_PORTAL_TRIGGER, 2f, 1f);
  }

  @Test
  void invalidAndDisabledKeysNeverReachTheServer() {
    play(" none ");
    play(" ");
    play("invalid key");
    play("pack:bad:format");
    play(new Object());
    verifyNoInteractions(world);
  }

  @Test
  void legacyFieldNamesPreserveWordBoundariesAndIgnoreTheServerLocale() {
    Locale previous = Locale.getDefault();
    try {
      Locale.setDefault(Locale.forLanguageTag("tr"));
      play(" block_iron_door_open ");
      verify(world).playSound(at, Sound.BLOCK_IRON_DOOR_OPEN, 2f, 1f);
      assertEquals(Sound.BLOCK_IRON_DOOR_OPEN, DimensionsUtils.getSound("block_iron_door_open"));
    } finally {
      Locale.setDefault(previous);
    }
  }

  @Test
  void resourcePackNamesRemainDistinctFromTheDefaultAndBuiltInSounds() {
    play("  my_pack:portal.chime_1 ");
    play("block.portal.travel");
    play(null);
    play(Sound.BLOCK_GLASS_BREAK);
    verify(world).playSound(at, "my_pack:portal.chime_1", 2f, 1f);
    verify(world).playSound(at, "block.portal.travel", 2f, 1f);
    verify(world).playSound(at, Sound.BLOCK_PORTAL_TRIGGER, 2f, 1f);
    verify(world).playSound(at, Sound.BLOCK_GLASS_BREAK, 2f, 1f);
  }
}

package me.xxastaspastaxx.dimensions.completePortal;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.logging.Logger;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.DimensionsScheduler;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import me.xxastaspastaxx.dimensions.customportal.CustomPortalManager;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CompletePortalLoaderTest {
  @TempDir Path directory;

  @Test
  void reloadCannotRetireLivePortalsBeforeTheFirstLoadOrAfterAReadFailure() throws IOException {
    Path file = Files.writeString(directory.resolve("savedPortals.json"), "[broken");
    var loader = new CompletePortalLoader(file);
    var portal = mock(CompletePortal.class);
    var plugin = mock(Dimensions.class);
    when(plugin.getLogger()).thenReturn(mock(Logger.class));
    try (var dimensions = mockStatic(Dimensions.class)) {
      dimensions.when(Dimensions::getInstance).thenReturn(plugin);
      assertThrows(IllegalStateException.class, () -> loader.save(List.of(portal), true));
      loader.loadAll();
      assertThrows(IllegalStateException.class, () -> loader.save(List.of(portal), true));
      loader.save(List.of(portal), false);
      verifyNoInteractions(portal);
      assertEquals("[broken", Files.readString(file));

      Files.writeString(file, "[]");
      loader.loadAll();
      loader.save(List.of(), true);
      assertEquals("[]", Files.readString(file).trim());
    }
  }

  @Test
  void firstRunCanSaveAnEmptySnapshot() throws IOException {
    Path file = directory.resolve("data/savedPortals.json");
    new CompletePortalLoader(file).save(List.of(), true);
    assertEquals("[]", Files.readString(file).trim());
  }

  @Test
  void malformedRowsArePreservedAndDoNotPreventRestoringOtherFrames() throws IOException {
    String raw =
        """
        [null, "legacy", {"customPortal":"gate","world":"w","centerX":"bad"},
         {"customPortal":"gate","world":"w","centerX":1.5,"centerY":62,"centerZ":-4,
          "portalTags":"{invalid"},
         {"customPortal":"gate","world":"w","centerX":1.5,"centerY":62,"centerZ":-4,
          "portalTags":"{}"}]
        """;
    Path file = Files.writeString(directory.resolve("savedPortals.json"), raw);
    var loader = new CompletePortalLoader(file);
    var plugin = mock(Dimensions.class);
    var world = mock(World.class);
    var type = mock(CustomPortal.class);
    var types = mock(CustomPortalManager.class);
    when(type.isEnabled()).thenReturn(true);
    when(types.getCustomPortal("gate")).thenReturn(type);
    when(plugin.getLogger()).thenReturn(mock(Logger.class));

    try (var dimensions = mockStatic(Dimensions.class);
        var bukkit = mockStatic(Bukkit.class);
        var scheduler = mockStatic(DimensionsScheduler.class)) {
      dimensions.when(Dimensions::getInstance).thenReturn(plugin);
      dimensions.when(Dimensions::getCustomPortalManager).thenReturn(types);
      bukkit.when(() -> Bukkit.getWorld("w")).thenReturn(world);
      loader.loadAll();
      scheduler.verify(
          () ->
              DimensionsScheduler.run(
                  eq(plugin), eq(new Location(world, 1.5, 62, -4)), any(Runnable.class)));
      loader.save(List.of(), false);
      assertEquals(JsonParser.parseString(raw), JsonParser.parseString(Files.readString(file)));
    }
  }
}

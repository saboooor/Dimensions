package me.xxastaspastaxx.dimensions.completePortal;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.logging.Logger;
import me.xxastaspastaxx.dimensions.Dimensions;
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
}

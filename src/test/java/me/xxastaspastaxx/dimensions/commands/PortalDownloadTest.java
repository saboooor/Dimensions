package me.xxastaspastaxx.dimensions.commands;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PortalDownloadTest {
  @TempDir Path portals;

  @Test
  void downloadsUseUtf8AndNeverReplaceAnExistingConfiguration() throws IOException {
    String data = "DisplayName: Forêt\n";
    CachedPortal.saveDownload(portals.toFile(), "twilight_forest", data);
    assertThrows(
        FileAlreadyExistsException.class,
        () -> CachedPortal.saveDownload(portals.toFile(), "twilight_forest", "Enable: false"));
    assertEquals(data, Files.readString(portals.resolve("twilight_forest.yml")));
  }

  @Test
  void invalidNamesAndEmptyContentCreateNoFiles() throws IOException {
    for (String name :
        List.of(
            "", ".", "..", ".hidden", "海".repeat(84), "a/b", "a\\b", "a:b", "two words", "a\nb")) {
      assertThrows(
          IOException.class, () -> CachedPortal.saveDownload(portals.toFile(), name, "data"));
    }
    assertThrows(
        IOException.class, () -> CachedPortal.saveDownload(portals.toFile(), "empty", "  "));
    try (var files = Files.list(portals)) {
      assertEquals(0, files.count());
    }
  }

  @Test
  void protectsExistingLegacyYamlIdsAndAllowsInteriorDots() throws IOException {
    Path legacy = portals.resolve("lobby.yaml");
    Files.writeString(legacy, "Enable: false");
    assertThrows(
        FileAlreadyExistsException.class,
        () -> CachedPortal.saveDownload(portals.toFile(), "lobby.yaml", "Enable: true"));
    assertEquals("Enable: false", Files.readString(legacy));
    assertTrue(Files.notExists(portals.resolve("lobby.yaml.yml")));
    CachedPortal.saveDownload(portals.toFile(), "new.lobby", "Enable: true");
    assertTrue(Files.exists(portals.resolve("new.lobby.yml")));
  }

  @Test
  void concurrentDownloadsHaveExactlyOneWinner() throws Exception {
    Callable<Boolean> download =
        () -> {
          try {
            CachedPortal.saveDownload(portals.toFile(), "portal", "Enable: true");
            return true;
          } catch (FileAlreadyExistsException e) {
            return false;
          }
        };
    try (var pool = Executors.newFixedThreadPool(2)) {
      var results = pool.invokeAll(List.of(download, download));
      assertTrue(results.get(0).get() ^ results.get(1).get());
    }
    assertEquals("Enable: true", Files.readString(portals.resolve("portal.yml")));
  }
}

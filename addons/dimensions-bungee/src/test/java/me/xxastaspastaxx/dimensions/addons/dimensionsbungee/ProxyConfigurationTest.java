package me.xxastaspastaxx.dimensions.addons.dimensionsbungee;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import me.xxastaspastaxx.dimensions.addons.routing.PortalRoutes;
import net.md_5.bungee.config.ConfigurationProvider;
import net.md_5.bungee.config.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ProxyConfigurationTest {
  @Test
  void firstRunCreatesReadableDefaultsAndPreservesUnversionedConfiguration(@TempDir Path directory)
      throws IOException {
    var file = directory.resolve("config.yml");
    DimensionsBungee.writeDefaults(directory);
    var defaults = ConfigurationProvider.getProvider(YamlConfiguration.class).load(file.toFile());
    assertEquals("main", defaults.getString("fallbackServer"));
    assertEquals(List.of(), defaults.getList("Portals"));
    String existing = "Portals:\n  - 'home->lobby'\n";
    Files.writeString(file, existing);
    DimensionsBungee.writeDefaults(directory);
    assertEquals(existing, Files.readString(file));
  }

  @Test
  void malformedRowsAreSkippedWithoutHidingOtherRoutesFromTheSameServer() {
    var warnings = new ArrayList<String>();
    var routes =
        PortalRoutes.parse(
            "main",
            List.of(
                "broken",
                42,
                "a->",
                "x->y->z->extra",
                "home -> lobby",
                "sky->cloud",
                "main -> sky -> air"),
            warnings::add);
    assertEquals(4, warnings.size());
    assertEquals("air", routes.destination("main", "sky", null));
    assertEquals("cloud", routes.destination("island", "sky", null));
    assertEquals("lobby", routes.destination("main", "home", null));
    assertEquals("linked", routes.destination("main", "sky", "linked"));
    assertEquals("main", routes.destination("lobby", "home", null));
    assertNull(routes.destination("main", "missing", null));
    assertNull(routes.destination("main", "home", "main"));
  }
}

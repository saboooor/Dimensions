package me.xxastaspastaxx.dimensions.addons.patreoncosmetics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.StringReader;
import java.util.Map;
import me.xxastaspastaxx.dimensions.addons.patreoncosmetics.cosmetics.CosmeticEffect;
import org.junit.jupiter.api.Test;

class CosmeticPreferencesTest {
  private static final String NO_EFFECTS =
      """
      {"postIgnitePortal":"NOTHING","postDestroyPortal":"NOTHING",
       "postUsePortal":"NOTHING","onPortalTick":"NOTHING"}
      """;

  @Test
  void unlinkedAccountHasNoActiveCosmetics() throws IOException {
    assertTrue(DimensionsPatreonCosmetics.parseEffects(new StringReader(NO_EFFECTS)).isEmpty());
  }

  @Test
  void onlyTheEventsEnabledByTheWebsitePlay() throws IOException {
    String response =
        NO_EFFECTS.replace("\"onPortalTick\":\"NOTHING\"", "\"onPortalTick\":\"LIL_RING\"");
    assertEquals(
        Map.of("onPortalTick", CosmeticEffect.LIL_RING),
        DimensionsPatreonCosmetics.parseEffects(new StringReader(response)));
  }

  @Test
  void incompleteResponseIsNotCachedAsAnOptOut() {
    assertThrows(
        IOException.class, () -> DimensionsPatreonCosmetics.parseEffects(new StringReader("{}")));
  }
}

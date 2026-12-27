package me.xxastaspastaxx.dimensions.addons.patreoncosmetics;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashMap;
import java.util.UUID;
import me.xxastaspastaxx.dimensions.addons.patreoncosmetics.cosmetics.CosmeticEffect;
import org.junit.jupiter.api.Test;

class CosmeticSessionsTest {
  private final CosmeticSessions sessions = new CosmeticSessions();
  private final UUID id = UUID.randomUUID();
  private final HashMap<String, CosmeticEffect> effects = new HashMap<>();

  CosmeticSessionsTest() {
    effects.put("onPortalTick", CosmeticEffect.LIL_RING);
  }

  @Test
  void disableWhileCheckingDiscardsTheResponseAndAllowsAnotherLogin() {
    Object first = sessions.begin(id, null);
    sessions.end(id);
    sessions.complete(id, first, effects);
    assertNull(sessions.effectsFor(id));
    Object second = sessions.begin(id, null);
    assertNotNull(second);
    sessions.complete(id, second, effects);
    assertEquals(effects, sessions.effectsFor(id));
  }

  @Test
  void freshLoginWinsEvenWhenTheFirstVerificationReturnsLast() {
    Object first = sessions.begin(id, null);
    sessions.end(id);
    Object second = sessions.begin(id, null);
    sessions.complete(id, second, new HashMap<>());
    sessions.complete(id, first, effects);
    assertNull(sessions.effectsFor(id));
    assertNull(sessions.begin(id, null));
    assertTrue(sessions.users().isEmpty());
  }

  @Test
  void cachedEffectsReturnOnNextLoginAndAreClearedAtShutdown() {
    sessions.complete(id, sessions.begin(id, null), effects);
    sessions.end(id);
    assertTrue(sessions.users().isEmpty());
    assertNull(sessions.begin(id, null));
    assertEquals(effects, sessions.effectsFor(id));
    UUID other = UUID.randomUUID();
    Object pending = sessions.begin(other, null);
    sessions.clear();
    sessions.complete(other, pending, effects);
    assertTrue(sessions.users().isEmpty());
    assertNotNull(sessions.begin(id, null));
  }

  @Test
  void localSettingsApplyImmediatelyAndAFailedLookupCanRetry() {
    Object failed = sessions.begin(id, null);
    sessions.complete(id, failed, null);
    Object retry = sessions.begin(id, null);
    assertNotNull(retry);
    assertNull(sessions.begin(id, effects));
    sessions.complete(id, retry, new HashMap<>());
    assertEquals(effects, sessions.effectsFor(id));
    sessions.end(id);
    assertNull(sessions.effectsFor(id));
  }
}

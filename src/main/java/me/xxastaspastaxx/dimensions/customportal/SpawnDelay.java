package me.xxastaspastaxx.dimensions.customportal;

import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Pattern;

/** Millisecond bounds, with an optional unit in the configuration file. */
record SpawnDelay(int minMillis, int maxMillis) {
  private static final Pattern FORMAT =
      Pattern.compile(
          "(\\d+)\\s*(ms|s|t)?(?:\\s*-\\s*(\\d+)\\s*(ms|s|t)?)?", Pattern.CASE_INSENSITIVE);

  static SpawnDelay parse(String value) {
    var match = FORMAT.matcher(value.trim());
    if (!match.matches())
      throw new IllegalArgumentException("Invalid Entities.Spawning.Delay: " + value);
    String firstUnit = match.group(2);
    String lastUnit = match.group(4);
    int first = millis(match.group(1), firstUnit == null ? lastUnit : firstUnit);
    int last =
        match.group(3) == null
            ? first
            : millis(match.group(3), lastUnit == null ? firstUnit : lastUnit);
    return new SpawnDelay(Math.min(first, last), Math.max(first, last));
  }

  private static int millis(String amount, String unit) {
    int factor = "t".equalsIgnoreCase(unit) ? 50 : "s".equalsIgnoreCase(unit) ? 1000 : 1;
    return Math.multiplyExact(Integer.parseInt(amount), factor);
  }

  /** Region schedulers require a positive initial delay and period. */
  int nextTicks() {
    if (maxMillis <= 0) return 0;
    int lower = Math.clamp(minMillis, 0, maxMillis);
    long millis = ThreadLocalRandom.current().nextLong(lower, (long) maxMillis + 1);
    return Math.max(1, (int) (millis / 50));
  }
}

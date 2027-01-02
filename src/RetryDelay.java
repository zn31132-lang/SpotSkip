package local.spotskip;

final class RetryDelay {
  private static final long[] DELAYS = {4000, 15000, 60000, 300000, 900000};

  static long millis(int failures) {
    return DELAYS[Math.min(Math.max(1, failures), DELAYS.length) - 1];
  }
}

package local.spotskip;

public final class RetryDelayTest {
  public static void main(String[] args) {
    int[] attempts = {1, 2, 3, 4, 5, 6, 100, Integer.MAX_VALUE};
    long[] expected = {4000, 15000, 60000, 300000, 900000, 900000, 900000, 900000};
    for (int i = 0; i < attempts.length; i++) {
      if (RetryDelay.millis(attempts[i]) != expected[i]) throw new AssertionError(attempts[i]);
    }
    System.out.println("8 retry delay cases passed.");
  }
}

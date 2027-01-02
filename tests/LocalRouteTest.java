package local.spotskip;

public class LocalRouteTest {
  public static void main(String[] args) {
    for (int mask = 0; mask < 8; mask++) {
      boolean main = (mask & 1) != 0;
      boolean backup = (mask & 2) != 0;
      boolean wantBackup = (mask & 4) != 0;
      LocalRoute.Path actual = LocalRoute.choose(main, backup);
      if ((actual == LocalRoute.Path.MAIN) != main
          || (actual == LocalRoute.Path.RESERVE) != (!main && backup)
          || (actual == LocalRoute.Path.OFFLINE) != (!main && !backup))
        throw new AssertionError("Wrong local route " + mask);
      boolean needsStart = !main || (wantBackup && !backup);
      if (LocalRoute.complete(main, backup, wantBackup) == needsStart)
        throw new AssertionError("Wrong recovery decision " + mask);
    }
    System.out.println("8 local routing cases passed.");
  }
}

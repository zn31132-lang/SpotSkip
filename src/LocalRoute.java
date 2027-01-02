package local.spotskip;

/** Local failover never depends on the current network or initiates pairing. */
final class LocalRoute {
  enum Path {
    MAIN,
    RESERVE,
    OFFLINE
  }

  static Path choose(boolean main, boolean reserve) {
    return main ? Path.MAIN : reserve ? Path.RESERVE : Path.OFFLINE;
  }

  static boolean complete(boolean main, boolean reserve, boolean wantReserve) {
    return main && (!wantReserve || reserve);
  }
}

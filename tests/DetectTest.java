package local.spotskip;

public class DetectTest {
  static int n;

  static void verify(boolean expected, String id, long flag, String title, String artist) {
    n++;
    if (Detect.has(id, flag, title, artist) != expected) throw new AssertionError(n);
  }

  public static void main(String[] args) {
    verify(true, "spotify:ad:123", 0, "brand", "artist");
    verify(true, null, 1, null, null);
    verify(true, null, 0, "Spotify", "广告 • 第 1 个，共 2 个");
    verify(true, null, 0, "brand", "Advertisement • 1 of 3");
    verify(true, null, 0, "廣告", "Spotify");
    verify(true, "", 0, "广告", null);
    verify(false, "spotify:track:123", 0, "广告", "Spotify");
    verify(false, "spotify:episode:123", 0, "Advertisement", null);
    verify(false, null, 0, "没有广告的日子", null);
    verify(false, "spotify:track:111", 0, "音乐", "歌手");
    verify(false, null, 0, null, null);
    verify(false, null, 0, "Advertisement Song", null);
    System.out.println("Passed: " + n);
  }
}

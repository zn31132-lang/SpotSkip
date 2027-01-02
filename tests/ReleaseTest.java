package local.spotskip;

import java.net.URI;

public class ReleaseTest {
  static int count;

  static void expect(boolean ok) {
    if (!ok) throw new AssertionError("Release case " + (count + 1));
    count++;
  }

  public static void main(String[] args) {
    expect(Release.newer("1.10", "1.9"));
    expect(Release.newer("1.4.1", "1.4"));
    expect(Release.newer("2.0", "1.99.99"));
    expect(!Release.newer("1.4.0", "1.4"));
    expect(!Release.newer("1.3", "1.4"));
    expect(!Release.newer("1.4-beta", "1.3"));
    expect(!Release.newer("999999999999.1", "1.4"));
    expect(Release.fromLocation(Release.BASE + "tag/v1.4").equals("1.4"));
    expect(Release.fromLocation(Release.BASE + "tag/v2.1.3").equals("2.1.3"));
    expect(Release.fromLocation(Release.BASE + "tag/v1.5-rc").isEmpty());
    expect(Release.fromLocation(Release.BASE + "tag/v1.5/../test").isEmpty());
    expect(Release.fromLocation("https://github.com/other/repo/releases/tag/v4.0").isEmpty());
    expect(Release.allowed(URI.create(Release.BASE + "latest")));
    expect(Release.allowed(URI.create("https://release-assets.githubusercontent.com/file")));
    expect(!Release.allowed(URI.create("http://release-assets.githubusercontent.com/file")));
    expect(
        !Release.allowed(
            URI.create("https://release-assets.githubusercontent.com.example.com/file")));
    expect(!Release.allowed(URI.create("https://a@release-assets.githubusercontent.com/file")));
    expect(!Release.allowed(URI.create("https://github.com/other/repo")));
    String hash = new String(new char[64]).replace('\0', 'b');
    String line = hash + "  SpotSkip-arm64.apk\r\n";
    expect(Release.sum(line).equals(hash));
    expect(Release.sum(line + line).isEmpty());
    expect(Release.sum(line.substring(1)).isEmpty());
    expect(Release.sum(hash + "  other.apk").isEmpty());
    System.out.println(count + " update checks passed.");
  }
}

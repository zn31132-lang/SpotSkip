package local.spotskip;

import java.net.URI;
import java.util.regex.*;

final class Release {
  static final String BASE = "https://github.com/zn31132-lang/SpotSkip/releases/";
  static final String APK = "SpotSkip-arm64.apk";
  static final int LIMIT = 64 * 1024 * 1024;
  static final Pattern VERSION = Pattern.compile("[0-9]{1,6}\\.[0-9]{1,6}(?:\\.[0-9]{1,6})?");

  static String fromLocation(String target) {
    String prefix = BASE + "tag/v";
    if (target == null || !target.startsWith(prefix)) return "";
    String v = target.substring(prefix.length());
    return VERSION.matcher(v).matches() ? v : "";
  }

  static boolean newer(String candidate, String current) {
    if (!VERSION.matcher(candidate).matches() || !VERSION.matcher(current).matches()) return false;
    String[] a = candidate.split("\\."), b = current.split("\\.");
    for (int i = 0; i < 3; i++) {
      int av = i < a.length ? Integer.parseInt(a[i]) : 0;
      int bv = i < b.length ? Integer.parseInt(b[i]) : 0;
      if (av != bv) return av > bv;
    }
    return false;
  }

  static boolean allowed(URI u) {
    if (!"https".equals(u.getScheme())
        || u.getRawUserInfo() != null
        || u.getPort() != -1
        || u.getRawFragment() != null) return false;
    return "release-assets.githubusercontent.com".equals(u.getHost())
        || "objects.githubusercontent.com".equals(u.getHost())
        || ("github.com".equals(u.getHost()) && u.toString().startsWith(BASE));
  }

  static String sum(String body) {
    Matcher m =
        Pattern.compile("(?m)^([a-fA-F0-9]{64})[ \\t]+\\*?SpotSkip-arm64\\.apk\\r?$").matcher(body);
    if (!m.find()) return "";
    String digest = m.group(1);
    return m.find() ? "" : digest;
  }
}

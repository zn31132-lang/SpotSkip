package local.spotskip;

import java.util.Locale;
import java.util.regex.Pattern;

final class Detect {
  static final String PLAYER = "com.spotify.music";
  private static final Pattern LABEL =
      Pattern.compile(
          "(?iu)^(?:广告|廣告|advertisement|werbung|publicité|anuncio|広告|광고)(?:\\s*[•·‧\\-–|:：]\\s*(?:第?\\s*[0-9]+.*))?$");

  static boolean has(String id, long marker, String title, String artist) {
    id = id == null ? "" : id.toLowerCase(Locale.ROOT);
    if (marker == 1 || id.startsWith("spotify:ad:")) return true;
    if (id.startsWith("spotify:track:")
        || id.startsWith("spotify:episode:")
        || id.startsWith("spotify:local:")) return false;
    return (title != null && LABEL.matcher(title.trim()).matches())
        || (artist != null && LABEL.matcher(artist.trim()).matches());
  }
}

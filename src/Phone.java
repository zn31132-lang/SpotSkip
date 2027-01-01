package local.spotskip;

import android.content.Context;
import android.os.Build;
import android.security.keystore.*;
import io.github.muntashirakon.adb.*;
import io.github.muntashirakon.adb.android.AdbMdns;
import java.security.*;
import java.security.cert.Certificate;
import java.util.concurrent.*;
import javax.security.auth.x500.X500Principal;

/** No remote host or shell arguments can be supplied by a caller. */
final class Phone extends AbsAdbConnectionManager {
  private static final String HOST = "127.0.0.1", ALIAS = "spotskip-local-tls";
  private final PrivateKey key;
  private final Certificate cert;

  Phone(boolean create) throws Exception {
    setApi(Build.VERSION.SDK_INT);
    setHostAddress(HOST);
    setTimeout(5, TimeUnit.SECONDS);
    setThrowOnUnauthorised(true);
    KeyStore store = KeyStore.getInstance("AndroidKeyStore");
    store.load(null);
    if (!store.containsAlias(ALIAS) && create) {
      KeyPairGenerator gen = KeyPairGenerator.getInstance("RSA", "AndroidKeyStore");
      gen.initialize(
          new KeyGenParameterSpec.Builder(
                  ALIAS, KeyProperties.PURPOSE_SIGN | KeyProperties.PURPOSE_VERIFY)
              // Conscrypt performs TLS transcript hashing and encoding before asking Android
              // Keystore to sign.
              .setKeySize(2048)
              .setDigests("SHA-256", "SHA-384", "SHA-512", KeyProperties.DIGEST_NONE)
              .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
              .setSignaturePaddings(
                  KeyProperties.SIGNATURE_PADDING_RSA_PKCS1,
                  KeyProperties.SIGNATURE_PADDING_RSA_PSS)
              .setCertificateSubject(new X500Principal("CN=SpotSkip"))
              .build());
      gen.generateKeyPair();
    }
    key = (PrivateKey) store.getKey(ALIAS, null);
    cert = store.getCertificate(ALIAS);
    if (key == null || cert == null) throw new KeyStoreException("Pair first");
  }

  protected PrivateKey getPrivateKey() {
    return key;
  }

  protected Certificate getCertificate() {
    return cert;
  }

  protected String getDeviceName() {
    return "SpotSkip@Android";
  }

  private int port(Context c, String type) throws Exception {
    ArrayBlockingQueue<Integer> result = new ArrayBlockingQueue<>(1);
    AdbMdns search =
        new AdbMdns(
            c,
            type,
            (ip, p) -> {
              if (p > 1023 && p < 65536) result.offer(p);
            });
    try {
      search.start();
      Integer found = result.poll(8, TimeUnit.SECONDS);
      if (found == null) throw new TimeoutException();
      return found;
    } finally {
      search.stop();
    }
  }

  void authorize(Context c, String code) throws Exception {
    int p = port(c, AdbMdns.SERVICE_TYPE_TLS_PAIRING);
    if (!pair(HOST, p, code)) throw new GeneralSecurityException();
  }

  void startHelper(Context c) throws Exception {
    int p = port(c, AdbMdns.SERVICE_TYPE_TLS_CONNECT);
    if (!connect(HOST, p)) throw new java.io.IOException();
    String path = c.getApplicationInfo().sourceDir;
    if (!path.matches("/data/app/[a-zA-Z0-9_=~./+\\-]+/base\\.apk"))
      throw new IllegalStateException();
    if (!Recovery.enabled(c) || Core.send(1) == 1) return;
    String cmd =
        "CLASSPATH="
            + path
            + " nohup app_process /system/bin --nice-name=spotskip_usb local.spotskip.Bridge "
            + android.os.Process.myUid()
            + " </dev/null >/data/local/tmp/spotskip-local-start.log 2>&1 &";
    try (AdbStream s = openStream("shell:" + cmd)) {
      for (int step = 0; step < 45; step++) {
        Thread.sleep(100);
        if (Core.send(1) == 1) return;
      }
      throw new IllegalStateException("No service");
    }
  }
}

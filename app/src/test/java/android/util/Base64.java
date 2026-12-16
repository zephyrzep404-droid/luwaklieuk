package android.util;

/**
 * Pengganti android.util.Base64 KHUSUS unit test JVM
 * (src/test): android.jar untuk unit test hanya stub yang
 * melempar "Stub!", padahal parser impor + kripto .lwk
 * memakai Base64. Kelas ini mendelegasikan ke
 * java.util.Base64 dengan semantik flag Android yang
 * dipakai kode utama (DEFAULT/NO_WRAP/NO_PADDING/URL_SAFE).
 * TIDAK masuk APK — source set test tidak dipaketkan.
 */
public final class Base64 {

    public static final int DEFAULT = 0;
    public static final int NO_PADDING = 1;
    public static final int NO_WRAP = 2;
    public static final int CRLF = 4;
    public static final int URL_SAFE = 8;
    public static final int NO_CLOSE = 16;

    private Base64() {
    }

    public static String encodeToString(byte[] input, int flags) {
        java.util.Base64.Encoder encoder = (flags & URL_SAFE) != 0
                ? java.util.Base64.getUrlEncoder()
                : java.util.Base64.getEncoder();
        if ((flags & NO_PADDING) != 0) {
            encoder = encoder.withoutPadding();
        }
        String encoded = encoder.encodeToString(input);
        if ((flags & NO_WRAP) == 0 && encoded.length() > 76) {
            // Android DEFAULT membungkus per 76 karakter.
            String lineSeparator = (flags & CRLF) != 0 ? "\r\n" : "\n";
            StringBuilder wrapped = new StringBuilder();
            for (int i = 0; i < encoded.length(); i += 76) {
                if (i > 0) {
                    wrapped.append(lineSeparator);
                }
                wrapped.append(encoded, i,
                        Math.min(i + 76, encoded.length()));
            }
            encoded = wrapped.toString();
        }
        return encoded;
    }

    public static byte[] encode(byte[] input, int flags) {
        return encodeToString(input, flags)
                .getBytes(java.nio.charset.StandardCharsets.US_ASCII);
    }

    public static byte[] decode(String str, int flags) {
        // Android toleran whitespace dan padding hilang,
        // alfabet standar maupun URL-safe.
        String normalized = str.replaceAll("\\s", "")
                .replace('-', '+').replace('_', '/');
        int remainder = normalized.length() % 4;
        if (remainder == 1) {
            throw new IllegalArgumentException("bad base-64");
        }
        if (remainder != 0) {
            normalized += "====".substring(0, 4 - remainder);
        }
        return java.util.Base64.getDecoder().decode(normalized);
    }

    public static byte[] decode(byte[] input, int flags) {
        return decode(new String(input,
                java.nio.charset.StandardCharsets.US_ASCII), flags);
    }
}

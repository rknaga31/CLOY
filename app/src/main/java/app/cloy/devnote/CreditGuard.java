package app.cloy.devnote;

import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.content.pm.SigningInfo;
import android.os.Build;
import android.view.Gravity;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;

import app.cloy.BuildConfig;
import app.cloy.R;

/**
 * Protects CLOY's attribution credit and release integrity cleanly offline.
 *
 * - Credit text is reconstructed at runtime from XOR-encoded bytes (no plain-text
 *   name in XML or DEX string pools).
 * - Verifies SHA-256 of the credit string AND (on release builds) verifies the APK's
 *   live signing certificate SHA-256 fingerprint so a modified & re-signed copy won't open.
 * - Owner can edit anytime using: python tools/update_credit.py "New Name"
 *   (see docs/CREDIT_LOCK_GUIDE.md).
 */
public final class CreditGuard {
    private static final byte[] K1 = {0x5A, 0x3C, 0x71, 0x2F, 0x69, 0x4D, 0x17};
    private static final byte[] K2 = {0x42, 0x19, 0x6E, 0x55, 0x37};
    private static final byte[] K3 = {0x2D, 0x7B, 0x11, 0x64, 0x3A, 0x5E};
    private static final byte[] K4 = {0x33, 0x65, 0x1F, 0x48, 0x72, 0x21};

    private static final byte[] NAME_ENC = {
            (byte) 0x08, (byte) 0x12, (byte) 0x51, (byte) 0x61, (byte) 0x08, (byte) 0x2A,
            (byte) 0x76, (byte) 0x7A, (byte) 0x7D, (byte) 0x13, (byte) 0x46, (byte) 0x1A,
            (byte) 0x25, (byte) 0x72, (byte) 0x33, (byte) 0x57
    };
    private static final byte[] NAME_SHA_ENC = {
            (byte) 0x6E, (byte) 0x5F, (byte) 0x40, (byte) 0x49, (byte) 0x58, (byte) 0x7B, (byte) 0x27, (byte) 0x63,
            (byte) 0x5A, (byte) 0x43, (byte) 0x1B, (byte) 0x0B, (byte) 0x75, (byte) 0x2F, (byte) 0x3B, (byte) 0x09,
            (byte) 0x17, (byte) 0x19, (byte) 0x58, (byte) 0x2C, (byte) 0x25, (byte) 0x63, (byte) 0x0E, (byte) 0x14,
            (byte) 0x16, (byte) 0x0A, (byte) 0x7F, (byte) 0x22, (byte) 0x63, (byte) 0x0F, (byte) 0x40, (byte) 0x49,
            (byte) 0x58, (byte) 0x29, (byte) 0x23, (byte) 0x3B, (byte) 0x5A, (byte) 0x17, (byte) 0x18, (byte) 0x0A,
            (byte) 0x75, (byte) 0x2E, (byte) 0x6E, (byte) 0x05, (byte) 0x42, (byte) 0x1E, (byte) 0x5A, (byte) 0x28,
            (byte) 0x21, (byte) 0x3C, (byte) 0x04, (byte) 0x48, (byte) 0x1E, (byte) 0x5D, (byte) 0x7E, (byte) 0x24,
            (byte) 0x3E, (byte) 0x59, (byte) 0x17, (byte) 0x4B, (byte) 0x59, (byte) 0x2C, (byte) 0x25, (byte) 0x3F
    };
    private static final byte[] EYEBROW_ENC = {
            (byte) 0x06, (byte) 0x5C, (byte) 0x3D, (byte) 0x1C, (byte) 0x70, (byte) 0x0C,
            (byte) 0x5C, (byte) 0x2A, (byte) 0x75, (byte) 0x75, (byte) 0x1B
    };
    private static final byte[] FOOTER_ENC = {
            (byte) 0x6E, (byte) 0x37, (byte) 0x5E, (byte) 0x3D, (byte) 0x1A, (byte) 0x28, (byte) 0x19, (byte) 0x55,
            (byte) 0x23, (byte) 0x44, (byte) 0xF8, (byte) 0xE9, (byte) 0x0D, (byte) 0x3F, (byte) 0x74, (byte) 0x17,
            (byte) 0x53, (byte) 0x39, (byte) 0x43, (byte) 0x1E, (byte) 0x75, (byte) 0x44, (byte) 0x58, (byte) 0x27,
            (byte) 0x0D, (byte) 0x29, (byte) 0x31, (byte) 0x2A, (byte) 0x7B, (byte) 0x19, (byte) 0x6C, (byte) 0x5B,
            (byte) 0x50, (byte) 0x26, (byte) 0x73, (byte) 0x0D, (byte) 0x65, (byte) 0x3E, (byte) 0x58, (byte) 0x2F
    };
    private static final byte[] CERT_ENC = {
            (byte) 0x0B, (byte) 0x55, (byte) 0x7A, (byte) 0x2A, (byte) 0x45, (byte) 0x40, (byte) 0x0A, (byte) 0x56,
            (byte) 0x2F, (byte) 0x2B, (byte) 0x16, (byte) 0x44, (byte) 0x01, (byte) 0x5D, (byte) 0x2D, (byte) 0x2D,
            (byte) 0x43, (byte) 0x13, (byte) 0x57, (byte) 0x5D, (byte) 0x26, (byte) 0x2A, (byte) 0x47, (byte) 0x43,
            (byte) 0x04, (byte) 0x55, (byte) 0x28, (byte) 0x7B, (byte) 0x46, (byte) 0x47, (byte) 0x04, (byte) 0x04,
            (byte) 0x7D, (byte) 0x2C, (byte) 0x41, (byte) 0x11, (byte) 0x01, (byte) 0x5D, (byte) 0x2F, (byte) 0x2B,
            (byte) 0x43, (byte) 0x19, (byte) 0x01, (byte) 0x00, (byte) 0x2A, (byte) 0x7B, (byte) 0x4B, (byte) 0x47,
            (byte) 0x01, (byte) 0x52, (byte) 0x2B, (byte) 0x2C, (byte) 0x4A, (byte) 0x19, (byte) 0x03, (byte) 0x51,
            (byte) 0x27, (byte) 0x7F, (byte) 0x44, (byte) 0x11, (byte) 0x05, (byte) 0x56, (byte) 0x2C, (byte) 0x7F
    };

    private CreditGuard() {}

    public static String name() {
        return decode(NAME_ENC, K1);
    }

    public static String eyebrow() {
        return decode(EYEBROW_ENC, K2);
    }

    public static String footer() {
        String raw = decode(FOOTER_ENC, K3);
        return raw.replaceFirst("v\\d+(?:\\.\\d+)+", "v" + BuildConfig.VERSION_NAME);
    }

    /** Returns true if credit & release APK signature are genuine; otherwise blocks launch. */
    public static boolean verifyOrBlock(Activity activity) {
        if (verifyIntegrity(activity)) return true;

        TextView msg = new TextView(activity);
        msg.setText("This copy of CLOY was modified and can't open.\nPlease download the official release from GitHub.");
        msg.setGravity(Gravity.CENTER);
        int p = Math.round(20 * activity.getResources().getDisplayMetrics().density);
        msg.setPadding(p, p, p, p / 2);

        new AlertDialog.Builder(activity, R.style.Theme_CLOY_Dialog)
                .setTitle("Official copy required")
                .setView(msg)
                .setCancelable(false)
                .setPositiveButton("Close", (d, w) -> {
                    activity.finishAffinity();
                })
                .show();
        return false;
    }

    private static boolean verifyIntegrity(Context ctx) {
        try {
            String decodedName = name();
            String expectedNameHash = decode(NAME_SHA_ENC, K1);
            if (!sha256Hex(decodedName.getBytes(StandardCharsets.UTF_8)).equalsIgnoreCase(expectedNameHash)) {
                return false;
            }
            // During local debug development, skip signing-certificate check.
            if (BuildConfig.DEBUG) return true;

            String expectedCert = decode(CERT_ENC, K4);
            if (expectedCert.isEmpty()) return true;

            return matchesSigningCert(ctx, expectedCert);
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean matchesSigningCert(Context ctx, String expectedHex) throws Exception {
        PackageManager pm = ctx.getPackageManager();
        String pkg = ctx.getPackageName();
        Signature[] sigs;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageInfo pi = pm.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES);
            SigningInfo info = pi.signingInfo;
            if (info == null) return false;
            sigs = info.hasMultipleSigners() ? info.getApkContentsSigners() : info.getSigningCertificateHistory();
        } else {
            @SuppressWarnings("deprecation")
            PackageInfo pi = pm.getPackageInfo(pkg, PackageManager.GET_SIGNATURES);
            sigs = pi.signatures;
        }
        if (sigs == null || sigs.length == 0) return false;
        for (Signature s : sigs) {
            String actual = sha256Hex(s.toByteArray());
            if (actual.equalsIgnoreCase(expectedHex)) return true;
        }
        return false;
    }

    private static String decode(byte[] enc, byte[] key) {
        byte[] out = new byte[enc.length];
        for (int i = 0; i < enc.length; i++) {
            out[i] = (byte) (enc[i] ^ key[i % key.length]);
        }
        return new String(out, StandardCharsets.UTF_8);
    }

    private static String sha256Hex(byte[] data) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        byte[] digest = md.digest(data);
        StringBuilder sb = new StringBuilder(digest.length * 2);
        for (byte b : digest) {
            sb.append(String.format(Locale.US, "%02x", b));
        }
        return sb.toString();
    }
}

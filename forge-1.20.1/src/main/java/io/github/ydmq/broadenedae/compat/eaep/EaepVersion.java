package io.github.ydmq.broadenedae.compat.eaep;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Version checks for the optional ExtendedAE+ integration.
 *
 * <p>EAEP moved the pattern-upload entry points more than once. The mixin plugin
 * selects the matching implementation before classes are applied, so this parser
 * must stay independent of any EAEP class.</p>
 */
public final class EaepVersion {
    // Some 1.21.1 builds publish versions such as "1.21.1-1.5.2-fix".
    private static final Pattern LOADER_VERSION_PREFIX =
            Pattern.compile("^1\\.(?:20|21|26)\\.\\d+(?:\\.\\d+)?-");
    private static final Pattern VERSION = Pattern.compile("(\\d+)(?:\\.(\\d+))?(?:\\.(\\d+))?");

    private EaepVersion() {
    }

    /**
     * EAEP 1.6.4 changed the provider upload result from {@code boolean} to
     * {@code ProviderUploadUtil.UploadOutcome}.
     */
    public static boolean usesUploadOutcome(String rawVersion) {
        return isAtLeast(rawVersion, 1, 6, 4);
    }

    /**
     * EAEP 1.5.5 added the matrix/slot arguments to
     * {@code MatrixUploadUtil.completeUploadSuccess}.
     */
    public static boolean usesSixArgumentMatrixCompletion(String rawVersion) {
        return isAtLeast(rawVersion, 1, 5, 5);
    }

    static boolean isAtLeast(String rawVersion, int major, int minor, int patch) {
        int[] parsed = parse(rawVersion);
        if (parsed[0] != major) {
            return parsed[0] > major;
        }
        if (parsed[1] != minor) {
            return parsed[1] > minor;
        }
        return parsed[2] >= patch;
    }

    static int[] parse(String rawVersion) {
        if (rawVersion == null || rawVersion.isBlank()) {
            return new int[]{0, 0, 0};
        }

        String normalized = LOADER_VERSION_PREFIX.matcher(rawVersion.trim()).replaceFirst("");
        Matcher matcher = VERSION.matcher(normalized);
        if (!matcher.find()) {
            return new int[]{0, 0, 0};
        }

        int major = Integer.parseInt(matcher.group(1));
        int minor = matcher.group(2) == null ? 0 : Integer.parseInt(matcher.group(2));
        int patch = matcher.group(3) == null ? 0 : Integer.parseInt(matcher.group(3));
        return new int[]{major, minor, patch};
    }
}

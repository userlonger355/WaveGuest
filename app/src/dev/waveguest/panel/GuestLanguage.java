// SPDX-License-Identifier: GPL-3.0-or-later
package dev.waveguest.panel;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;

/** Applied before guest launch. Keep the user's own preferences and the original
 * fwprep framebuffer setting when switching the per-device language override. */
final class GuestLanguage {
    private GuestLanguage() {}

    private static final String KEY = "CAEnableDeepFramebuffer";
    private static final String MARK = "<!-- WaveGuest locale -->";
    private static final String HEADER = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
            + "<plist version=\"1.0\">\n" + MARK + "\n<dict>\n";

    private static String values(String tag) {
        final String lang, locale;
        switch (tag) {
            case "ru": lang = "ru-RU"; locale = "ru_RU"; break;
            case "en": lang = "en-US"; locale = "en_US"; break;
            case "zh": lang = "zh-Hans-CN"; locale = "zh_CN"; break;
            default: return "";
        }
        return "<key>AppleLanguages</key><array><string>" + lang + "</string>"
                + (tag.equals("en") ? "" : "<string>en-US</string>") + "</array>\n"
                + "<key>AppleLocale</key><string>" + locale + "</string>\n";
    }

    private static void write(Path path, byte[] bytes) throws IOException {
        Files.createDirectories(path.getParent());
        Path temp = Files.createTempFile(path.getParent(), "waveguest-", ".tmp");
        try {
            Files.write(temp, bytes);
            if (!temp.toFile().setReadable(true, false)) throw new IOException("Cannot set preference permissions");
            Files.move(temp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    static void apply(File root, String tag, boolean firstBoot) throws IOException {
        Path var = root.toPath().resolve("private/var");
        Path managed = var.resolve("Managed Preferences/mobile/.GlobalPreferences.plist");
        Path original = managed.resolveSibling(".waveguest-original");
        String language = values(tag);
        byte[] current = Files.exists(managed, LinkOption.NOFOLLOW_LINKS) ? Files.readAllBytes(managed) : new byte[0];
        String content = new String(current, StandardCharsets.ISO_8859_1);
        boolean ours = content.contains(MARK);
        boolean saved = Files.isRegularFile(original, LinkOption.NOFOLLOW_LINKS);
        if (!ours && language.isEmpty() && content.contains(KEY)) return;
        if (ours && saved && language.isEmpty()) {
            write(managed, Files.readAllBytes(original));
            Files.deleteIfExists(original);
            return;
        }
        // Only replace the single-key framebuffer plist shipped by fwprep or the
        // earlier panel. Leave unrelated managed preferences alone.
        if (!ours && current.length != 0) {
            boolean stock = content.contains(KEY) && (content.startsWith("bplist00")
                    ? current.length >= 40 && java.nio.ByteBuffer.wrap(current).getLong(current.length - 24) == 3
                    : content.contains("<key>") && content.indexOf("<key>") == content.lastIndexOf("<key>"));
            if (!stock) throw new IOException("Unexpected managed preferences");
            write(original, current);
        }
        byte[] updated = (HEADER + "<key>" + KEY + "</key><false/>\n" + language
                + "</dict></plist>\n").getBytes(StandardCharsets.UTF_8);
        if (!Arrays.equals(current, updated)) write(managed, updated);

        // A newly prepared data volume has no mobile preferences yet. Seed the
        // normal domain once for clients that read it directly. Never replace
        // the user's own file on an existing installation.
        Path mobile = var.resolve("mobile/Library/Preferences/.GlobalPreferences.plist");
        if (firstBoot && !language.isEmpty() && Files.notExists(mobile, LinkOption.NOFOLLOW_LINKS))
            write(mobile, (HEADER + language + "</dict></plist>\n").getBytes(StandardCharsets.UTF_8));
    }
}

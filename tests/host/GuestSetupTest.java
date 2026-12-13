// SPDX-License-Identifier: GPL-3.0-or-later
package dev.waveguest.panel;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;
import javax.xml.parsers.DocumentBuilderFactory;

public final class GuestSetupTest {
    private static void check(boolean ok) {
        if (!ok) throw new AssertionError();
    }

    private static void language(Path root) throws Exception {
        Path managed = root.resolve("private/var/Managed Preferences/mobile/.GlobalPreferences.plist");
        Path user = root.resolve("private/var/mobile/Library/Preferences/.GlobalPreferences.plist");
        Files.createDirectories(managed.getParent());
        byte[] stock = "<plist><dict><key>CAEnableDeepFramebuffer</key><false/></dict></plist>".getBytes(StandardCharsets.UTF_8);
        Files.write(managed, stock);
        GuestLanguage.apply(root.toFile(), "ru", true);
        byte[] saved = Files.readAllBytes(user);
        String text = DocumentBuilderFactory.newInstance().newDocumentBuilder()
                .parse(managed.toFile()).getDocumentElement().getTextContent();
        check(text.contains("CAEnableDeepFramebuffer") && text.contains("ru-RU") && text.contains("ru_RU"));
        check(new String(saved, StandardCharsets.UTF_8).contains("AppleLanguages"));
        GuestLanguage.apply(root.toFile(), "en", false);
        check(new String(Files.readAllBytes(managed), StandardCharsets.UTF_8).contains("en_US"));
        GuestLanguage.apply(root.toFile(), "", false);
        check(Arrays.equals(stock, Files.readAllBytes(managed)));
        check(Arrays.equals(saved, Files.readAllBytes(user)));
        Files.write(user, new byte[]{1, 2, 3});
        GuestLanguage.apply(root.toFile(), "ru", true);
        check(Arrays.equals(new byte[]{1, 2, 3}, Files.readAllBytes(user)));
        System.out.println("OK: Russian guest locale, English, restore and keep existing preferences");
    }

    private static byte[] archive(String... names) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            for (String name : names) {
                zip.putNextEntry(new ZipEntry(name));
                zip.write(new byte[4096]);
                zip.closeEntry();
            }
        }
        return bytes.toByteArray();
    }

    private static int stage(Path home, byte[] input, long free) throws IOException {
        File dir = Files.createTempDirectory(home, "stage").toFile();
        InstallJobs.Job job = new InstallJobs.Job(InstallJobs.newId(), "Тест.ipa");
        IpaSpace space = new IpaSpace(() -> free);
        space.check(0);
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(input))) {
            int result = IpaArchive.extract(dir, new InstallJobs(home.toFile()), job, zip, space);
            if (result == 0) {
                check(new File(dir, "Payload/App.app/Info.plist").length() == 4096);
                check(new File(dir, "Payload/App.app/App").length() == 4096 && job.bytes == 8192);
                check(!new File(dir, "metadata").exists());
            }
            return result;
        }
    }

    public static void main(String[] args) throws Exception {
        Path home = Files.createTempDirectory("guest-setup");
        try {
            language(home.resolve("root"));
            byte[] valid = archive("metadata", "Payload/App.app/Info.plist", "Payload/App.app/App");
            check(stage(home, valid, Long.MAX_VALUE) == 0);
            check(stage(home, new byte[]{1, 2, 3}, Long.MAX_VALUE) == -1);
            check(stage(home, archive("metadata"), Long.MAX_VALUE) == 1);
            try {
                stage(home, valid, IpaSpace.RESERVE + 512);
                throw new AssertionError("Low space ignored");
            } catch (IpaSpace.Full expected) { }
            try {
                stage(home, archive("Payload/../../outside"), Long.MAX_VALUE);
                throw new AssertionError("Invalid path accepted");
            } catch (IOException expected) {
                check(Files.notExists(home.resolve("outside")));
            }
            System.out.println("OK: IPA unpack, invalid input, no Payload, low space, path bounds");
        } finally {
            InstallJobs.deletePart(home.toFile());
        }
    }
}

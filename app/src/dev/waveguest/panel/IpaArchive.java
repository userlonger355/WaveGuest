// SPDX-License-Identifier: GPL-3.0-or-later
package dev.waveguest.panel;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Stage only Payload/ before the guest daemon validates and registers the app. */
final class IpaArchive {
    private IpaArchive() {}

    static int extract(File to, InstallJobs store, InstallJobs.Job job,
                       ZipInputStream zip, IpaSpace space) throws IOException {
        boolean any = false, payload = false;
        long last = System.nanoTime() / 1_000_000L;
        byte[] buf = new byte[1 << 16];
        for (ZipEntry e; (e = zip.getNextEntry()) != null; ) {
            any = true;
            File f = InstallJobs.payloadFile(to, e.getName());
            if (f == null) continue;
            payload = true;
            space.entry();
            if (e.isDirectory()) {
                f.mkdirs();
                continue;
            }
            f.getParentFile().mkdirs();
            try (OutputStream out = new FileOutputStream(f)) {
                for (int n; (n = zip.read(buf)) > 0; ) {
                    space.beforeWrite(n);
                    out.write(buf, 0, n);
                    job.bytes += n;
                    long now = System.nanoTime() / 1_000_000L;
                    if (now - last >= 350) {
                        store.save(job, "unpacking", "");
                        last = now;
                    }
                }
            }
        }
        space.check(0);
        return !any ? -1 : payload ? 0 : 1;
    }
}

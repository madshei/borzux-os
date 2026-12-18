// SPDX-License-Identifier: MIT
package dev.borzux.h3probe;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.FileAlreadyExistsException;
import java.util.Set;

/** Development-only private namespace. No legacy storage access or disk attachment. */
final class StorageNamespace {
    private static final Set<String> DISTROS=Set.of("debian","alpine","kali","ubuntu","archlinux","fedora","void");
    private static Path directory(Path parent,String name) throws IOException {
        Path p=parent.resolve(name);
        try { Files.createDirectory(p); } catch (FileAlreadyExistsException expected) {}
        if (!Files.isDirectory(p,LinkOption.NOFOLLOW_LINKS) || Files.isSymbolicLink(p))
            throw new IOException("Invalid storage directory");
        return p;
    }
    static Path open(Path privateRoot,String distro) throws IOException {
        if (!DISTROS.contains(distro)) throw new IOException("Unknown distro");
        Path root=privateRoot.toRealPath();
        if (!Files.isDirectory(root,LinkOption.NOFOLLOW_LINKS)) throw new IOException("Invalid private root");
        return directory(directory(root,"h3-storage-v1"),distro);
    }
    static java.nio.channels.FileChannel lockChannel(Path namespace) throws IOException {
        Path p=namespace.resolve("guest.lock");
        return java.nio.channels.FileChannel.open(p,java.nio.file.StandardOpenOption.CREATE,
            java.nio.file.StandardOpenOption.WRITE,LinkOption.NOFOLLOW_LINKS);
    }
    private StorageNamespace() {}
}

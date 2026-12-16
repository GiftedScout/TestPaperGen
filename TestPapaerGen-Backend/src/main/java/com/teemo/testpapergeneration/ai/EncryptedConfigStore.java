package com.teemo.testpapergeneration.ai;

import com.alibaba.fastjson.JSONObject;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.nio.file.attribute.*;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.*;

/** AES-GCM envelope; no plaintext configuration or audit file is ever written. */
public class EncryptedConfigStore {
    private final Path directory;
    private final String externalKey;
    public EncryptedConfigStore(Path directory, String externalKey) {
        this.directory = directory.toAbsolutePath().normalize(); this.externalKey = externalKey;
    }
    public Path file() { return directory.resolve("ai-settings.enc"); }
    private void checkLocation() throws Exception {
        Path parent = directory;
        while (parent != null) {
            if (Files.isSymbolicLink(parent)) throw new Exception("symlink");
            if (Files.exists(parent.resolve(".git"))) throw new Exception("repository");
            parent = parent.getParent();
        }
    }
    public static void restrict(Path path, boolean folder) throws Exception {
        PosixFileAttributeView posix = Files.getFileAttributeView(path, PosixFileAttributeView.class);
        if (posix != null) posix.setPermissions(PosixFilePermissions.fromString(folder ? "rwx------" : "rw-------"));
        AclFileAttributeView acl = Files.getFileAttributeView(path, AclFileAttributeView.class);
        if (acl != null) {
            AclEntry entry = AclEntry.newBuilder().setType(AclEntryType.ALLOW).setPrincipal(Files.getOwner(path))
                    .setPermissions(EnumSet.allOf(AclEntryPermission.class)).build();
            acl.setAcl(Collections.singletonList(entry));
        }
    }
    private byte[] key(boolean create) throws Exception {
        if (externalKey != null && !externalKey.trim().isEmpty()) {
            byte[] decoded = Base64.getDecoder().decode(externalKey.trim());
            if (decoded.length != 32) throw new Exception("key length");
            return decoded;
        }
        Path path = directory.resolve("master.key");
        if (!Files.exists(path)) {
            if (!create) throw new Exception("missing key");
            byte[] bytes = new byte[32]; new SecureRandom().nextBytes(bytes);
            atomic(path, bytes);
        }
        if (Files.isSymbolicLink(path)) throw new Exception("symlink");
        byte[] bytes = Files.readAllBytes(path);
        if (bytes.length != 32) throw new Exception("key length");
        return bytes;
    }
    public JSONObject read() throws Exception {
        checkLocation();
        if (!Files.exists(file())) return null;
        if (Files.isSymbolicLink(file()) || Files.size(file()) > 4 * 1024 * 1024) throw new Exception("invalid file");
        ByteBuffer input = ByteBuffer.wrap(Files.readAllBytes(file()));
        if (input.getInt() != 0x54504731) throw new Exception("invalid version");
        byte[] iv = new byte[12]; input.get(iv);
        byte[] encrypted = new byte[input.remaining()]; input.get(encrypted);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key(false), "AES"), new GCMParameterSpec(128, iv));
        return JSONObject.parseObject(new String(cipher.doFinal(encrypted), StandardCharsets.UTF_8));
    }
    public void save(JSONObject document) throws Exception {
        checkLocation(); Files.createDirectories(directory); restrict(directory, true);
        byte[] iv = new byte[12]; new SecureRandom().nextBytes(iv);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key(true), "AES"), new GCMParameterSpec(128, iv));
        byte[] encrypted = cipher.doFinal(document.toJSONString().getBytes(StandardCharsets.UTF_8));
        atomic(file(), ByteBuffer.allocate(16 + encrypted.length).putInt(0x54504731).put(iv).put(encrypted).array());
    }
    private void atomic(Path target, byte[] bytes) throws Exception {
        Path temp = Files.createTempFile(directory, ".pending-", ".enc");
        try {
            restrict(temp, false);
            try (FileChannel output = FileChannel.open(temp, StandardOpenOption.WRITE)) {
                ByteBuffer buffer = ByteBuffer.wrap(bytes);
                while (buffer.hasRemaining()) output.write(buffer);
                output.force(true);
            }
            Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally { Files.deleteIfExists(temp); }
    }
    public void quarantine() throws Exception {
        checkLocation();
        if (Files.exists(file())) Files.move(file(), directory.resolve("ai-settings.broken-" + UUID.randomUUID() + ".enc"));
    }
}

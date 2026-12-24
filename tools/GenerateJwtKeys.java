import java.nio.file.*;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.KeyPairGenerator;
import java.util.Base64;

// Run locally with Java 17+. Never commit or distribute the private key.
public class GenerateJwtKeys {
    public static void main(String[] args) throws Exception {
        Path dir = Path.of("keys");
        boolean posix = FileSystems.getDefault().supportedFileAttributeViews().contains("posix");
        if (!Files.exists(dir)) {
            if (posix) Files.createDirectory(dir, PosixFilePermissions.asFileAttribute(
                PosixFilePermissions.fromString("rwx------")));
            else Files.createDirectory(dir);
        }
        Path privateKey = dir.resolve("jwt-private.b64");
        Path publicKey = dir.resolve("jwt-public.b64");
        if (Files.exists(privateKey) || Files.exists(publicKey)) {
            throw new IllegalStateException("Key files already exist. Refusing to overwrite them.");
        }
        var generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(3072);
        var pair = generator.generateKeyPair();
        if (posix) {
            Files.createFile(privateKey, PosixFilePermissions.asFileAttribute(
                PosixFilePermissions.fromString("rw-------")));
            Files.writeString(privateKey, Base64.getEncoder().encodeToString(pair.getPrivate().getEncoded()));
        } else {
            Files.writeString(privateKey, Base64.getEncoder().encodeToString(pair.getPrivate().getEncoded()),
                StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
        }
        Files.writeString(publicKey, Base64.getEncoder().encodeToString(pair.getPublic().getEncoded()),
            StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
        System.out.println("Created keys/jwt-public.b64 and keys/jwt-private.b64; keep the private file confidential.");
    }
}

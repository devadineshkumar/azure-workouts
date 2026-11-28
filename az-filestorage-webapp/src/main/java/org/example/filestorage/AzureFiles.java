package org.example.filestorage;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.azure.identity.ManagedIdentityCredentialBuilder;
import com.azure.storage.file.share.ShareClient;
import com.azure.storage.file.share.ShareClientBuilder;
import com.azure.storage.file.share.ShareDirectoryClient;
import com.azure.storage.file.share.ShareFileClient;
import com.azure.storage.file.share.models.ShareFileItem;
import com.azure.storage.file.share.models.ShareFileUploadRangeOptions;
import com.azure.storage.file.share.models.ShareTokenIntent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
class AzureFiles {
    private static final Logger log = LoggerFactory.getLogger(AzureFiles.class);
    private static final int CHUNK_SIZE = 4 * 1024 * 1024;
    private final String account;
    private final String shareName;
    private final String identityClientId;

    AzureFiles(@Value("${app.storage.account}") String account,
               @Value("${app.storage.share}") String shareName,
               @Value("${app.storage.managed-identity-client-id}") String identityClientId) {
        this.account = account;
        this.shareName = shareName;
        this.identityClientId = identityClientId;
    }

    ShareClient share() {
        if (!account.matches("[a-z0-9]{3,24}") || !shareName.matches("[a-z0-9](?:[a-z0-9-]{1,61}[a-z0-9])")) {
            throw new IllegalStateException("Set valid AZURE_STORAGE_ACCOUNT and AZURE_STORAGE_SHARE values");
        }
        ManagedIdentityCredentialBuilder identity = new ManagedIdentityCredentialBuilder();
        if (!identityClientId.isBlank()) {
            identity.clientId(identityClientId);
        }
        return new ShareClientBuilder()
                .endpoint("https://" + account + ".file.core.windows.net")
                .shareName(shareName)
                .credential(identity.build())
                .shareTokenIntent(ShareTokenIntent.BACKUP)
                .buildClient();
    }

    String account() { return account; }
    String shareName() { return shareName; }

    static String validPath(String path) {
        if (path == null || path.isEmpty()) return "";
        for (String segment : path.split("/", -1)) {
            if (segment.isBlank() || segment.equals(".") || segment.equals("..")
                    || segment.indexOf('\\') >= 0 || segment.chars().anyMatch(Character::isISOControl)) {
                throw new IllegalArgumentException("Invalid file path");
            }
        }
        return path;
    }

    ShareDirectoryClient directory(String path) {
        String safe = validPath(path);
        return safe.isEmpty() ? share().getRootDirectoryClient() : share().getDirectoryClient(safe);
    }

    List<ShareFileItem> list(String path, String query) {
        List<ShareFileItem> result = new ArrayList<>();
        String search = query == null ? "" : query.toLowerCase(java.util.Locale.ROOT);
        for (ShareFileItem item : directory(path).listFilesAndDirectories()) {
            if (item.getName().toLowerCase(java.util.Locale.ROOT).contains(search)) result.add(item);
        }
        return result;
    }

    ShareFileClient file(String path, String name) {
        validName(name);
        return directory(path).getFileClient(name);
    }

    private static void validName(String name) {
        if (name == null || name.isBlank() || name.contains("/") || name.contains("\\")
                || name.equals(".") || name.equals("..") || name.chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("Invalid filename");
        }
    }

    void upload(String path, MultipartFile upload) throws IOException {
        String name = upload.getOriginalFilename();
        validName(name);
        ShareFileClient target = file(path, UUID.randomUUID() + "-" + name);
        target.create(upload.getSize());
        try (InputStream input = upload.getInputStream()) {
            long offset = 0;
            while (offset < upload.getSize()) {
                byte[] chunk = input.readNBytes((int) Math.min(CHUNK_SIZE, upload.getSize() - offset));
                if (chunk.length == 0) throw new IOException("Upload ended unexpectedly");
                target.uploadRangeWithResponse(new ShareFileUploadRangeOptions(new ByteArrayInputStream(chunk), chunk.length)
                        .setOffset(offset), null, null);
                offset += chunk.length;
            }
        } catch (IOException | RuntimeException e) {
            try {
                target.delete();
            } catch (RuntimeException cleanupFailure) {
                log.error("Failed to remove incomplete upload {}", target.getFileUrl(), cleanupFailure);
            }
            throw e;
        }
    }
}

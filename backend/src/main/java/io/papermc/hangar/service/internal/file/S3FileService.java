package io.papermc.hangar.service.internal.file;

import io.awspring.cloud.s3.ObjectMetadata;
import io.awspring.cloud.s3.S3Resource;
import io.awspring.cloud.s3.S3Template;
import io.papermc.hangar.config.hangar.StorageConfig;
import io.papermc.hangar.model.common.Platform;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.checkerframework.checker.nullness.qual.Nullable;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.S3Object;

@Service
@ConditionalOnProperty(value = "hangar.storage.type", havingValue = "object")
public class S3FileService implements FileService {

    private static final String URL_FORMAT = "%s/plugins/%s/%s/versions/%s/%s/%s";
    private final StorageConfig config;
    private final ResourceLoader resourceLoader;
    private final S3Template s3Template;
    private final S3Client s3Client;

    public S3FileService(final StorageConfig config, final ResourceLoader resourceLoader, final S3Template s3Template, final S3Client s3Client) {
        this.config = config;
        this.resourceLoader = resourceLoader;
        this.s3Template = s3Template;
        this.s3Client = s3Client;
    }

    @Override
    public Resource getResource(final String path) {
        return this.resourceLoader.getResource(path);
    }

    @Override
    public boolean exists(final String path) {
        return this.getResource(path).exists();
    }

    @Override
    public void deleteDirectory(final String path) {
        final String sourceDirectory = this.directoryPrefix(path);
        for (final S3Object object : this.s3Client.listObjectsV2Paginator(builder -> builder.bucket(this.config.bucket()).prefix(sourceDirectory)).contents()) {
            this.s3Client.deleteObject(builder -> builder.bucket(this.config.bucket()).key(object.key()));
        }
    }

    @Override
    public boolean delete(final String path) {
        this.s3Template.deleteObject(path);
        return true;
    }

    @Override
    public byte[] bytes(final String path) throws IOException {
        return this.getResource(path).getInputStream().readAllBytes();
    }

    @Override
    public void write(final InputStream inputStream, final String path, final @Nullable String contentType) throws IOException {
        final S3Resource resource = (S3Resource) this.getResource(path);
        resource.setObjectMetadata(ObjectMetadata.builder().contentType(contentType).build());
        try (final OutputStream outputStream = resource.getOutputStream()) {
            outputStream.write(inputStream.readAllBytes());
        }
    }

    @Override
    public void write(final MultipartFile file, final byte[] fileBytes, final String path, @Nullable final String contentType) throws IOException {
        final S3Resource resource = (S3Resource) this.getResource(path);
        resource.setObjectMetadata(ObjectMetadata.builder().contentType(contentType).build());
        try (final OutputStream outputStream = resource.getOutputStream()) {
            outputStream.write(fileBytes);
        }
    }

    @Override
    public void moveFile(final String oldPath, final String newPath) throws IOException {
        if (!oldPath.startsWith(this.getRoot()) && newPath.startsWith(this.getRoot())) {
            // upload from file to s3
            try (final InputStream in = Files.newInputStream(Path.of(oldPath))) {
                this.write(in, newPath, null);
            }
        } else if (oldPath.startsWith(this.getRoot()) && newPath.startsWith(this.getRoot())) {
            // "rename" in s3
            this.s3Client.copyObject((builder -> builder
                .sourceBucket(this.config.bucket()).sourceKey(oldPath.replace(this.getRoot(), ""))
                .destinationBucket(this.config.bucket()).destinationKey(newPath.replace(this.getRoot(), ""))
            ));
            this.s3Template.deleteObject(oldPath);
        } else {
            throw new UnsupportedOperationException("cant move " + oldPath + " to " + newPath);
        }
    }

    @Override
    public void move(final String oldPath, final String newPath) throws IOException {
        if (!oldPath.startsWith(this.getRoot()) && newPath.startsWith(this.getRoot())) {
            // upload from file to s3
            try (final InputStream in = Files.newInputStream(Path.of(oldPath))) {
                this.write(in, newPath, null);
            }
        } else if (oldPath.startsWith(this.getRoot()) && newPath.startsWith(this.getRoot())) {
            // There is no renaming and there are no directories, so we have to copy and delete individual objects
            final String sourceDirectory = this.directoryPrefix(oldPath);
            final String destinationDirectory = this.directoryPrefix(newPath);
            for (final S3Object object : this.s3Client.listObjectsV2Paginator(builder -> builder.bucket(this.config.bucket()).prefix(sourceDirectory)).contents()) {
                final String key = object.key();
                this.s3Client.copyObject(builder -> builder
                        .sourceBucket(this.config.bucket())
                        .sourceKey(key)
                        .destinationBucket(this.config.bucket())
                        .destinationKey(destinationDirectory + key.substring(sourceDirectory.length()))
                );
                this.s3Template.deleteObject(this.config.bucket(), key);
            }
        } else {
            throw new UnsupportedOperationException("cant move " + oldPath + " to " + newPath);
        }
    }

    @Override
    public void link(final String existingPath, final String newPath) throws IOException {
        throw new UnsupportedOperationException("cant link " + existingPath + " to " + newPath);
    }

    @Override
    public String resolve(final String path, final String fileName) {
        if (path.endsWith("/")) {
            return path + fileName;
        } else {
            return path + "/" + fileName;
        }
    }

    private String directoryPrefix(final String path) {
        final String root = this.getRoot();
        final String key = path.startsWith(root) ? path.substring(root.length()) : path;
        return key.isEmpty() || key.endsWith("/") ? key : key + "/";
    }

    @Override
    public String getRoot() {
        return "s3://" + this.config.bucket() + "/";
    }

    @Override
    public String getVersionDownloadUrl(final String user, final String project, final String version, final Platform platform, final String fileName) {
        final String encodedVersion = URLEncoder.encode(version, StandardCharsets.UTF_8).replace("+", "%20");
        final String encodedFileName = URLEncoder.encode(fileName, StandardCharsets.UTF_8).replace("+", "%20");
        final String endpoint = this.config.cdnIncludeBucket() ? this.config.cdnEndpoint() + "/" + this.config.bucket() : this.config.cdnEndpoint();
        return URL_FORMAT.formatted(endpoint, user, project, encodedVersion, platform.name(), encodedFileName);
    }

    @Override
    public String getAvatarUrlPrefix() {
        return this.config.cdnEndpoint() + (this.config.cdnIncludeBucket() ? "/" + this.config.bucket() : "") + "/avatars";
    }
}

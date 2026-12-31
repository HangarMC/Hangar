package io.papermc.hangar.service.internal.file;

import io.awspring.cloud.s3.S3Template;
import io.papermc.hangar.config.hangar.StorageConfig;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.io.ResourceLoader;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.CopyObjectRequest;
import software.amazon.awssdk.services.s3.model.CopyObjectResponse;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.DeleteObjectResponse;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Response;
import software.amazon.awssdk.services.s3.model.S3Object;
import software.amazon.awssdk.services.s3.paginators.ListObjectsV2Iterable;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class S3FileServiceTest {

    private static final String BUCKET = "bucket";
    private static final String ROOT = "s3://bucket/";
    private final Map<String, String> objects = new HashMap<>();
    private final S3Client client = mock(S3Client.class);
    private final S3Template template = mock(S3Template.class);
    private final S3FileService service;

    S3FileServiceTest() {
        final StorageConfig config = mock(StorageConfig.class);
        when(config.bucket()).thenReturn(BUCKET);
        this.service = new S3FileService(config, mock(ResourceLoader.class), this.template, this.client);

        when(this.client.listObjectsV2Paginator(any(Consumer.class))).thenAnswer(invocation -> {
            final Consumer<ListObjectsV2Request.Builder> consumer = invocation.getArgument(0);
            final ListObjectsV2Request.Builder builder = ListObjectsV2Request.builder();
            consumer.accept(builder);
            return new ListObjectsV2Iterable(this.client, builder.build());
        });
        when(this.client.listObjectsV2(any(ListObjectsV2Request.class))).thenAnswer(invocation -> {
            final ListObjectsV2Request request = invocation.getArgument(0);
            assertEquals(BUCKET, request.bucket());
            return ListObjectsV2Response.builder().contents(this.objects.keySet().stream()
                .filter(key -> key.startsWith(request.prefix()))
                .map(key -> S3Object.builder().key(key).build())
                .toList()).build();
        });
        when(this.client.copyObject(any(Consumer.class))).thenAnswer(invocation -> {
            final Consumer<CopyObjectRequest.Builder> consumer = invocation.getArgument(0);
            final CopyObjectRequest.Builder builder = CopyObjectRequest.builder();
            consumer.accept(builder);
            final CopyObjectRequest request = builder.build();
            assertEquals(BUCKET, request.sourceBucket());
            assertEquals(BUCKET, request.destinationBucket());
            this.objects.put(request.destinationKey(), this.objects.get(request.sourceKey()));
            return CopyObjectResponse.builder().build();
        });
        when(this.client.deleteObject(any(Consumer.class))).thenAnswer(invocation -> {
            final Consumer<DeleteObjectRequest.Builder> consumer = invocation.getArgument(0);
            final DeleteObjectRequest.Builder builder = DeleteObjectRequest.builder();
            consumer.accept(builder);
            final DeleteObjectRequest request = builder.build();
            assertEquals(BUCKET, request.bucket());
            this.objects.remove(request.key());
            return DeleteObjectResponse.builder().build();
        });
        doAnswer(invocation -> {
            assertEquals(BUCKET, invocation.getArgument(0));
            this.objects.remove(invocation.getArgument(1));
            return null;
        }).when(this.template).deleteObject(any(String.class), any(String.class));
    }

    @ParameterizedTest
    @CsvSource({"'', ''", "'/', ''", "'', '/'", "'/', '/'"})
    void moveOnlyTouchesTheSourceDirectory(final String sourceSlash, final String destinationSlash) throws Exception {
        this.objects.put("plugins/alice/project/file.jar", "project");
        this.objects.put("plugins/alice/project/", "directory marker");
        this.objects.put("plugins/alice/project/plugins/alice/project/file.jar", "nested");
        this.objects.put("plugins/alice/project-other/file.jar", "other project");
        this.objects.put("plugins/alice/project", "directory-shaped object");
        this.objects.put("plugins/alice/renamed-other/file.jar", "existing destination");

        this.service.move(ROOT + "plugins/alice/project" + sourceSlash, ROOT + "plugins/alice/renamed" + destinationSlash);

        assertEquals(Map.of(
            "plugins/alice/renamed/file.jar", "project",
            "plugins/alice/renamed/", "directory marker",
            "plugins/alice/renamed/plugins/alice/project/file.jar", "nested",
            "plugins/alice/project-other/file.jar", "other project",
            "plugins/alice/project", "directory-shaped object",
            "plugins/alice/renamed-other/file.jar", "existing destination"
        ), this.objects);
    }

    @Test
    void moveUserDoesNotMoveAnotherUsersFiles() throws Exception {
        this.objects.put("plugins/alice/project/file.jar", "alice");
        this.objects.put("plugins/alice-other/project/file.jar", "other");
        this.objects.put("plugins/bob-other/project/file.jar", "existing destination");

        this.service.move(ROOT + "plugins/alice", ROOT + "plugins/bob");

        assertEquals(Map.of(
            "plugins/bob/project/file.jar", "alice",
            "plugins/alice-other/project/file.jar", "other",
            "plugins/bob-other/project/file.jar", "existing destination"
        ), this.objects);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "/"})
    void deleteOnlyTouchesTheRequestedDirectory(final String slash) {
        this.objects.put("tmp/alice/nested/file.jar", "alice");
        this.objects.put("tmp/alice/", "directory marker");
        this.objects.put("tmp/alice-other/file.jar", "other");
        this.objects.put("tmp/alice", "directory-shaped object");

        this.service.deleteDirectory(ROOT + "tmp/alice" + slash);

        assertEquals(Map.of("tmp/alice-other/file.jar", "other", "tmp/alice", "directory-shaped object"), this.objects);
    }

    @Test
    void deleteBucketRootStillIncludesAllObjects() {
        this.objects.put("file.jar", "root");
        this.objects.put("tmp/alice/file.jar", "nested");

        this.service.deleteDirectory(ROOT);

        assertEquals(Map.of(), this.objects);
    }
}

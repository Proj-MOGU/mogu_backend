package com.mogu.member.infrastructure;

import com.mogu.common.storage.StorageProperties;
import com.mogu.member.application.ProfileImageStorage;
import com.mogu.member.application.ProfileImageStorageException;
import com.mogu.member.domain.ProfileImageKey;
import com.mogu.member.domain.ProfileImageType;
import com.mogu.member.domain.ProfileImageUploadKey;
import java.net.URI;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.CopyObjectRequest;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.MetadataDirective;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

@Component
public class S3ProfileImageStorage implements ProfileImageStorage {
    private final S3Client client;
    private final S3Presigner presigner;
    private final String bucket;

    public S3ProfileImageStorage(S3Client client, S3Presigner presigner, StorageProperties properties) {
        this.client = client;
        this.presigner = presigner;
        this.bucket = properties.bucket();
    }

    @Override
    public PresignedUpload presignUpload(
            ProfileImageUploadKey key, ProfileImageType type, long contentLength, Duration ttl) {
        try {
            var request = PutObjectRequest.builder()
                    .bucket(bucket)
                    .key(key.value())
                    .contentType(type.contentType())
                    .contentLength(contentLength)
                    .build();
            var signed = presigner.presignPutObject(PutObjectPresignRequest.builder()
                    .signatureDuration(ttl)
                    .putObjectRequest(request)
                    .build());
            return new PresignedUpload(
                    URI.create(signed.url().toString()),
                    Map.of("Content-Type", type.contentType(), "Content-Length", Long.toString(contentLength)),
                    signed.expiration());
        } catch (SdkException exception) {
            throw new ProfileImageStorageException();
        }
    }

    @Override
    public boolean copy(ProfileImageUploadKey from, ProfileImageKey to) {
        try {
            client.copyObject(CopyObjectRequest.builder()
                    .sourceBucket(bucket)
                    .sourceKey(from.value())
                    .destinationBucket(bucket)
                    .destinationKey(to.value())
                    .metadataDirective(MetadataDirective.COPY)
                    .build());
            return true;
        } catch (NoSuchKeyException exception) {
            return false;
        } catch (S3Exception exception) {
            if (exception.statusCode() == 404) return false;
            throw new ProfileImageStorageException();
        } catch (SdkException exception) {
            throw new ProfileImageStorageException();
        }
    }

    @Override
    public URI presignView(ProfileImageKey key, Duration ttl) {
        try {
            var request =
                    GetObjectRequest.builder().bucket(bucket).key(key.value()).build();
            return URI.create(presigner
                    .presignGetObject(GetObjectPresignRequest.builder()
                            .signatureDuration(ttl)
                            .getObjectRequest(request)
                            .build())
                    .url()
                    .toString());
        } catch (SdkException exception) {
            throw new ProfileImageStorageException();
        }
    }

    @Override
    public Optional<StoredImage> inspect(ProfileImageKey key, int headBytes) {
        try {
            HeadObjectResponse metadata = client.headObject(
                    HeadObjectRequest.builder().bucket(bucket).key(key.value()).build());
            byte[] head = client.getObjectAsBytes(GetObjectRequest.builder()
                            .bucket(bucket)
                            .key(key.value())
                            .range("bytes=0-" + (headBytes - 1))
                            .build())
                    .asByteArray();
            return Optional.of(new StoredImage(metadata.contentLength(), metadata.contentType(), head));
        } catch (NoSuchKeyException exception) {
            return Optional.empty();
        } catch (S3Exception exception) {
            if (exception.statusCode() == 404) return Optional.empty();
            throw new ProfileImageStorageException();
        } catch (SdkException exception) {
            throw new ProfileImageStorageException();
        }
    }

    @Override
    public void delete(String objectKey) {
        try {
            client.deleteObject(
                    DeleteObjectRequest.builder().bucket(bucket).key(objectKey).build());
        } catch (SdkException exception) {
            throw new ProfileImageStorageException();
        }
    }
}

package com.slsmart.shared.storage;

import com.slsmart.shared.config.SlSmartProperties;
import com.slsmart.shared.exception.ApiException;
import com.slsmart.shared.exception.ErrorCode;
import java.net.URI;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.ResponseBytes;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.NoSuchBucketException;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.S3Exception;

/**
 * Implementação S3. O bucket é criado sob demanda na primeira gravação, para que a API suba mesmo com
 * o armazenamento temporariamente indisponível (somente as operações com imagens falham).
 */
@Slf4j
@Component
public class S3ObjectStorage implements ObjectStorage, DisposableBean {

    private final S3Client client;
    private final String bucket;
    private volatile boolean bucketReady;

    public S3ObjectStorage(SlSmartProperties properties) {
        SlSmartProperties.Storage config = properties.storage();
        this.bucket = config.bucket();
        this.client = S3Client.builder()
                .endpointOverride(URI.create(config.endpoint()))
                .region(Region.of(config.region()))
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create(config.accessKey(), config.secretKey())))
                .serviceConfiguration(S3Configuration.builder()
                        .pathStyleAccessEnabled(config.pathStyleAccess())
                        .build())
                .build();
    }

    @Override
    public void put(String key, byte[] content, String contentType) {
        try {
            ensureBucket();
            client.putObject(b -> b.bucket(bucket).key(key).contentType(contentType).contentLength((long) content.length),
                    RequestBody.fromBytes(content));
        } catch (SdkException ex) {
            throw unavailable("gravar", key, ex);
        }
    }

    @Override
    public Optional<StoredObject> get(String key) {
        try {
            ResponseBytes<GetObjectResponse> bytes = client.getObjectAsBytes(b -> b.bucket(bucket).key(key));
            return Optional.of(new StoredObject(bytes.asByteArray(), bytes.response().contentType()));
        } catch (NoSuchKeyException | NoSuchBucketException ex) {
            return Optional.empty();
        } catch (SdkException ex) {
            throw unavailable("ler", key, ex);
        }
    }

    @Override
    public void delete(String key) {
        try {
            client.deleteObject(b -> b.bucket(bucket).key(key));
        } catch (NoSuchBucketException ex) {
            log.debug("Bucket inexistente ao remover {}", key);
        } catch (SdkException ex) {
            throw unavailable("remover", key, ex);
        }
    }

    @Override
    public void destroy() {
        client.close();
    }

    private void ensureBucket() {
        if (bucketReady) {
            return;
        }
        synchronized (this) {
            if (bucketReady) {
                return;
            }
            try {
                client.headBucket(b -> b.bucket(bucket));
            } catch (NoSuchBucketException ex) {
                createBucket();
            } catch (S3Exception ex) {
                if (ex.statusCode() != 404) {
                    throw ex;
                }
                createBucket();
            }
            bucketReady = true;
        }
    }

    private void createBucket() {
        log.info("Criando bucket de armazenamento {}", bucket);
        client.createBucket(b -> b.bucket(bucket));
    }

    private static ApiException unavailable(String operation, String key, SdkException ex) {
        log.error("Falha ao {} o objeto {} no armazenamento: {}", operation, key, ex.getMessage());
        return new ApiException(ErrorCode.SERVICE_UNAVAILABLE,
                "O armazenamento de arquivos está indisponível no momento. Tente novamente em instantes.");
    }
}

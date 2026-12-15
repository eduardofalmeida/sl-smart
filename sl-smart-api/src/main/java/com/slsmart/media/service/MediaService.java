package com.slsmart.media.service;

import com.slsmart.media.domain.ImageFormat;
import com.slsmart.media.domain.ImageSize;
import com.slsmart.shared.config.SlSmartProperties;
import com.slsmart.shared.storage.ObjectStorage;
import com.slsmart.shared.storage.ObjectStorage.StoredObject;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Imagens públicas (produtos, logo das lojas). Cada imagem recebe um identificador aleatório e é gravada
 * em dois tamanhos. A gravação acompanha a transação de negócio: se ela for desfeita, os arquivos são
 * removidos; remoções só acontecem depois da confirmação.
 */
@Slf4j
@Service
public class MediaService {

    static final String KEY_PREFIX = "media/";
    private static final Pattern FILE_NAME = Pattern.compile(
            "^([0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12})-(lg|sm)\\.(jpg|png)$");

    private final ImageProcessor processor;
    private final ObjectStorage storage;
    private final String publicBaseUrl;

    public record StoredMedia(UUID id, ImageFormat format, int width, int height) {
    }

    public MediaService(ImageProcessor processor, ObjectStorage storage, SlSmartProperties properties) {
        this.processor = processor;
        this.storage = storage;
        String base = properties.storage().publicBaseUrl();
        this.publicBaseUrl = base.endsWith("/") ? base.substring(0, base.length() - 1) : base;
    }

    public StoredMedia storeImage(byte[] data) {
        ImageProcessor.ProcessedImage image = processor.process(data);
        UUID id = UUID.randomUUID();
        storage.put(key(id, image.format(), ImageSize.LARGE), image.large(), image.format().contentType());
        try {
            storage.put(key(id, image.format(), ImageSize.SMALL), image.small(), image.format().contentType());
        } catch (RuntimeException ex) {
            deleteQuietly(id, image.format());
            throw ex;
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    if (status != STATUS_COMMITTED) {
                        deleteQuietly(id, image.format());
                    }
                }
            });
        }
        return new StoredMedia(id, image.format(), image.width(), image.height());
    }

    /** Remove os arquivos depois da confirmação da transação (ou imediatamente, fora de transação). */
    public void deleteAfterCommit(UUID id, ImageFormat format) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    deleteQuietly(id, format);
                }
            });
        } else {
            deleteQuietly(id, format);
        }
    }

    public String url(UUID id, ImageFormat format, ImageSize size) {
        return publicBaseUrl + "/" + fileName(id, format, size);
    }

    /** Leitura pública. Somente nomes no formato gerado por este serviço são aceitos. */
    public Optional<StoredObject> read(String fileName) {
        Matcher matcher = FILE_NAME.matcher(fileName);
        if (!matcher.matches()) {
            return Optional.empty();
        }
        return storage.get(KEY_PREFIX + fileName);
    }

    private void deleteQuietly(UUID id, ImageFormat format) {
        for (ImageSize size : ImageSize.values()) {
            try {
                storage.delete(key(id, format, size));
            } catch (RuntimeException ex) {
                log.warn("Não foi possível remover a imagem {} ({}): {}", id, size, ex.getMessage());
            }
        }
    }

    private static String key(UUID id, ImageFormat format, ImageSize size) {
        return KEY_PREFIX + fileName(id, format, size);
    }

    private static String fileName(UUID id, ImageFormat format, ImageSize size) {
        return id + "-" + size.suffix() + "." + format.extension();
    }
}

package com.slsmart.shared.storage;

import java.util.Optional;

/** Armazenamento de objetos binários (imagens) por chave. */
public interface ObjectStorage {

    void put(String key, byte[] content, String contentType);

    Optional<StoredObject> get(String key);

    void delete(String key);

    record StoredObject(byte[] content, String contentType) {
    }
}

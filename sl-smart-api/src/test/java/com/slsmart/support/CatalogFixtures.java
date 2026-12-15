package com.slsmart.support;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import javax.imageio.ImageIO;

/** Dados de catálogo para os testes de integração (requisições como o frontend envia). */
public final class CatalogFixtures {

    private final TestApi api;

    public CatalogFixtures(TestApi api) {
        this.api = api;
    }

    public UUID category(String token, String name, UUID parentId) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", name);
        body.put("parentId", parentId);
        TestApi.Response created = api.post("/api/v1/catalog/categories", token, body);
        assertThat(created.status()).as("categoria: %s", created.body()).isEqualTo(201);
        return created.id();
    }

    public TestApi.Response createProduct(String token, Map<String, Object> body) {
        return api.post("/api/v1/catalog/products", token, body);
    }

    public TestApi.Response product(String token, Map<String, Object> body) {
        TestApi.Response created = createProduct(token, body);
        assertThat(created.status()).as("produto: %s", created.body()).isEqualTo(201);
        return created;
    }

    /** Produto simples (uma variação sem nome). */
    public static Map<String, Object> simple(UUID categoryId, String name, String price) {
        return productBody(categoryId, name, List.of(variant(null, null, price)));
    }

    public static Map<String, Object> productBody(UUID categoryId, String name, List<Map<String, Object>> variants) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("categoryId", categoryId);
        body.put("name", name);
        body.put("unit", "UN");
        body.put("variants", new ArrayList<>(variants));
        return body;
    }

    public static Map<String, Object> variant(String name, String code, String price) {
        Map<String, Object> variant = new LinkedHashMap<>();
        variant.put("name", name);
        variant.put("code", code);
        variant.put("salePrice", price);
        return variant;
    }

    /** EAN-13 aleatório com dígito verificador válido. */
    public static String ean13() {
        StringBuilder digits = new StringBuilder("789");
        while (digits.length() < 12) {
            digits.append(ThreadLocalRandom.current().nextInt(10));
        }
        int sum = 0;
        for (int i = 0; i < 12; i++) {
            int digit = digits.charAt(i) - '0';
            sum += i % 2 == 0 ? digit : digit * 3;
        }
        return digits.append((10 - sum % 10) % 10).toString();
    }

    public static byte[] png(int width, int height, boolean alpha) {
        BufferedImage image = new BufferedImage(width, height,
                alpha ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setColor(alpha ? new Color(200, 30, 30, 128) : Color.ORANGE);
        graphics.fillRect(0, 0, width / 2, height);
        graphics.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            ImageIO.write(image, "png", out);
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
        return out.toByteArray();
    }
}

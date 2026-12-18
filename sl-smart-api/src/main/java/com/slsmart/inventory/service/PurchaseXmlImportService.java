package com.slsmart.inventory.service;

import com.slsmart.catalog.repository.ProductVariantRepository;
import com.slsmart.catalog.service.CatalogStockQuery;
import com.slsmart.inventory.domain.PurchaseXmlImport;
import com.slsmart.inventory.dto.PurchaseOrderRequest;
import com.slsmart.inventory.dto.PurchaseOrderResponse;
import com.slsmart.inventory.dto.PurchaseXmlPreviewResponse;
import com.slsmart.inventory.repository.PurchaseXmlImportRepository;
import com.slsmart.inventory.repository.SupplierRepository;
import com.slsmart.shared.exception.BusinessRuleException;
import com.slsmart.shared.tenant.StoreContext;
import com.slsmart.shared.tenant.TenantContext;
import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import javax.xml.parsers.DocumentBuilderFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

@Service
public class PurchaseXmlImportService {

    private final PurchaseXmlImportRepository imports;
    private final SupplierRepository suppliers;
    private final ProductVariantRepository variants;
    private final PurchaseOrderService purchaseOrders;
    private final CatalogStockQuery catalog;

    public PurchaseXmlImportService(PurchaseXmlImportRepository imports, SupplierRepository suppliers,
                                    ProductVariantRepository variants, PurchaseOrderService purchaseOrders,
                                    CatalogStockQuery catalog) {
        this.catalog = catalog;
        this.imports = imports;
        this.suppliers = suppliers;
        this.variants = variants;
        this.purchaseOrders = purchaseOrders;
    }

    @Transactional
    public PurchaseXmlPreviewResponse importXml(MultipartFile file, boolean confirm) {
        if (file == null || file.isEmpty()) {
            throw new BusinessRuleException("Envie o arquivo XML da NF-e.");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (Exception ex) {
            throw new BusinessRuleException("Não foi possível ler o XML.");
        }
        ParsedNfe parsed = parse(bytes);
        UUID tenantId = TenantContext.requireTenantId();
        imports.findByTenantIdAndAccessKey(tenantId, parsed.accessKey).ifPresent(existing -> {
            throw new BusinessRuleException("Esta chave de acesso já foi importada.");
        });
        UUID supplierId = parsed.supplierDocument == null ? null
                : suppliers.findByTenantIdAndDocument(tenantId, parsed.supplierDocument).map(s -> s.getId())
                        .orElse(null);
        List<PurchaseXmlPreviewResponse.Item> items = new ArrayList<>();
        boolean allMatched = true;
        for (ParsedItem item : parsed.items) {
            UUID variantId = matchVariant(tenantId, item);
            if (variantId == null) {
                allMatched = false;
            }
            boolean packaged = variantId != null && catalog.packaging(variantId)
                    .map(packaging -> packaging.matchesInvoiceUnit(item.unit)).orElse(false);
            items.add(new PurchaseXmlPreviewResponse.Item(item.code, item.ean, item.description, item.quantity,
                    item.unitCost, variantId, item.unit, packaged));
        }
        UUID orderId = null;
        String message = "Pré-visualização. Confirme para criar o pedido em rascunho.";
        if (confirm) {
            if (supplierId == null) {
                throw new BusinessRuleException("Cadastre o fornecedor com o CNPJ do emitente antes de confirmar.");
            }
            if (!allMatched || items.isEmpty()) {
                throw new BusinessRuleException("Todos os itens precisam ter variante correspondente (GTIN ou código).");
            }
            List<PurchaseOrderRequest.Item> lines = items.stream()
                    .map(i -> new PurchaseOrderRequest.Item(i.matchedVariantId(), i.quantity(), i.unitCost(),
                            i.packaged()))
                    .toList();
            PurchaseOrderResponse created = purchaseOrders.create(new PurchaseOrderRequest(supplierId, null,
                    "Importado da NF-e " + parsed.accessKey, lines, null));
            orderId = created.id();
            PurchaseXmlImport row = new PurchaseXmlImport(tenantId, StoreContext.requireStoreId(), parsed.accessKey,
                    parsed.supplierDocument, parsed.supplierName, sha256(bytes));
            row.linkOrder(orderId);
            imports.saveAndFlush(row);
            message = "Pedido de compra criado em rascunho.";
        }
        return new PurchaseXmlPreviewResponse(parsed.accessKey, parsed.supplierName, parsed.supplierDocument,
                supplierId, allMatched, items, orderId, message);
    }

    private UUID matchVariant(UUID tenantId, ParsedItem item) {
        if (item.ean != null && !item.ean.isBlank() && !"SEM GTIN".equalsIgnoreCase(item.ean)) {
            List<UUID> byBarcode = variants.findIdsByBarcode(tenantId, item.ean);
            if (byBarcode.size() == 1) {
                return byBarcode.getFirst();
            }
        }
        if (item.code != null && !item.code.isBlank()) {
            List<UUID> byCode = variants.findIdsByCode(tenantId, item.code);
            if (byCode.size() == 1) {
                return byCode.getFirst();
            }
        }
        return null;
    }

    static ParsedNfe parse(byte[] bytes) {
        try {
            var factory = DocumentBuilderFactory.newInstance();
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setExpandEntityReferences(false);
            Document doc = factory.newDocumentBuilder().parse(new ByteArrayInputStream(bytes));
            Element root = doc.getDocumentElement();
            Element infNFe = first(root, "infNFe");
            if (infNFe == null) {
                Element nfe = first(root, "NFe");
                infNFe = nfe == null ? null : first(nfe, "infNFe");
            }
            if (infNFe == null) {
                throw new BusinessRuleException("XML sem infNFe — envie uma NF-e válida.");
            }
            String accessKey = text(first(root, "chNFe"));
            if (accessKey == null || accessKey.isBlank()) {
                String id = infNFe.getAttribute("Id");
                accessKey = id != null && id.startsWith("NFe") ? id.substring(3) : id;
            }
            if (accessKey == null || accessKey.replaceAll("\\D", "").length() < 44) {
                throw new BusinessRuleException("Chave de acesso da NF-e não encontrada.");
            }
            accessKey = accessKey.replaceAll("\\D", "").substring(0, 44);
            Element emit = first(infNFe, "emit");
            String document = emit == null ? null : firstNonBlank(text(first(emit, "CNPJ")), text(first(emit, "CPF")));
            String name = emit == null ? null : firstNonBlank(text(first(emit, "xNome")), text(first(emit, "xFant")));
            List<ParsedItem> items = new ArrayList<>();
            NodeList dets = infNFe.getElementsByTagNameNS("*", "det");
            if (dets.getLength() == 0) {
                dets = infNFe.getElementsByTagName("det");
            }
            for (int i = 0; i < dets.getLength(); i++) {
                Element det = (Element) dets.item(i);
                Element prod = first(det, "prod");
                if (prod == null) {
                    continue;
                }
                BigDecimal qty = decimal(text(first(prod, "qCom")));
                BigDecimal unit = decimal(text(first(prod, "vUnCom")));
                if (qty == null || unit == null || qty.signum() <= 0) {
                    continue;
                }
                items.add(new ParsedItem(
                        text(first(prod, "cProd")),
                        text(first(prod, "cEAN")),
                        text(first(prod, "xProd")),
                        qty,
                        unit,
                        text(first(prod, "uCom"))));
            }
            if (items.isEmpty()) {
                throw new BusinessRuleException("Nenhum item utilizável encontrado no XML.");
            }
            return new ParsedNfe(accessKey, document, name, items);
        } catch (BusinessRuleException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BusinessRuleException("XML inválido ou não é uma NF-e: " + ex.getMessage());
        }
    }

    private static Element first(Element parent, String local) {
        if (parent == null) {
            return null;
        }
        NodeList list = parent.getElementsByTagNameNS("*", local);
        if (list.getLength() == 0) {
            list = parent.getElementsByTagName(local);
        }
        return list.getLength() == 0 ? null : (Element) list.item(0);
    }

    private static String text(Element el) {
        if (el == null) {
            return null;
        }
        String value = el.getTextContent();
        return value == null ? null : value.trim();
    }

    private static String firstNonBlank(String a, String b) {
        if (a != null && !a.isBlank()) {
            return a;
        }
        return b;
    }

    private static BigDecimal decimal(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        return new BigDecimal(raw.replace(',', '.')).setScale(2, java.math.RoundingMode.HALF_UP);
    }

    private static String sha256(byte[] bytes) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(bytes);
            return HexFormat.of().formatHex(digest);
        } catch (Exception ex) {
            return HexFormat.of().formatHex(Integer.toHexString(bytes.length).getBytes(StandardCharsets.UTF_8));
        }
    }

    record ParsedNfe(String accessKey, String supplierDocument, String supplierName, List<ParsedItem> items) {
    }

    record ParsedItem(String code, String ean, String description, BigDecimal quantity, BigDecimal unitCost,
                      String unit) {
    }
}

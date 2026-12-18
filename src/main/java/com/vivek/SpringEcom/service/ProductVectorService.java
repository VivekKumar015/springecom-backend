package com.vivek.SpringEcom.service;

import com.vivek.SpringEcom.model.Product;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Keeps the pgvector store in sync with products (used by the AI chatbot).
 * index() replaces the old vector, so there are no duplicates.
 */
@Service
public class ProductVectorService {

    private final VectorStore vectorStore;

    public ProductVectorService(VectorStore vectorStore) {
        this.vectorStore = vectorStore;
    }

    public void index(Product product) {
        remove(product.getId());

        String content = String.format("""

                Product Name: %s
                Description: %s
                Brand: %s
                Category: %s
                Price: ₹%.2f
                Release Date: %s
                Available: %s
                Stock: %s
                """,
                product.getName(),
                product.getDescription(),
                product.getBrand(),
                product.getCategory(),
                product.getPrice(),
                product.getReleaseDate(),
                product.isProductAvailable(),
                product.getStockQuantity()
        );

        Document document = new Document(
                UUID.randomUUID().toString(),
                content,
                Map.of("productId", String.valueOf(product.getId()))
        );
        vectorStore.add(List.of(document));
    }

    public void remove(int productId) {
        vectorStore.delete("productId == '" + productId + "'");
    }
}
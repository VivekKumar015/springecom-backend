package com.vivek.SpringEcom.service;

import com.vivek.SpringEcom.model.Product;
import com.vivek.SpringEcom.repo.ProductRepo;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;

@Service
public class ProductService {

    @Autowired
    private ProductRepo productRepo;

    @Autowired
    private AiImageGeneratorService aiImageGenService;

    @Autowired
    private ChatClient chatClient;

    // CHANGED: replaces the old VectorStore field
    @Autowired
    private ProductVectorService productVectorService;

    public List<Product> getAllProducts() {

        return productRepo.findAll();
    }

    public Product getProductById(int id) {

        return productRepo.findById(id).orElse(new Product(-1));
    }

    public Product addOrUpdateProduct(Product product, MultipartFile image) throws IOException {

        // CHANGED: image is optional, so updating a product without a new image does not crash
        if (image != null && !image.isEmpty()) {
            product.setImageName(image.getOriginalFilename());
            product.setImageType(image.getContentType());
            product.setImageData(image.getBytes());
        }

        Product savedProduct = productRepo.save(product);

        // CHANGED: one line replaces the whole "String content = ... vectorStore.add(...)" block.
        // It also removes the old vector first, so there are no duplicates.
        productVectorService.index(savedProduct);

        return savedProduct;
    }

    public void deleteProduct(int id) {
        productRepo.deleteById(id);
        // CHANGED: the chatbot must forget deleted products
        productVectorService.remove(id);
    }

    // @Transactional is needed when the image column is a PostgreSQL large object (@Lob):
    // reading it outside a transaction fails and the search then looks like "no results"
    @Transactional(readOnly = true)
    public List<Product> searchProducts(String keyword) {
        return productRepo.searchProducts(keyword);
    }

    public String generateDescription(String name, String category){
        String descprompt = String.format("""
                    Write a concise and a proffesional descrioption for e-commerce listing.
                    
                    Product name : %s
                    Category : %s
                    
                    keep it simple, engaging and highlight its primary feature and benefits.
                    Avoid technical jargon and keep it customer frendly.
                    Limit the description to 250 chaacters maximum.
                """, name , category);

        String desc =  chatClient.prompt(descprompt)
                .call()
                .chatResponse()
                .getResult()
                .getOutput()
                .getText();


        return desc;
    }

    public byte[] generateImage(String name, String category, String description){

        String imagePrompt = String.format("""
                
                    Generate a highly realistic, professional-grade e-commerce product image.
                
                                         Product Details:
                                         - name: %s
                                         - category: '%s'
                                         - description: %s
                
                                         Requirements:
                                         - Use a clean, minimalistic, white or very light grey background.
                                         - Ensure the product is well-lit with soft, natural-looking lighting.
                                         - Add realistic shadows and soft reflections to ground the product naturally.
                                         - No humans, brand logos, watermarks, or text overlays should be visible.
                                         - Showcase the product from its most flattering angle that highlights key features.
                                         - Ensure the product occupies a prominent position in the frame, centered or slightly off-centered.
                                         - Maintain a high resolution and sharpness, ensuring all textures, colors, and details are clear.
                                         - Follow the typical visual style of top e-commerce websites like Amazon, Flipkart, or Shopify.
                                         - Make the product appear life-like and professionally photographed in a studio setup.
                                         - The final image should look immediately ready for use on an e-commerce website without further editing.
                                        """, name, category, description);


        byte[] aiImage = aiImageGenService.generateImage(imagePrompt);

        return aiImage;
    }

}
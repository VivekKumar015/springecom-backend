package com.vivek.SpringEcom.service;

import com.vivek.SpringEcom.model.Order;
import com.vivek.SpringEcom.model.OrderItem;
import com.vivek.SpringEcom.model.Product;
import com.vivek.SpringEcom.model.User;
import com.vivek.SpringEcom.model.dto.OrderItemRequest;
import com.vivek.SpringEcom.model.dto.OrderItemResponse;
import com.vivek.SpringEcom.model.dto.OrderRequest;
import com.vivek.SpringEcom.model.dto.OrderResponse;
import com.vivek.SpringEcom.repo.OrderRepo;
import com.vivek.SpringEcom.repo.ProductRepo;
import com.vivek.SpringEcom.repo.UserRepo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class OrderService {

    private static final Logger log = LoggerFactory.getLogger(OrderService.class);

    private final ProductRepo productRepo;
    private final OrderRepo orderRepo;
    private final UserRepo userRepo;
    private final ProductVectorService productVectorService;

    public OrderService(ProductRepo productRepo,
                        OrderRepo orderRepo,
                        UserRepo userRepo,
                        ProductVectorService productVectorService) {
        this.productRepo = productRepo;
        this.orderRepo = orderRepo;
        this.userRepo = userRepo;
        this.productVectorService = productVectorService;
    }

    @Transactional
    public OrderResponse placeOrder(OrderRequest request, String userEmail) {

        User user = userRepo.findByEmail(userEmail)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));

        if (request.items() == null || request.items().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cart is empty");
        }

        Order order = new Order();
        order.setOrderId("ORD" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        order.setCustomerName(request.customerName());
        order.setEmail(request.email());
        order.setStatus("PLACED");
        order.setOrderDate(LocalDate.now());
        order.setUser(user);

        List<OrderItem> orderItems = new ArrayList<>();
        List<Product> changedProducts = new ArrayList<>();

        for (OrderItemRequest itemReq : request.items()) {

            if (itemReq.quantity() <= 0) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Quantity must be at least 1");
            }

            Product product = productRepo.findById(itemReq.productId())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found"));

            if (!product.isProductAvailable() || product.getStockQuantity() < itemReq.quantity()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Not enough stock for " + product.getName());
            }

            product.setStockQuantity(product.getStockQuantity() - itemReq.quantity());
            productRepo.save(product);
            changedProducts.add(product);

            OrderItem orderItem = OrderItem.builder()
                    .product(product)
                    .quantity(itemReq.quantity())
                    // price always comes from the database, never from the client
                    .totalPrice(product.getPrice().multiply(BigDecimal.valueOf(itemReq.quantity())))
                    .order(order)
                    .build();
            orderItems.add(orderItem);
        }

        order.setOrderItems(orderItems);
        Order savedOrder = orderRepo.save(order);

        // Refresh the chatbot's product info (new stock). A failure here (for example a Gemini
        // quota error) must not cancel the order, so it is only logged.
        for (Product product : changedProducts) {
            try {
                productVectorService.index(product);
            } catch (Exception e) {
                log.warn("Could not refresh vector data for product {}: {}", product.getId(), e.getMessage());
            }
        }

        return toResponse(savedOrder);
    }

    @Transactional(readOnly = true)
    public List<OrderResponse> getAllOrderResponses() {
        return orderRepo.findAll().stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public List<OrderResponse> getOrderResponsesForUser(String userEmail) {
        return orderRepo.findByUser_Email(userEmail).stream().map(this::toResponse).toList();
    }

    private OrderResponse toResponse(Order order) {
        List<OrderItemResponse> itemResponses = new ArrayList<>();
        for (OrderItem item : order.getOrderItems()) {
            itemResponses.add(new OrderItemResponse(
                    item.getProduct().getName(),
                    item.getQuantity(),
                    item.getTotalPrice()
            ));
        }
        return new OrderResponse(
                order.getOrderId(),
                order.getCustomerName(),
                order.getEmail(),
                order.getStatus(),
                order.getOrderDate(),
                itemResponses
        );
    }
}
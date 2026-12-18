package com.vivek.SpringEcom.controller;

import com.vivek.SpringEcom.model.dto.OrderRequest;
import com.vivek.SpringEcom.model.dto.OrderResponse;
import com.vivek.SpringEcom.service.OrderService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping("/orders/place")
    public ResponseEntity<OrderResponse> placeOrder(@RequestBody OrderRequest orderRequest,
                                                    Authentication authentication) {
        // authentication.getName() is the email stored in the token
        OrderResponse response = orderService.placeOrder(orderRequest, authentication.getName());
        return new ResponseEntity<>(response, HttpStatus.CREATED);
    }

    // admin sees every order, a normal user sees only their own
    @GetMapping("/orders")
    public ResponseEntity<List<OrderResponse>> getOrders(Authentication authentication) {
        boolean isAdmin = authentication.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));

        List<OrderResponse> orders = isAdmin
                ? orderService.getAllOrderResponses()
                : orderService.getOrderResponsesForUser(authentication.getName());

        return new ResponseEntity<>(orders, HttpStatus.OK);
    }
}
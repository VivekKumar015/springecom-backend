package com.vivek.SpringEcom.repo;

import com.vivek.SpringEcom.model.Order;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface OrderRepo extends JpaRepository<Order, Integer> {

    Optional<Order> findByOrderId(String orderId);

    // orders that belong to the logged-in account (Order.user.email)
    List<Order> findByUser_Email(String email);
}
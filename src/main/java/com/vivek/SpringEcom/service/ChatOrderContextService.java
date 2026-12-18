package com.vivek.SpringEcom.service;

import com.vivek.SpringEcom.model.Order;
import com.vivek.SpringEcom.model.OrderItem;
import com.vivek.SpringEcom.model.User;
import com.vivek.SpringEcom.repo.OrderRepo;
import com.vivek.SpringEcom.repo.UserRepo;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Builds the ORDER DATA block that is given to the chatbot.
 *
 * The identity always comes from the verified JWT (passed in by the controller),
 * never from the chat text. The chatbot only receives data this user may see,
 * so it cannot leak anything else, whatever the user types.
 */
@Service
public class ChatOrderContextService {

    // Order ids created by this app look like ORD + 8 hex characters, e.g. ORD7EDF517B
    private static final Pattern ORDER_ID_PATTERN =
            Pattern.compile("\\bORD[- ]?([A-F0-9]{8})\\b", Pattern.CASE_INSENSITIVE);

    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}");

    private static final Pattern ORDER_INTENT_PATTERN = Pattern.compile(
            "\\b(orders?|tracking|track|shipments?|shipped|deliver(?:y|ed|ies)|purchases?|purchased|bought"
                    + "|invoice|refund|cancel(?:l?ation|led)?|return(?:ed)?|status)\\b",
            Pattern.CASE_INSENSITIVE);

    private static final int MAX_IDS_PER_MESSAGE = 3;
    private static final int MAX_EMAILS_PER_MESSAGE = 3;
    private static final int MAX_ORDERS_LISTED = 10;

    private final OrderRepo orderRepo;
    private final UserRepo userRepo;

    public ChatOrderContextService(OrderRepo orderRepo, UserRepo userRepo) {
        this.orderRepo = orderRepo;
        this.userRepo = userRepo;
    }

    /**
     * @param userMessage text typed in the chat
     * @param authEmail   email of the logged-in account (from the verified JWT)
     * @param admin       true if the logged-in account has the ADMIN role
     * @return text for the prompt, or "" when the message has nothing to do with orders
     */
    @Transactional(readOnly = true)
    public String buildOrderContext(String userMessage, String authEmail, boolean admin) {

        Optional<User> userOpt = userRepo.findByEmail(authEmail);
        if (userOpt.isEmpty()) {
            return "";
        }
        User user = userOpt.get();

        List<String> orderIds = extractOrderIds(userMessage);
        List<String> emails = extractEmails(userMessage);
        boolean wantsOrders = ORDER_INTENT_PATTERN.matcher(userMessage).find();

        if (orderIds.isEmpty() && emails.isEmpty() && !wantsOrders) {
            return "";
        }

        StringBuilder ctx = new StringBuilder();
        ctx.append("Logged-in customer (verified by the server): ")
                .append(user.getName()).append(" <").append(user.getEmail()).append(">\n");
        ctx.append("Tracking information available: only the order status shown below. ")
                .append("There is no courier name, tracking number or delivery date in the system.\n\n");

        boolean handled = false;

        // Scenario A: the customer gave an order number
        for (String orderId : orderIds) {
            handled = true;
            Optional<Order> found = orderRepo.findByOrderId(orderId);
            // Ownership is checked on the account (order.user), not on any email typed in the chat.
            // An order that belongs to somebody else gets the same answer as an order that does not exist.
            if (found.isPresent() && (admin || isOwner(found.get(), user))) {
                appendOrder(ctx, found.get());
            } else {
                ctx.append("ORDER ").append(orderId)
                        .append(": NOT FOUND. No matching order was found for this order number.\n\n");
            }
        }

        // Scenario C: the customer typed an email address
        boolean ownOrdersListed = false;
        for (String email : emails) {
            handled = true;
            if (email.equalsIgnoreCase(user.getEmail())) {
                if (!ownOrdersListed) {
                    appendOwnOrders(ctx, user);
                    ownOrdersListed = true;
                }
            } else {
                ctx.append("EMAIL CHECK: the email address typed in the message does NOT match the logged-in account. ")
                        .append("Do not look up, mention or confirm anything about that email address. ")
                        .append("Orders can only be shown for the account that is logged in.\n\n");
            }
        }

        // Scenario B: no order number and no email, but the customer is asking about orders
        if (!handled && wantsOrders) {
            appendOwnOrders(ctx, user);
        }

        return ctx.toString();
    }

    private boolean isOwner(Order order, User user) {
        return order.getUser() != null && Objects.equals(order.getUser().getId(), user.getId());
    }

    private void appendOwnOrders(StringBuilder ctx, User user) {
        List<Order> orders = new ArrayList<>(orderRepo.findByUser_Email(user.getEmail()));
        orders.sort(Comparator.comparing(Order::getOrderDate, Comparator.nullsLast(Comparator.reverseOrder())));

        if (orders.isEmpty()) {
            ctx.append("The logged-in customer has no orders yet.\n\n");
            return;
        }

        ctx.append("ORDERS OF THE LOGGED-IN CUSTOMER (")
                .append(orders.size()).append(" in total");
        if (orders.size() > MAX_ORDERS_LISTED) {
            ctx.append(", the ").append(MAX_ORDERS_LISTED).append(" most recent are shown");
        }
        ctx.append("):\n\n");

        orders.stream().limit(MAX_ORDERS_LISTED).forEach(order -> appendOrder(ctx, order));
    }

    private void appendOrder(StringBuilder ctx, Order order) {
        BigDecimal total = BigDecimal.ZERO;

        ctx.append("ORDER ").append(order.getOrderId()).append("\n");
        ctx.append("  Status: ").append(order.getStatus()).append("\n");
        ctx.append("  Order date: ").append(order.getOrderDate()).append("\n");
        ctx.append("  Customer: ").append(order.getCustomerName())
                .append(" <").append(order.getEmail()).append(">\n");
        ctx.append("  Items:\n");

        for (OrderItem item : order.getOrderItems()) {
            ctx.append("    - ").append(item.getProduct().getName())
                    .append(" x ").append(item.getQuantity())
                    .append(" = ₹").append(String.format("%.2f", item.getTotalPrice())).append("\n");
            total = total.add(item.getTotalPrice());
        }

        ctx.append("  Total: ₹").append(String.format("%.2f", total)).append("\n\n");
    }

    private List<String> extractOrderIds(String message) {
        Set<String> ids = new LinkedHashSet<>();
        Matcher matcher = ORDER_ID_PATTERN.matcher(message);
        while (matcher.find() && ids.size() < MAX_IDS_PER_MESSAGE) {
            ids.add("ORD" + matcher.group(1).toUpperCase());
        }
        return new ArrayList<>(ids);
    }

    private List<String> extractEmails(String message) {
        Set<String> emails = new LinkedHashSet<>();
        Matcher matcher = EMAIL_PATTERN.matcher(message);
        while (matcher.find() && emails.size() < MAX_EMAILS_PER_MESSAGE) {
            emails.add(matcher.group().toLowerCase());
        }
        return new ArrayList<>(emails);
    }
}
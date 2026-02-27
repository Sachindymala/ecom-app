package com.ecom.service;

import com.ecom.dto.OrderRequest;
import com.ecom.dto.OrderResponse;
import com.ecom.entity.*;
import com.ecom.exception.BadRequestException;
import com.ecom.exception.ResourceNotFoundException;
import com.ecom.repository.CartItemRepository;
import com.ecom.repository.OrderRepository;
import com.ecom.repository.ProductRepository;
import com.ecom.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OrderServiceTest {

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private CartItemRepository cartItemRepository;

    @Mock
    private ProductRepository productRepository;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private OrderService orderService;

    private User user;
    private Product product;
    private CartItem cartItem;
    private Order order;
    private OrderRequest orderRequest;

    @BeforeEach
    void setUp() {
        user = User.builder()
                .id(1L)
                .username("john")
                .email("john@example.com")
                .password("pass")
                .role(Role.CUSTOMER)
                .createdAt(LocalDateTime.now())
                .build();

        product = Product.builder()
                .id(1L)
                .name("Wireless Headphones")
                .price(new BigDecimal("79.99"))
                .stockQuantity(50)
                .active(true)
                .createdAt(LocalDateTime.now())
                .build();

        cartItem = CartItem.builder()
                .id(1L)
                .user(user)
                .product(product)
                .quantity(2)
                .build();

        OrderItem orderItem = OrderItem.builder()
                .id(1L)
                .product(product)
                .quantity(2)
                .unitPrice(new BigDecimal("79.99"))
                .subtotal(new BigDecimal("159.98"))
                .build();

        order = Order.builder()
                .id(1L)
                .user(user)
                .status(OrderStatus.PENDING)
                .totalAmount(new BigDecimal("159.98"))
                .shippingStreet("123 Main St")
                .shippingCity("Springfield")
                .shippingState("IL")
                .shippingZipCode("62701")
                .shippingCountry("USA")
                .orderItems(new ArrayList<>(List.of(orderItem)))
                .orderDate(LocalDateTime.now())
                .build();
        orderItem.setOrder(order);

        orderRequest = new OrderRequest();
        orderRequest.setShippingStreet("123 Main St");
        orderRequest.setShippingCity("Springfield");
        orderRequest.setShippingState("IL");
        orderRequest.setShippingZipCode("62701");
        orderRequest.setShippingCountry("USA");
    }

    @Test
    void placeOrder_Success() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(cartItemRepository.findByUserId(1L)).thenReturn(List.of(cartItem));
        when(productRepository.save(any(Product.class))).thenReturn(product);
        when(orderRepository.save(any(Order.class))).thenReturn(order);
        doNothing().when(cartItemRepository).deleteByUserId(1L);

        OrderResponse response = orderService.placeOrder(1L, orderRequest);

        assertThat(response.getUserId()).isEqualTo(1L);
        assertThat(response.getUsername()).isEqualTo("john");
        assertThat(response.getStatus()).isEqualTo(OrderStatus.PENDING);
        assertThat(response.getTotalAmount()).isEqualByComparingTo(new BigDecimal("159.98"));
        assertThat(response.getShippingStreet()).isEqualTo("123 Main St");
        assertThat(response.getItems()).hasSize(1);

        verify(productRepository).save(any(Product.class));
        verify(cartItemRepository).deleteByUserId(1L);
    }

    @Test
    void placeOrder_ReducesStock() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(cartItemRepository.findByUserId(1L)).thenReturn(List.of(cartItem));
        when(productRepository.save(any(Product.class))).thenReturn(product);
        when(orderRepository.save(any(Order.class))).thenReturn(order);
        doNothing().when(cartItemRepository).deleteByUserId(1L);

        orderService.placeOrder(1L, orderRequest);

        assertThat(product.getStockQuantity()).isEqualTo(48);
        verify(productRepository).save(product);
    }

    @Test
    void placeOrder_MultipleItems_Success() {
        Product product2 = Product.builder()
                .id(2L)
                .name("USB-C Hub")
                .price(new BigDecimal("49.99"))
                .stockQuantity(75)
                .active(true)
                .createdAt(LocalDateTime.now())
                .build();

        CartItem cartItem2 = CartItem.builder()
                .id(2L)
                .user(user)
                .product(product2)
                .quantity(1)
                .build();

        OrderItem orderItem2 = OrderItem.builder()
                .id(2L)
                .product(product2)
                .quantity(1)
                .unitPrice(new BigDecimal("49.99"))
                .subtotal(new BigDecimal("49.99"))
                .build();

        Order multiItemOrder = Order.builder()
                .id(1L)
                .user(user)
                .status(OrderStatus.PENDING)
                .totalAmount(new BigDecimal("209.97"))
                .orderItems(new ArrayList<>(Arrays.asList(order.getOrderItems().get(0), orderItem2)))
                .orderDate(LocalDateTime.now())
                .build();

        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(cartItemRepository.findByUserId(1L)).thenReturn(Arrays.asList(cartItem, cartItem2));
        when(productRepository.save(any(Product.class))).thenAnswer(i -> i.getArgument(0));
        when(orderRepository.save(any(Order.class))).thenReturn(multiItemOrder);
        doNothing().when(cartItemRepository).deleteByUserId(1L);

        OrderResponse response = orderService.placeOrder(1L, orderRequest);

        assertThat(response.getItems()).hasSize(2);
        verify(productRepository, times(2)).save(any(Product.class));
    }

    @Test
    void placeOrder_UserNotFound_ThrowsException() {
        when(userRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> orderService.placeOrder(99L, orderRequest))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void placeOrder_EmptyCart_ThrowsBadRequest() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(cartItemRepository.findByUserId(1L)).thenReturn(List.of());

        assertThatThrownBy(() -> orderService.placeOrder(1L, orderRequest))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Cart is empty");
    }

    @Test
    void placeOrder_InsufficientStock_ThrowsBadRequest() {
        product.setStockQuantity(1);
        cartItem.setQuantity(5);

        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(cartItemRepository.findByUserId(1L)).thenReturn(List.of(cartItem));

        assertThatThrownBy(() -> orderService.placeOrder(1L, orderRequest))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Insufficient stock");
    }

    @Test
    void getOrderById_Success() {
        when(orderRepository.findById(1L)).thenReturn(Optional.of(order));

        OrderResponse response = orderService.getOrderById(1L);

        assertThat(response.getId()).isEqualTo(1L);
        assertThat(response.getStatus()).isEqualTo(OrderStatus.PENDING);
        assertThat(response.getTotalAmount()).isEqualByComparingTo(new BigDecimal("159.98"));
    }

    @Test
    void getOrderById_NotFound_ThrowsException() {
        when(orderRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> orderService.getOrderById(99L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void getOrdersByUser_ReturnsPaginatedResults() {
        Pageable pageable = PageRequest.of(0, 10);
        Page<Order> orderPage = new PageImpl<>(List.of(order));
        when(orderRepository.findByUserId(eq(1L), eq(pageable))).thenReturn(orderPage);

        Page<OrderResponse> result = orderService.getOrdersByUser(1L, pageable);

        assertThat(result.getContent()).hasSize(1);
        assertThat(result.getContent().get(0).getUserId()).isEqualTo(1L);
    }

    @Test
    void updateOrderStatus_Success() {
        when(orderRepository.findById(1L)).thenReturn(Optional.of(order));
        when(orderRepository.save(any(Order.class))).thenReturn(order);

        OrderResponse response = orderService.updateOrderStatus(1L, OrderStatus.CONFIRMED);

        assertThat(response).isNotNull();
        verify(orderRepository).save(any(Order.class));
    }

    @Test
    void updateOrderStatus_CancelledOrder_ThrowsBadRequest() {
        order.setStatus(OrderStatus.CANCELLED);
        when(orderRepository.findById(1L)).thenReturn(Optional.of(order));

        assertThatThrownBy(() -> orderService.updateOrderStatus(1L, OrderStatus.CONFIRMED))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Cannot update a cancelled order");
    }

    @Test
    void updateOrderStatus_DeliveredOrder_ThrowsBadRequest() {
        order.setStatus(OrderStatus.DELIVERED);
        when(orderRepository.findById(1L)).thenReturn(Optional.of(order));

        assertThatThrownBy(() -> orderService.updateOrderStatus(1L, OrderStatus.CONFIRMED))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Cannot update a delivered order");
    }

    @Test
    void updateOrderStatus_NotFound_ThrowsException() {
        when(orderRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> orderService.updateOrderStatus(99L, OrderStatus.CONFIRMED))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void cancelOrder_Success() {
        when(orderRepository.findById(1L)).thenReturn(Optional.of(order));
        when(productRepository.save(any(Product.class))).thenReturn(product);
        when(orderRepository.save(any(Order.class))).thenReturn(order);

        OrderResponse response = orderService.cancelOrder(1L);

        assertThat(response).isNotNull();
        verify(productRepository).save(any(Product.class));
        verify(orderRepository).save(any(Order.class));
    }

    @Test
    void cancelOrder_RestoresStock() {
        product.setStockQuantity(48);
        when(orderRepository.findById(1L)).thenReturn(Optional.of(order));
        when(productRepository.save(any(Product.class))).thenReturn(product);
        when(orderRepository.save(any(Order.class))).thenReturn(order);

        orderService.cancelOrder(1L);

        assertThat(product.getStockQuantity()).isEqualTo(50);
    }

    @Test
    void cancelOrder_ShippedOrder_ThrowsBadRequest() {
        order.setStatus(OrderStatus.SHIPPED);
        when(orderRepository.findById(1L)).thenReturn(Optional.of(order));

        assertThatThrownBy(() -> orderService.cancelOrder(1L))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Cannot cancel order");
    }

    @Test
    void cancelOrder_DeliveredOrder_ThrowsBadRequest() {
        order.setStatus(OrderStatus.DELIVERED);
        when(orderRepository.findById(1L)).thenReturn(Optional.of(order));

        assertThatThrownBy(() -> orderService.cancelOrder(1L))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Cannot cancel order");
    }

    @Test
    void cancelOrder_NotFound_ThrowsException() {
        when(orderRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> orderService.cancelOrder(99L))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}

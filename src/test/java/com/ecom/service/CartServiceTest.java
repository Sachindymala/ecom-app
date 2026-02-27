package com.ecom.service;

import com.ecom.dto.CartItemRequest;
import com.ecom.dto.CartItemResponse;
import com.ecom.entity.CartItem;
import com.ecom.entity.Product;
import com.ecom.entity.Role;
import com.ecom.entity.User;
import com.ecom.exception.BadRequestException;
import com.ecom.exception.ResourceNotFoundException;
import com.ecom.repository.CartItemRepository;
import com.ecom.repository.ProductRepository;
import com.ecom.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CartServiceTest {

    @Mock
    private CartItemRepository cartItemRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private ProductRepository productRepository;

    @InjectMocks
    private CartService cartService;

    private User user;
    private Product product;
    private CartItem cartItem;
    private CartItemRequest cartItemRequest;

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

        cartItemRequest = new CartItemRequest();
        cartItemRequest.setProductId(1L);
        cartItemRequest.setQuantity(2);
    }

    @Test
    void getCartItems_Success() {
        Product product2 = Product.builder()
                .id(2L)
                .name("USB-C Hub")
                .price(new BigDecimal("49.99"))
                .stockQuantity(75)
                .active(true)
                .build();

        CartItem cartItem2 = CartItem.builder()
                .id(2L)
                .user(user)
                .product(product2)
                .quantity(1)
                .build();

        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(cartItemRepository.findByUserId(1L)).thenReturn(Arrays.asList(cartItem, cartItem2));

        List<CartItemResponse> result = cartService.getCartItems(1L);

        assertThat(result).hasSize(2);
        assertThat(result.get(0).getProductName()).isEqualTo("Wireless Headphones");
        assertThat(result.get(0).getQuantity()).isEqualTo(2);
        assertThat(result.get(0).getSubtotal()).isEqualByComparingTo(new BigDecimal("159.98"));
        assertThat(result.get(1).getProductName()).isEqualTo("USB-C Hub");
    }

    @Test
    void getCartItems_EmptyCart() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(cartItemRepository.findByUserId(1L)).thenReturn(List.of());

        List<CartItemResponse> result = cartService.getCartItems(1L);

        assertThat(result).isEmpty();
    }

    @Test
    void getCartItems_UserNotFound_ThrowsException() {
        when(userRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> cartService.getCartItems(99L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void addToCart_NewItem_Success() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(productRepository.findById(1L)).thenReturn(Optional.of(product));
        when(cartItemRepository.findByUserIdAndProductId(1L, 1L)).thenReturn(Optional.empty());
        when(cartItemRepository.save(any(CartItem.class))).thenReturn(cartItem);

        CartItemResponse response = cartService.addToCart(1L, cartItemRequest);

        assertThat(response.getProductId()).isEqualTo(1L);
        assertThat(response.getQuantity()).isEqualTo(2);
        assertThat(response.getProductName()).isEqualTo("Wireless Headphones");
        verify(cartItemRepository).save(any(CartItem.class));
    }

    @Test
    void addToCart_ExistingItem_IncrementsQuantity() {
        CartItem existingItem = CartItem.builder()
                .id(1L)
                .user(user)
                .product(product)
                .quantity(3)
                .build();

        CartItem updatedItem = CartItem.builder()
                .id(1L)
                .user(user)
                .product(product)
                .quantity(5)
                .build();

        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(productRepository.findById(1L)).thenReturn(Optional.of(product));
        when(cartItemRepository.findByUserIdAndProductId(1L, 1L)).thenReturn(Optional.of(existingItem));
        when(cartItemRepository.save(existingItem)).thenReturn(updatedItem);

        CartItemResponse response = cartService.addToCart(1L, cartItemRequest);

        assertThat(response.getQuantity()).isEqualTo(5);
    }

    @Test
    void addToCart_UserNotFound_ThrowsException() {
        when(userRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> cartService.addToCart(99L, cartItemRequest))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void addToCart_ProductNotFound_ThrowsException() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(productRepository.findById(1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> cartService.addToCart(1L, cartItemRequest))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void addToCart_InactiveProduct_ThrowsBadRequest() {
        product.setActive(false);
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(productRepository.findById(1L)).thenReturn(Optional.of(product));

        assertThatThrownBy(() -> cartService.addToCart(1L, cartItemRequest))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Product is not available");
    }

    @Test
    void addToCart_InsufficientStock_ThrowsBadRequest() {
        product.setStockQuantity(1);
        cartItemRequest.setQuantity(5);

        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(productRepository.findById(1L)).thenReturn(Optional.of(product));

        assertThatThrownBy(() -> cartService.addToCart(1L, cartItemRequest))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Insufficient stock");
    }

    @Test
    void updateCartItem_Success() {
        when(cartItemRepository.findByUserIdAndProductId(1L, 1L)).thenReturn(Optional.of(cartItem));

        CartItem updatedCartItem = CartItem.builder()
                .id(1L)
                .user(user)
                .product(product)
                .quantity(5)
                .build();
        when(cartItemRepository.save(any(CartItem.class))).thenReturn(updatedCartItem);

        CartItemResponse response = cartService.updateCartItem(1L, 1L, 5);

        assertThat(response.getQuantity()).isEqualTo(5);
        verify(cartItemRepository).save(any(CartItem.class));
    }

    @Test
    void updateCartItem_NotFound_ThrowsException() {
        when(cartItemRepository.findByUserIdAndProductId(1L, 99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> cartService.updateCartItem(1L, 99L, 3))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void updateCartItem_InsufficientStock_ThrowsBadRequest() {
        when(cartItemRepository.findByUserIdAndProductId(1L, 1L)).thenReturn(Optional.of(cartItem));

        assertThatThrownBy(() -> cartService.updateCartItem(1L, 1L, 100))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Insufficient stock");
    }

    @Test
    void removeFromCart_Success() {
        doNothing().when(cartItemRepository).deleteByUserIdAndProductId(1L, 1L);

        cartService.removeFromCart(1L, 1L);

        verify(cartItemRepository).deleteByUserIdAndProductId(1L, 1L);
    }

    @Test
    void clearCart_Success() {
        doNothing().when(cartItemRepository).deleteByUserId(1L);

        cartService.clearCart(1L);

        verify(cartItemRepository).deleteByUserId(1L);
    }
}

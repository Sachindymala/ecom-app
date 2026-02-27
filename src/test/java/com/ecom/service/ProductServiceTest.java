package com.ecom.service;

import com.ecom.dto.ProductRequest;
import com.ecom.dto.ProductResponse;
import com.ecom.entity.Category;
import com.ecom.entity.Product;
import com.ecom.exception.ResourceNotFoundException;
import com.ecom.repository.CategoryRepository;
import com.ecom.repository.ProductRepository;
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
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProductServiceTest {

    @Mock
    private ProductRepository productRepository;

    @Mock
    private CategoryRepository categoryRepository;

    @InjectMocks
    private ProductService productService;

    private Product product;
    private Category category;
    private ProductRequest productRequest;

    @BeforeEach
    void setUp() {
        category = Category.builder()
                .id(1L)
                .name("Electronics")
                .build();

        product = Product.builder()
                .id(1L)
                .name("Wireless Headphones")
                .description("High quality headphones")
                .price(new BigDecimal("79.99"))
                .stockQuantity(50)
                .imageUrl("http://example.com/headphones.jpg")
                .sku("WH-001")
                .active(true)
                .category(category)
                .createdAt(LocalDateTime.now())
                .build();

        productRequest = new ProductRequest();
        productRequest.setName("Wireless Headphones");
        productRequest.setDescription("High quality headphones");
        productRequest.setPrice(new BigDecimal("79.99"));
        productRequest.setStockQuantity(50);
        productRequest.setImageUrl("http://example.com/headphones.jpg");
        productRequest.setSku("WH-001");
        productRequest.setActive(true);
        productRequest.setCategoryId(1L);
    }

    @Test
    void createProduct_WithCategory_Success() {
        when(categoryRepository.findById(1L)).thenReturn(Optional.of(category));
        when(productRepository.save(any(Product.class))).thenReturn(product);

        ProductResponse response = productService.createProduct(productRequest);

        assertThat(response.getName()).isEqualTo("Wireless Headphones");
        assertThat(response.getPrice()).isEqualByComparingTo(new BigDecimal("79.99"));
        assertThat(response.getCategoryName()).isEqualTo("Electronics");
        verify(productRepository).save(any(Product.class));
    }

    @Test
    void createProduct_WithoutCategory_Success() {
        productRequest.setCategoryId(null);

        Product productNoCategory = Product.builder()
                .id(2L)
                .name("Wireless Headphones")
                .price(new BigDecimal("79.99"))
                .stockQuantity(50)
                .active(true)
                .createdAt(LocalDateTime.now())
                .build();

        when(productRepository.save(any(Product.class))).thenReturn(productNoCategory);

        ProductResponse response = productService.createProduct(productRequest);

        assertThat(response.getName()).isEqualTo("Wireless Headphones");
        assertThat(response.getCategoryId()).isNull();
        assertThat(response.getCategoryName()).isNull();
        verify(categoryRepository, never()).findById(any());
    }

    @Test
    void createProduct_CategoryNotFound_ThrowsException() {
        when(categoryRepository.findById(1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> productService.createProduct(productRequest))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void getAllProducts_ReturnsPaginatedResults() {
        Pageable pageable = PageRequest.of(0, 10);
        Page<Product> productPage = new PageImpl<>(List.of(product));
        when(productRepository.findByActiveTrue(pageable)).thenReturn(productPage);

        Page<ProductResponse> result = productService.getAllProducts(pageable);

        assertThat(result.getContent()).hasSize(1);
        assertThat(result.getContent().get(0).getName()).isEqualTo("Wireless Headphones");
    }

    @Test
    void getAllProducts_EmptyPage() {
        Pageable pageable = PageRequest.of(0, 10);
        Page<Product> emptyPage = new PageImpl<>(List.of());
        when(productRepository.findByActiveTrue(pageable)).thenReturn(emptyPage);

        Page<ProductResponse> result = productService.getAllProducts(pageable);

        assertThat(result.getContent()).isEmpty();
    }

    @Test
    void getProductById_Success() {
        when(productRepository.findById(1L)).thenReturn(Optional.of(product));

        ProductResponse response = productService.getProductById(1L);

        assertThat(response.getId()).isEqualTo(1L);
        assertThat(response.getName()).isEqualTo("Wireless Headphones");
        assertThat(response.isActive()).isTrue();
    }

    @Test
    void getProductById_NotFound_ThrowsException() {
        when(productRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> productService.getProductById(99L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void getProductsByCategory_ReturnsPaginatedResults() {
        Pageable pageable = PageRequest.of(0, 10);
        Page<Product> productPage = new PageImpl<>(List.of(product));
        when(productRepository.findByCategoryId(eq(1L), eq(pageable))).thenReturn(productPage);

        Page<ProductResponse> result = productService.getProductsByCategory(1L, pageable);

        assertThat(result.getContent()).hasSize(1);
        assertThat(result.getContent().get(0).getCategoryId()).isEqualTo(1L);
    }

    @Test
    void searchProducts_ReturnsMatchingProducts() {
        Pageable pageable = PageRequest.of(0, 10);
        Page<Product> productPage = new PageImpl<>(List.of(product));
        when(productRepository.searchProducts(eq("headphones"), eq(pageable))).thenReturn(productPage);

        Page<ProductResponse> result = productService.searchProducts("headphones", pageable);

        assertThat(result.getContent()).hasSize(1);
        assertThat(result.getContent().get(0).getName()).contains("Headphones");
    }

    @Test
    void updateProduct_Success() {
        ProductRequest updateRequest = new ProductRequest();
        updateRequest.setName("Updated Headphones");
        updateRequest.setDescription("Updated description");
        updateRequest.setPrice(new BigDecimal("99.99"));
        updateRequest.setStockQuantity(100);
        updateRequest.setActive(true);
        updateRequest.setCategoryId(1L);

        Product updatedProduct = Product.builder()
                .id(1L)
                .name("Updated Headphones")
                .price(new BigDecimal("99.99"))
                .stockQuantity(100)
                .active(true)
                .category(category)
                .createdAt(LocalDateTime.now())
                .build();

        when(productRepository.findById(1L)).thenReturn(Optional.of(product));
        when(categoryRepository.findById(1L)).thenReturn(Optional.of(category));
        when(productRepository.save(any(Product.class))).thenReturn(updatedProduct);

        ProductResponse response = productService.updateProduct(1L, updateRequest);

        assertThat(response.getName()).isEqualTo("Updated Headphones");
        assertThat(response.getPrice()).isEqualByComparingTo(new BigDecimal("99.99"));
    }

    @Test
    void updateProduct_NotFound_ThrowsException() {
        when(productRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> productService.updateProduct(99L, productRequest))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void updateProduct_CategoryNotFound_ThrowsException() {
        when(productRepository.findById(1L)).thenReturn(Optional.of(product));
        when(categoryRepository.findById(1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> productService.updateProduct(1L, productRequest))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void deleteProduct_SoftDeletesProduct() {
        when(productRepository.findById(1L)).thenReturn(Optional.of(product));
        when(productRepository.save(any(Product.class))).thenReturn(product);

        productService.deleteProduct(1L);

        assertThat(product.isActive()).isFalse();
        verify(productRepository).save(product);
    }

    @Test
    void deleteProduct_NotFound_ThrowsException() {
        when(productRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> productService.deleteProduct(99L))
                .isInstanceOf(ResourceNotFoundException.class);

        verify(productRepository, never()).save(any());
    }
}

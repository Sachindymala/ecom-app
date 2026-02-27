package com.ecom.config;

import com.ecom.entity.*;
import com.ecom.repository.CategoryRepository;
import com.ecom.repository.ProductRepository;
import com.ecom.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Arrays;

@Component
@RequiredArgsConstructor
@Slf4j
public class DataInitializer implements CommandLineRunner {

    private final UserRepository userRepository;
    private final CategoryRepository categoryRepository;
    private final ProductRepository productRepository;

    @Override
    public void run(String... args) {
        if (userRepository.count() > 0) return;

        log.info("Loading sample data...");

        // Users
        userRepository.saveAll(Arrays.asList(
                User.builder().username("admin").email("admin@ecom.com")
                        .password("admin123").firstName("Admin").lastName("User")
                        .role(Role.ADMIN).build(),
                User.builder().username("john").email("john@example.com")
                        .password("password123").firstName("John").lastName("Doe")
                        .phone("555-0100").role(Role.CUSTOMER).build()
        ));

        // Categories
        Category electronics = categoryRepository.save(
                Category.builder().name("Electronics").description("Electronic devices and gadgets").build());
        Category clothing = categoryRepository.save(
                Category.builder().name("Clothing").description("Fashion and apparel").build());
        Category books = categoryRepository.save(
                Category.builder().name("Books").description("Books and literature").build());

        // Products
        productRepository.saveAll(Arrays.asList(
                Product.builder().name("Wireless Headphones")
                        .description("Noise-cancelling Bluetooth headphones")
                        .price(new BigDecimal("79.99")).stockQuantity(50)
                        .sku("ELEC-001").category(electronics).active(true).build(),
                Product.builder().name("USB-C Hub")
                        .description("7-in-1 USB-C hub with HDMI")
                        .price(new BigDecimal("49.99")).stockQuantity(75)
                        .sku("ELEC-002").category(electronics).active(true).build(),
                Product.builder().name("Classic T-Shirt")
                        .description("100% cotton classic fit t-shirt")
                        .price(new BigDecimal("24.99")).stockQuantity(150)
                        .sku("CLTH-001").category(clothing).active(true).build(),
                Product.builder().name("Running Shoes")
                        .description("Lightweight breathable running shoes")
                        .price(new BigDecimal("89.99")).stockQuantity(60)
                        .sku("CLTH-002").category(clothing).active(true).build(),
                Product.builder().name("Java Programming")
                        .description("Complete guide to Java programming")
                        .price(new BigDecimal("44.99")).stockQuantity(40)
                        .sku("BOOK-001").category(books).active(true).build(),
                Product.builder().name("Design Patterns")
                        .description("Elements of Reusable Object-Oriented Software")
                        .price(new BigDecimal("39.99")).stockQuantity(35)
                        .sku("BOOK-002").category(books).active(true).build()
        ));

        log.info("Sample data loaded: 2 users, 3 categories, 6 products");
    }
}

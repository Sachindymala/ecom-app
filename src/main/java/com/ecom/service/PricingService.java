package com.ecom.service;

import com.ecom.exception.BadRequestException;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;

@Service
public class PricingService {

    private static final BigDecimal DEFAULT_TAX_RATE = new BigDecimal("0.10"); // 10%
    private static final BigDecimal FREE_SHIPPING_THRESHOLD = new BigDecimal("100.00");
    private static final BigDecimal FLAT_SHIPPING_COST = new BigDecimal("9.99");

    private static final Map<String, BigDecimal> STATE_TAX_RATES = Map.of(
            "CA", new BigDecimal("0.0725"),
            "TX", new BigDecimal("0.0625"),
            "NY", new BigDecimal("0.08"),
            "FL", new BigDecimal("0.06"),
            "IL", new BigDecimal("0.0625"),
            "WA", new BigDecimal("0.065"),
            "OR", BigDecimal.ZERO
    );

    /**
     * Calculates tax amount for a given price and tax rate.
     */
    public BigDecimal calculateTax(BigDecimal price, BigDecimal taxRate) {
        validatePositive(price, "Price");
        if (taxRate == null) {
            taxRate = DEFAULT_TAX_RATE;
        }
        if (taxRate.compareTo(BigDecimal.ZERO) < 0 || taxRate.compareTo(BigDecimal.ONE) > 0) {
            throw new BadRequestException("Tax rate must be between 0 and 1");
        }
        return price.multiply(taxRate).setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * Returns the tax rate for a given US state code.
     * Falls back to default rate for unknown states.
     */
    public BigDecimal getTaxRateByState(String stateCode) {
        if (stateCode == null || stateCode.isBlank()) {
            return DEFAULT_TAX_RATE;
        }
        return STATE_TAX_RATES.getOrDefault(stateCode.toUpperCase(), DEFAULT_TAX_RATE);
    }

    /**
     * Calculates the total price including tax for a given state.
     */
    public BigDecimal calculatePriceWithTax(BigDecimal price, String stateCode) {
        validatePositive(price, "Price");
        BigDecimal taxRate = getTaxRateByState(stateCode);
        BigDecimal tax = calculateTax(price, taxRate);
        return price.add(tax).setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * Applies a percentage discount (0-100) to a price.
     */
    public BigDecimal applyPercentageDiscount(BigDecimal price, BigDecimal discountPercent) {
        validatePositive(price, "Price");
        if (discountPercent == null || discountPercent.compareTo(BigDecimal.ZERO) < 0
                || discountPercent.compareTo(new BigDecimal("100")) > 0) {
            throw new BadRequestException("Discount percent must be between 0 and 100");
        }
        BigDecimal discountMultiplier = BigDecimal.ONE.subtract(
                discountPercent.divide(new BigDecimal("100"), 4, RoundingMode.HALF_UP));
        return price.multiply(discountMultiplier).setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * Applies a flat discount amount to a price. Result is never below zero.
     */
    public BigDecimal applyFlatDiscount(BigDecimal price, BigDecimal discountAmount) {
        validatePositive(price, "Price");
        if (discountAmount == null || discountAmount.compareTo(BigDecimal.ZERO) < 0) {
            throw new BadRequestException("Discount amount must not be negative");
        }
        BigDecimal result = price.subtract(discountAmount);
        return result.compareTo(BigDecimal.ZERO) < 0
                ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
                : result.setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * Calculates the line item subtotal: unit price * quantity.
     */
    public BigDecimal calculateSubtotal(BigDecimal unitPrice, int quantity) {
        validatePositive(unitPrice, "Unit price");
        if (quantity <= 0) {
            throw new BadRequestException("Quantity must be greater than zero");
        }
        return unitPrice.multiply(BigDecimal.valueOf(quantity)).setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * Calculates the cart total from a list of line subtotals.
     */
    public BigDecimal calculateCartTotal(List<BigDecimal> subtotals) {
        if (subtotals == null || subtotals.isEmpty()) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        return subtotals.stream()
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * Calculates shipping cost. Free shipping for orders above threshold.
     */
    public BigDecimal calculateShippingCost(BigDecimal orderTotal) {
        if (orderTotal == null || orderTotal.compareTo(BigDecimal.ZERO) <= 0) {
            return FLAT_SHIPPING_COST;
        }
        return orderTotal.compareTo(FREE_SHIPPING_THRESHOLD) >= 0
                ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
                : FLAT_SHIPPING_COST;
    }

    /**
     * Calculates the final order total: subtotal + tax + shipping - discount.
     */
    public BigDecimal calculateOrderTotal(BigDecimal subtotal, String stateCode, BigDecimal discountAmount) {
        validatePositive(subtotal, "Subtotal");

        BigDecimal tax = calculateTax(subtotal, getTaxRateByState(stateCode));
        BigDecimal shipping = calculateShippingCost(subtotal);

        BigDecimal total = subtotal.add(tax).add(shipping);

        if (discountAmount != null && discountAmount.compareTo(BigDecimal.ZERO) > 0) {
            total = total.subtract(discountAmount);
            if (total.compareTo(BigDecimal.ZERO) < 0) {
                total = BigDecimal.ZERO;
            }
        }

        return total.setScale(2, RoundingMode.HALF_UP);
    }

    private void validatePositive(BigDecimal value, String fieldName) {
        if (value == null || value.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BadRequestException(fieldName + " must be greater than zero");
        }
    }
}

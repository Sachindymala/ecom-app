package com.ecom.service;

import com.ecom.exception.BadRequestException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PricingServiceTest {

    private PricingService pricingService;

    @BeforeEach
    void setUp() {
        pricingService = new PricingService();
    }

    // ========== Tax Calculation Tests ==========

    @Nested
    class CalculateTaxTests {

        @Test
        void calculateTax_WithExplicitRate() {
            BigDecimal tax = pricingService.calculateTax(
                    new BigDecimal("100.00"), new BigDecimal("0.08"));
            assertThat(tax).isEqualByComparingTo(new BigDecimal("8.00"));
        }

        @Test
        void calculateTax_WithNullRate_UsesDefault10Percent() {
            BigDecimal tax = pricingService.calculateTax(new BigDecimal("200.00"), null);
            assertThat(tax).isEqualByComparingTo(new BigDecimal("20.00"));
        }

        @Test
        void calculateTax_ZeroTaxRate() {
            BigDecimal tax = pricingService.calculateTax(
                    new BigDecimal("50.00"), BigDecimal.ZERO);
            assertThat(tax).isEqualByComparingTo(BigDecimal.ZERO);
        }

        @Test
        void calculateTax_MaxTaxRate_100Percent() {
            BigDecimal tax = pricingService.calculateTax(
                    new BigDecimal("50.00"), BigDecimal.ONE);
            assertThat(tax).isEqualByComparingTo(new BigDecimal("50.00"));
        }

        @Test
        void calculateTax_RoundsToTwoDecimalPlaces() {
            // 33.33 * 0.07 = 2.3331 -> rounds to 2.33
            BigDecimal tax = pricingService.calculateTax(
                    new BigDecimal("33.33"), new BigDecimal("0.07"));
            assertThat(tax).isEqualByComparingTo(new BigDecimal("2.33"));
        }

        @Test
        void calculateTax_RoundsHalfUp() {
            // 10.05 * 0.10 = 1.005 -> rounds to 1.01 (HALF_UP)
            BigDecimal tax = pricingService.calculateTax(
                    new BigDecimal("10.05"), new BigDecimal("0.10"));
            assertThat(tax).isEqualByComparingTo(new BigDecimal("1.01"));
        }

        @Test
        void calculateTax_NullPrice_ThrowsBadRequest() {
            assertThatThrownBy(() -> pricingService.calculateTax(null, new BigDecimal("0.10")))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessageContaining("Price must be greater than zero");
        }

        @Test
        void calculateTax_ZeroPrice_ThrowsBadRequest() {
            assertThatThrownBy(() -> pricingService.calculateTax(
                    BigDecimal.ZERO, new BigDecimal("0.10")))
                    .isInstanceOf(BadRequestException.class);
        }

        @Test
        void calculateTax_NegativePrice_ThrowsBadRequest() {
            assertThatThrownBy(() -> pricingService.calculateTax(
                    new BigDecimal("-10.00"), new BigDecimal("0.10")))
                    .isInstanceOf(BadRequestException.class);
        }

        @Test
        void calculateTax_NegativeTaxRate_ThrowsBadRequest() {
            assertThatThrownBy(() -> pricingService.calculateTax(
                    new BigDecimal("100.00"), new BigDecimal("-0.05")))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessageContaining("Tax rate must be between 0 and 1");
        }

        @Test
        void calculateTax_TaxRateOver100Percent_ThrowsBadRequest() {
            assertThatThrownBy(() -> pricingService.calculateTax(
                    new BigDecimal("100.00"), new BigDecimal("1.50")))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessageContaining("Tax rate must be between 0 and 1");
        }
    }

    // ========== State Tax Rate Tests ==========

    @Nested
    class GetTaxRateByStateTests {

        @ParameterizedTest
        @CsvSource({
                "CA, 0.0725",
                "TX, 0.0625",
                "NY, 0.08",
                "FL, 0.06",
                "IL, 0.0625",
                "WA, 0.065",
                "OR, 0"
        })
        void getTaxRateByState_KnownStates(String state, String expectedRate) {
            BigDecimal rate = pricingService.getTaxRateByState(state);
            assertThat(rate).isEqualByComparingTo(new BigDecimal(expectedRate));
        }

        @Test
        void getTaxRateByState_UnknownState_ReturnsDefault() {
            BigDecimal rate = pricingService.getTaxRateByState("ZZ");
            assertThat(rate).isEqualByComparingTo(new BigDecimal("0.10"));
        }

        @Test
        void getTaxRateByState_LowerCase_StillWorks() {
            BigDecimal rate = pricingService.getTaxRateByState("ca");
            assertThat(rate).isEqualByComparingTo(new BigDecimal("0.0725"));
        }

        @ParameterizedTest
        @NullAndEmptySource
        @ValueSource(strings = {"  "})
        void getTaxRateByState_NullOrBlank_ReturnsDefault(String state) {
            BigDecimal rate = pricingService.getTaxRateByState(state);
            assertThat(rate).isEqualByComparingTo(new BigDecimal("0.10"));
        }
    }

    // ========== Price With Tax Tests ==========

    @Nested
    class CalculatePriceWithTaxTests {

        @Test
        void calculatePriceWithTax_California() {
            // 100 + (100 * 0.0725) = 107.25
            BigDecimal total = pricingService.calculatePriceWithTax(
                    new BigDecimal("100.00"), "CA");
            assertThat(total).isEqualByComparingTo(new BigDecimal("107.25"));
        }

        @Test
        void calculatePriceWithTax_Oregon_NoTax() {
            BigDecimal total = pricingService.calculatePriceWithTax(
                    new BigDecimal("100.00"), "OR");
            assertThat(total).isEqualByComparingTo(new BigDecimal("100.00"));
        }

        @Test
        void calculatePriceWithTax_UnknownState_UsesDefault() {
            // 50 + (50 * 0.10) = 55.00
            BigDecimal total = pricingService.calculatePriceWithTax(
                    new BigDecimal("50.00"), "ZZ");
            assertThat(total).isEqualByComparingTo(new BigDecimal("55.00"));
        }

        @Test
        void calculatePriceWithTax_NullPrice_ThrowsBadRequest() {
            assertThatThrownBy(() -> pricingService.calculatePriceWithTax(null, "CA"))
                    .isInstanceOf(BadRequestException.class);
        }
    }

    // ========== Percentage Discount Tests ==========

    @Nested
    class ApplyPercentageDiscountTests {

        @Test
        void applyPercentageDiscount_10Percent() {
            BigDecimal result = pricingService.applyPercentageDiscount(
                    new BigDecimal("100.00"), new BigDecimal("10"));
            assertThat(result).isEqualByComparingTo(new BigDecimal("90.00"));
        }

        @Test
        void applyPercentageDiscount_50Percent() {
            BigDecimal result = pricingService.applyPercentageDiscount(
                    new BigDecimal("79.99"), new BigDecimal("50"));
            assertThat(result).isEqualByComparingTo(new BigDecimal("40.00"));
        }

        @Test
        void applyPercentageDiscount_100Percent_FreeItem() {
            BigDecimal result = pricingService.applyPercentageDiscount(
                    new BigDecimal("49.99"), new BigDecimal("100"));
            assertThat(result).isEqualByComparingTo(BigDecimal.ZERO);
        }

        @Test
        void applyPercentageDiscount_ZeroPercent_NoChange() {
            BigDecimal result = pricingService.applyPercentageDiscount(
                    new BigDecimal("49.99"), BigDecimal.ZERO);
            assertThat(result).isEqualByComparingTo(new BigDecimal("49.99"));
        }

        @Test
        void applyPercentageDiscount_FractionalPercent() {
            // 200 * (1 - 0.155) = 200 * 0.845 = 169.00
            BigDecimal result = pricingService.applyPercentageDiscount(
                    new BigDecimal("200.00"), new BigDecimal("15.5"));
            assertThat(result).isEqualByComparingTo(new BigDecimal("169.00"));
        }

        @Test
        void applyPercentageDiscount_NullPercent_ThrowsBadRequest() {
            assertThatThrownBy(() -> pricingService.applyPercentageDiscount(
                    new BigDecimal("100.00"), null))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessageContaining("Discount percent must be between 0 and 100");
        }

        @Test
        void applyPercentageDiscount_NegativePercent_ThrowsBadRequest() {
            assertThatThrownBy(() -> pricingService.applyPercentageDiscount(
                    new BigDecimal("100.00"), new BigDecimal("-5")))
                    .isInstanceOf(BadRequestException.class);
        }

        @Test
        void applyPercentageDiscount_Over100Percent_ThrowsBadRequest() {
            assertThatThrownBy(() -> pricingService.applyPercentageDiscount(
                    new BigDecimal("100.00"), new BigDecimal("101")))
                    .isInstanceOf(BadRequestException.class);
        }

        @Test
        void applyPercentageDiscount_NullPrice_ThrowsBadRequest() {
            assertThatThrownBy(() -> pricingService.applyPercentageDiscount(
                    null, new BigDecimal("10")))
                    .isInstanceOf(BadRequestException.class);
        }
    }

    // ========== Flat Discount Tests ==========

    @Nested
    class ApplyFlatDiscountTests {

        @Test
        void applyFlatDiscount_NormalCase() {
            BigDecimal result = pricingService.applyFlatDiscount(
                    new BigDecimal("100.00"), new BigDecimal("15.00"));
            assertThat(result).isEqualByComparingTo(new BigDecimal("85.00"));
        }

        @Test
        void applyFlatDiscount_DiscountExceedsPrice_ReturnsZero() {
            BigDecimal result = pricingService.applyFlatDiscount(
                    new BigDecimal("10.00"), new BigDecimal("25.00"));
            assertThat(result).isEqualByComparingTo(BigDecimal.ZERO);
        }

        @Test
        void applyFlatDiscount_DiscountEqualsPrice_ReturnsZero() {
            BigDecimal result = pricingService.applyFlatDiscount(
                    new BigDecimal("50.00"), new BigDecimal("50.00"));
            assertThat(result).isEqualByComparingTo(BigDecimal.ZERO);
        }

        @Test
        void applyFlatDiscount_ZeroDiscount_ReturnsSamePrice() {
            BigDecimal result = pricingService.applyFlatDiscount(
                    new BigDecimal("79.99"), BigDecimal.ZERO);
            assertThat(result).isEqualByComparingTo(new BigDecimal("79.99"));
        }

        @Test
        void applyFlatDiscount_NullDiscount_ThrowsBadRequest() {
            assertThatThrownBy(() -> pricingService.applyFlatDiscount(
                    new BigDecimal("100.00"), null))
                    .isInstanceOf(BadRequestException.class);
        }

        @Test
        void applyFlatDiscount_NegativeDiscount_ThrowsBadRequest() {
            assertThatThrownBy(() -> pricingService.applyFlatDiscount(
                    new BigDecimal("100.00"), new BigDecimal("-10")))
                    .isInstanceOf(BadRequestException.class);
        }

        @Test
        void applyFlatDiscount_NullPrice_ThrowsBadRequest() {
            assertThatThrownBy(() -> pricingService.applyFlatDiscount(
                    null, new BigDecimal("10")))
                    .isInstanceOf(BadRequestException.class);
        }
    }

    // ========== Subtotal Calculation Tests ==========

    @Nested
    class CalculateSubtotalTests {

        @Test
        void calculateSubtotal_SingleItem() {
            BigDecimal result = pricingService.calculateSubtotal(new BigDecimal("79.99"), 1);
            assertThat(result).isEqualByComparingTo(new BigDecimal("79.99"));
        }

        @Test
        void calculateSubtotal_MultipleItems() {
            BigDecimal result = pricingService.calculateSubtotal(new BigDecimal("24.99"), 3);
            assertThat(result).isEqualByComparingTo(new BigDecimal("74.97"));
        }

        @Test
        void calculateSubtotal_LargeQuantity() {
            BigDecimal result = pricingService.calculateSubtotal(new BigDecimal("9.99"), 1000);
            assertThat(result).isEqualByComparingTo(new BigDecimal("9990.00"));
        }

        @Test
        void calculateSubtotal_ZeroQuantity_ThrowsBadRequest() {
            assertThatThrownBy(() -> pricingService.calculateSubtotal(new BigDecimal("10.00"), 0))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessageContaining("Quantity must be greater than zero");
        }

        @Test
        void calculateSubtotal_NegativeQuantity_ThrowsBadRequest() {
            assertThatThrownBy(() -> pricingService.calculateSubtotal(new BigDecimal("10.00"), -1))
                    .isInstanceOf(BadRequestException.class);
        }

        @Test
        void calculateSubtotal_NullPrice_ThrowsBadRequest() {
            assertThatThrownBy(() -> pricingService.calculateSubtotal(null, 2))
                    .isInstanceOf(BadRequestException.class);
        }
    }

    // ========== Cart Total Tests ==========

    @Nested
    class CalculateCartTotalTests {

        @Test
        void calculateCartTotal_MultipleItems() {
            List<BigDecimal> subtotals = Arrays.asList(
                    new BigDecimal("79.99"),
                    new BigDecimal("49.99"),
                    new BigDecimal("24.99"));
            BigDecimal total = pricingService.calculateCartTotal(subtotals);
            assertThat(total).isEqualByComparingTo(new BigDecimal("154.97"));
        }

        @Test
        void calculateCartTotal_SingleItem() {
            List<BigDecimal> subtotals = List.of(new BigDecimal("79.99"));
            BigDecimal total = pricingService.calculateCartTotal(subtotals);
            assertThat(total).isEqualByComparingTo(new BigDecimal("79.99"));
        }

        @Test
        void calculateCartTotal_EmptyList_ReturnsZero() {
            BigDecimal total = pricingService.calculateCartTotal(Collections.emptyList());
            assertThat(total).isEqualByComparingTo(BigDecimal.ZERO);
        }

        @Test
        void calculateCartTotal_NullList_ReturnsZero() {
            BigDecimal total = pricingService.calculateCartTotal(null);
            assertThat(total).isEqualByComparingTo(BigDecimal.ZERO);
        }
    }

    // ========== Shipping Cost Tests ==========

    @Nested
    class CalculateShippingCostTests {

        @Test
        void calculateShippingCost_BelowThreshold_ReturnsFlatRate() {
            BigDecimal shipping = pricingService.calculateShippingCost(new BigDecimal("50.00"));
            assertThat(shipping).isEqualByComparingTo(new BigDecimal("9.99"));
        }

        @Test
        void calculateShippingCost_ExactlyAtThreshold_FreeShipping() {
            BigDecimal shipping = pricingService.calculateShippingCost(new BigDecimal("100.00"));
            assertThat(shipping).isEqualByComparingTo(BigDecimal.ZERO);
        }

        @Test
        void calculateShippingCost_AboveThreshold_FreeShipping() {
            BigDecimal shipping = pricingService.calculateShippingCost(new BigDecimal("250.00"));
            assertThat(shipping).isEqualByComparingTo(BigDecimal.ZERO);
        }

        @Test
        void calculateShippingCost_JustBelowThreshold_ReturnsFlatRate() {
            BigDecimal shipping = pricingService.calculateShippingCost(new BigDecimal("99.99"));
            assertThat(shipping).isEqualByComparingTo(new BigDecimal("9.99"));
        }

        @Test
        void calculateShippingCost_NullTotal_ReturnsFlatRate() {
            BigDecimal shipping = pricingService.calculateShippingCost(null);
            assertThat(shipping).isEqualByComparingTo(new BigDecimal("9.99"));
        }

        @Test
        void calculateShippingCost_ZeroTotal_ReturnsFlatRate() {
            BigDecimal shipping = pricingService.calculateShippingCost(BigDecimal.ZERO);
            assertThat(shipping).isEqualByComparingTo(new BigDecimal("9.99"));
        }
    }

    // ========== Order Total Tests ==========

    @Nested
    class CalculateOrderTotalTests {

        @Test
        void calculateOrderTotal_WithTaxAndShipping_NoDiscount() {
            // subtotal=50, CA tax=50*0.0725=3.63, shipping=9.99 (under 100)
            // total = 50 + 3.63 + 9.99 = 63.62
            BigDecimal total = pricingService.calculateOrderTotal(
                    new BigDecimal("50.00"), "CA", null);
            assertThat(total).isEqualByComparingTo(new BigDecimal("63.62"));
        }

        @Test
        void calculateOrderTotal_FreeShipping_NoDiscount() {
            // subtotal=150, CA tax=150*0.0725=10.88, shipping=0 (over 100)
            // total = 150 + 10.88 + 0 = 160.88
            BigDecimal total = pricingService.calculateOrderTotal(
                    new BigDecimal("150.00"), "CA", null);
            assertThat(total).isEqualByComparingTo(new BigDecimal("160.88"));
        }

        @Test
        void calculateOrderTotal_WithDiscount() {
            // subtotal=200, NY tax=200*0.08=16.00, shipping=0, discount=20
            // total = 200 + 16 + 0 - 20 = 196.00
            BigDecimal total = pricingService.calculateOrderTotal(
                    new BigDecimal("200.00"), "NY", new BigDecimal("20.00"));
            assertThat(total).isEqualByComparingTo(new BigDecimal("196.00"));
        }

        @Test
        void calculateOrderTotal_Oregon_NoTax() {
            // subtotal=150, OR tax=0, shipping=0 (over 100)
            // total = 150 + 0 + 0 = 150.00
            BigDecimal total = pricingService.calculateOrderTotal(
                    new BigDecimal("150.00"), "OR", null);
            assertThat(total).isEqualByComparingTo(new BigDecimal("150.00"));
        }

        @Test
        void calculateOrderTotal_DiscountExceedsTotal_ReturnsZero() {
            // subtotal=10, default tax=10*0.10=1.00, shipping=9.99, discount=500
            // total = max(0, 10 + 1 + 9.99 - 500) = 0
            BigDecimal total = pricingService.calculateOrderTotal(
                    new BigDecimal("10.00"), null, new BigDecimal("500.00"));
            assertThat(total).isEqualByComparingTo(BigDecimal.ZERO);
        }

        @Test
        void calculateOrderTotal_ZeroDiscount_SameAsNoDiscount() {
            BigDecimal withZero = pricingService.calculateOrderTotal(
                    new BigDecimal("100.00"), "TX", BigDecimal.ZERO);
            BigDecimal withNull = pricingService.calculateOrderTotal(
                    new BigDecimal("100.00"), "TX", null);
            assertThat(withZero).isEqualByComparingTo(withNull);
        }

        @Test
        void calculateOrderTotal_NullSubtotal_ThrowsBadRequest() {
            assertThatThrownBy(() -> pricingService.calculateOrderTotal(null, "CA", null))
                    .isInstanceOf(BadRequestException.class);
        }
    }
}

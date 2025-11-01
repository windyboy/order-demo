package me.windy.demo.order.adapter.incoming.http.dto

import io.micronaut.serde.annotation.Serdeable
import java.math.BigDecimal

/**
 * HTTP request DTO for placing an order.
 * Includes validation constraints to ensure data integrity.
 *
 * ## HTTP Adapter Layer
 * This DTO is part of the **inbound HTTP adapter**, translating HTTP requests
 * to domain commands via [OrderMapper].
 *
 * @property items List of items to order (must not be empty)
 * @property requestId Optional idempotency key for duplicate request detection
 *
 * @see me.windy.demo.order.adapter.incoming.http.mapper.OrderMapper
 * @see me.windy.demo.order.core.port.incoming.PlaceOrderCommand
 */
@Serdeable
data class PlaceOrderRequest(
    val items: List<Item>,
    val requestId: String? = null,
) {
    /**
     * Individual item in the order request.
     *
     * @property sku Product SKU identifier (must not be blank)
     * @property unitPrice Unit price in decimal format (must be non-negative)
     * @property quantity Number of items to order (must be positive)
     */
    @Serdeable
    data class Item(
        val sku: String,
        val unitPrice: BigDecimal,
        val quantity: Int,
    )
}

/**
 * HTTP response DTO for order placement result.
 * Returned when an order is successfully placed.
 *
 * @property orderId The unique identifier of the newly created order
 *
 * @see me.windy.demo.order.core.domain.OrderId
 */
@Serdeable
data class PlaceOrderResponse(
    val orderId: String,
)

/**
 * HTTP error response DTO.
 * Simple error structure for backward compatibility.
 * Modern API uses [ApiResponse.ErrorDetails] instead.
 *
 * @property message Human-readable error message
 * @property code Machine-readable error code
 *
 * @see me.windy.demo.order.adapter.incoming.http.dto.ApiResponse.ErrorDetails
 * @deprecated Use ApiResponse wrapper for consistent error structure
 */
data class ErrorResponse(
    val message: String,
    val code: String,
)

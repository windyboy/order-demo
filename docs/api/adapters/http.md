# Adapter Layer - HTTP Adapter

> **Architecture Layer**: Adapter Layer (Hexagonal Architecture - External Interface)

This document describes the HTTP REST API adapter that translates HTTP requests into use case commands and domain responses back to HTTP.

## Table of Contents

- [HTTP Adapter Overview](#http-adapter-overview)
- [OrderController](#ordercontroller)
- [DTOs](#dtos)
- [OrderMapper](#ordermapper)
- [ApiResponse](#apiresponse)

---

## HTTP Adapter Overview

The **HTTP adapter** is an **inbound adapter** that:

- Exposes REST API endpoints
- Translates HTTP requests to domain commands
- Maps domain results to HTTP responses
- Handles HTTP-specific concerns (status codes, content-type)
- **Depends on ports**, not domain or application directly

**Key Principle**: The adapter adapts HTTP to the application core, not vice versa.

---

## OrderController

**Package**: `me.windy.demo.order.adapter.incoming.http`

**File**: `OrderController.kt`

### Overview

HTTP REST controller for order operations. Translates HTTP requests to use case commands and domain responses back to HTTP with appropriate status codes.

**Responsibilities**:
- Handle HTTP POST /orders endpoint
- Validate and map request DTOs
- Execute use case via port interface
- Map results/errors to HTTP responses
- Log requests and errors

### Class Definition

```kotlin
@Controller("/orders")
class OrderController(
    private val placeOrderUseCase: PlaceOrderUseCase,
    private val mapper: OrderMapper
)
```

### Dependencies

| Dependency | Type | Purpose |
|------------|------|---------|
| `placeOrderUseCase` | `PlaceOrderUseCase` (Port) | Execute place order use case |
| `mapper` | `OrderMapper` | Transform between DTOs and domain |

**Note**: Controller depends on the **port interface**, not the handler implementation (dependency inversion).

### Endpoints

#### POST /orders

Places a new order.

**Request**:
```http
POST /orders
Content-Type: application/json

{
  "items": [
    {
      "sku": "APPLE-001",
      "unitPrice": 5.99,
      "quantity": 3
    },
    {
      "sku": "BANANA-002",
      "unitPrice": 2.49,
      "quantity": 5
    }
  ],
  "requestId": "optional-idempotency-key"
}
```

**Success Response (201 Created)**:
```http
HTTP/1.1 201 Created
Content-Type: application/json

{
  "success": true,
  "data": {
    "orderId": "550e8400-e29b-41d4-a716-446655440000"
  },
  "error": null
}
```

**Error Response (409 Conflict - Insufficient Stock)**:
```http
HTTP/1.1 409 Conflict
Content-Type: application/json

{
  "success": false,
  "data": null,
  "error": {
    "code": "INSUFFICIENT_STOCK",
    "message": "Items out of stock: SKU-001, SKU-002",
    "details": ["SKU-001", "SKU-002"]
  }
}
```

**Error Response (400 Bad Request - Invalid Order)**:
```http
HTTP/1.1 400 Bad Request
Content-Type: application/json

{
  "success": false,
  "data": null,
  "error": {
    "code": "INVALID_ORDER",
    "message": "Order must contain at least one item"
  }
}
```

---

### Method: place

```kotlin
@Post
fun place(@Body request: PlaceOrderRequest): HttpResponse<ApiResponse<PlaceOrderResponse>>
```

**Parameters**:
- `@Body request`: PlaceOrderRequest DTO (validated by framework)

**Returns**: `HttpResponse<ApiResponse<PlaceOrderResponse>>`
- 201 Created: Order placed successfully
- 400 Bad Request: Invalid order data
- 409 Conflict: Insufficient stock
- 500 Internal Server Error: System failure

**Implementation**:
```kotlin
@Post
fun place(@Body request: PlaceOrderRequest): HttpResponse<ApiResponse<PlaceOrderResponse>> {
    val requestId = request.requestId ?: UUID.randomUUID().toString()
    log.info("Received place order request: requestId={}, items={}", requestId, request.items.size)

    val command = mapper.toCommand(request)
    val result = placeOrderUseCase.execute(command)

    return result.fold(
        onSuccess = { orderId ->
            log.info("Order placed successfully: orderId={}, requestId={}", orderId.value, requestId)
            val response = mapper.toResponse(orderId)
            HttpResponse.status<ApiResponse<PlaceOrderResponse>>(HttpStatus.CREATED)
                .body(ApiResponse.success(response))
        },
        onFailure = { throwable ->
            toErrorResponse(throwable, requestId)
        }
    )
}
```

**Flow**:
1. Extract/generate request ID for tracing
2. Log incoming request
3. Map DTO → Command (via OrderMapper)
4. Execute use case (via port)
5. Map Result → HTTP response
6. Log outcome

---

### Error Mapping

The controller maps domain errors to appropriate HTTP status codes:

```kotlin
private fun toErrorResponse(throwable: Throwable, requestId: String): HttpResponse<ApiResponse<PlaceOrderResponse>> {
    return when (val error = throwable as? OrderError) {
        is OrderError.InsufficientStock -> {
            log.warn("Failed - insufficient stock: requestId={}, items={}", requestId, error.unavailableItems)
            HttpResponse.status<ApiResponse<PlaceOrderResponse>>(HttpStatus.CONFLICT)
                .body(ApiResponse.error(code = error.code, message = error.message, details = error.unavailableItems))
        }
        is OrderError.InvalidOrder -> {
            log.warn("Failed - invalid request: requestId={}, error={}", requestId, error.message)
            HttpResponse.badRequest(ApiResponse.error<PlaceOrderResponse>(code = error.code, message = error.message))
        }
        is OrderError.InvalidState -> {
            log.warn("Failed - invalid state: requestId={}, current={}, target={}", requestId, error.currentState, error.targetState)
            HttpResponse.badRequest(ApiResponse.error<PlaceOrderResponse>(code = error.code, message = error.message))
        }
        is OrderError.DomainViolation -> {
            log.warn("Failed - domain violation: requestId={}, error={}", requestId, error.message)
            HttpResponse.badRequest(ApiResponse.error<PlaceOrderResponse>(code = error.code, message = error.message))
        }
        is OrderError.OrderPlacementFailed -> {
            log.error("Failed - system error: requestId={}, error={}", requestId, error.message, error.cause)
            HttpResponse.serverError(ApiResponse.error<PlaceOrderResponse>(code = error.code, message = error.message))
        }
        else -> {
            log.error("Unexpected error: requestId={}", requestId, throwable)
            HttpResponse.serverError(ApiResponse.error<PlaceOrderResponse>(code = "INTERNAL_ERROR", message = "An unexpected error occurred"))
        }
    }
}
```

**Error Mapping Table**:

| Domain Error | HTTP Status | Error Code | Log Level |
|--------------|-------------|------------|-----------|
| `InsufficientStock` | 409 Conflict | INSUFFICIENT_STOCK | WARN |
| `InvalidOrder` | 400 Bad Request | INVALID_ORDER | WARN |
| `InvalidState` | 400 Bad Request | INVALID_STATE | WARN |
| `DomainViolation` | 400 Bad Request | DOMAIN_VIOLATION | WARN |
| `OrderPlacementFailed` | 500 Internal Server Error | ORDER_PLACEMENT_FAILED | ERROR |
| Other | 500 Internal Server Error | INTERNAL_ERROR | ERROR |

**See Also**: [ErrorMapping.md](../../../ErrorMapping.md) for complete reference

---

#### GET /orders/health

Health check endpoint.

**Request**:
```http
GET /orders/health
```

**Response (200 OK)**:
```http
HTTP/1.1 200 OK
Content-Type: application/json

{
  "success": true,
  "data": {
    "status": "healthy",
    "service": "order"
  }
}
```

**Implementation**:
```kotlin
@Get("/health")
fun health(): HttpResponse<ApiResponse<Map<String, String>>> {
    return HttpResponse.ok(
        ApiResponse.success(mapOf("status" to "healthy", "service" to "order"))
    )
}
```

---

## DTOs

**Package**: `me.windy.demo.order.adapter.incoming.http.dto`

**File**: `PlaceOrderDtos.kt`

### PlaceOrderRequest

HTTP request DTO for placing an order.

```kotlin
@Serdeable
data class PlaceOrderRequest(
    val items: List<Item>,
    val requestId: String? = null
) {
    @Serdeable
    data class Item(
        val sku: String,
        val unitPrice: BigDecimal,
        val quantity: Int
    )
}
```

**Properties**:
- `items`: List of items to order (required)
- `requestId`: Optional idempotency key

**Validation**: Can be enhanced with Bean Validation annotations (@NotEmpty, @Positive, etc.)

**Example**:
```json
{
  "items": [
    {"sku": "SKU-001", "unitPrice": 10.50, "quantity": 2}
  ],
  "requestId": "client-req-123"
}
```

---

### PlaceOrderResponse

HTTP response DTO for order placement result.

```kotlin
@Serdeable
data class PlaceOrderResponse(
    val orderId: String
)
```

**Properties**:
- `orderId`: The ID of the newly created order

**Example**:
```json
{
  "orderId": "550e8400-e29b-41d4-a716-446655440000"
}
```

---

### ErrorResponse

HTTP error response DTO.

```kotlin
data class ErrorResponse(
    val message: String,
    val code: String
)
```

**Note**: This is wrapped inside `ApiResponse.ErrorDetails` in actual responses.

---

## OrderMapper

**Package**: `me.windy.demo.order.adapter.incoming.http.mapper`

**File**: `OrderMapper.kt`

### Overview

Mapper between HTTP DTOs and Domain objects. Keeps adapters decoupled from domain internals.

### Class Definition

```kotlin
@Singleton
class OrderMapper
```

### Methods

#### toDomain

Maps HTTP request item to domain OrderItem.

```kotlin
fun toDomain(dto: PlaceOrderRequest.Item): OrderItem {
    return OrderItem.of(
        sku = dto.sku,
        unitPrice = Money.of(dto.unitPrice),
        quantity = dto.quantity
    )
}
```

---

#### toCommand

Maps HTTP request to PlaceOrderCommand.

```kotlin
fun toCommand(request: PlaceOrderRequest): PlaceOrderCommand {
    val items = request.items.map { toDomain(it) }
    return if (request.requestId != null) {
        PlaceOrderCommand(items, request.requestId)
    } else {
        PlaceOrderCommand(items)
    }
}
```

**Transformation**:
- Maps DTOs to domain value objects
- Preserves requestId for idempotency
- Generates requestId if not provided

---

#### toResponse

Maps OrderId to HTTP response.

```kotlin
fun toResponse(orderId: OrderId): PlaceOrderResponse {
    return PlaceOrderResponse(orderId = orderId.value)
}
```

---

## ApiResponse

**Package**: `me.windy.demo.order.adapter.incoming.http.dto`

**File**: `ApiResponse.kt`

### Overview

Generic API response wrapper providing consistent response structure for both success and error cases.

### Class Definition

```kotlin
@Serdeable
data class ApiResponse<T>(
    val success: Boolean,
    val data: T? = null,
    val error: ErrorDetails? = null,
    val meta: Map<String, Any>? = null
)
```

### Properties

| Property | Type | Description |
|----------|------|-------------|
| `success` | `Boolean` | Whether the operation succeeded |
| `data` | `T?` | Actual response data (null on error) |
| `error` | `ErrorDetails?` | Error details (null on success) |
| `meta` | `Map<String, Any>?` | Optional metadata (pagination, timestamps, etc.) |

### ErrorDetails

```kotlin
@Serdeable
data class ErrorDetails(
    val code: String,
    val message: String,
    val details: List<String>? = null
)
```

### Factory Methods

#### success

Creates a successful response with data.

```kotlin
companion object {
    fun <T> success(data: T, meta: Map<String, Any>? = null): ApiResponse<T> {
        return ApiResponse(success = true, data = data, error = null, meta = meta)
    }
}
```

**Usage**:
```kotlin
ApiResponse.success(PlaceOrderResponse("order-123"))
```

---

#### error

Creates an error response.

```kotlin
companion object {
    fun <T> error(code: String, message: String, details: List<String>? = null): ApiResponse<T> {
        return ApiResponse(
            success = false,
            data = null,
            error = ErrorDetails(code, message, details),
            meta = null
        )
    }
}
```

**Usage**:
```kotlin
ApiResponse.error<PlaceOrderResponse>(
    code = "INSUFFICIENT_STOCK",
    message = "Out of stock: SKU-001",
    details = listOf("SKU-001")
)
```

---

## Design Patterns Used

| Pattern | Application | Benefit |
|---------|-------------|---------|
| **Adapter** | OrderController | Adapts HTTP to application core |
| **DTO** | Request/Response objects | Decouples API from domain |
| **Mapper** | OrderMapper | Transforms between layers |
| **Envelope** | ApiResponse | Consistent response structure |
| **Dependency Inversion** | Depends on port interface | Decouples from implementation |

---

## Testing Strategy

### Controller Testing

```kotlin
@MicronautTest
class OrderControllerTest(@Client("/") private val client: HttpClient) : StringSpec({
    "POST /orders should return 201 Created" {
        val request = PlaceOrderRequest(
            items = listOf(
                PlaceOrderRequest.Item("SKU-001", BigDecimal("10.50"), 2)
            )
        )
        
        val response = client.toBlocking().exchange(
            HttpRequest.POST("/orders", request),
            PlaceOrderResponse::class.java
        )
        
        response.status shouldBe HttpStatus.CREATED
        response.body()!!.orderId shouldNotBe null
    }
})
```

---

## Related Documentation

- [PlaceOrderUseCase](../ports/incoming.md) - Port interface used by controller
- [OrderCLI](cli.md) - Alternative adapter using same use case
- [Domain Errors](../domain/errors.md) - Errors mapped to HTTP status codes
- [Error Mapping Guide](../../../ErrorMapping.md) - Complete HTTP status mapping

---

## Architecture Notes

The HTTP adapter demonstrates **hexagonal architecture** principles:

1. **Outer Layer**: HTTP concerns stay in adapter
2. **Port Dependency**: Depends on use case interface, not implementation
3. **DTO Translation**: HTTP DTOs don't leak into core
4. **Error Mapping**: Domain errors mapped to HTTP status codes
5. **Swappable**: Can be replaced with GraphQL, gRPC, etc. without changing core

**Location in Hexagon**: Outer adapter layer (inbound), translates HTTP to domain.

### Dependency Direction

```
HTTP Request
     ↓
OrderController (Adapter) ← You are here
     ↓
PlaceOrderUseCase (Port)
     ↓
PlaceOrderHandler
     ↓
PlaceOrderService
     ↓
Domain
```

Dependencies point **INWARD** toward the domain.


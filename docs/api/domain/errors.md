# Domain Layer - Domain Errors

> **Architecture Layer**: Core Domain (Hexagonal Architecture - Innermost Circle)

This document describes error types in the order service domain. Domain errors use the Result type pattern for functional error handling instead of exceptions.

## Table of Contents

- [Error Handling Philosophy](#error-handling-philosophy)
- [OrderError Base Class](#ordererror-base-class)
- [InsufficientStock](#insufficientstock)
- [InvalidOrder](#invalidorder)
- [InvalidState](#invalidstate)
- [DomainViolation](#domainviolation)
- [OrderPlacementFailed](#orderplacementfailed)
- [Result Type Pattern](#result-type-pattern)

---

## Error Handling Philosophy

This codebase follows **functional error handling** principles:

✅ **DO**:
- Use `Result<T>` types for operations that can fail
- Return explicit error types with context
- Make errors part of the function signature
- Handle errors at appropriate boundaries

❌ **DON'T**:
- Throw exceptions for business rule violations
- Use exceptions for control flow
- Hide error possibilities in signatures
- Catch-all exception handlers

**Benefits**:
- Compiler-enforced error handling
- Self-documenting APIs
- Type-safe error codes
- Better testability
- Predictable control flow

---

## OrderError Base Class

**Package**: `me.windy.demo.order.core.domain`

**File**: `OrderError.kt`

### Overview

`OrderError` is a sealed class hierarchy representing all domain-level errors. It extends `Throwable` to be compatible with Kotlin's `Result` type while following functional patterns.

```kotlin
sealed class OrderError(
    override val message: String,
    val code: String,
    override val cause: Throwable? = null
) : Throwable(message, cause)
```

### Properties

| Property | Type | Description |
|----------|------|-------------|
| `message` | `String` | Human-readable error description |
| `code` | `String` | Machine-readable error code (e.g., "INSUFFICIENT_STOCK") |
| `cause` | `Throwable?` | Optional underlying cause |

### Why Sealed Class?

- **Exhaustive when expressions**: Compiler ensures all cases are handled
- **Type hierarchy**: Explicit error types with specific properties
- **Pattern matching**: Easy to handle specific error types
- **Extension**: New error types can be added to the sealed hierarchy

---

## InsufficientStock

### Overview

Error when stock is insufficient for one or more items in the order.

### Definition

```kotlin
class InsufficientStock(
    message: String = "One or more items are out of stock",
    val unavailableItems: List<String> = emptyList()
) : OrderError(message, "INSUFFICIENT_STOCK")
```

### Properties

| Property | Type | Description |
|----------|------|-------------|
| `message` | `String` | Error description |
| `unavailableItems` | `List<String>` | SKUs of items that are out of stock |
| `code` | `String` | "INSUFFICIENT_STOCK" |

### When It Occurs

- Stock check fails during order placement
- Inventory service reports insufficient quantity
- Reserved stock is no longer available

### HTTP Mapping

**Status Code**: `409 Conflict`

**Response**:
```json
{
  "success": false,
  "error": {
    "code": "INSUFFICIENT_STOCK",
    "message": "Items out of stock: SKU-001, SKU-002",
    "details": ["SKU-001", "SKU-002"]
  }
}
```

### Example

```kotlin
val result: Result<OrderId> = placeOrder(items)
result.fold(
    onSuccess = { orderId -> /* handle success */ },
    onFailure = { error ->
        when (error as OrderError) {
            is OrderError.InsufficientStock -> {
                println("Out of stock: ${error.unavailableItems}")
            }
        }
    }
)
```

---

## InvalidOrder

### Overview

Error when order data is invalid (e.g., empty items, negative prices, blank SKU).

### Definition

```kotlin
class InvalidOrder(
    message: String,
    cause: Throwable? = null
) : OrderError(message, "INVALID_ORDER", cause)
```

### Properties

| Property | Type | Description |
|----------|------|-------------|
| `message` | `String` | Specific validation error message |
| `cause` | `Throwable?` | Optional underlying exception |
| `code` | `String` | "INVALID_ORDER" |

### When It Occurs

- Empty items list
- Invalid item data (blank SKU, zero/negative quantity)
- Invalid money values (negative prices)
- Validation constraint violations

### HTTP Mapping

**Status Code**: `400 Bad Request`

**Response**:
```json
{
  "success": false,
  "error": {
    "code": "INVALID_ORDER",
    "message": "Order must contain at least one item"
  }
}
```

### Example

```kotlin
if (items.isEmpty()) {
    return Result.failure(
        OrderError.InvalidOrder(
            message = "Order must contain at least one item"
        )
    )
}
```

---

## InvalidState

### Overview

Error when attempting an invalid state transition on an order.

### Definition

```kotlin
class InvalidState(
    message: String,
    val currentState: String,
    val targetState: String
) : OrderError(message, "INVALID_STATE")
```

### Properties

| Property | Type | Description |
|----------|------|-------------|
| `message` | `String` | Error description |
| `currentState` | `String` | Current order status |
| `targetState` | `String` | Attempted target status |
| `code` | `String` | "INVALID_STATE" |

### When It Occurs

- Attempting invalid status transition (e.g., NEW → SHIPPED without CONFIRMED)
- Trying to modify terminal state (DELIVERED, CANCELLED)
- State machine validation failure

### HTTP Mapping

**Status Code**: `400 Bad Request`

**Response**:
```json
{
  "success": false,
  "error": {
    "code": "INVALID_STATE",
    "message": "Cannot transition order from DELIVERED to PROCESSING"
  }
}
```

### Example

```kotlin
fun transitionTo(newStatus: OrderStatus): Result<Order> {
    if (!status.canTransitionTo(newStatus)) {
        return Result.failure(
            OrderError.InvalidState(
                message = "Cannot transition from $status to $newStatus",
                currentState = status.name,
                targetState = newStatus.name
            )
        )
    }
    // ... proceed with transition
}
```

**See Also**: [OrderStatus State Machine](value-objects.md#orderstatus)

---

## DomainViolation

### Overview

Error when a domain invariant or business rule is violated.

### Definition

```kotlin
class DomainViolation(
    message: String,
    cause: Throwable? = null
) : OrderError(message, "DOMAIN_VIOLATION", cause)
```

### Properties

| Property | Type | Description |
|----------|------|-------------|
| `message` | `String` | Description of the violated rule |
| `cause` | `Throwable?` | Optional underlying exception |
| `code` | `String` | "DOMAIN_VIOLATION" |

### When It Occurs

- Business rule validation failure
- Aggregate invariant violation
- Domain constraint violation
- Unexpected domain-level exception

### HTTP Mapping

**Status Code**: `400 Bad Request`

**Response**:
```json
{
  "success": false,
  "error": {
    "code": "DOMAIN_VIOLATION",
    "message": "Order total cannot exceed maximum allowed amount"
  }
}
```

### Example

```kotlin
val order = runCatching { Order.create(items) }.fold(
    onSuccess = { it },
    onFailure = { throwable ->
        return Result.failure(
            OrderError.DomainViolation(
                message = throwable.message ?: "Failed to create order",
                cause = throwable
            )
        )
    }
)
```

---

## OrderPlacementFailed

### Overview

Error when order placement fails due to system/infrastructure issues.

### Definition

```kotlin
class OrderPlacementFailed(
    message: String = "Failed to place order",
    cause: Throwable? = null
) : OrderError(message, "ORDER_PLACEMENT_FAILED", cause)
```

### Properties

| Property | Type | Description |
|----------|------|-------------|
| `message` | `String` | Error description |
| `cause` | `Throwable?` | Underlying system error |
| `code` | `String` | "ORDER_PLACEMENT_FAILED" |

### When It Occurs

- Database persistence failure
- Event publishing failure
- Network/infrastructure errors
- Unexpected system exceptions

### HTTP Mapping

**Status Code**: `500 Internal Server Error`

**Response**:
```json
{
  "success": false,
  "error": {
    "code": "ORDER_PLACEMENT_FAILED",
    "message": "Failed to persist order: Database connection timeout"
  }
}
```

### Example

```kotlin
val savedOrderId = repository.save(order).fold(
    onSuccess = { it },
    onFailure = { throwable ->
        return Result.failure(
            OrderError.OrderPlacementFailed(
                message = "Failed to persist order: ${throwable.message}",
                cause = throwable
            )
        )
    }
)
```

---

## Result Type Pattern

### Why Result<T>?

Kotlin's `Result` type provides:
- **Type safety**: Errors are part of the signature
- **Composability**: Chain operations with `fold`, `map`, `flatMap`
- **Explicitness**: Cannot ignore errors
- **No performance penalty**: Inline value class

### Usage Pattern

```kotlin
// Function signature with explicit error handling
fun placeOrder(items: List<OrderItem>): Result<OrderId> {
    // Operations return Result
    return runCatching {
        // ... business logic ...
    }
}

// Consuming code handles both cases
result.fold(
    onSuccess = { orderId -> /* happy path */ },
    onFailure = { error -> /* error handling */ }
)
```

### Chaining Results

```kotlin
fun processOrder(): Result<OrderId> {
    return validateItems()
        .map { items -> Order.create(items) }
        .flatMap { order -> repository.save(order) }
        .flatMap { orderId -> publishEvents(orderId) }
}
```

### Pattern Matching on Errors

```kotlin
result.fold(
    onSuccess = { /* success */ },
    onFailure = { throwable ->
        when (val error = throwable as? OrderError) {
            is OrderError.InsufficientStock -> handle409(error)
            is OrderError.InvalidOrder -> handle400(error)
            is OrderError.InvalidState -> handle400(error)
            is OrderError.DomainViolation -> handle400(error)
            is OrderError.OrderPlacementFailed -> handle500(error)
            else -> handleUnexpected(throwable)
        }
    }
)
```

---

## Error Code Reference

| Error Class | Code | HTTP Status | Description |
|-------------|------|-------------|-------------|
| `InsufficientStock` | `INSUFFICIENT_STOCK` | 409 Conflict | Items out of stock |
| `InvalidOrder` | `INVALID_ORDER` | 400 Bad Request | Invalid order data |
| `InvalidState` | `INVALID_STATE` | 400 Bad Request | Invalid state transition |
| `DomainViolation` | `DOMAIN_VIOLATION` | 400 Bad Request | Business rule violation |
| `OrderPlacementFailed` | `ORDER_PLACEMENT_FAILED` | 500 Internal Error | System/infrastructure failure |

**See Also**: [ErrorMapping.md](../../../ErrorMapping.md) for complete HTTP error mapping

---

## Design Patterns Used

| Pattern | Application | Benefit |
|---------|-------------|---------|
| **Result Type** | All port operations | Explicit error handling |
| **Sealed Class** | OrderError hierarchy | Exhaustive pattern matching |
| **Error Codes** | Machine-readable codes | API consistency, i18n |
| **Functional Errors** | Domain operations | No exception control flow |

---

## Related Documentation

- [Order Aggregate](aggregates.md) - Returns Result types
- [Ports](../ports/incoming.md) - Use Result<T> signatures
- [Application Services](../application/services.md) - Error handling orchestration
- [HTTP Controller](../adapters/http.md) - Error-to-HTTP mapping
- [Error Mapping Guide](../../../ErrorMapping.md) - Complete HTTP status mapping

---

## Architecture Notes

Error handling demonstrates **hexagonal architecture** principles:

1. **Domain Layer**: Defines error types and business rules
2. **Port Layer**: Functions return `Result<T>` (framework-agnostic)
3. **Adapter Layer**: Maps errors to appropriate formats (HTTP status codes, CLI messages)
4. **No Coupling**: Domain doesn't know about HTTP, only business errors

**Benefits**:
- Domain errors are portable across adapters
- Same error handling for HTTP, CLI, GraphQL, etc.
- Easy to test error scenarios
- Type-safe error propagation

**Location in Hexagon**: Core domain (error definitions) used by all layers.


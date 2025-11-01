# Port Layer - Incoming Ports

> **Architecture Layer**: Port Layer (Hexagonal Architecture - Interface Boundary)

This document describes inbound ports (use case interfaces) that define how external actors interact with the application core.

## Table of Contents

- [Incoming Port Pattern](#incoming-port-pattern)
- [PlaceOrderUseCase](#placeorderusecase)
- [PlaceOrderCommand](#placeordercommand)

---

## Incoming Port Pattern

**Incoming ports** (also called "driving ports") are interfaces that define the application's use cases. They:

- Define **what the application can do** from an external perspective
- Are **implemented by** the application layer (handlers)
- Are **called by** inbound adapters (HTTP controllers, CLI, GraphQL, etc.)
- Use **domain language** and types, not infrastructure types
- Return **Result types** for explicit error handling

**Key Principle**: The port (interface) lives in the core, adapters depend on it (dependency inversion).

```
HTTP Controller ──implements──> PlaceOrderUseCase (Port)
                                       ↑
                                  implemented by
                                       │
                             PlaceOrderHandler (Core)
```

---

## PlaceOrderUseCase

**Package**: `me.windy.demo.order.core.port.incoming`

**File**: `PlaceOrderUseCase.kt`

### Overview

Use case interface for placing orders. This is the **entry point** to the application core for order placement operations.

### Interface Definition

```kotlin
interface PlaceOrderUseCase {
    /**
     * Places a new order.
     * @param command The order placement command
     * @return Result containing OrderId on success, or OrderError on failure
     */
    fun execute(command: PlaceOrderCommand): Result<OrderId>
}
```

### Method: execute

#### Signature

```kotlin
fun execute(command: PlaceOrderCommand): Result<OrderId>
```

#### Parameters

| Parameter | Type | Description |
|-----------|------|-------------|
| `command` | `PlaceOrderCommand` | Command object containing order details and request ID |

#### Returns

`Result<OrderId>`:
- **Success**: `OrderId` of the newly created order
- **Failure**: One of the following `OrderError` types:
  - `InvalidOrder` - Invalid order data (empty items, invalid prices)
  - `InsufficientStock` - Stock unavailable for one or more items
  - `DomainViolation` - Business rule violation
  - `OrderPlacementFailed` - System error during order placement

#### Example Usage

```kotlin
// In HTTP Controller
val command = PlaceOrderCommand(
    items = listOf(
        OrderItem.of("SKU-001", Money.of(10.50), 2),
        OrderItem.of("SKU-002", Money.of(5.25), 1)
    ),
    requestId = "req-12345"
)

val result = placeOrderUseCase.execute(command)

result.fold(
    onSuccess = { orderId ->
        // Return 201 Created with orderId
        HttpResponse.created(orderId)
    },
    onFailure = { error ->
        // Map error to appropriate HTTP status
        when (error as OrderError) {
            is OrderError.InsufficientStock -> HttpResponse.conflict()
            is OrderError.InvalidOrder -> HttpResponse.badRequest()
            // ... etc
        }
    }
)
```

### Implementations

| Implementation | Location | Environment |
|----------------|----------|-------------|
| `PlaceOrderHandler` | `core.application.handler` | All |

**See**: [PlaceOrderHandler](../application/handlers.md#placeorderhandler)

### Called By (Adapters)

| Adapter | Type | Purpose |
|---------|------|---------|
| `OrderController` | HTTP REST | Web API endpoint POST /orders |
| `OrderCLI` | Command-Line | CLI demo and scripting |

**See**: 
- [OrderController](../adapters/http.md#ordercontroller)
- [OrderCLI](../adapters/cli.md#ordercli)

### Design Notes

**Why an Interface?**
- **Testability**: Mock the use case in adapter tests
- **Flexibility**: Swap implementations without changing adapters
- **Dependency Inversion**: Adapters depend on abstraction, not concrete implementation
- **Adapter Swapping**: Same use case works with HTTP, CLI, GraphQL, gRPC

**Use Case vs Service**:
- **Use Case (Port)**: Interface defining the operation
- **Handler**: Thin implementation delegating to service
- **Service**: Business logic orchestration

---

## PlaceOrderCommand

**Package**: `me.windy.demo.order.core.port.incoming`

**File**: `PlaceOrderCommand.kt`

### Overview

Command object encapsulating all data required for placing an order. Follows the Command pattern to decouple data from behavior.

### Class Definition

```kotlin
data class PlaceOrderCommand(
    val items: List<OrderItem>,
    val requestId: String = UUID.randomUUID().toString()
)
```

### Properties

| Property | Type | Description | Default |
|----------|------|-------------|---------|
| `items` | `List<OrderItem>` | Items to order (must not be empty) | - |
| `requestId` | `String` | Unique request identifier for idempotency | Generated UUID |

### Usage

#### Creating a Command

```kotlin
// With explicit requestId
val command = PlaceOrderCommand(
    items = listOf(
        OrderItem.of("SKU-001", Money.of(10.00), 2)
    ),
    requestId = "client-request-123"
)

// With generated requestId
val command = PlaceOrderCommand(
    items = listOf(
        OrderItem.of("SKU-001", Money.of(10.00), 2)
    )
)
```

#### From HTTP Request

```kotlin
// In OrderMapper
fun toCommand(request: PlaceOrderRequest): PlaceOrderCommand {
    val items = request.items.map { toDomain(it) }
    return if (request.requestId != null) {
        PlaceOrderCommand(items, request.requestId)
    } else {
        PlaceOrderCommand(items)
    }
}
```

### Idempotency Support

The `requestId` field enables idempotent order placement:

1. Client sends request with unique `requestId`
2. If request is retried (network failure, timeout), same `requestId` is used
3. Server can detect duplicate and return existing order

**Future Enhancement**: Check if `requestId` already exists before creating new order.

### Validation

Validation occurs at multiple levels:

1. **DTO Level**: HTTP request validation (Bean Validation annotations)
2. **Command Level**: Items list presence (not enforced at this level)
3. **Domain Level**: Order.create() enforces business rules

### Design Notes

**Why Command Pattern?**
- **Explicit Intent**: Clear what data is needed
- **Validation**: Single place to validate input
- **Logging**: Easy to log entire command
- **Auditing**: Store commands for audit trail
- **Testing**: Easy to construct test data

**Immutability**: Data class ensures command cannot be modified after creation.

---

## Port Pattern Benefits

### Adapter Swapping Example

**HTTP Adapter**:
```kotlin
@Controller("/orders")
class OrderController(
    private val placeOrderUseCase: PlaceOrderUseCase
) {
    @Post
    fun place(@Body request: PlaceOrderRequest): HttpResponse<*> {
        val command = mapper.toCommand(request)
        return placeOrderUseCase.execute(command) // Same use case!
            .fold(/*...*/)
    }
}
```

**CLI Adapter**:
```kotlin
@Singleton
class OrderCLI(
    private val placeOrderUseCase: PlaceOrderUseCase
) {
    fun runDemo() {
        val command = PlaceOrderCommand(items)
        placeOrderUseCase.execute(command) // Same use case!
            .fold(/*...*/)
    }
}
```

**Result**: Both adapters use the **same** business logic with **zero** duplication!

---

## Design Patterns Used

| Pattern | Application | Benefit |
|---------|-------------|---------|
| **Use Case** | PlaceOrderUseCase | Clear application boundaries |
| **Command** | PlaceOrderCommand | Encapsulates request data |
| **Dependency Inversion** | Adapters → Port ← Handler | Decouples layers |
| **Result Type** | Return value | Explicit error handling |

---

## Related Documentation

- [PlaceOrderHandler](../application/handlers.md) - Implementation
- [PlaceOrderService](../application/services.md) - Business logic
- [OrderController](../adapters/http.md) - HTTP adapter
- [OrderCLI](../adapters/cli.md) - CLI adapter
- [Order Aggregate](../domain/aggregates.md) - Domain model
- [OrderError](../domain/errors.md) - Error types

---

## Architecture Notes

Incoming ports are **crucial** to hexagonal architecture:

1. **Define Application API**: What can the application do?
2. **Dependency Inversion**: Adapters depend on ports, not implementations
3. **Testability**: Easy to mock in adapter tests
4. **Adapter Swapping**: Change UI without touching core
5. **Framework Independence**: Pure Kotlin interfaces

**Location in Hexagon**: Port layer (interface), connects outer adapters to inner core.

### Architecture Diagram

```
┌─────────────────────────────────────────┐
│         ADAPTERS (Outer)                │
│  ┌─────────────┐      ┌─────────────┐  │
│  │HTTP         │      │CLI          │  │
│  │Controller   │      │             │  │
│  └──────┬──────┘      └──────┬──────┘  │
│         │                    │         │
└─────────┼────────────────────┼─────────┘
          │                    │
          └──────┬─────────────┘
                 ↓
       PlaceOrderUseCase (PORT)
                 ↓
          PlaceOrderHandler
                 ↓
          PlaceOrderService
                 ↓
         Order (DOMAIN)
```

**All arrows point INWARD** - that's the key to hexagonal architecture!


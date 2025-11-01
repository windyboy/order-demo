# Application Layer - Services

> **Architecture Layer**: Application Layer (Hexagonal Architecture - Use Case Orchestration)

This document describes application services that orchestrate business processes by coordinating domain objects and external dependencies.

## Table of Contents

- [Application Layer Role](#application-layer-role)
- [PlaceOrderService](#placeorderservice)

---

## Application Layer Role

The **application layer** sits between ports and domain, orchestrating business processes:

**Responsibilities**:
- Orchestrate use case execution
- Coordinate domain objects and ports
- Define transaction boundaries
- Handle cross-aggregate operations
- Publish domain events

**What it does NOT do**:
- ❌ Contain business rules (that's the domain layer)
- ❌ Know about HTTP, databases, or frameworks
- ❌ Implement UI/infrastructure logic

**Pattern**: Services are typically thin orchestrators that delegate to rich domain models.

---

## PlaceOrderService

**Package**: `me.windy.demo.order.core.application.service`

**File**: `PlaceOrderService.kt`

### Overview

Application service for order placement business logic. Orchestrates the order placement use case by coordinating domain objects and external dependencies through ports.

**Key Responsibilities**:
1. Validate order items
2. Check and reserve stock
3. Create Order aggregate (domain logic)
4. Persist order to repository
5. Publish domain events

### Class Definition

```kotlin
class PlaceOrderService(
    private val repository: OrderRepository,
    private val stockChecker: StockAvailabilityChecker,
    private val eventPublisher: DomainEventPublisher
)
```

### Dependencies (via Constructor Injection)

| Dependency | Type | Purpose |
|------------|------|---------|
| `repository` | `OrderRepository` | Persist orders |
| `stockChecker` | `StockAvailabilityChecker` | Validate inventory |
| `eventPublisher` | `DomainEventPublisher` | Publish domain events |

**Note**: All dependencies are **port interfaces**, not concrete implementations (dependency inversion principle).

### Methods

#### placeOrder

Places an order after validating stock availability.

```kotlin
@Transactional
fun placeOrder(items: List<OrderItem>): Result<OrderId>
```

**Parameters**:
- `items`: List of items to order (must not be empty)

**Returns**: `Result<OrderId>`
- Success: OrderId of the newly created order
- Failure: One of the following OrderError types:
  - `InvalidOrder` - Empty items list
  - `InsufficientStock` - Stock unavailable
  - `DomainViolation` - Domain rule violation
  - `OrderPlacementFailed` - Persistence or event publishing failure

**Transaction Boundary**: `@Transactional` annotation defines the transaction scope. Either everything succeeds or everything rolls back.

### Implementation Flow

```kotlin
@Transactional
fun placeOrder(items: List<OrderItem>): Result<OrderId> {
    // 1. Validate items
    if (items.isEmpty()) {
        return Result.failure(
            OrderError.InvalidOrder("Order must contain at least one item")
        )
    }

    // 2. Check and reserve stock for all items
    val stockReservationResults = items.map { item ->
        item to stockChecker.checkAndReserve(item.sku, item.quantity)
    }
    
    val failedReservations = stockReservationResults.filter { it.second.isFailure }
    if (failedReservations.isNotEmpty()) {
        val unavailableSkus = failedReservations.map { it.first.sku }
        return Result.failure(
            OrderError.InsufficientStock(
                message = "Items out of stock: ${unavailableSkus.joinToString(", ")}",
                unavailableItems = unavailableSkus
            )
        )
    }

    // 3. Create order (domain validation and event raising happen here)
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

    // 4. Persist order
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

    // 5. Pull and publish domain events (after successful persistence)
    val events = order.pullDomainEvents()
    eventPublisher.publishAll(events).fold(
        onSuccess = { /* Events published successfully */ },
        onFailure = { throwable ->
            return Result.failure(
                OrderError.OrderPlacementFailed(
                    message = "Failed to publish domain events: ${throwable.message}",
                    cause = throwable
                )
            )
        }
    )

    return Result.success(savedOrderId)
}
```

### Sequence Diagram

```
┌──────────┐        ┌─────────┐        ┌────────┐        ┌────────────┐
│ Handler  │        │ Service │        │ Domain │        │   Ports    │
└────┬─────┘        └────┬────┘        └───┬────┘        └─────┬──────┘
     │                   │                  │                   │
     │ placeOrder(items) │                  │                   │
     ├──────────────────>│                  │                   │
     │                   │                  │                   │
     │                   │ 1. Validate      │                   │
     │                   ├─────────┐        │                   │
     │                   │         │        │                   │
     │                   │<────────┘        │                   │
     │                   │                  │                   │
     │                   │ 2. checkAndReserve(sku, qty)         │
     │                   ├────────────────────────────────────>│
     │                   │                  │   StockChecker   │
     │                   │<────────────────────────────────────┤
     │                   │ Result<Unit>     │                   │
     │                   │                  │                   │
     │                   │ 3. create(items) │                   │
     │                   ├─────────────────>│                   │
     │                   │                  │ - validate        │
     │                   │                  │ - raise events    │
     │                   │<─────────────────┤                   │
     │                   │ Order            │                   │
     │                   │                  │                   │
     │                   │ 4. save(order)   │                   │
     │                   ├────────────────────────────────────>│
     │                   │                  │   Repository      │
     │                   │<────────────────────────────────────┤
     │                   │ Result<OrderId>  │                   │
     │                   │                  │                   │
     │                   │ 5. pullDomainEvents()                │
     │                   ├─────────────────>│                   │
     │                   │<─────────────────┤                   │
     │                   │ List<DomainEvent>│                   │
     │                   │                  │                   │
     │                   │ 6. publishAll(events)                │
     │                   ├────────────────────────────────────>│
     │                   │                  │  EventPublisher   │
     │                   │<────────────────────────────────────┤
     │                   │ Result<Unit>     │                   │
     │                   │                  │                   │
     │<──────────────────┤                  │                   │
     │ Result<OrderId>   │                  │                   │
```

### Error Handling Strategy

The service uses **Result types** throughout for explicit error handling:

1. **Validation Errors** → `InvalidOrder`
2. **Stock Errors** → `InsufficientStock`
3. **Domain Errors** → `DomainViolation`
4. **Infrastructure Errors** → `OrderPlacementFailed`

**No exceptions** are used for control flow. All errors are returned explicitly.

### Event Publishing Pattern

**Current Implementation** (Pull-based):
- Events published AFTER persistence succeeds
- If event publishing fails, order is already saved
- Acceptable for dev/test, **not ideal for production**

**Production Recommendation** (Transactional Outbox):
1. Save order AND events in same database transaction (atomic)
2. Separate process reads events from outbox table
3. Publishes events to message broker
4. Marks events as published

This ensures **exactly-once delivery** and maintains consistency.

**See**: [Transactional Outbox Pattern](https://microservices.io/patterns/data/transactional-outbox.html)

### Transaction Management

The `@Transactional` annotation defines the transaction boundary:

```kotlin
@Transactional
fun placeOrder(items: List<OrderItem>): Result<OrderId>
```

**Scope**:
- Repository operations (save)
- Stock reservations (if transactional)
- All-or-nothing semantics

**Rollback**: Transaction rolls back on exception (though we use Result types, so exceptions should be rare).

### Design Notes

**Why Service Layer?**
- **Orchestration**: Coordinates multiple operations
- **Transaction Boundary**: Defines atomic units of work
- **Cross-Aggregate Logic**: Handles operations spanning multiple aggregates
- **Adapter-Agnostic**: Works with any adapter (HTTP, CLI, GraphQL)

**Service vs Domain**:
- **Domain (Order.create)**: Business rules, invariants, calculations
- **Service (placeOrder)**: Orchestration, coordination, transactions

**Thin vs Fat Services**:
- ✅ **This service**: Thin orchestrator, domain has business logic
- ❌ **Anemic domain**: Fat service with all logic, domain as data carrier

---

## Configuration

Services are instantiated via dependency injection in `ApplicationConfig`.

```kotlin
@Factory
class ApplicationConfig {
    @Singleton
    fun placeOrderService(
        repository: OrderRepository,
        stockChecker: StockAvailabilityChecker,
        eventPublisher: DomainEventPublisher
    ): PlaceOrderService {
        return PlaceOrderService(repository, stockChecker, eventPublisher)
    }
}
```

**Benefits**:
- Constructor injection (testability)
- Explicit dependencies
- Single responsibility
- Easy to mock for testing

---

## Testing Strategy

### Unit Testing with Fakes

```kotlin
class PlaceOrderServiceTest : StringSpec({
    "should place order successfully when stock is available" {
        // Arrange
        val repository = FakeOrderRepository()
        val stockChecker = FakeStockAvailabilityChecker(available = true)
        val eventPublisher = FakeDomainEventPublisher()
        val service = PlaceOrderService(repository, stockChecker, eventPublisher)
        
        val items = listOf(OrderItem.of("SKU-001", Money.of(10.0), 2))
        
        // Act
        val result = service.placeOrder(items)
        
        // Assert
        result.isSuccess shouldBe true
        repository.count() shouldBe 1
        eventPublisher.getPublishedEvents().size shouldBe 1
    }
    
    "should fail when stock is insufficient" {
        // Arrange
        val stockChecker = FakeStockAvailabilityChecker(available = false)
        val service = PlaceOrderService(repository, stockChecker, eventPublisher)
        
        // Act
        val result = service.placeOrder(items)
        
        // Assert
        result.isFailure shouldBe true
        val error = result.exceptionOrNull() as OrderError.InsufficientStock
        error.unavailableItems shouldContain "SKU-001"
    }
})
```

**Benefits of Fakes**:
- No mocking framework needed
- Fast execution
- Predictable behavior
- Easy to understand

---

## Design Patterns Used

| Pattern | Application | Benefit |
|---------|-------------|---------|
| **Service Layer** | PlaceOrderService | Orchestrates use cases |
| **Transaction Script** | placeOrder method | Defines transaction boundary |
| **Dependency Injection** | Constructor injection | Testability, flexibility |
| **Result Type** | Return values | Explicit error handling |
| **Domain Events** | Event publishing | Decouples side effects |

---

## Related Documentation

- [PlaceOrderHandler](handlers.md) - Use case handler (delegates to this service)
- [Order Aggregate](../domain/aggregates.md) - Domain model
- [Outgoing Ports](../ports/outgoing.md) - Port interfaces used by this service
- [Domain Events](../domain/events.md) - Events published by this service
- [Domain Errors](../domain/errors.md) - Error types returned

---

## Architecture Notes

The application layer demonstrates **hexagonal architecture** principles:

1. **Orchestration, Not Logic**: Service coordinates, domain contains business rules
2. **Port Dependencies**: Depends on interfaces, not implementations
3. **Framework Independence**: Uses Micronaut's @Transactional, but could be swapped
4. **Testability**: Easy to test with fakes, no infrastructure needed
5. **Explicit Errors**: Result types make error handling explicit

**Location in Hexagon**: Middle layer (between ports and domain), orchestrates use cases.

### Dependency Direction

```
Adapters
   ↓
  Ports
   ↓
Application (PlaceOrderService) ← You are here
   ↓
Domain
```

All dependencies point **INWARD** toward the domain.


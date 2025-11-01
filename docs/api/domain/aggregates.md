# Domain Layer - Aggregates

> **Architecture Layer**: Core Domain (Hexagonal Architecture - Innermost Circle)

This document describes the aggregate roots in the order service domain model.

## Table of Contents

- [Order Aggregate](#order-aggregate)
  - [Overview](#overview)
  - [Properties](#properties)
  - [Methods](#methods)
  - [Factory Methods](#factory-methods)
  - [Domain Events](#domain-events)
  - [State Management](#state-management)

---

## Order Aggregate

**Package**: `me.windy.demo.order.core.domain`

**File**: `Order.kt`

### Overview

`Order` is the **aggregate root** representing an order in the system. It encapsulates all business rules and invariants related to orders, ensuring consistency boundaries for the order and its items.

**Key Characteristics**:
- ✅ **Aggregate Root**: Primary entity managing order lifecycle
- ✅ **Private Constructor**: Enforces creation through factory methods
- ✅ **Domain Events**: Publishes `OrderPlacedEvent` and `OrderStatusChangedEvent`
- ✅ **State Machine**: Manages order status transitions with validation
- ✅ **Invariant Protection**: Ensures at least one item, validates state transitions
- ✅ **Zero Framework Dependencies**: Pure Kotlin, no Micronaut imports

### Properties

| Property | Type | Description |
|----------|------|-------------|
| `id` | `OrderId` | Unique identifier for the order |
| `items` | `List<OrderItem>` | Immutable list of order items (minimum 1) |
| `status` | `OrderStatus` | Current lifecycle status (default: `NEW`) |
| `domainEvents` | `List<DomainEvent>` | Read-only list of uncommitted domain events |

**Invariants**:
- Order must contain at least one item
- Items list is immutable after creation
- Status transitions must follow state machine rules

### Methods

#### `total(): Money`

Calculates the total amount for all items in the order.

```kotlin
fun total(): Money
```

**Returns**: `Money` - Sum of all item subtotals

**Example**:
```kotlin
val order = Order.create(items)
val totalAmount = order.total() // Money(59.97)
```

---

#### `transitionTo(newStatus: OrderStatus): Result<Order>`

Transitions the order to a new status with validation.

```kotlin
fun transitionTo(newStatus: OrderStatus): Result<Order>
```

**Parameters**:
- `newStatus`: Target status to transition to

**Returns**: `Result<Order>` 
- Success: Updated order with new status and `OrderStatusChangedEvent` added
- Failure: `OrderError.InvalidState` if transition is not allowed

**Example**:
```kotlin
val result = order.transitionTo(OrderStatus.CONFIRMED)
result.fold(
    onSuccess = { confirmedOrder -> /* handle success */ },
    onFailure = { error -> /* handle invalid transition */ }
)
```

**See Also**: [OrderStatus State Machine](value-objects.md#orderstatus)

---

#### `confirm(): Result<Order>`

Confirms the order (moves from `NEW` to `CONFIRMED`).

```kotlin
fun confirm(): Result<Order>
```

**Returns**: `Result<Order>`
- Success: Order with status `CONFIRMED`
- Failure: `OrderError.InvalidState` if not in `NEW` status

---

#### `cancel(): Result<Order>`

Cancels the order.

```kotlin
fun cancel(): Result<Order>
```

**Returns**: `Result<Order>`
- Success: Order with status `CANCELLED`
- Failure: `OrderError.InvalidState` if cancellation not allowed from current status

---

#### `pullDomainEvents(): List<DomainEvent>`

Pulls all uncommitted domain events and clears the internal event list. Should be called after successful persistence to publish events and prevent duplicate publishing.

```kotlin
fun pullDomainEvents(): List<DomainEvent>
```

**Returns**: `List<DomainEvent>` - Events that were pending publication

**Usage Pattern**:
```kotlin
val order = Order.create(items)
repository.save(order)
val events = order.pullDomainEvents() // Get events and clear
eventPublisher.publishAll(events)
```

---

#### `canBeModified(): Boolean`

Checks if the order can be modified (only `NEW` orders can be modified).

```kotlin
fun canBeModified(): Boolean
```

**Returns**: `true` if order status is `NEW`, `false` otherwise

---

### Factory Methods

#### `Order.create(items: List<OrderItem>): Order`

Creates a new order with a generated ID and raises `OrderPlacedEvent`.

```kotlin
companion object {
    fun create(items: List<OrderItem>): Order
}
```

**Parameters**:
- `items`: List of order items (must not be empty)

**Returns**: New `Order` instance with:
- Generated `OrderId`
- Status: `NEW`
- `OrderPlacedEvent` added to domain events

**Throws**: `IllegalArgumentException` if items list is empty

**Example**:
```kotlin
val items = listOf(
    OrderItem.of("SKU-001", Money.of(10.00), 2),
    OrderItem.of("SKU-002", Money.of(5.50), 1)
)
val order = Order.create(items)
// orderId: generated UUID
// status: NEW
// events: [OrderPlacedEvent]
```

---

#### `Order.reconstitute(id: OrderId, items: List<OrderItem>, status: OrderStatus): Order`

Reconstitutes an order from persistence with existing ID and status. Does not raise domain events (already persisted).

```kotlin
companion object {
    fun reconstitute(
        id: OrderId,
        items: List<OrderItem>,
        status: OrderStatus = OrderStatus.NEW
    ): Order
}
```

**Parameters**:
- `id`: Existing order ID
- `items`: List of order items
- `status`: Current order status (default: `NEW`)

**Returns**: Reconstituted `Order` instance without raising events

**Use Case**: Loading orders from database

---

### Domain Events

The Order aggregate raises the following domain events:

1. **OrderPlacedEvent** - When a new order is created via `Order.create()`
   - Contains: `orderId`, `totalAmount`, `itemCount`
   - Use cases: Send confirmation email, reserve inventory, create shipment

2. **OrderStatusChangedEvent** - When order status transitions
   - Contains: `orderId`, `previousStatus`, `newStatus`
   - Use cases: Update dashboards, trigger workflows, notify customers

**See Also**: [Domain Events](events.md)

---

### State Management

Order status follows a strict state machine with validated transitions. See [OrderStatus documentation](value-objects.md#orderstatus) for the complete state diagram.

**Valid Transitions**:
- `NEW` → `CONFIRMED`, `CANCELLED`
- `CONFIRMED` → `PROCESSING`, `CANCELLED`
- `PROCESSING` → `SHIPPED`, `CANCELLED`
- `SHIPPED` → `DELIVERED`
- `DELIVERED` → (terminal state)
- `CANCELLED` → (terminal state)

---

## Design Patterns Used

| Pattern | Application | Benefit |
|---------|-------------|---------|
| **Aggregate Root** | Order manages consistency boundary | Enforces invariants, encapsulates business rules |
| **Factory Method** | `Order.create()` | Controls object creation, ensures valid initial state |
| **Domain Events** | Event collection and publishing | Decouples order logic from side effects |
| **State Machine** | OrderStatus transitions | Prevents invalid state changes |
| **Value Objects** | OrderItem, Money, OrderId | Immutability, type safety, encapsulation |

---

## Related Documentation

- [Value Objects](value-objects.md) - OrderItem, Money, OrderId, OrderStatus
- [Domain Events](events.md) - Event types and patterns
- [Domain Errors](errors.md) - OrderError types
- [Order Repository Port](../ports/outgoing.md#orderrepository) - Persistence interface
- [Place Order Use Case](../ports/incoming.md#placeorderusecase) - Entry point for order creation

---

## Architecture Notes

The Order aggregate demonstrates **hexagonal architecture** principles:

1. **No Framework Dependencies**: Pure Kotlin, can be used in any context
2. **Domain-Centric**: Business rules live here, not in services
3. **Testable**: Can be tested without infrastructure
4. **Portable**: Can be moved to different frameworks without changes

**Location in Hexagon**: Inner circle (core domain), all dependencies point inward.


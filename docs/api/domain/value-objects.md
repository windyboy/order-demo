# Domain Layer - Value Objects

> **Architecture Layer**: Core Domain (Hexagonal Architecture - Innermost Circle)

This document describes the value objects in the order service domain model. Value objects are immutable objects that represent descriptive aspects of the domain with no conceptual identity.

## Table of Contents

- [Money](#money)
- [OrderItem](#orderitem)
- [OrderId](#orderid)
- [OrderStatus](#orderstatus)

---

## Money

**Package**: `me.windy.demo.order.core.domain`

**File**: `Money.kt`

### Overview

`Money` is a value object representing monetary amounts. It provides safe arithmetic operations and prevents primitive obsession (using `Double` for money is dangerous due to floating-point precision issues).

**Key Characteristics**:
- ✅ **Immutability**: Cannot be changed after creation
- ✅ **Self-Validation**: Enforces non-negative amounts
- ✅ **Value Semantics**: Compared by value, not identity
- ✅ **Encapsulation**: Business rules (precision, rounding) are hidden
- ✅ **Type Safety**: Cannot accidentally use `Double`/`BigDecimal` as money
- ✅ **Inline Class**: Zero runtime overhead (Kotlin optimization)

### Properties

| Property | Type | Description |
|----------|------|-------------|
| `amount` | `BigDecimal` | The monetary amount (2 decimal places, non-negative) |

**Invariants**:
- Amount must be non-negative
- All amounts normalized to 2 decimal places using `HALF_UP` rounding

### Operators

#### `plus(other: Money): Money`

Adds two monetary amounts.

```kotlin
operator fun plus(other: Money): Money
```

**Example**:
```kotlin
val price1 = Money.of(10.50)
val price2 = Money.of(5.25)
val total = price1 + price2 // Money(15.75)
```

---

#### `times(qty: Int): Money`

Multiplies money by a quantity.

```kotlin
operator fun times(qty: Int): Money
```

**Parameters**:
- `qty`: Quantity (must be non-negative)

**Returns**: Normalized money amount

**Throws**: `IllegalArgumentException` if quantity is negative

**Example**:
```kotlin
val unitPrice = Money.of(19.99)
val total = unitPrice * 3 // Money(59.97)
// NOT: 19.99 * 3 = 59.97000000000001 (float precision issues)
```

### Factory Methods

#### `Money.of(value: String): Money`

Creates Money from string representation.

```kotlin
fun of(value: String): Money
```

**Example**:
```kotlin
val price = Money.of("19.99")
```

---

#### `Money.of(value: Double): Money`

Creates Money from double value.

```kotlin
fun of(value: Double): Money
```

**Example**:
```kotlin
val price = Money.of(19.99)
```

---

#### `Money.of(value: BigDecimal): Money`

Creates Money from BigDecimal value.

```kotlin
fun of(value: BigDecimal): Money
```

### Constants

#### `Money.ZERO`

Represents zero money amount.

```kotlin
val ZERO: Money
```

**Example**:
```kotlin
val total = items.fold(Money.ZERO) { acc, item -> acc + item.subtotal() }
```

---

## OrderItem

**Package**: `me.windy.demo.order.core.domain`

**File**: `OrderItem.kt`

### Overview

`OrderItem` is a value object representing an item in an order. It encapsulates SKU, unit price, and quantity with validation.

### Properties

| Property | Type | Description |
|----------|------|-------------|
| `sku` | `String` | Product SKU (must not be blank) |
| `unitPrice` | `Money` | Unit price of the item |
| `quantity` | `Int` | Quantity ordered (must be positive) |

**Invariants**:
- SKU cannot be blank
- Quantity must be positive (> 0)
- Unit price must be valid Money (non-negative)

### Methods

#### `subtotal(): Money`

Calculates the subtotal for this line item (unitPrice × quantity).

```kotlin
fun subtotal(): Money
```

**Returns**: Subtotal amount

**Example**:
```kotlin
val item = OrderItem.of("SKU-001", Money.of(10.50), 3)
val subtotal = item.subtotal() // Money(31.50)
```

### Factory Methods

#### `OrderItem.of(sku: String, unitPrice: Money, quantity: Int): OrderItem`

Creates an OrderItem with validation.

```kotlin
companion object {
    fun of(sku: String, unitPrice: Money, quantity: Int): OrderItem
}
```

**Parameters**:
- `sku`: Product SKU (must not be blank)
- `unitPrice`: Unit price (Money value object)
- `quantity`: Quantity to order (must be positive)

**Returns**: Validated OrderItem instance

**Throws**: 
- `IllegalArgumentException` if SKU is blank
- `IllegalArgumentException` if quantity is not positive

**Example**:
```kotlin
val item = OrderItem.of("APPLE-001", Money.of(5.99), 3)
```

---

## OrderId

**Package**: `me.windy.demo.order.core.domain`

**File**: `OrderId.kt`

### Overview

`OrderId` is a value object representing a unique order identifier. It provides type safety to prevent mixing up different types of IDs.

### Properties

| Property | Type | Description |
|----------|------|-------------|
| `value` | `String` | The unique identifier string (must not be blank) |

**Invariants**:
- Value cannot be blank

### Factory Methods

#### `OrderId.generate(): OrderId`

Generates a new unique OrderId using UUID.

```kotlin
companion object {
    fun generate(): OrderId
}
```

**Returns**: New OrderId with generated UUID

**Example**:
```kotlin
val orderId = OrderId.generate() 
// OrderId("550e8400-e29b-41d4-a716-446655440000")
```

---

#### `OrderId.of(value: String): OrderId`

Creates OrderId from an existing string value.

```kotlin
companion object {
    fun of(value: String): OrderId
}
```

**Parameters**:
- `value`: The ID string (must not be blank)

**Returns**: OrderId instance

**Throws**: `IllegalArgumentException` if value is blank

**Example**:
```kotlin
val orderId = OrderId.of("order-12345")
```

---

## OrderStatus

**Package**: `me.windy.demo.order.core.domain`

**File**: `OrderStatus.kt`

### Overview

`OrderStatus` represents the lifecycle status of an order. It implements a state machine pattern to prevent invalid state transitions.

### Enum Values

| Status | Description | Terminal? |
|--------|-------------|-----------|
| `NEW` | Order created but not yet confirmed/paid | No |
| `CONFIRMED` | Order confirmed and payment received | No |
| `PROCESSING` | Order being prepared/processed | No |
| `SHIPPED` | Order has been shipped/dispatched | No |
| `DELIVERED` | Order delivered to customer | **Yes** |
| `CANCELLED` | Order has been cancelled | **Yes** |

### Methods

#### `canTransitionTo(target: OrderStatus): Boolean`

Validates if transition to target status is allowed.

```kotlin
fun canTransitionTo(target: OrderStatus): Boolean
```

**Parameters**:
- `target`: The target status to transition to

**Returns**: `true` if transition is allowed, `false` otherwise

**Example**:
```kotlin
val status = OrderStatus.NEW
status.canTransitionTo(OrderStatus.CONFIRMED) // true
status.canTransitionTo(OrderStatus.SHIPPED) // false
```

### State Machine Diagram

```
NEW
 ├─→ CONFIRMED
 │    ├─→ PROCESSING
 │    │    ├─→ SHIPPED
 │    │    │    └─→ DELIVERED (terminal)
 │    │    └─→ CANCELLED (terminal)
 │    └─→ CANCELLED (terminal)
 └─→ CANCELLED (terminal)
```

### Valid State Transitions

| From | To | Valid? |
|------|-----|---------|
| `NEW` | `CONFIRMED` | ✅ Yes |
| `NEW` | `CANCELLED` | ✅ Yes |
| `NEW` | `PROCESSING` | ❌ No (must confirm first) |
| `CONFIRMED` | `PROCESSING` | ✅ Yes |
| `CONFIRMED` | `CANCELLED` | ✅ Yes |
| `PROCESSING` | `SHIPPED` | ✅ Yes |
| `PROCESSING` | `CANCELLED` | ✅ Yes |
| `SHIPPED` | `DELIVERED` | ✅ Yes |
| `DELIVERED` | _any_ | ❌ No (terminal state) |
| `CANCELLED` | _any_ | ❌ No (terminal state) |

**See Also**: [Order.transitionTo()](aggregates.md#transitiontonewstatus-orderstatus-resultorder)

---

## Why Value Objects?

Value objects provide several benefits:

1. **Prevents Primitive Obsession**: Using `Money` instead of `Double` prevents precision errors
2. **Type Safety**: Cannot accidentally mix up different types (OrderId vs CustomerId)
3. **Encapsulation**: Business rules centralized (e.g., Money rounding)
4. **Immutability**: Thread-safe, predictable behavior
5. **Expressiveness**: `Money.of(10.0)` is clearer than `10.0`
6. **Self-Validation**: Invalid states cannot be created

---

## Design Patterns Used

| Pattern | Application | Benefit |
|---------|-------------|---------|
| **Value Object** | Money, OrderItem, OrderId | Immutability, equality by value, type safety |
| **Inline Class** | Money, OrderId | Zero runtime overhead |
| **State Machine** | OrderStatus | Prevents invalid state transitions |
| **Factory Method** | All value objects | Controlled creation with validation |

---

## Related Documentation

- [Order Aggregate](aggregates.md) - Uses these value objects
- [Domain Errors](errors.md) - Error handling for validation failures
- [Place Order Command](../ports/incoming.md#placeordercommand) - Uses OrderItem
- [Application Service](../application/services.md) - Orchestrates value object creation

---

## Architecture Notes

Value objects are fundamental to **Domain-Driven Design**:

- **No Identity**: Compared by value, not by ID
- **Immutable**: Cannot be changed after creation (use copy for modifications)
- **Self-Validating**: Cannot exist in invalid state
- **Framework-Independent**: Pure Kotlin, no external dependencies

**Location in Hexagon**: Inner circle (core domain), used throughout all layers.


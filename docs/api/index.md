# API Documentation - Order Service

> **Hexagonal Architecture (Ports and Adapters Pattern)**

Welcome to the API documentation for the Order Service. This documentation is organized by architectural layer to help you understand the structure and design of the system.

## Table of Contents

- [Quick Start](#quick-start)
- [Architecture Overview](#architecture-overview)
- [Documentation by Layer](#documentation-by-layer)
- [Quick Reference](#quick-reference)
- [Design Patterns](#design-patterns)

---

## Quick Start

### For New Developers

1. **Start with Domain Layer**: Understand the core business logic
   - [Order Aggregate](domain/aggregates.md) - Heart of the system
   - [Value Objects](domain/value-objects.md) - Money, OrderItem, OrderId

2. **Understand Ports**: See how external world interacts with core
   - [Incoming Ports](ports/incoming.md) - Use case interfaces
   - [Outgoing Ports](ports/outgoing.md) - External dependencies

3. **Explore Adapters**: See how different UIs work
   - [HTTP Adapter](adapters/http.md) - REST API
   - [CLI Adapter](adapters/cli.md) - Command-line interface

### Common Tasks

| Task | Where to Look |
|------|---------------|
| **Add a new use case** | [Incoming Ports](ports/incoming.md) → [Handlers](application/handlers.md) → [Services](application/services.md) |
| **Change business rules** | [Domain Layer](domain/aggregates.md) |
| **Add new endpoint** | [HTTP Adapter](adapters/http.md) |
| **Switch database** | [Infrastructure Adapters](adapters/infrastructure.md) |
| **Handle new error type** | [Domain Errors](domain/errors.md) |
| **Add domain event** | [Domain Events](domain/events.md) |

---

## Architecture Overview

This system follows **Hexagonal Architecture** (also known as Ports and Adapters), organizing code into layers with strict dependency rules.

### Architectural Layers

```
┌─────────────────────────────────────────────────┐
│          ADAPTERS (Outer Layer)                 │
│  HTTP Controller, CLI, Repository Impl, etc.    │
│                                                 │
│  ┌───────────────────────────────────────────┐ │
│  │       PORTS (Interface Boundary)          │ │
│  │   Use Case Interfaces, Repository Ports  │ │
│  │                                           │ │
│  │  ┌─────────────────────────────────────┐ │ │
│  │  │    APPLICATION (Orchestration)      │ │ │
│  │  │   Handlers, Services               │ │ │
│  │  │                                    │ │ │
│  │  │  ┌──────────────────────────────┐ │ │ │
│  │  │  │   DOMAIN (Business Logic)    │ │ │ │
│  │  │  │  Order, Money, OrderItem    │ │ │ │
│  │  │  └──────────────────────────────┘ │ │ │
│  │  └─────────────────────────────────────┘ │ │
│  └───────────────────────────────────────────┘ │
└─────────────────────────────────────────────────┘
```

**Dependency Rule**: All dependencies point **INWARD** toward the domain.

---

## Documentation by Layer

### 1. Domain Layer (Core)

The **innermost layer** containing business rules and domain logic. Zero framework dependencies.

| Document | Description |
|----------|-------------|
| **[Aggregates](domain/aggregates.md)** | Order aggregate root - main business entity |
| **[Value Objects](domain/value-objects.md)** | Money, OrderItem, OrderId, OrderStatus |
| **[Domain Events](domain/events.md)** | OrderPlacedEvent, OrderStatusChangedEvent |
| **[Domain Errors](domain/errors.md)** | OrderError hierarchy and error handling |

**Key Classes**:
- `Order` - Aggregate root managing order lifecycle
- `Money` - Value object for monetary amounts (2 decimal precision)
- `OrderItem` - Value object representing line items
- `OrderStatus` - Enum with state machine for order states

---

### 2. Port Layer (Interfaces)

The **interface boundary** defining how external world interacts with core.

| Document | Description |
|----------|-------------|
| **[Incoming Ports](ports/incoming.md)** | Use case interfaces (PlaceOrderUseCase) |
| **[Outgoing Ports](ports/outgoing.md)** | External dependency interfaces (Repository, StockChecker, EventPublisher) |

**Incoming Ports** (Driving Ports):
- `PlaceOrderUseCase` - Entry point for order placement
- `PlaceOrderCommand` - Command object for order data

**Outgoing Ports** (Driven Ports):
- `OrderRepository` - Persistence interface
- `OrderQueryRepository` - Read-only operations (CQRS)
- `StockAvailabilityChecker` - Inventory checking
- `DomainEventPublisher` - Event publishing

---

### 3. Application Layer (Orchestration)

The **orchestration layer** coordinating domain objects and external dependencies.

| Document | Description |
|----------|-------------|
| **[Services](application/services.md)** | PlaceOrderService - business logic orchestration |
| **[Handlers](application/handlers.md)** | PlaceOrderHandler - use case implementation |

**Key Classes**:
- `PlaceOrderService` - Orchestrates order placement (check stock → create order → save → publish events)
- `PlaceOrderHandler` - Thin implementation of PlaceOrderUseCase, delegates to service
- `ApplicationConfig` - Dependency injection configuration

---

### 4. Adapter Layer (Infrastructure)

The **outermost layer** connecting external systems and UIs.

#### Inbound Adapters (Driving Adapters)

| Document | Description |
|----------|-------------|
| **[HTTP Adapter](adapters/http.md)** | REST API controller, DTOs, mappers |
| **[CLI Adapter](adapters/cli.md)** | Command-line interface (demonstrates adapter swapping) |

**HTTP Adapter**:
- `OrderController` - REST endpoints (POST /orders)
- `PlaceOrderRequest/Response` - DTOs
- `OrderMapper` - DTO ↔ Domain transformation
- `ApiResponse` - Standardized response wrapper

**CLI Adapter**:
- `OrderCLI` - Command-line demo
- Uses **same use case** as HTTP adapter (proves hexagonal architecture!)

#### Outbound Adapters (Driven Adapters)

| Document | Description |
|----------|-------------|
| **[Infrastructure Adapters](adapters/infrastructure.md)** | Repository, StockChecker, EventPublisher implementations |

**Implementations**:
- `InMemoryOrderRepository` - Fast in-memory storage (dev/test)
- `DummyStockAvailabilityChecker` - Simulated inventory (dev/test)
- `LoggingDomainEventPublisher` - Console logging (dev/test)

---

## Quick Reference

### Core Domain Types

| Type | Purpose | Example |
|------|---------|---------|
| `Order` | Aggregate root | `Order.create(items)` |
| `OrderId` | Unique identifier | `OrderId.generate()` |
| `OrderItem` | Line item | `OrderItem.of("SKU-001", Money.of(10.50), 2)` |
| `Money` | Monetary amount | `Money.of(19.99)` |
| `OrderStatus` | Order state | `OrderStatus.NEW`, `OrderStatus.CONFIRMED` |

### Port Interfaces

| Port | Type | Purpose |
|------|------|---------|
| `PlaceOrderUseCase` | Inbound | Order placement entry point |
| `OrderRepository` | Outbound | Order persistence |
| `StockAvailabilityChecker` | Outbound | Inventory checking |
| `DomainEventPublisher` | Outbound | Event publishing |

### Error Types

| Error | HTTP Status | Code |
|-------|-------------|------|
| `InsufficientStock` | 409 Conflict | INSUFFICIENT_STOCK |
| `InvalidOrder` | 400 Bad Request | INVALID_ORDER |
| `InvalidState` | 400 Bad Request | INVALID_STATE |
| `DomainViolation` | 400 Bad Request | DOMAIN_VIOLATION |
| `OrderPlacementFailed` | 500 Internal Server Error | ORDER_PLACEMENT_FAILED |

### API Endpoints

| Endpoint | Method | Purpose |
|----------|--------|---------|
| `/orders` | POST | Place a new order |
| `/orders/health` | GET | Health check |

---

## Design Patterns

This codebase demonstrates numerous design patterns:

### Domain-Driven Design (DDD)

| Pattern | Location | Benefit |
|---------|----------|---------|
| **Aggregate Root** | `Order` | Consistency boundary |
| **Value Object** | `Money`, `OrderItem`, `OrderId` | Immutability, self-validation |
| **Domain Events** | `OrderPlacedEvent`, etc. | Decoupled communication |
| **Factory Method** | `Order.create()` | Controlled creation |
| **Repository** | `OrderRepository` | Persistence abstraction |

### Hexagonal Architecture

| Pattern | Location | Benefit |
|---------|----------|---------|
| **Ports** | Port interfaces | Dependency inversion |
| **Adapters** | HTTP, CLI, Repository impl | Swappable implementations |
| **Use Case** | `PlaceOrderUseCase` | Clear boundaries |
| **Dependency Inversion** | Throughout | Core independence |

### Error Handling

| Pattern | Location | Benefit |
|---------|----------|---------|
| **Result Type** | All ports | Explicit error handling |
| **Sealed Class** | `OrderError` | Exhaustive pattern matching |
| **Error Codes** | All errors | Machine-readable |

### Other Patterns

| Pattern | Location | Benefit |
|---------|----------|---------|
| **Command** | `PlaceOrderCommand` | Encapsulates request data |
| **State Machine** | `OrderStatus` | Validates transitions |
| **Mapper** | `OrderMapper` | Layer decoupling |
| **DTO** | Request/Response objects | API/Domain separation |

---

## Architecture Benefits

### What This Architecture Provides

1. **Testability**: Each layer can be tested in isolation
   - Domain: Pure business logic tests
   - Application: Tests with fakes
   - Adapters: Integration tests

2. **Flexibility**: Easy to swap implementations
   - In-memory → JPA database
   - HTTP → CLI → GraphQL
   - Logging → Kafka event publisher

3. **Maintainability**: Clear separation of concerns
   - Business rules in domain
   - Orchestration in application
   - Technology details in adapters

4. **Framework Independence**: Core is portable
   - Domain has zero dependencies
   - Can move to different framework
   - Business logic is reusable

5. **Adapter Swapping**: Multiple UIs with same logic
   - HTTP and CLI use same use case
   - Zero code duplication
   - Proves the pattern works!

---

## Related Documentation

### Project Documentation

- **[README.md](../../README.md)** - Project overview and quick start
- **[ARCHITECTURE.md](../../ARCHITECTURE.md)** - Detailed architecture design
- **[ARCHITECTURE_COMPARISON.md](../ARCHITECTURE_COMPARISON.md)** - Why hexagonal architecture wins
- **[ErrorMapping.md](../../ErrorMapping.md)** - HTTP error status code mapping
- **[DEMO_SCRIPT.md](../../DEMO_SCRIPT.md)** - Live presentation guide

### External Resources

- [Hexagonal Architecture (Alistair Cockburn)](https://alistair.cockburn.us/hexagonal-architecture/)
- [Clean Architecture (Uncle Bob)](https://blog.cleancoder.com/uncle-bob/2012/08/13/the-clean-architecture.html)
- [Domain-Driven Design (Eric Evans)](https://www.domainlanguage.com/ddd/)
- [Kotlin Documentation](https://kotlinlang.org/docs/home.html)
- [Micronaut Framework](https://docs.micronaut.io/)

---

## Navigation Tips

### Reading Order for New Team Members

1. **Start here** → You are here!
2. **[Order Aggregate](domain/aggregates.md)** → Understand the core entity
3. **[Value Objects](domain/value-objects.md)** → Learn the building blocks
4. **[PlaceOrderUseCase](ports/incoming.md)** → See how to place orders
5. **[PlaceOrderService](application/services.md)** → Understand orchestration
6. **[HTTP Adapter](adapters/http.md)** → See how API works
7. **[CLI Adapter](adapters/cli.md)** → See adapter swapping in action!

### By Concern

- **Adding Features**: Start with [Incoming Ports](ports/incoming.md)
- **Changing Business Rules**: Go to [Domain Layer](domain/aggregates.md)
- **API Changes**: See [HTTP Adapter](adapters/http.md)
- **Database Changes**: Check [Infrastructure Adapters](adapters/infrastructure.md)
- **Error Handling**: Review [Domain Errors](domain/errors.md)

---

## Contributing

When adding new features:

1. **Domain First**: Add business logic to domain layer
2. **Define Ports**: Create port interfaces for new dependencies
3. **Implement Use Case**: Add handler and service in application layer
4. **Add Adapters**: Create HTTP/CLI adapters as needed
5. **Document**: Update this documentation!

---

## Feedback

This documentation was generated to help developers understand the hexagonal architecture implementation. If you find gaps or have suggestions, please contribute!

---

**Welcome to the Order Service!** This architecture demonstrates production-quality hexagonal architecture with:
- ✅ Complete layer separation
- ✅ Adapter swapping (HTTP + CLI)
- ✅ Rich domain model with DDD patterns
- ✅ Result type error handling
- ✅ Domain events
- ✅ Comprehensive testing

Happy coding! 🚀


package me.windy.demo

import io.micronaut.runtime.Micronaut.run

/**
 * Main application entry point for the Order Service.
 *
 * This application demonstrates hexagonal architecture (Ports and Adapters) with:
 * - Multiple inbound adapters (HTTP REST API, CLI)
 * - Clean separation of concerns (Domain, Application, Adapters)
 * - Dependency inversion (core defines ports, adapters implement them)
 * - Rich domain model with DDD patterns
 *
 * ## Running the Application
 *
 * **HTTP Server Mode** (default):
 * ```
 * ./gradlew run
 * ```
 * Then access: http://localhost:8080/orders
 *
 * **CLI Demo Mode**:
 * ```
 * ./gradlew run --args="cli demo"
 * ```
 *
 * @see me.windy.demo.order.adapter.incoming.http.OrderController
 * @see me.windy.demo.order.adapter.incoming.cli.OrderCLI
 */
fun main(args: Array<String>) {
    run(*args)
}

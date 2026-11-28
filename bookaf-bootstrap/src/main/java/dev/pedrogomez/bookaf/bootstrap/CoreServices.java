package dev.pedrogomez.bookaf.bootstrap;

import dev.pedrogomez.bookaf.application.service.OrderService;
import dev.pedrogomez.bookaf.application.service.QueryService;

/**
 * Servicios que implementan varios puertos de entrada. Se guardan aquí sin envolver y se exponen como un bean
 * trazado por cada interfaz, para que cada puerto tenga un único candidato.
 */
public record CoreServices(OrderService orders, QueryService queries) {
}

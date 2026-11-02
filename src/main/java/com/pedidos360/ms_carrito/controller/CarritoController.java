package com.pedidos360.ms_carrito.controller;

import com.pedidos360.ms_carrito.entity.CarritoItem;
import com.pedidos360.ms_carrito.kafka.TiendaEvento;
import com.pedidos360.ms_carrito.kafka.TiendaEventoPublisher;
import com.pedidos360.ms_carrito.service.CarritoService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

// Controladores REST para la gestión del carrito de compras - Pedidos360 (v1.1.0)
@RestController
@RequestMapping("/api/carrito")
public class CarritoController {

    // Body de /interaccion: el producto que el usuario agrego al carrito
    public record InteraccionRequest(Long productoId, String nombreProducto, String categoria) {}

    private final CarritoService service;
    private final TiendaEventoPublisher eventoPublisher;

    public CarritoController(CarritoService service, TiendaEventoPublisher eventoPublisher) {
        this.service = service;
        this.eventoPublisher = eventoPublisher;
    }

    @GetMapping("/usuario/{usuarioId}")
    public List<CarritoItem> getByUsuario(@PathVariable String usuarioId) {
        return service.obtenerPorUsuario(usuarioId);
    }

    @PostMapping
    public ResponseEntity<CarritoItem> agregarItem(
            @RequestBody CarritoItem item) {

        CarritoItem guardado = service.agregarOActualizar(item);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(guardado);
    }

    // Registra que el usuario agrego un producto al carrito
    // -> evento PRODUCTO_AGREGADO_CARRITO en Kafka (no guarda nada en MySQL).
    @PostMapping("/interaccion")
    public ResponseEntity<Void> registrarInteraccion(@RequestBody InteraccionRequest request,
                                                     @AuthenticationPrincipal Jwt jwt) {
        if (request == null || request.productoId() == null) {
            return ResponseEntity.badRequest().build();
        }

        eventoPublisher.publicar(TiendaEvento.agregadoAlCarrito(
                usuarioDesde(jwt),
                request.productoId(),
                request.nombreProducto(),
                request.categoria()
        ));

        return ResponseEntity.accepted().build();
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> eliminarItem(@PathVariable Long id) {

        service.eliminarItem(id);

        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/usuario/{usuarioId}")
    public ResponseEntity<Void> vaciarCarrito(
            @PathVariable String usuarioId) {

        service.vaciarCarrito(usuarioId);

        return ResponseEntity.noContent().build();
    }

    // Mismo usuarioId que usan los otros microservicios (UPN / correo del token)
    private static String usuarioDesde(Jwt jwt) {
        if (jwt == null) {
            return "anonimo";
        }
        for (String claim : new String[]{"preferred_username", "upn", "unique_name", "email"}) {
            String valor = jwt.getClaimAsString(claim);
            if (valor != null && !valor.isBlank()) {
                return valor;
            }
        }
        return jwt.getSubject();
    }
}
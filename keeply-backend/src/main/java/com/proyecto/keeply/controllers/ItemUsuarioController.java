package com.proyecto.keeply.controllers;

import com.proyecto.keeply.entities.ItemUsuario;
import com.proyecto.keeply.entities.Usuario;
import com.proyecto.keeply.security.UsuarioActual;
import com.proyecto.keeply.services.ItemUsuarioService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

/**
 * Controlador REST que expone las operaciones de la Biblioteca Personal ("ItemUsuario").
 * Permite listar, agregar, actualizar y borrar elementos (películas, libros, etc.) 
 * que un usuario en particular ha decidido guardar o consumir.
 */
@RestController
@RequestMapping("/api/items")
@RequiredArgsConstructor
public class ItemUsuarioController {

    private final ItemUsuarioService itemUsuarioService;
    private final UsuarioActual usuarioActual;

    /**
     * Obtiene un registro individual de biblioteca basado en su ID único.
     * @param id ID interno de la entrada (ItemUsuario).
     * @return 200 OK con el objeto si se encuentra, 404 si no.
     */
    @GetMapping("/{id}")
    public ResponseEntity<ItemUsuario> getItemById(@PathVariable Integer id) {
        return itemUsuarioService.findById(id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    /**
     * Retorna la "Biblioteca de un Usuario", es decir, la lista completa de ítems 
     * asociados a un usuario en concreto.
     * @param usuarioId ID del dueño de la biblioteca.
     * @return 200 OK con la colección de ítems.
     */
    @GetMapping("/usuario/{usuarioId}")
    public ResponseEntity<List<ItemUsuario>> getItemsByUsuario(@PathVariable Integer usuarioId) {
        return ResponseEntity.ok(itemUsuarioService.findByUsuarioId(usuarioId));
    }

    /**
     * Registra un nuevo elemento en la biblioteca del usuario autenticado.
     * @param itemUsuario Objeto JSON representando el ítem (incluye la relación a la obra).
     * @return 201 Created con el nuevo ítem, o 200 OK con el existente si la obra ya estaba guardada.
     */
    @PostMapping
    public ResponseEntity<ItemUsuario> createItem(@RequestBody ItemUsuario itemUsuario) {
        if (itemUsuario.getObra() == null || itemUsuario.getObra().getIdObra() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Falta la obra");
        }
        exigirValoracionValida(itemUsuario.getValoracionPersonal());

        Usuario usuario = usuarioActual.obtener();
        Optional<ItemUsuario> existente =
                itemUsuarioService.findByUsuarioYObra(usuario, itemUsuario.getObra().getIdObra());
        if (existente.isPresent()) {
            return ResponseEntity.ok(existente.get());
        }

        itemUsuario.setIdItemUsuario(null);
        itemUsuario.setUsuario(usuario);
        ItemUsuario saved = itemUsuarioService.save(itemUsuario);
        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }

    /**
     * Actualiza el estado y la valoración de un ítem existente (ej. pasar de "Plan to Watch" a "Completed").
     * @param id El identificador del registro en biblioteca.
     * @param itemUsuario Los nuevos datos enviados por el frontend.
     * @return 200 OK con el ítem modificado, o 404 si no existe.
     */
    @PutMapping("/{id}")
    public ResponseEntity<ItemUsuario> updateItem(@PathVariable Integer id, @RequestBody ItemUsuario itemUsuario) {
        return itemUsuarioService.findById(id)
                .map(existente -> {
                    usuarioActual.exigirQueSea(existente.getUsuario().getIdUsuario());
                    exigirValoracionValida(itemUsuario.getValoracionPersonal());
                    existente.setEstado(itemUsuario.getEstado());
                    existente.setValoracionPersonal(itemUsuario.getValoracionPersonal());
                    return ResponseEntity.ok(itemUsuarioService.save(existente));
                })
                .orElse(ResponseEntity.notFound().build());
    }

    /**
     * Elimina un ítem de la biblioteca de un usuario.
     * @param id El ID interno del registro a borrar.
     * @return 204 No Content confirmando la acción, o 404 si ya no estaba en la base de datos.
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteItem(@PathVariable Integer id) {
        Optional<ItemUsuario> existente = itemUsuarioService.findById(id);
        if (existente.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        usuarioActual.exigirQueSea(existente.get().getUsuario().getIdUsuario());
        itemUsuarioService.deleteById(id);
        return ResponseEntity.noContent().build();
    }

    /** La valoración es opcional, pero si se envía debe estar entre 1 y 10. */
    private void exigirValoracionValida(BigDecimal valoracion) {
        if (valoracion != null
                && (valoracion.compareTo(BigDecimal.ONE) < 0 || valoracion.compareTo(BigDecimal.TEN) > 0)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La valoración debe estar entre 1 y 10");
        }
    }
}

